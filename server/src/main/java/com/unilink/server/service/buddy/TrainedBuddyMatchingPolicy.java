package com.unilink.server.service.buddy;

import ai.onnxruntime.OrtException;
import com.unilink.server.common.TimeZones;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.CandidateProposal;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.MatchingEntity;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.PolicyStatus;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/** Runs the trained HGT + Set Transformer + PPO policy directly inside the JVM. */
@Primary
@Service
public class TrainedBuddyMatchingPolicy implements BuddyMatchingPolicy {
    private static final Logger LOG = LoggerFactory.getLogger(TrainedBuddyMatchingPolicy.class);
    private static final int MAXIMUM_CACHE_ENTRIES = 128;

    private final HeuristicBuddyMatchingPolicy fallback;
    private final boolean enabled;
    private final OnnxMatchingModel model;
    private final OnnxBuddyMatchingPlanner planner;
    private final Map<String, List<CandidateProposal>> cache = new LinkedHashMap<>(16, 0.75f, true);
    private volatile boolean modelReady;
    private volatile String activePolicy;
    private volatile String detail;

    @Autowired
    public TrainedBuddyMatchingPolicy(
            HeuristicBuddyMatchingPolicy fallback,
            @Value("${AI_MATCHING_MODEL:classpath:/models/unilink-matching.onnx}") String modelLocation,
            @Value("${AI_MATCHING_ENABLED:true}") boolean enabled) {
        this.fallback = fallback;
        this.enabled = enabled;
        OnnxMatchingModel loaded = null;
        OnnxBuddyMatchingPlanner loadedPlanner = null;
        if (enabled) {
            try {
                loaded = new OnnxMatchingModel(modelLocation);
                loadedPlanner = new OnnxBuddyMatchingPlanner(loaded);
                modelReady = true;
                activePolicy = loaded.policyName();
                detail = "ONNX Runtime " + loaded.runtimeVersion() + ", model "
                        + loaded.sha256().substring(0, 12);
                LOG.info("AI matching ONNX model ready: policy={}, sha256={}", activePolicy, loaded.sha256());
            } catch (IOException | OrtException | RuntimeException error) {
                if (loaded != null) loaded.close();
                activePolicy = fallback.name();
                detail = "ONNX model unavailable: " + concise(error);
                LOG.warn("AI matching fallback activated: {}", detail);
            }
        } else {
            activePolicy = fallback.name();
            detail = "disabled by AI_MATCHING_ENABLED";
        }
        model = loaded;
        planner = loadedPlanner;
    }

    @Override
    public String name() {
        return "hgt-ppo-onnx";
    }

    @Override
    public List<CandidateProposal> propose(Long schoolId, List<MatchingEntity> entities, int limit) {
        if (!enabled || planner == null || !modelReady) return fallback.propose(schoolId, entities, limit);
        LocalDateTime now = LocalDateTime.now(TimeZones.SHANGHAI);
        String fingerprint = fingerprint(schoolId, entities, limit, now, TimeZones.SHANGHAI);
        List<CandidateProposal> cached = cached(fingerprint);
        if (cached != null) return cached;
        try {
            long seed = ByteBuffer.wrap(HexFormat.of().parseHex(fingerprint), 0, Long.BYTES).getLong();
            List<CandidateProposal> proposals = List.copyOf(planner.plan(schoolId, entities, limit, now, seed));
            putCache(fingerprint, proposals);
            modelReady = true;
            activePolicy = model.policyName();
            return proposals;
        } catch (OrtException | RuntimeException error) {
            modelReady = false;
            activePolicy = fallback.name();
            detail = "ONNX inference failed: " + concise(error);
            LOG.warn("AI matching fallback activated: {}", detail);
            return fallback.propose(schoolId, entities, limit);
        }
    }

    @Override
    public PolicyStatus status() {
        return new PolicyStatus(name(), activePolicy, modelReady, !modelReady, detail);
    }

    @PreDestroy
    void close() {
        if (model != null) model.close();
    }

    private synchronized List<CandidateProposal> cached(String fingerprint) {
        return cache.get(fingerprint);
    }

    private synchronized void putCache(String fingerprint, List<CandidateProposal> proposals) {
        cache.put(fingerprint, proposals);
        while (cache.size() > MAXIMUM_CACHE_ENTRIES) {
            String oldest = cache.keySet().iterator().next();
            cache.remove(oldest);
        }
    }

    private String fingerprint(
            Long schoolId, List<MatchingEntity> entities, int limit,
            LocalDateTime now, ZoneId zoneId) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long bucket = now.atZone(zoneId).toEpochSecond() / 300;
            update(digest, schoolId + "|" + bucket + "|" + limit);
            List<MatchingEntity> ordered = new ArrayList<>(entities);
            ordered.sort(Comparator.comparing(MatchingEntity::entityType)
                    .thenComparing(MatchingEntity::entityId));
            for (MatchingEntity entity : ordered) {
                update(digest, entity.entityType() + "|" + entity.entityId() + "|" + entity.ownerId()
                        + "|" + entity.activityCategory() + "|" + entity.activityProject()
                        + "|" + entity.timeWindows() + "|" + entity.minimumPeople()
                        + "|" + entity.maximumPeople() + "|" + entity.deadline()
                        + "|" + entity.organizerWillingness() + "|" + entity.keywords()
                        + "|" + entity.createdAt());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }

    private void update(MessageDigest digest, String value) {
        digest.update(value.getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
    }

    private static String concise(Throwable error) {
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }
}
