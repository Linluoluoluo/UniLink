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

    @Test void rejectionInvalidatesGroupAndReleasesEarlierSelections() {
        service.decide(20L, new CandidateDecisionReq("reject", 1));
        verify(mapper).invalidateGroup(1L, 20L, now);
        verify(mapper).reactivateInvalidatedIntents(1L, now);
        verify(mapper).reactivateInvalidatedPosts(1L, now);
        verify(mapper).releaseInvalidatedCommitments(1L);
    }
}
