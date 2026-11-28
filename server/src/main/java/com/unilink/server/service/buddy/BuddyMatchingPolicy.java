package com.unilink.server.service.buddy;

import java.time.LocalDateTime;
import java.util.List;

/** Produces candidate plans; transactional state changes always stay in BuddyMatchingService. */
public interface BuddyMatchingPolicy {
    String name();

    List<CandidateProposal> propose(Long schoolId, List<MatchingEntity> entities, int limit);

    default PolicyStatus status() {
        return new PolicyStatus(name(), name(), true, false, "ready");
    }

    record MatchingEntity(
            String entityType, Long entityId, Long ownerId,
            String activityCategory, String activityProject,
            List<TimeWindow> timeWindows,
            int minimumPeople, int maximumPeople, LocalDateTime deadline,
            boolean organizerWillingness, List<String> keywords, LocalDateTime createdAt) { }

    record TimeWindow(LocalDateTime start, LocalDateTime end) { }

    record CandidateProposal(
            List<MatchingEntity> members,
            LocalDateTime suggestedStart, LocalDateTime suggestedEnd,
            double score, double timeScore, LocalDateTime expiresAt, String policyName) { }

    record PolicyStatus(
            String configuredPolicy, String activePolicy, boolean modelReady,
            boolean usingFallback, String detail) { }
}
