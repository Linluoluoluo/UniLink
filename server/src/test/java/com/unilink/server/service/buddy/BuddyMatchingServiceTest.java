package com.unilink.server.service.buddy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.unilink.server.common.BizException;
import com.unilink.server.common.TimeZones;
import com.unilink.server.common.UserContext;
import com.unilink.server.dto.buddy.BuddyMatchingDtos.CandidateDecisionReq;
import com.unilink.server.entity.buddy.BuddyMatchingModels.CandidateGroup;
import com.unilink.server.entity.buddy.BuddyModels.Profile;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.buddy.BuddyMapper;
import com.unilink.server.mapper.buddy.BuddyMatchingMapper;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.CandidateProposal;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.MatchingEntity;
import com.unilink.server.service.buddy.BuddyMatchingPolicy.TimeWindow;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BuddyMatchingServiceTest {
    private BuddyMatchingMapper mapper;
    private BuddyMatchingService service;
    private CandidateGroup group;
    private LocalDateTime now;

    @BeforeEach void setup() {
        mapper = mock(BuddyMatchingMapper.class);
        BuddyMapper buddy = mock(BuddyMapper.class);
        now = LocalDateTime.of(2026, 11, 25, 12, 0);
        service = new BuddyMatchingService(mapper, buddy, mock(SchoolMapper.class),
                new HeuristicBuddyMatchingPolicy(), Clock.fixed(now.atZone(TimeZones.SHANGHAI).toInstant(), TimeZones.SHANGHAI));
        UserContext.set(11L, 1L, "user", "approved");
        Profile profile = new Profile();
        profile.setId(11L);
        profile.setIdentity("student");
        profile.setAuthStatus("approved");
        when(buddy.profile(1L, 11L)).thenReturn(profile);
        group = new CandidateGroup();
        group.setId(20L);
        group.setSchoolId(1L);
        group.setActivityCategory("sport");
        group.setActivityProject("羽毛球");
        group.setSuggestedStart(now.plusHours(1));
        group.setSuggestedEnd(now.plusHours(2));
        group.setMinimumPeople(2);
        group.setMaximumPeople(4);
        group.setScore(BigDecimal.valueOf(0.8));
        group.setTimeScore(BigDecimal.valueOf(0.7));
        group.setStatus("active");
        group.setVersion(1);
        group.setPolicyName("heuristic-v1");
        group.setExpiresAt(now.plusMinutes(30));
        when(mapper.lockGroup(1L, 20L)).thenReturn(group);
        when(mapper.group(1L, 20L)).thenReturn(group);
        when(mapper.members(1L, 20L)).thenReturn(List.of());
        when(mapper.userInGroup(1L, 20L, 11L)).thenReturn(1);
    }

    @AfterEach void clear() { UserContext.clear(); }

    @Test void firstFormalSelectionRemovesUserFromOtherCandidates() {
        when(mapper.commit(anyLong(), anyLong(), anyLong(), anyLong(), any())).thenReturn(1);
        when(mapper.ownerCount(1L, 20L)).thenReturn(2);
        when(mapper.acceptedCount(1L, 20L)).thenReturn(1);
        var selected = service.decide(20L, new CandidateDecisionReq("accept", 1));
        assertEquals("accepted", selected.myDecision());
        verify(mapper).commitIntents(1L, 11L, 20L, now);
        verify(mapper).stopPostRecruitment(1L, 11L, now);
        verify(mapper).removeUserFromOtherGroups(1L, 11L, 20L);
        verify(mapper).releaseInvalidatedCommitments(1L);
    }

    @Test void aSecondDifferentSelectionIsRejected() {
        when(mapper.commit(anyLong(), anyLong(), anyLong(), anyLong(), any())).thenReturn(0);
        when(mapper.committedGroup(1L, 11L)).thenReturn(99L);
        assertThrows(BizException.class, () -> service.decide(20L, new CandidateDecisionReq("accept", 1)));
    }

    @Test void oldPairPlusNewcomerIsStillCreatedButAnExactRepeatIsNot() {
        LocalDateTime start = now.plusHours(3);
        MatchingEntity oldA = entity(1L, 31L, now.minusHours(3));
        MatchingEntity oldB = entity(2L, 32L, now.minusHours(2));
        MatchingEntity newcomer = entity(3L, 33L, now.minusMinutes(1));
        BuddyMatchingPolicy policy = new BuddyMatchingPolicy() {
            @Override public String name() { return "stub"; }
            @Override public List<CandidateProposal> propose(Long schoolId, List<MatchingEntity> entities, int limit) {
                return List.of(
                        new CandidateProposal(List.of(oldA, oldB, newcomer), start, start.plusHours(2), 0.8, 0.9,
                                start.minusHours(1), "stub"),
                        new CandidateProposal(List.of(oldA, oldB), start, start.plusHours(2), 0.8, 0.9,
                                start.minusHours(1), "stub"));
            }
        };
        service = new BuddyMatchingService(mapper, mock(BuddyMapper.class), mock(SchoolMapper.class), policy,
                Clock.fixed(now.atZone(TimeZones.SHANGHAI).toInstant(), TimeZones.SHANGHAI));
        when(mapper.activePair(1L, "INTENT", 1L, "INTENT", 2L)).thenReturn(1);
        when(mapper.activePair(1L, "INTENT", 2L, "INTENT", 1L)).thenReturn(1);
        when(mapper.insertGroup(any())).thenReturn(1);

        assertEquals(1, service.refreshSchool(1L), "只有带新意向的组合会新建，老两位的重复组合仍被跳过");
        verify(mapper).activePair(1L, "INTENT", 3L, "INTENT", 2L);
    }

    private MatchingEntity entity(Long id, Long owner, LocalDateTime createdAt) {
        LocalDateTime start = now.plusHours(3);
        return new MatchingEntity("INTENT", id, owner, "sport", "羽毛球", List.of(new TimeWindow(start, start.plusHours(2))),
                2, 4, start.minusHours(1), true, List.of("新手"), createdAt);
    }

    @Test void rejectionInvalidatesGroupAndReleasesEarlierSelections() {
        service.decide(20L, new CandidateDecisionReq("reject", 1));
        verify(mapper).invalidateGroup(1L, 20L, now);
        verify(mapper).reactivateInvalidatedIntents(1L, now);
        verify(mapper).reactivateInvalidatedPosts(1L, now);
        verify(mapper).releaseInvalidatedCommitments(1L);
    }
}
