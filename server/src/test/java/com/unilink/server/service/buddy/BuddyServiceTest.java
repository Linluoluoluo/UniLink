package com.unilink.server.service.buddy;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.unilink.server.common.*;
import com.unilink.server.dto.buddy.BuddyDtos.*;
import com.unilink.server.entity.buddy.BuddyModels.*;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.buddy.BuddyMapper;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;

class BuddyServiceTest {
    BuddyMapper mapper;
    BuddyService service;
    Post post;
    Profile target;
    List<Vote> votes;
    Map<Long,Outcome> outcomes;
    LocalDateTime now;

    @BeforeEach
    void setup() {
        mapper=mock(BuddyMapper.class);
        Clock clock=Clock.fixed(Instant.parse("2026-10-03T04:00:00Z"),TimeZones.SHANGHAI);
        now=LocalDateTime.now(clock);
        service=new BuddyService(mapper,mock(SchoolMapper.class),clock,7);
        UserContext.set(2L,1L,"user","approved");
        post=new Post(); post.setId(10L); post.setSchoolId(1L); post.setAuthorId(1L);
        post.setActivityTime(now.minusHours(1)); post.setStatus("ended"); post.setCapacity(6);
        post.setJoinedCount(4); post.setHidden(false); post.setTitle("自习局");
        target=profile(3L); votes=new ArrayList<>(); outcomes=new HashMap<>();
        when(mapper.lockPost(1L,10L)).thenReturn(post);
        when(mapper.profile(eq(1L),anyLong())).thenAnswer(call -> profile(call.getArgument(1)));
        when(mapper.lockProfile(1L,3L)).thenReturn(target);
        when(mapper.members(1L,10L)).thenReturn(List.of(member(1L),member(2L),member(3L),member(4L)));
        when(mapper.votes(1L,10L)).thenAnswer(call -> List.copyOf(votes));
        when(mapper.outcome(eq(1L),eq(10L),anyLong())).thenAnswer(call -> outcomes.get(call.getArgument(2)));
        doAnswer(call -> { Outcome r=call.getArgument(0); outcomes.put(r.getUserId(),r); return 1; }).when(mapper).insertOutcome(any());
        doAnswer(call -> {
            Vote v=new Vote(); v.setTargetId(call.getArgument(3)); v.setMarkerId(call.getArgument(4)); v.setResult(call.getArgument(5)); votes.add(v); return 1;
        }).when(mapper).vote(anyLong(),eq(1L),eq(10L),anyLong(),anyLong(),anyString(),any());
    }
    private Profile profile(Long id) {
        Profile p=new Profile(); p.setId(id); p.setSchoolId(1L); p.setNickname("成员"+id);
        p.setIdentity("student"); p.setAuthStatus("approved"); p.setSuccessCount(0); p.setNoShowCount(0);
        p.setExemptUsed(false); p.setExemptMonth("2026-10"); return p;
    }
    private Member member(Long id) { Member m=new Member(); m.setUserId(id); m.setNickname("成员"+id); return m; }
    private OutcomeVO mark(Long marker,String result) {
        UserContext.set(marker,1L,"user","approved"); return service.mark(10L,new MarkReq(3L,result));
    }
    @AfterEach void clear() { UserContext.clear(); }

