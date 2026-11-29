package com.unilink.server.service.buddy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.unilink.server.common.TimeZones;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.MatchingEntity;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.TimeWindow;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class TrainedBuddyMatchingPolicyTest {
    @Test void productionConstructorIsExplicitlyAutowired() throws Exception {
        var constructor = TrainedBuddyMatchingPolicy.class.getConstructor(
                HeuristicBuddyMatchingPolicy.class, String.class, boolean.class);

        assertTrue(constructor.isAnnotationPresent(Autowired.class));
    }

    @Test void bundledOnnxModelLoadsAndRunsWithoutSidecar() {
        LocalDateTime now = LocalDateTime.now(TimeZones.SHANGHAI);
        LocalDateTime start = now.plusHours(3);
        TrainedBuddyMatchingPolicy policy = new TrainedBuddyMatchingPolicy(
                new HeuristicBuddyMatchingPolicy(), OnnxMatchingModel.DEFAULT_LOCATION, true);

        List<MatchingEntity> demand = new ArrayList<>();
        for (long index = 1; index <= 128; index++) {
            demand.add(entity(index % 2 == 0 ? "POST" : "INTENT", index, 10L + index,
                    start, start.plusHours(2), now.plusHours(2)));
        }
        var result = policy.propose(7L, demand, 10);

        assertTrue(policy.status().modelReady(), policy.status().detail());
        assertEquals("hgt-ppo-onnx-u39", policy.status().activePolicy());
        assertFalse(result.isEmpty(), "trained policy should produce a shown group for dense compatible demand");
        assertTrue(result.stream().allMatch(proposal -> proposal.policyName().equals("hgt-ppo-onnx-u39")));
        assertTrue(result.stream().allMatch(proposal -> proposal.members().stream()
                .map(MatchingEntity::ownerId).distinct().count() == proposal.members().size()));
        assertTrue(result.stream().allMatch(proposal -> proposal.members().size()
                <= proposal.members().stream().mapToInt(MatchingEntity::maximumPeople).min().orElseThrow()));
        assertTrue(result.stream().allMatch(proposal -> proposal.members().stream()
                .filter(member -> "POST".equals(member.entityType())).count() <= 3));
        assertTrue(result.stream().allMatch(proposal -> proposal.suggestedEnd().isAfter(proposal.suggestedStart())));
        policy.close();
    }

    @Test void disabledModelUsesExplicitHeuristicFallback() {
        LocalDateTime now = LocalDateTime.now(TimeZones.SHANGHAI);
        LocalDateTime start = now.plusHours(3);
        var policy = new TrainedBuddyMatchingPolicy(
                new HeuristicBuddyMatchingPolicy(), OnnxMatchingModel.DEFAULT_LOCATION, false);

        var result = policy.propose(7L, entities(start, start.plusHours(2), now.plusHours(2)), 10);

        assertEquals(1, result.size());
        assertEquals("heuristic-v1", result.get(0).policyName());
        assertFalse(policy.status().modelReady());
        assertTrue(policy.status().usingFallback());
    }

    @Test void missingOnnxModelFallsBackWithoutBreakingStartup() {
        var policy = new TrainedBuddyMatchingPolicy(
                new HeuristicBuddyMatchingPolicy(), "classpath:/models/missing.onnx", true);

        assertFalse(policy.status().modelReady());
        assertTrue(policy.status().usingFallback());
        assertTrue(policy.status().detail().contains("not found"));
    }

    private List<MatchingEntity> entities(LocalDateTime start, LocalDateTime end, LocalDateTime deadline) {
        return List.of(
                entity("INTENT", 1L, 11L, start, end, deadline),
                entity("POST", 2L, 12L, start, end, deadline));
    }

    private MatchingEntity entity(String type, Long id, Long owner, LocalDateTime start,
            LocalDateTime end, LocalDateTime deadline) {
        return new MatchingEntity(type, id, owner, "sport", "羽毛球",
                List.of(new TimeWindow(start, end)), 2, 4, deadline, true,
                List.of("新手", "轻松"), start.minusHours(2));
    }
}
