package com.unilink.server.service.buddy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilink.server.common.TimeZones;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.CandidateProposal;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.MatchingEntity;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.PolicyStatus;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/** Calls the local PyTorch sidecar and validates every proposed state transition before persistence. */
@Primary
@Service
public class TrainedBuddyMatchingPolicy implements BuddyMatchingPolicy {
    private static final Logger LOG = LoggerFactory.getLogger(TrainedBuddyMatchingPolicy.class);
    private static final int MAX_POSTS_PER_GROUP = 3;
    private final HeuristicBuddyMatchingPolicy fallback;
    private final ObjectMapper json;
    private final HttpClient http;
    private final URI baseUri;
    private final boolean enabled;
    private volatile boolean modelReady;
    private volatile String activePolicy = "heuristic-v1";
    private volatile String detail;

    @Autowired
    public TrainedBuddyMatchingPolicy(
            HeuristicBuddyMatchingPolicy fallback,
            ObjectMapper json,
            @Value("${AI_MATCHING_URL:http://127.0.0.1:8091}") String url,
            @Value("${AI_MATCHING_ENABLED:true}") boolean enabled) {
        this(fallback, json, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build(),
                URI.create(url), enabled);
    }

    TrainedBuddyMatchingPolicy(HeuristicBuddyMatchingPolicy fallback, ObjectMapper json,
            HttpClient http, URI baseUri, boolean enabled) {
        this.fallback = fallback;
        this.json = json;
        this.http = http;
        this.baseUri = baseUri;
        this.enabled = enabled;
        this.detail = enabled ? "model service has not been contacted" : "disabled by AI_MATCHING_ENABLED";
    }

    @Override
    public String name() { return "hgt-ppo-sidecar"; }

