package com.unilink.server.service.buddy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.unilink.server.service.buddy.BuddyMatchingPolicy.MatchingEntity;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.TimeWindow;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class HeuristicBuddyMatchingPolicyTest {
    private final HeuristicBuddyMatchingPolicy policy = new HeuristicBuddyMatchingPolicy();
    private final LocalDateTime start = LocalDateTime.of(2026, 12, 1, 18, 0);

    @Test void catalogMatchesFinalModelVocabulary() {
        assertEquals(6, BuddyActivityCatalog.CATEGORIES.size());
        assertEquals(43, BuddyActivityCatalog.CATEGORIES.stream().mapToInt(item -> item.projects().size()).sum());
        assertTrue(BuddyActivityCatalog.CATEGORIES.stream().noneMatch(item -> item.projects().contains("其他")));
    }

    @Test void nearbyTimeWindowsCanMatchWithoutExactOverlap() {
        MatchingEntity left = entity("INTENT", 1L, 11L, "羽毛球", start, start.plusHours(1));
        MatchingEntity right = entity("POST", 2L, 12L, "羽毛球", start.plusMinutes(90), start.plusHours(3));
        var proposals = policy.propose(1L, List.of(left, right), 10);
        assertEquals(1, proposals.size());
        assertTrue(proposals.get(0).timeScore() > 0);
        assertTrue(proposals.get(0).score() >= 0.58);
    }

    @Test void differentProjectsAndSameOwnerDoNotForceAGroup() {
        MatchingEntity left = entity("INTENT", 1L, 11L, "羽毛球", start, start.plusHours(1));
        MatchingEntity differentProject = entity("POST", 2L, 12L, "篮球", start, start.plusHours(1));
        MatchingEntity sameOwner = entity("POST", 3L, 11L, "羽毛球", start, start.plusHours(1));
        assertTrue(policy.propose(1L, List.of(left, differentProject, sameOwner), 10).isEmpty());
    }

    @Test void insufficientSupplyWaitsInsteadOfCreatingAnUndersizedGroup() {
        MatchingEntity left = new MatchingEntity("INTENT", 1L, 11L, "sport", "羽毛球",
                List.of(new TimeWindow(start, start.plusHours(1))), 3, 4, start.plusHours(5), true,
                List.of("新手"), start.minusHours(1));
        MatchingEntity right = new MatchingEntity("POST", 2L, 12L, "sport", "羽毛球",
                List.of(new TimeWindow(start, start.plusHours(1))), 3, 4, start.plusHours(5), true,
                List.of("新手"), start.minusHours(1));
        assertTrue(policy.propose(1L, List.of(left, right), 10).isEmpty());
    }

    private MatchingEntity entity(String type, Long id, Long owner, String project,
            LocalDateTime windowStart, LocalDateTime windowEnd) {
        return new MatchingEntity(type, id, owner, "sport", project,
                List.of(new TimeWindow(windowStart, windowEnd)), 2, 4, start.plusHours(5),
                true, List.of("新手", "轻松"), start.minusHours(1));
    }
}
