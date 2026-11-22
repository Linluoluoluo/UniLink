package com.unilink.server.service.team;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.unilink.server.common.*;
import com.unilink.server.entity.team.TeamModels.*;
import com.unilink.server.mapper.team.TeamMapper;
import com.unilink.server.mapper.activity.ActivityMapper;
import com.unilink.server.service.activity.ActivityService;
import java.util.List;
import org.junit.jupiter.api.*;
class TeamInvitationServiceTest {
 TeamMapper mapper;ActivityMapper notices;TeamInvitationService service;Application a;TeamRow t;
 @BeforeEach void setup(){mapper=mock(TeamMapper.class);notices=mock(ActivityMapper.class);service=new TeamInvitationService(mapper,mock(ActivityService.class),notices);UserContext.set(2L,1L,"user","approved");a=new Application();a.setId(5L);a.setSchoolId(1L);a.setTeamId(10L);a.setUserId(2L);a.setGapId(20L);a.setStatus("invited");a.setConfirmDeadline(ActivityService.now().plusHours(1));t=new TeamRow();t.setId(10L);t.setOwnerId(3L);t.setStatus("recruiting");when(mapper.applicationById(1,5)).thenReturn(a);when(mapper.lockTeam(1L,10L)).thenReturn(t);when(mapper.identityOf(1L,2L)).thenReturn("student");when(mapper.release(eq(1L),eq(20L),anyInt(),any())).thenReturn(1);}
 @AfterEach void clear(){UserContext.clear();}
 @Test void acceptConvertsOnlySpecifiedReservation(){service.respond(5,"accept");verify(mapper).release(eq(1L),eq(20L),eq(1),any());verify(mapper).insertMember(anyLong(),eq(1L),eq(10L),eq(2L),eq(false),eq(20L),any());}
 @Test void duplicateAcceptDoesNotOccupyTwice(){a.setStatus("accepted");service.respond(5,"accept");verify(mapper,never()).release(anyLong(),anyLong(),anyInt(),any());}
 @Test void expiredInviteCannotBeAccepted(){a.setConfirmDeadline(ActivityService.now().minusSeconds(1));assertThrows(BizException.class,()->service.respond(5,"accept"));verify(mapper,never()).insertMember(anyLong(),anyLong(),anyLong(),anyLong(),anyBoolean(),anyLong(),any());}
 @Test void declineReleasesOnlyReservation(){service.respond(5,"exit");verify(mapper).release(eq(1L),eq(20L),eq(0),any());verify(mapper,never()).insertMember(anyLong(),anyLong(),anyLong(),anyLong(),anyBoolean(),anyLong(),any());}
 @Test void anotherUserCannotAccept(){UserContext.set(4L,1L,"user","approved");assertThrows(BizException.class,()->service.respond(5,"accept"));}
 @Test void alumniCannotAccept(){when(mapper.identityOf(1L,2L)).thenReturn("alumni");assertThrows(BizException.class,()->service.respond(5,"accept"));}
 @Test void roleChangeKeepsOldRoleUntilAcceptance(){Member m=new Member();m.setGapId(19L);when(mapper.member(1L,10L,2L)).thenReturn(m);service.respond(5,"accept");verify(mapper).unfillGap(eq(1L),eq(19L),any());verify(mapper).switchRole(eq(1L),eq(10L),eq(2L),eq(20L),any());}
 @Test void scanRechecksStateAfterLock(){when(mapper.dueInvitations(anyLong(),any())).thenReturn(List.of(a));a.setStatus("accepted");service.scan(1L,ActivityService.now());verify(mapper,never()).release(anyLong(),anyLong(),anyInt(),any());}
}
