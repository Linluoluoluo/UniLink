package com.unilink.server.service.buddy;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.unilink.server.common.*;
import com.unilink.server.dto.buddy.BuddyDtos.*;
import com.unilink.server.entity.buddy.BuddyModels.*;
import com.unilink.server.mapper.SchoolMapper;
import com.unilink.server.mapper.buddy.BuddyMapper;
import com.unilink.server.service.activity.AttendanceService;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
class BuddyServiceTest {
 BuddyMapper mapper;BuddyService service;Post p;LocalDateTime now;
 @BeforeEach void setup(){mapper=mock(BuddyMapper.class);now=LocalDateTime.of(2026,11,23,12,0);service=new BuddyService(mapper,mock(SchoolMapper.class),Clock.fixed(now.atZone(TimeZones.SHANGHAI).toInstant(),TimeZones.SHANGHAI),7);UserContext.set(2L,1L,"user","approved");Profile user=new Profile();user.setId(2L);user.setIdentity("student");user.setAuthStatus("approved");when(mapper.profile(1L,2L)).thenReturn(user);p=new Post();p.setId(10L);p.setSchoolId(1L);p.setAuthorId(1L);p.setActivityTime(now.plusHours(1));p.setActivityEndTime(now.plusHours(3));p.setCapacity(2);p.setJoinedCount(1);p.setStatus("recruiting");when(mapper.lockPost(1L,10L)).thenReturn(p);}
 @AfterEach void clear(){UserContext.clear();}
 @Test void cancelledCannotJoin(){p.setStatus("cancelled");assertThrows(BizException.class,()->service.join(10L));verify(mapper,never()).addMember(anyLong(),anyLong(),anyLong(),anyLong(),any());}
 @Test void startedCannotJoin(){p.setActivityTime(now.minusSeconds(1));assertThrows(BizException.class,()->service.join(10L));}
 @Test void fullCannotJoin(){p.setJoinedCount(2);assertThrows(BizException.class,()->service.join(10L));}
 @Test void invalidEndRejected(){assertThrows(BizException.class,()->service.create(new CreateReq("球局",null,"sport",now.plusHours(1),"球场",4,"",now)));}
 @Test void unknownSchoolPostNotFound(){when(mapper.lockPost(1L,10L)).thenReturn(null);assertThrows(BizException.class,()->service.join(10L));}
 @Test void organizerCannotLeave(){p.setAuthorId(2L);assertThrows(BizException.class,()->service.leave(10L));}
 @Test void unapprovedCannotList(){UserContext.set(2L,1L,"user","pending");assertThrows(BizException.class,()->service.list("active",null,1,20));}
 @Test void duplicateJoinDoesNotInsert(){Member m=new Member();m.setUserId(2L);when(mapper.members(1L,10L)).thenReturn(List.of(m));service.join(10L);verify(mapper,never()).addMember(anyLong(),anyLong(),anyLong(),anyLong(),any());}
 @Test void markingUsesReviewInsteadOfAutomaticScore(){AttendanceService review=mock(AttendanceService.class);ReflectionTestUtils.setField(service,"attendance",review);MarkReq req=new MarkReq(3L,"absent");service.mark(10L,req);verify(review).mark(10L,req);verify(mapper,never()).counters(anyLong(),anyLong(),anyInt(),anyInt(),anyBoolean(),any(),any());}
}
