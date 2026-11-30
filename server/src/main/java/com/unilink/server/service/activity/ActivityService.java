package com.unilink.server.service.activity;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.unilink.server.common.*;
import com.unilink.server.dto.activity.ActivityDtos.*;
import com.unilink.server.entity.activity.ActivityModels.*;
import com.unilink.server.entity.buddy.BuddyModels.Post;
import com.unilink.server.mapper.activity.ActivityMapper;
import com.unilink.server.service.buddy.LifecycleStep;
import java.time.*;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActivityService implements LifecycleStep {
    private final ActivityMapper mapper;
    public ActivityService(ActivityMapper mapper) { this.mapper=mapper; }
    public static LocalDateTime now() { return LocalDateTime.now(TimeZones.SHANGHAI); }
    public static long school() {
        if (!"approved".equals(UserContext.getAuthStatus())) throw new BizException(ErrorCode.FORBIDDEN,"请先完成校园认证");
        return UserContext.requireSchoolId();
    }
    public static LocalDateTime end(Post p) { return p.getActivityEndTime()==null ? p.getActivityTime() : p.getActivityEndTime(); }
    public static String phase(Post p,LocalDateTime time) {
        if ("cancelled".equals(p.getStatus())) return "cancelled";
        if (!end(p).isAfter(time)) return "ended";
        return p.getActivityTime().isAfter(time) ? "recruiting" : "ongoing";
    }
    public void notice(long s,long user,String kind,long ref,String title,String message) {
        mapper.notice(IdWorker.getId(),s,user,kind,ref,title,message,now());
    }
    /** 把某个用户的一条待办标记为已处理（如岗位申请全部审完后，队长的「有新的岗位申请」）。 */
    public void finishNotice(long s,long user,String kind,long ref) {
        mapper.finishUser(s,kind,ref,user,now());
    }
    public void audit(long s,String kind,long ref,String reason,String before,String after) {
        mapper.audit(IdWorker.getId(),s,UserContext.requireUserId(),kind,ref,reason,before,after,now());
    }
    private Post owner(long s,long id) {
        Post p=mapper.lock(s,id);
        if (p==null || Boolean.TRUE.equals(p.getHidden())) throw new BizException(ErrorCode.NOT_FOUND);
        if (!p.getAuthorId().equals(UserContext.requireUserId())) throw new BizException(ErrorCode.FORBIDDEN,"仅发起人可操作");
        if (!"recruiting".equals(phase(p,now()))) throw new BizException(ErrorCode.BAD_REQUEST,"仅活动开始前可以调整");
        return p;
    }
    @Transactional
    public void change(long id,ChangeReq req) {
        long s=school(); Post p=owner(s,id);
        if (!req.startTime().isAfter(now()) || !req.endTime().isAfter(req.startTime())
                || !req.deadline().isAfter(now()) || !req.deadline().isBefore(req.startTime())
                || !req.deadline().isBefore(p.getActivityTime())) throw new BizException(ErrorCode.BAD_REQUEST,"确认期限须早于原、新开始时间，结束时间须晚于开始时间");
        closePending(s,id,"superseded");
        Change c=base(p,"change",req.deadline());
        c.setNewTime(req.startTime()); c.setNewEndTime(req.endTime()); c.setNewLocation(req.location().trim());
        c.setReason(req.reason().trim());
        mapper.insert(c,now()); mapper.update(c,now());
        for (long user:mapper.members(s,id)) if (user!=p.getAuthorId()) addResponse(c,user,"时间或地点有变化，请确认；无法参加可直接退出");
        audit(s,"activity-change",id,req.reason(),p.getActivityTime()+" "+p.getLocationText(),req.startTime()+" "+req.location());
    }
    @Transactional
    public void cancel(long id,ReasonReq req) {
        long s=school(); Post p=owner(s,id); closePending(s,id,"cancelled");
        mapper.cancel(s,id,now());
        for (long user:mapper.members(s,id)) notice(s,user,"cancelled",id,p.getTitle(),"活动已取消："+req.reason());
        audit(s,"activity-cancel",id,req.reason(),p.getStatus(),"cancelled");
    }
    @Transactional
    public void transfer(long id,TransferReq req) {
        long s=school(); Post p=owner(s,id);
        if (req.userId().equals(p.getAuthorId()) || !mapper.members(s,id).contains(req.userId())
                || !req.deadline().isAfter(now()) || !req.deadline().isBefore(p.getActivityTime())) throw new BizException(ErrorCode.BAD_REQUEST,"请选择本局其他成员，并设置开始前的确认期限");
        if (!mapper.pending(s,id).isEmpty()) throw new BizException(ErrorCode.BAD_REQUEST,"请先完成当前变更确认");
        Change c=base(p,"transfer",req.deadline()); c.setTargetUserId(req.userId()); mapper.insert(c,now());
        addResponse(c,req.userId(),"发起人邀请你接任，接受后才会转让");
    }
    @Transactional
    public Change requestLeave(Post p, long applicantId, String applicantNickname, String reason, LocalDateTime time) {
        long s=p.getSchoolId();
        boolean exists=mapper.pendingLeaveRequests(s,p.getId()).stream()
                .anyMatch(item -> Long.valueOf(applicantId).equals(item.getCreatedBy()));
        if (exists) throw new BizException(ErrorCode.BAD_REQUEST,"退局申请已发送，请等待发起人确认");
        Change c=new Change();
        c.setId(IdWorker.getId()); c.setSchoolId(s); c.setPostId(p.getId());
        c.setVersion((p.getActivityVersion()==null ? 0:p.getActivityVersion())+1);
        c.setKind("leave_request");
        c.setTargetUserId(p.getAuthorId());
        c.setCreatedBy(applicantId);
        c.setReason(reason);
        c.setOldTime(p.getActivityTime()); c.setNewTime(p.getActivityTime());
        c.setOldEndTime(end(p)); c.setNewEndTime(end(p));
        c.setOldLocation(p.getLocationText()); c.setNewLocation(p.getLocationText());
        c.setDeadline(p.getActivityTime());
        c.setTitle(p.getTitle());
        c.setCreatedAt(time);
        mapper.insert(c,time);
        mapper.response(IdWorker.getId(),s,c.getId(),p.getId(),p.getAuthorId(),time);
        mapper.notice(IdWorker.getId(),s,p.getAuthorId(),"leave_request",c.getId(),p.getTitle(),
                applicantNickname+" 申请临期退出："+reason,time);
        mapper.audit(IdWorker.getId(),s,applicantId,"leave-request",p.getId(),reason,"joined","pending-approval",time);
        return c;
    }
    public List<Change> pendingLeaveRequests(long s, long postId) {
        return mapper.pendingLeaveRequests(s, postId);
    }
    private Change base(Post p,String kind,LocalDateTime deadline) {
        Change c=new Change(); c.setId(IdWorker.getId()); c.setSchoolId(p.getSchoolId()); c.setPostId(p.getId());
        c.setVersion((p.getActivityVersion()==null ? 0:p.getActivityVersion())+1); c.setKind(kind);
        c.setOldTime(p.getActivityTime()); c.setNewTime(p.getActivityTime()); c.setOldEndTime(end(p)); c.setNewEndTime(end(p));
        c.setOldLocation(p.getLocationText()); c.setNewLocation(p.getLocationText()); c.setDeadline(deadline);
        c.setCreatedBy(UserContext.requireUserId()); c.setTitle(p.getTitle()); return c;
    }
    private void addResponse(Change c,long user,String message) {
        mapper.response(IdWorker.getId(),c.getSchoolId(),c.getId(),c.getPostId(),user,now());
        notice(c.getSchoolId(),user,c.getKind(),c.getId(),c.getTitle(),message);
    }
    private void closePending(long s,long post,String state) {
        for (Change c:mapper.pending(s,post)) {
            for (Response r:mapper.responses(s,c.getId())) mapper.respond(s,c.getId(),r.getUserId(),state,now());
            mapper.state(s,c.getId(),state); mapper.finish(s,c.getKind(),c.getId(),now());
        }
    }
    public ChangeVO detail(long id) {
        long s=school(); Change c=mapper.change(s,id);
        if (c==null || (mapper.responseOf(s,id,UserContext.requireUserId())==null && !c.getCreatedBy().equals(UserContext.requireUserId()))) throw new BizException(ErrorCode.NOT_FOUND);
        Response r=mapper.responseOf(s,id,UserContext.requireUserId());
        return new ChangeVO(c.getId().toString(),c.getPostId().toString(),c.getTitle(),c.getKind(),
                c.getOldLocation(),c.getNewLocation(),c.getOldTime(),c.getNewTime(),
                c.getOldEndTime(),c.getNewEndTime(),c.getDeadline(),r==null ? c.getState():r.getState(),
                c.getReason(),c.getCreatedBy()==null ? null:c.getCreatedBy().toString(),c.getApplicantNickname());
    }
    @Transactional
    public void respond(long id,RespondReq req) {
        long s=school(),user=UserContext.requireUserId(); Change c=mapper.change(s,id);
        if(c==null) throw new BizException(ErrorCode.NOT_FOUND);
        Post p=mapper.lock(s,c.getPostId()); // 全部写操作按活动行串行化
        c=mapper.change(s,id); Response r=mapper.responseOf(s,id,user);
        if(r==null) throw new BizException(ErrorCode.FORBIDDEN);
        if(!"pending".equals(r.getState())) return;
        if(!"pending".equals(c.getState()) || !c.getDeadline().isAfter(now()) || "cancelled".equals(p.getStatus())) throw new BizException(ErrorCode.BAD_REQUEST,"该待办已失效，请刷新");
        if(!mapper.members(s,c.getPostId()).contains(user)) throw new BizException(ErrorCode.BAD_REQUEST,"你已退出活动");
        if("leave_request".equals(c.getKind())) {
            if(!p.getAuthorId().equals(user)) throw new BizException(ErrorCode.FORBIDDEN,"仅发起人可确认退局申请");
            boolean accepted="accept".equals(req.action());
            String outcome=accepted ? "accepted":"declined";
            if(accepted && mapper.leave(s,c.getPostId(),c.getCreatedBy(),"approved_late_leave")>0) {
                mapper.decrement(s,c.getPostId(),now());
                mapper.closeMemberResponses(s,c.getPostId(),c.getCreatedBy(),now());
                mapper.closeMemberTasks(s,c.getPostId(),c.getCreatedBy(),now());
            }
            mapper.state(s,id,outcome);
            mapper.respond(s,id,user,outcome,now());
            mapper.finishUser(s,c.getKind(),id,user,now());
            notice(s,c.getCreatedBy(),"leave_result",c.getPostId(),p.getTitle(),
                    accepted ? "发起人已同意你的退局申请，名额已释放":"发起人未同意你的临期退局申请，你仍在活动名单中");
            audit(s,accepted ? "leave-approve":"leave-reject",c.getPostId(),
                    c.getReason()==null ? (accepted ? "同意临期退出":"拒绝临期退出"):c.getReason(),
                    "joined",accepted ? "left":"joined");
            return;
        }
        if("transfer".equals(c.getKind())) {
            if("accept".equals(req.action())) {
                mapper.owner(s,c.getPostId(),user,now());
                audit(s,"activity-transfer",c.getPostId(),"接任者确认",p.getAuthorId().toString(),Long.toString(user));
            }
            mapper.state(s,id,"accept".equals(req.action()) ? "accepted":"declined");
        } else if(!"accept".equals(req.action()) && mapper.leave(s,c.getPostId(),user,"change")>0) mapper.decrement(s,c.getPostId(),now());
        mapper.respond(s,id,user,"accept".equals(req.action())?"accepted":"exited",now());
        mapper.finishUser(s,c.getKind(),id,user,now());
    }
    @Override @Transactional
    public void scan(Long s,LocalDateTime time) {
        for(long id:mapper.due(s,time)) {
            Change c=mapper.change(s,id); mapper.lock(s,c.getPostId()); c=mapper.change(s,id);
            if(!"pending".equals(c.getState())) continue;
            for(Response r:mapper.responses(s,id)) {
                if("change".equals(c.getKind()) && mapper.leave(s,c.getPostId(),r.getUserId(),"change_timeout")>0) mapper.decrement(s,c.getPostId(),time);
                mapper.respond(s,id,r.getUserId(),"expired",time);
            }
            mapper.state(s,id,"expired"); mapper.finish(s,c.getKind(),id,time);
        }
    }
    public List<NoticeVO> notices() { long s=school(); return mapper.notices(s,UserContext.requireUserId()).stream().map(n->new NoticeVO(n.getId().toString(),n.getKind(),n.getRefId().toString(),n.getTitle(),n.getMessage(),n.getState(),n.getCreatedAt())).toList(); }
    public void read(long id) { mapper.read(school(),UserContext.requireUserId(),id,now()); }
    public List<ActivityVO> mine() {
        long s=school(),user=UserContext.requireUserId();
        return mapper.activities(s,user).stream().map(p->new ActivityVO(p.getId().toString(),p.getType(),p.getTitle(),p.getActivityTime(),p.getActivityEndTime(),p.getLocationText(),"cancelled".equals(p.getStatus())?"cancelled":!(p.getActivityEndTime()==null?p.getActivityTime():p.getActivityEndTime()).isAfter(now())?"ended":p.getActivityTime().isAfter(now())?"recruiting":"ongoing",p.getState(),p.getAuthorId()==user)).toList();
    }
    public List<AuditVO> audits(long s) {
        if(!"admin".equals(UserContext.getRole())) throw new BizException(ErrorCode.FORBIDDEN);
        return mapper.audits(s).stream().map(a->new AuditVO(a.getId().toString(),a.getActorId().toString(),a.getKind(),a.getRefId().toString(),a.getReason(),a.getBeforeValue(),a.getAfterValue(),a.getCreatedAt())).toList();
    }
}