    @Override
    public List<CandidateProposal> propose(Long schoolId, List<MatchingEntity> entities, int limit) {
        if (!enabled) return fallback.propose(schoolId, entities, limit);
        try {
            LocalDateTime current = LocalDateTime.now(TimeZones.SHANGHAI);
            InferenceRequest payload = new InferenceRequest(
                    schoolId.toString(), requestId(schoolId, entities, current), current,
                    Math.max(1, Math.min(40, limit)), entities);
            HttpRequest request = HttpRequest.newBuilder(baseUri.resolve("/v1/propose"))
                    .timeout(Duration.ofSeconds(12))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("model service returned HTTP " + response.statusCode());
            }
            InferenceResponse inference = json.readValue(response.body(), InferenceResponse.class);
            List<CandidateProposal> proposals = validate(inference, entities, payload.now(), payload.limit());
            modelReady = true;
            activePolicy = inference.policyName();
            detail = "model inference ready";
            return proposals;
        } catch (IOException error) {
            fallback(error.getMessage());
            return fallback.propose(schoolId, entities, limit);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            fallback("model request was interrupted");
            return fallback.propose(schoolId, entities, limit);
        } catch (RuntimeException error) {
            fallback("invalid model response: " + error.getMessage());
            return fallback.propose(schoolId, entities, limit);
        }
    }

    @Override
    public PolicyStatus status() {
        if (enabled) probeHealth();
        return new PolicyStatus(name(), activePolicy, modelReady, !modelReady, detail);
    }

    private void probeHealth() {
        try {
            HttpRequest request = HttpRequest.newBuilder(baseUri.resolve("/health"))
                    .timeout(Duration.ofSeconds(3)).GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
            HealthResponse health = json.readValue(response.body(), HealthResponse.class);
            if (!"UP".equals(health.status()) || health.policyName() == null || health.policyName().isBlank()) {
                throw new IOException("model health payload is invalid");
            }
            modelReady = true;
            activePolicy = health.policyName();
            detail = "checkpoint update " + health.checkpointUpdate() + " on " + health.device();
        } catch (IOException error) {
            fallback(error.getMessage());
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            fallback("health request was interrupted");
        }
    }

    private void fallback(String reason) {
        modelReady = false;
        activePolicy = fallback.name();
        detail = reason == null || reason.isBlank() ? "model service unavailable" : reason;
        LOG.warn("AI matching fallback activated: {}", detail);
    }

    private List<CandidateProposal> validate(
            InferenceResponse response,
            List<MatchingEntity> input,
            LocalDateTime now,
            int limit) {
        if (response == null || response.policyName() == null || response.policyName().isBlank()
                || response.policyName().length() > 64 || response.proposals() == null) {
            throw new IllegalArgumentException("missing policy name or proposals");
        }
        Map<String, MatchingEntity> byReference = new HashMap<>();
        for (MatchingEntity entity : input) byReference.put(key(entity.entityType(), entity.entityId()), entity);
        List<CandidateProposal> result = new ArrayList<>();
        Set<String> signatures = new HashSet<>();
        for (InferenceProposal proposal : response.proposals()) {
            if (result.size() >= limit || proposal == null || proposal.members() == null) break;
            List<MatchingEntity> members = new ArrayList<>();
            Set<String> references = new HashSet<>();
            Set<Long> owners = new HashSet<>();
            int posts = 0;
            int capacity = Integer.MAX_VALUE;
            for (EntityReference reference : proposal.members()) {
                if (reference == null) throw new IllegalArgumentException("null entity reference");
                String key = key(reference.entityType(), reference.entityId());
                MatchingEntity entity = byReference.get(key);
                if (entity == null || !references.add(key) || !owners.add(entity.ownerId())) {
                    throw new IllegalArgumentException("unknown, duplicate or same-owner entity");
                }
                if ("POST".equals(entity.entityType())) posts++;
                capacity = Math.min(capacity, entity.maximumPeople());
                members.add(entity);
            }
            if (members.size() < 2 || members.size() > capacity || posts > MAX_POSTS_PER_GROUP) {
                throw new IllegalArgumentException("proposal violates group capacity");
            }
            if (proposal.suggestedStart() == null || proposal.suggestedEnd() == null
                    || !proposal.suggestedEnd().isAfter(proposal.suggestedStart())
                    || proposal.expiresAt() == null || !proposal.expiresAt().isAfter(now)
                    || !validScore(proposal.score()) || !validScore(proposal.timeScore())) {
                throw new IllegalArgumentException("proposal has invalid times or scores");
            }
            String signature = references.stream().sorted().reduce((left, right) -> left + "|" + right).orElseThrow();
            if (!signatures.add(signature)) continue;
            result.add(new CandidateProposal(List.copyOf(members), proposal.suggestedStart(),
                    proposal.suggestedEnd(), proposal.score(), proposal.timeScore(), proposal.expiresAt(),
                    response.policyName()));
        }
        return result;
    }

    private boolean validScore(double value) { return Double.isFinite(value) && value >= 0.0 && value <= 1.0; }

    private String requestId(Long schoolId, List<MatchingEntity> entities, LocalDateTime current) {
        try {
            long fiveMinuteBucket = current.atZone(TimeZones.SHANGHAI).toEpochSecond() / 300;
            byte[] snapshot = json.writeValueAsBytes(
                    new MatchingSnapshot(schoolId, fiveMinuteBucket, entities));
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(snapshot));
        } catch (IOException error) {
            throw new IllegalArgumentException("cannot serialize matching snapshot", error);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }

    private String key(String entityType, Object entityId) {
        return String.valueOf(entityType).toUpperCase() + ":" + entityId;
    }

    private record InferenceRequest(
            String schoolId, String requestId, LocalDateTime now, int limit,
            List<MatchingEntity> entities) { }
    private record MatchingSnapshot(
            Long schoolId, long fiveMinuteBucket, List<MatchingEntity> entities) { }
    private record EntityReference(String entityType, String entityId) { }
    private record InferenceProposal(
            List<EntityReference> members, LocalDateTime suggestedStart, LocalDateTime suggestedEnd,
            double score, double timeScore, LocalDateTime expiresAt) { }
    private record InferenceResponse(String policyName, List<InferenceProposal> proposals, Object diagnostics) { }
    private record HealthResponse(
            String status, String modelType, String policyName, int checkpointUpdate,
            String checkpointSha256, String device) { }
}
