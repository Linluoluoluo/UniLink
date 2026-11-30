package com.unilink.server.service.team;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.unilink.server.common.*;
import com.unilink.server.dto.team.TeamDtos.ApplicationVO;
import com.unilink.server.entity.team.TeamModels.*;
import com.unilink.server.mapper.team.TeamMapper;
import com.unilink.server.mapper.activity.ActivityMapper;
import com.unilink.server.service.activity.ActivityService;
import com.unilink.server.service.buddy.LifecycleStep;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TeamInvitationService implements LifecycleStep {
    private final TeamMapper mapper; private final ActivityService workflows; private final ActivityMapper notices;
    public TeamInvitationService(TeamMapper mapper,ActivityService workflows,ActivityMapper notices) {this.mapper=mapper;this.workflows=workflows;this.notices=notices;}
    public ApplicationVO detail(long id) {
        long s=ActivityService.school(); Application a=require(s,id);
        TeamRow t=mapper.team(s,a.getTeamId());
        if(!a.getUserId().equals(UserContext.requireUserId()) && !t.getOwnerId().equals(UserContext.requireUserId())) throw new BizException(ErrorCode.FORBIDDEN);
        return vo(a);
    }
    private Application require(long s,long id){Application a=mapper.applicationById(s,id);if(a==null)throw new BizException(ErrorCode.NOT_FOUND);return a;}
    @Transactional public void respond(long id,String action) {
        long s=ActivityService.school(),user=UserContext.requireUserId();Application a=require(s,id);
        TeamRow t=mapper.lockTeam(s,a.getTeamId());a=require(s,id);
        if(!a.getUserId().equals(user))throw new BizException(ErrorCode.FORBIDDEN);
        if(!"invited".equals(a.getStatus())) {if("accepted".equals(a.getStatus()) && "accept".equals(action))return;throw new BizException(ErrorCode.BAD_REQUEST,"邀请已关闭");}
        if(!a.getConfirmDeadline().isAfter(ActivityService.now()) || "cancelled".equals(t.getStatus()) || Boolean.TRUE.equals(t.getHidden()))throw new BizException(ErrorCode.BAD_REQUEST,"邀请已失效");
        if("accept".equals(action)) {
            if(!"student".equals(mapper.identityOf(s,user)))throw new BizException(ErrorCode.FORBIDDEN);
            Member m=mapper.member(s,t.getId(),user);
            if(mapper.release(s,a.getGapId(),1,ActivityService.now())!=1)throw new BizException(ErrorCode.BAD_REQUEST,"名额已失效");
            if(m==null)mapper.insertMember(IdWorker.getId(),s,t.getId(),user,false,a.getGapId(),ActivityService.now());
            else {if(m.getGapId()!=null)mapper.unfillGap(s,m.getGapId(),ActivityService.now());mapper.switchRole(s,t.getId(),user,a.getGapId(),ActivityService.now());}
            mapper.applicationState(s,id,"accepted",null,ActivityService.now());
            if(mapper.openSlots(s,t.getId())==0)mapper.closeTeam(s,t.getId(),ActivityService.now());
        } else close(s,a,"declined");
        notices.finishUser(s,"invitation",id,user,ActivityService.now());
        workflows.audit(s,"invitation",id,"申请者"+action,"invited","accept".equals(action)?"accepted":"declined");
    }
    @Transactional public void withdraw(long id) {
        long s=ActivityService.school();Application a=require(s,id);TeamRow t=mapper.lockTeam(s,a.getTeamId());a=require(s,id);
        if(!t.getOwnerId().equals(UserContext.requireUserId()))throw new BizException(ErrorCode.FORBIDDEN);
        if(!"invited".equals(a.getStatus()))return;
        close(s,a,"withdrawn");workflows.audit(s,"invitation",id,"队长撤回","invited","withdrawn");
    }
    @Transactional public void cancel(long id,String reason) {
        long s=ActivityService.school();TeamRow t=mapper.lockTeam(s,id);
        if(t==null)throw new BizException(ErrorCode.NOT_FOUND);
        if(!t.getOwnerId().equals(UserContext.requireUserId()))throw new BizException(ErrorCode.FORBIDDEN);
        if("cancelled".equals(t.getStatus()))return;
        for(Application a:mapper.openApplications(s,id)){if("invited".equals(a.getStatus()))close(s,a,"team_cancelled");else mapper.applicationState(s,a.getId(),"closed","team_cancelled",ActivityService.now());}
        mapper.cancel(s,id,ActivityService.now());
        notices.finishUser(s,"application",id,t.getOwnerId(),ActivityService.now());
        for(Member m:mapper.members(s,id))workflows.notice(s,m.getUserId(),"team-cancelled",id,t.getName(),reason);
        workflows.audit(s,"team-cancel",id,reason,t.getStatus(),"cancelled");
    }
    private void close(long s,Application a,String reason){
        mapper.release(s,a.getGapId(),0,ActivityService.now());mapper.applicationState(s,a.getId(),"closed",reason,ActivityService.now());
        notices.finishUser(s,"invitation",a.getId(),a.getUserId(),ActivityService.now());
    }
    @Override @Transactional public void scan(Long s,LocalDateTime time){for(Application due:mapper.dueInvitations(s,time)){mapper.lockTeam(s,due.getTeamId());Application a=require(s,due.getId());if("invited".equals(a.getStatus()) && !a.getConfirmDeadline().isAfter(time))close(s,a,"expired");}}
    public List<ApplicationVO> admin(long s){if(!"admin".equals(UserContext.getRole()))throw new BizException(ErrorCode.FORBIDDEN);return mapper.allApplications(s).stream().map(this::vo).toList();}
    private ApplicationVO vo(Application a){return new ApplicationVO(a.getId().toString(),a.getTeamId().toString(),a.getUserId().toString(),a.getNickname(),List.of(),a.getStatement(),a.getStatus(),a.getCreatedAt(),a.getGapId()==null?null:a.getGapId().toString(),a.getAvailability(),a.getPortfolioUrl(),a.getConfirmDeadline(),a.getCloseReason());}
}
