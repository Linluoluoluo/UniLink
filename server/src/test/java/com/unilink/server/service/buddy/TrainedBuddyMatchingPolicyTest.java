package com.unilink.server.service.buddy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.unilink.server.common.TimeZones;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.CandidateProposal;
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

    @Test void trainedPolicyNeverMixesActivitiesInOneGroup() {
        LocalDateTime now = LocalDateTime.now(TimeZones.SHANGHAI);
        LocalDateTime start = now.plusHours(3);
        TrainedBuddyMatchingPolicy policy = new TrainedBuddyMatchingPolicy(
                new HeuristicBuddyMatchingPolicy(), OnnxMatchingModel.DEFAULT_LOCATION, true);
        String[][] activities = {{"sport", "羽毛球"}, {"study", "期末复习"}, {"leisure", "桌游"}};

        List<MatchingEntity> demand = new ArrayList<>();
        for (long index = 1; index <= 24; index++) {
            String[] activity = activities[(int) (index % activities.length)];
            demand.add(new MatchingEntity(index % 2 == 0 ? "POST" : "INTENT", index, 100L + index,
                    activity[0], activity[1], List.of(new TimeWindow(start, start.plusHours(2))), 2, 4,
                    now.plusHours(2), true, List.of("轻松"), start.minusHours(4).plusMinutes(index)));
        }
        var result = policy.propose(7L, demand, 10);

        assertFalse(result.isEmpty(), "trained policy should still group compatible demand");
        assertTrue(result.stream().allMatch(proposal -> proposal.members().stream()
                .map(MatchingEntity::activityProject).distinct().count() == 1),
                "a candidate group must not mix different activities");
        policy.close();
    }

    @Test void ruleProposalsOnlyFillActivitiesTheModelLeftUncovered() {
        LocalDateTime start = LocalDateTime.now(TimeZones.SHANGHAI).plusHours(3);
        MatchingEntity badmintonA = activity("INTENT", 1L, 11L, "sport", "羽毛球", start);
        MatchingEntity badmintonB = activity("INTENT", 2L, 12L, "sport", "羽毛球", start);
        MatchingEntity badmintonC = activity("INTENT", 3L, 13L, "sport", "羽毛球", start);
        MatchingEntity studyA = activity("INTENT", 4L, 14L, "study", "期末复习", start);
        MatchingEntity studyB = activity("INTENT", 5L, 15L, "study", "期末复习", start);
        MatchingEntity studyC = activity("INTENT", 6L, 16L, "study", "期末复习", start);
        var model = List.of(proposal("hgt-ppo-onnx-u39", start, badmintonA, badmintonB));
        var rules = List.of(
                proposal("heuristic-v1", start, badmintonB, badmintonC),
                proposal("heuristic-v1", start, studyA, studyB),
                proposal("heuristic-v1", start, studyB, studyC));

        var merged = TrainedBuddyMatchingPolicy.coverMissingActivities(model, rules, 10);

        assertEquals(2, merged.size());
        assertEquals("hgt-ppo-onnx-u39", merged.get(0).policyName());
        assertEquals(List.of(studyA, studyB), merged.get(1).members());
        assertEquals("heuristic-v1", merged.get(1).policyName());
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

    private MatchingEntity activity(String type, Long id, Long owner, String category, String project,
            LocalDateTime start) {
        return new MatchingEntity(type, id, owner, category, project,
                List.of(new TimeWindow(start, start.plusHours(2))), 2, 4, start.minusHours(1), true,
                List.of("轻松"), start.minusHours(3));
    }

    private CandidateProposal proposal(String policy, LocalDateTime start, MatchingEntity... members) {
        return new CandidateProposal(List.of(members), start, start.plusHours(2), 0.8, 0.9,
                start.minusHours(1), policy);
    }

    private MatchingEntity entity(String type, Long id, Long owner, LocalDateTime start,
            LocalDateTime end, LocalDateTime deadline) {
        return new MatchingEntity(type, id, owner, "sport", "羽毛球",
                List.of(new TimeWindow(start, end)), 2, 4, deadline, true,
                List.of("新手", "轻松"), start.minusHours(2));
    }
}