    @Test void ordinarySingleAbsentIsPending() {
        assertEquals("pending",mark(2L,"absent").result());
        assertEquals(0,target.getNoShowCount()); assertFalse(target.getExemptUsed());
    }
    @Test void secondDistinctAbsentAutomaticallyUsesExemption() {
        mark(2L,"absent"); assertEquals("exempt",mark(4L,"absent").result());
        assertTrue(target.getExemptUsed()); assertEquals(0,target.getNoShowCount());
        verify(mapper).notifyExempt(anyLong(),eq(1L),eq(3L),eq(10L),eq(now));
    }
    @Test void organizerSingleAbsentIsEffective() { assertEquals("exempt",mark(1L,"absent").result()); }
    @Test void usedExemptionIncrementsNoShowOnce() {
        target.setExemptUsed(true); assertEquals("no_show",mark(1L,"absent").result());
        assertEquals(1,target.getNoShowCount());
        assertThrows(BizException.class,() -> mark(2L,"absent")); assertEquals(1,target.getNoShowCount());
    }
    @Test void previousMonthExemptionResetsLazily() {
        target.setExemptMonth("2026-09"); target.setExemptUsed(true);
        assertEquals("exempt",mark(1L,"absent").result()); assertEquals("2026-10",target.getExemptMonth());
    }
    @Test void multipleAttendanceConfirmationsOnlyCountOneEvent() {
        mark(2L,"attended"); mark(4L,"attended"); assertEquals(1,target.getSuccessCount());
    }
    @Test void effectiveAbsenceReversesEarlierAttendance() {
        mark(2L,"attended"); assertEquals("exempt",mark(1L,"absent").result()); assertEquals(0,target.getSuccessCount());
    }
    @Test void repeatedMarkerCannotChangeVoteOrCountTwice() {
        mark(2L,"absent"); BizException error=assertThrows(BizException.class,() -> mark(2L,"absent"));
        assertEquals(30802,error.getCode()); assertEquals(1,votes.size());
    }
    @Test void selfEvaluationForbidden() { assertEquals(40300,assertThrows(BizException.class,() -> mark(3L,"attended")).getCode()); }
    @Test void outsidersCannotEvaluate() { assertEquals(40300,assertThrows(BizException.class,() -> mark(9L,"absent")).getCode()); }
    @Test void beforeActivityCannotEvaluate() {
        post.setActivityTime(now.plusMinutes(1)); assertThrows(BizException.class,() -> mark(2L,"attended"));
    }
    @Test void exactConfirmationDeadlineIsClosed() {
        post.setActivityTime(now.minusDays(7)); assertThrows(BizException.class,() -> mark(2L,"attended"));
    }
    @Test void crossSchoolPostIsNotFound() {
        UserContext.set(2L,2L,"user","approved"); assertEquals(40400,assertThrows(BizException.class,() -> service.mark(10L,new MarkReq(3L,"absent"))).getCode());
    }
    @Test void unverifiedUserCannotReadContent() {
        UserContext.set(2L,1L,"user","pending"); assertEquals(40300,assertThrows(BizException.class,() -> service.list("active",null,1,20)).getCode());
    }
    @Test void alumniCannotJoin() {
        Profile alumni=profile(2L); alumni.setIdentity("alumni"); when(mapper.profile(1L,2L)).thenReturn(alumni);
        assertEquals(40300,assertThrows(BizException.class,() -> service.join(10L)).getCode());
    }
    @Test void alumniCannotPublish() {
        Profile alumni=profile(2L); alumni.setIdentity("alumni"); when(mapper.profile(1L,2L)).thenReturn(alumni);
        assertEquals(40300,assertThrows(BizException.class,() -> service.create(new CreateReq("搭子","","study",now.plusDays(1),"图书馆",2,"beginner"))).getCode());
    }
    @Test void joiningFullEventRejectsNewMember() {
        UserContext.set(9L,1L,"user","approved"); post.setActivityTime(now.plusHours(1)); post.setJoinedCount(6); post.setStatus("full");
        assertEquals(30302,assertThrows(BizException.class,() -> service.join(10L)).getCode());
        verify(mapper,never()).addMember(anyLong(),anyLong(),anyLong(),anyLong(),any());
    }
    @Test void activityBoundaryRejectsExit() { assertEquals(30301,assertThrows(BizException.class,() -> service.leave(10L)).getCode()); }
    @Test void hiddenEventCannotBeJoined() {
        post.setHidden(true); assertEquals(40400,assertThrows(BizException.class,() -> service.join(10L)).getCode());
    }
    @Test void departureReopensFullEvent() {
        post.setActivityTime(now.plusHours(1)); post.setJoinedCount(6); post.setStatus("full");
        when(mapper.removeMember(1L,10L,2L)).thenReturn(1);
        service.leave(10L); assertEquals(5,post.getJoinedCount()); assertEquals("recruiting",post.getStatus());
    }
    @Test void duplicateJoinIsIdempotent() {
        post.setActivityTime(now.plusHours(1)); post.setStatus("recruiting"); service.join(10L);
        assertEquals(4,post.getJoinedCount()); verify(mapper,never()).addMember(anyLong(),anyLong(),anyLong(),anyLong(),any());
    }
    @Test void schedulerScopesEveryStepAndResetsMonth() {
        new BuddyLifecycle(mapper,7).scan(1L,now);
        verify(mapper).expireActivities(1L,now); verify(mapper).fadePosts(1L,now);
        verify(mapper).resetMonth(1L,"2026-10",now); verify(mapper).abandon(1L,now.minusDays(7),now);
    }
}
