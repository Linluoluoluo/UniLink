package com.unilink.server.service.buddy;

import java.time.LocalDateTime;
import java.util.List;

/** Replace this bean with the trained-model adapter; transactional state changes stay in BuddyMatchingService. */
public interface BuddyMatchingPolicy {
    String name();

    List<CandidateProposal> propose(List<MatchingEntity> entities, int limit);

    record MatchingEntity(
            String entityType, Long entityId, Long ownerId,
            String activityCategory, String activityProject,
            List<TimeWindow> timeWindows,
            int minimumPeople, int maximumPeople, LocalDateTime deadline,
            boolean organizerWillingness, List<String> keywords) { }

    record TimeWindow(LocalDateTime start, LocalDateTime end) { }

    record CandidateProposal(
            List<MatchingEntity> members,
            LocalDateTime suggestedStart, LocalDateTime suggestedEnd,
            double score, double timeScore, LocalDateTime expiresAt) { }
}
