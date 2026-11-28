package com.unilink.server.service.activity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.unilink.server.common.*;
import com.unilink.server.dto.activity.ActivityDtos.*;
import com.unilink.server.entity.activity.ActivityModels.*;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.mapper.activity.ActivityMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.*;

class ActivityServiceTest {
    ActivityMapper mapper; ActivityService service; Post post;
    @BeforeEach void setup() {
        mapper=mock(ActivityMapper.class); service=new ActivityService(mapper);
        UserContext.set(1L,2L,"user","approved"); post=new Post(); post.setId(10L);post.setSchoolId(2L);
        post.setAuthorId(1L);post.setActivityTime(ActivityService.now().plusDays(2));post.setActivityEndTime(post.getActivityTime().plusHours(2));
        post.setLocationText("球场");post.setTitle("羽毛球");post.setStatus("recruiting");post.setActivityVersion(0);
        when(mapper.lock(2,10)).thenReturn(post);when(mapper.members(2,10)).thenReturn(List.of(1L,3L));
    }
    @AfterEach void clear(){UserContext.clear();}
    @Test void startDoesNotEndActivity(){assertEquals("ongoing",ActivityService.phase(post,post.getActivityTime().plusMinutes(1)));}
    @Test void endTransitionsAtEnd(){assertEquals("ended",ActivityService.phase(post,post.getActivityEndTime()));}
    @Test void cancellationSurvivesTime(){post.setStatus("cancelled");assertEquals("cancelled",ActivityService.phase(post,post.getActivityEndTime().plusDays(1)));}
    @Test void nonOwnerCannotCancel(){UserContext.set(3L,2L,"user","approved");assertThrows(BizException.class,()->service.cancel(10,new ReasonReq("下雨")));verify(mapper,never()).cancel(anyLong(),anyLong(),any());}
    @Test void changeNotifiesOnlyOtherMembers(){service.change(10,new ChangeReq(post.getActivityTime(),post.getActivityEndTime(),"室内馆",post.getActivityTime().minusHours(1),"下雨"));verify(mapper).response(anyLong(),eq(2L),anyLong(),eq(10L),eq(3L),any());verify(mapper).audit(anyLong(),eq(2L),eq(1L),eq("activity-change"),eq(10L),anyString(),anyString(),anyString(),any());}
    @Test void invalidDeadlineDoesNotWrite(){assertThrows(BizException.class,()->service.change(10,new ChangeReq(post.getActivityTime(),post.getActivityEndTime(),"室内馆",post.getActivityTime(),"下雨")));verify(mapper,never()).insert(any(),any());}
    @Test void nonMemberCannotReceiveTransfer(){assertThrows(BizException.class,()->service.transfer(10,new TransferReq(9L,post.getActivityTime().minusHours(1))));}
    @Test void repeatedResponseDoesNotReleaseTwice(){Change c=new Change();c.setId(5L);c.setPostId(10L);c.setCreatedBy(1L);Response r=new Response();r.setState("exited");when(mapper.change(2,5)).thenReturn(c);when(mapper.responseOf(2,5,1)).thenReturn(r);service.respond(5,new RespondReq("exit"));verify(mapper,never()).decrement(anyLong(),anyLong(),any());}
}
