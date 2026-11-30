package com.unilink.server.service.team;

import com.unilink.server.common.TimeZones;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.team.TeamDtos.MatchingVO;
import com.unilink.server.entity.team.TeamModels.Candidate;
import com.unilink.server.entity.team.TeamModels.Profile;
import com.unilink.server.entity.team.TeamModels.RecruitmentSlot;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.team.TeamMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TeamOnnxMatchingTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T02:00:00Z"), TimeZones.SHANGHAI);

    @AfterEach void clearUser() { UserContext.clear(); }

    @Test
    void bundledModelProcessesTheFullObservationWindow() throws Exception {
        var labels = new TeamMatchingLabels();
        var rows = IntStream.rangeClosed(1, 63)
                .mapToObj(index -> slot(index, "数学建模")).toList();
        var graph = new TeamMatchingGraph(labels.topic("数学建模竞赛"), 2L,
                List.of("数学建模"), 12, rows, LocalDateTime.now(clock));
        assertEquals(64, graph.entityCount());
        try (var model = new TeamOnnxModel(TeamOnnxModel.LOCATION)) {
            assertEquals("team-hgt-ppo-onnx-u90", model.name());
            var actions = TeamMatchingPlanner.legalActions(graph, List.of(), Set.of());
            var output = model.infer(graph.inputs(List.of(), actions, 0));
            assertEquals(64, output.entity().length);
            assertEquals(256, output.position().length);
            assertTrue(IntStream.range(0, 63).allMatch(index -> Float.isFinite(output.position()[index])));
        }
    }

    @Test
    void existingMatchingEndpointUsesNativeResultsWithoutFallingBack() {
        UserContext.set(2L, 1L, "user", "approved");
        TeamMapper mapper = mock(TeamMapper.class);
        when(mapper.profile(1L, 2L)).thenReturn(profile());
        when(mapper.matchingRecruitmentSlots(1L, 2L, "数学建模竞赛", null))
                .thenReturn(List.of(slot(20, "数学建模"), slot(21, "论文写作")));
        var planner = new TeamMatchingPlanner(mapper, TeamOnnxModel.LOCATION, true);
        planner.load();
        try {
            assertTrue(planner.status().available());
            var service = new TeamService(mapper, mock(SchoolMapper.class), clock, planner);
            assertEquals(List.of("20"), service.matching().stream().map(MatchingVO::teamId).toList());
            assertEquals(List.of("20"), service.matching().stream().map(MatchingVO::teamId).toList());
            assertEquals("competition", service.matching().get(0).category());
            assertTrue(planner.status().available());
            verify(mapper, never()).matchingTeams(anyLong(), anyLong(), any(), anyInt());
        } finally {
            planner.close();
        }
    }

    @Test
    void fallsBackToEligibleDatabaseResultsIfTheModelCannotLoad() {
        UserContext.set(2L, 1L, "user", "approved");
        TeamMapper mapper = mock(TeamMapper.class);
        when(mapper.profile(1L, 2L)).thenReturn(profile());
        var candidate = new Candidate();
        candidate.setTeamId(20L);
        candidate.setCategory("research");
        candidate.setMatches(1);
        when(mapper.matchingTeams(1L, 2L, "research", 10)).thenReturn(List.of(candidate));
        var planner = new TeamMatchingPlanner(mapper, "classpath:/models/does-not-exist.onnx", true);
        planner.load();
        assertFalse(planner.status().available());
        var service = new TeamService(mapper, mock(SchoolMapper.class), clock, planner);
        assertEquals(List.of("20"), service.matching("research").stream().map(MatchingVO::teamId).toList());
        assertEquals("research", service.matching("research").get(0).category());
        verify(mapper, never()).matchingRecruitmentSlots(anyLong(), anyLong(), anyString(), any());
    }

    private Profile profile() {
        var profile = new Profile();
        profile.setSkillTags("[\"数学建模\"]");
        profile.setTargetEvent("数学建模竞赛");
        profile.setWeeklyHours(12);
        return profile;
    }

    private RecruitmentSlot slot(long id, String tag) {
        var row = new RecruitmentSlot();
        row.setTeamId(id);
        row.setOwnerId(id + 100L);
        row.setGapId(id + 200L);
        row.setTeamName("数模队" + id);
        row.setCompetitionName("数学建模竞赛");
        row.setTagName(tag);
        row.setSeats(2);
        row.setFilled(0);
        row.setReserved(0);
        row.setWeeklyHours(8);
        row.setDurationWeeks(4);
        row.setRecruitDeadline(LocalDateTime.now(clock).plusDays(1));
        return row;
    }
}
