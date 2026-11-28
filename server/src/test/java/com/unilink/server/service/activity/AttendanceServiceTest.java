package com.unilink.server.service.activity;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.unilink.server.common.*;
import com.unilink.server.dto.activity.AttendanceDtos.*;
import com.unilink.server.entity.activity.AttendanceReport;
import com.unilink.server.entity.buddy.BuddyModels.*;
import com.unilink.server.mapper.activity.*;
import com.unilink.server.mapper.buddy.BuddyMapper;
import java.util.List;
import org.junit.jupiter.api.*;
class AttendanceServiceTest {
 AttendanceMapper reports;BuddyMapper buddy;ActivityMapper activities;AttendanceService service;Post post;AttendanceReport r;Outcome outcome;Profile profile;
 @BeforeEach void setup(){reports=mock(AttendanceMapper.class);buddy=mock(BuddyMapper.class);activities=mock(ActivityMapper.class);service=new AttendanceService(reports,buddy,activities,mock(ActivityService.class));UserContext.set(1L,2L,"user","approved");post=new Post();post.setId(10L);post.setSchoolId(2L);post.setActivityTime(ActivityService.now().minusHours(3));post.setActivityEndTime(ActivityService.now().minusHours(1));post.setStatus("ended");when(activities.lock(2,10)).thenReturn(post);when(activities.members(2,10)).thenReturn(List.of(1L,3L));r=new AttendanceReport();r.setId(5L);r.setSchoolId(2L);r.setPostId(10L);r.setTargetId(3L);r.setReporterId(1L);r.setState("pending");when(reports.get(2,5)).thenReturn(r);outcome=new Outcome();outcome.setId(7L);outcome.setPostId(10L);outcome.setSchoolId(2L);outcome.setUserId(3L);outcome.setResult("pending");when(buddy.outcome(2L,10L,3L)).thenReturn(outcome);profile=new Profile();profile.setId(3L);profile.setSuccessCount(0);profile.setNoShowCount(0);profile.setExemptUsed(false);when(buddy.lockProfile(2L,3L)).thenReturn(profile);}
 @AfterEach void clear(){UserContext.clear();}
 @Test void singleAbsentReportDoesNotCount(){service.submit(10,new ReportReq(3L,"absent","未到集合点",null),false);verify(reports).insert(any());verify(buddy,never()).counters(anyLong(),anyLong(),anyInt(),anyInt(),anyBoolean(),any(),any());}
 @Test void activityMustHaveEnded(){post.setActivityEndTime(ActivityService.now().plusHours(1));assertThrows(BizException.class,()->service.submit(10,new ReportReq(3L,"absent","说明",null),false));}
 @Test void outsiderCannotReport(){UserContext.set(9L,2L,"user","approved");assertThrows(BizException.class,()->service.submit(10,new ReportReq(3L,"absent","说明",null),false));}
 @Test void onlyAdminCanResolve(){assertThrows(BizException.class,()->service.resolve(5,new ResolveReq(2L,"absent","核实")));}
 @Test void correctionReversesOldCount(){UserContext.set(9L,2L,"admin","approved");outcome.setResult("no_show");profile.setNoShowCount(1);service.resolve(5,new ResolveReq(2L,"attended","证据证明到场"));verify(buddy).counters(eq(3L),eq(2L),eq(1),eq(0),eq(false),isNull(),any());assertEquals("attended",outcome.getResult());}
 @Test void duplicateResolutionDoesNotCount(){UserContext.set(9L,2L,"admin","approved");r.setState("resolved");service.resolve(5,new ResolveReq(2L,"absent","核实"));verify(buddy,never()).lockProfile(anyLong(),anyLong());}
 @Test void claimantCanAppealButNotForAnotherUser(){assertThrows(BizException.class,()->service.submit(10,new ReportReq(3L,"attended","申诉",null),true));}
}
