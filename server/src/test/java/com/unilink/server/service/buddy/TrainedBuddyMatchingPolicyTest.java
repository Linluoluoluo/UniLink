package com.unilink.server.service.buddy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unilink.server.common.TimeZones;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.MatchingEntity;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.TimeWindow;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class TrainedBuddyMatchingPolicyTest {
    @Test void productionConstructorIsExplicitlyAutowired() throws Exception {
        var constructor = TrainedBuddyMatchingPolicy.class.getConstructor(
                HeuristicBuddyMatchingPolicy.class, ObjectMapper.class, String.class, boolean.class);

        assertTrue(constructor.isAnnotationPresent(Autowired.class));
    }

    @Test void validModelProposalIsConvertedToProductionEntities() throws Exception {
        LocalDateTime now = LocalDateTime.now(TimeZones.SHANGHAI);
        LocalDateTime start = now.plusHours(3);
        LocalDateTime end = start.plusHours(2);
        LocalDateTime deadline = now.plusHours(2);
        String proposal = """
                {"policyName":"hgt-ppo-best-u39","proposals":[{"members":[
                {"entityType":"INTENT","entityId":"1"},{"entityType":"POST","entityId":"2"}],
                "suggestedStart":"%s","suggestedEnd":"%s","score":0.91,"timeScore":0.84,
                "expiresAt":"%s"}],"diagnostics":{}}
                """.formatted(start, end, deadline).replace("\n", "");
        String health = """
                {"status":"UP","modelType":"online_hgt_set_transformer_v1",
                "policyName":"hgt-ppo-best-u39","checkpointUpdate":39,
                "checkpointSha256":"abc","device":"cpu"}
                """.replace("\n", "");
        HttpClient http = mock(HttpClient.class);
        when(http.send(any(), any())).thenAnswer(invocation -> {
            var request = (java.net.http.HttpRequest) invocation.getArgument(0);
            return response(request.uri().getPath().equals("/health") ? health : proposal);
        });
        TrainedBuddyMatchingPolicy policy = policy(http, true);

        var result = policy.propose(7L, entities(start, end, deadline), 10);

        assertEquals(1, result.size());
        assertEquals("hgt-ppo-best-u39", result.get(0).policyName());
        assertEquals(List.of(1L, 2L), result.get(0).members().stream().map(MatchingEntity::entityId).toList());
        assertTrue(policy.status().modelReady());
        assertEquals("hgt-ppo-best-u39", policy.status().activePolicy());
    }

    @Test void disabledModelUsesExplicitHeuristicFallback() {
        LocalDateTime now = LocalDateTime.now(TimeZones.SHANGHAI);
        LocalDateTime start = now.plusHours(3);
        var policy = new TrainedBuddyMatchingPolicy(
                new HeuristicBuddyMatchingPolicy(), new ObjectMapper().findAndRegisterModules(),
                mock(HttpClient.class), URI.create("http://127.0.0.1:1"), false);

        var result = policy.propose(7L, entities(start, start.plusHours(2), now.plusHours(2)), 10);

        assertEquals(1, result.size());
        assertEquals("heuristic-v1", result.get(0).policyName());
        assertFalse(policy.status().modelReady());
        assertTrue(policy.status().usingFallback());
    }

    private TrainedBuddyMatchingPolicy policy(HttpClient http, boolean enabled) {
        return new TrainedBuddyMatchingPolicy(
                new HeuristicBuddyMatchingPolicy(), new ObjectMapper().findAndRegisterModules(),
                http, URI.create("http://127.0.0.1:8091"), enabled);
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

    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(body);
        return response;
    }
}
