package com.unilink.server.service.activity;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.unilink.server.common.*;
import com.unilink.server.dto.activity.AttendanceDtos.*;
import com.unilink.server.dto.buddy.BuddyDtos.*;
import com.unilink.server.entity.activity.AttendanceReport;
import com.unilink.server.entity.buddy.BuddyModels.*;
import com.unilink.server.mapper.activity.*;
import com.unilink.server.mapper.buddy.BuddyMapper;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service public class AttendanceService {
 private final AttendanceMapper reports;private final BuddyMapper buddy;private final ActivityMapper activities;private final ActivityService workflows;
 public AttendanceService(AttendanceMapper reports,BuddyMapper buddy,ActivityMapper activities,ActivityService workflows){this.reports=reports;this.buddy=buddy;this.activities=activities;this.workflows=workflows;}
 @Transactional public OutcomeVO mark(long post,MarkReq req){submit(post,new ReportReq(req.targetId(),req.result(),"成员报告，请核实实际到场情况",null),false);Outcome o=buddy.outcome(ActivityService.school(),post,req.targetId());return new OutcomeVO(o.getId().toString(),Long.toString(post),req.targetId().toString(),o.getNickname(),o.getTitle(),o.getResult(),o.getCreatedAt(),o.getUpdatedAt());}
 @Transactional public void submit(long postId,ReportReq req,boolean appeal){
  long s=ActivityService.school(),me=UserContext.requireUserId();Post p=activities.lock(s,postId);
  if(p==null || Boolean.TRUE.equals(p.getHidden()) || !"ended".equals(ActivityService.phase(p,ActivityService.now())))throw new BizException(ErrorCode.BAD_REQUEST,"仅已结束活动可提交情况报告");
  List<Long> members=activities.members(s,postId);
  if(!members.contains(me)||!members.contains(req.targetId())||(!appeal&&me==req.targetId())||(appeal&&me!=req.targetId()))throw new BizException(ErrorCode.FORBIDDEN);
  if(reports.pending(s,postId,req.targetId(),me)>0)throw new BizException(ErrorCode.BAD_REQUEST,"已提交，等待核实");
  Outcome o=buddy.outcome(s,postId,req.targetId());
  if(o==null){o=new Outcome();o.setId(IdWorker.getId());o.setSchoolId(s);o.setPostId(postId);o.setUserId(req.targetId());o.setResult("pending");o.setCreatedAt(ActivityService.now());o.setUpdatedAt(ActivityService.now());buddy.insertOutcome(o);}
  if("no_show".equals(o.getResult())) {
    Profile target=buddy.lockProfile(s,req.targetId());
    buddy.counters(target.getId(),s,target.getSuccessCount(),Math.max(0,target.getNoShowCount()-1),target.getExemptUsed(),target.getExemptMonth(),ActivityService.now());
    workflows.audit(s,"attendance-dispute",o.getId(),req.explanation(),"no_show","pending");
    o.setResult("pending");o.setUpdatedAt(ActivityService.now());buddy.updateOutcome(o);
  }
  AttendanceReport r=new AttendanceReport();r.setId(IdWorker.getId());r.setSchoolId(s);r.setPostId(postId);r.setTargetId(req.targetId());r.setReporterId(me);r.setKind(appeal?"appeal":"report");r.setProposedResult(req.result());r.setExplanation(req.explanation());r.setEvidenceUrl(req.evidenceUrl());r.setCreatedAt(ActivityService.now());r.setUpdatedAt(ActivityService.now());reports.insert(r);
  reports.verification(s,postId,req.targetId(),appeal?"disputed":"pending",ActivityService.now());
  workflows.notice(s,req.targetId(),"report",r.getId(),p.getTitle(),"收到赴约情况报告，可补充说明或申诉；未回应不证明缺席");
  workflows.audit(s,"attendance-report",r.getId(),req.explanation(),o.getResult(),"pending-review");
 }
 public ReportVO detail(long id){long s=ActivityService.school();AttendanceReport r=require(s,id);if(r.getTargetId().longValue()!=UserContext.requireUserId().longValue()&&r.getReporterId().longValue()!=UserContext.requireUserId().longValue())throw new BizException(ErrorCode.FORBIDDEN);return vo(r);}
 @Transactional public void reply(long id,String text){long s=ActivityService.school();AttendanceReport r=require(s,id);activities.lock(s,r.getPostId());r=require(s,id);if(r.getTargetId().longValue()!=UserContext.requireUserId().longValue())throw new BizException(ErrorCode.FORBIDDEN);if("resolved".equals(r.getState()))throw new BizException(ErrorCode.BAD_REQUEST,"已处理，请重新提交申诉");reports.reply(s,id,text,ActivityService.now());reports.verification(s,r.getPostId(),r.getTargetId(),"disputed",ActivityService.now());activities.finishUser(s,"report",id,r.getTargetId(),ActivityService.now());}
 @Transactional public void resolve(long id,ResolveReq req){
  if(!"admin".equals(UserContext.getRole()))throw new BizException(ErrorCode.FORBIDDEN);
  long s=req.schoolId();AttendanceReport r=require(s,id);activities.lock(s,r.getPostId());r=require(s,id);if("resolved".equals(r.getState()))return;
  Outcome o=buddy.outcome(s,r.getPostId(),r.getTargetId());Profile p=buddy.lockProfile(s,r.getTargetId());
  String result="absent".equals(req.result())?"no_show":"unknown".equals(req.result())?"unconfirmed":"attended";
  int success=p.getSuccessCount()+("attended".equals(result)?1:0)-("attended".equals(o.getResult())?1:0);
  int absent=p.getNoShowCount()+("no_show".equals(result)?1:0)-("no_show".equals(o.getResult())?1:0);
  buddy.counters(p.getId(),s,Math.max(0,success),Math.max(0,absent),p.getExemptUsed(),p.getExemptMonth(),ActivityService.now());
  workflows.audit(s,"attendance-resolve",o.getId(),req.reason(),o.getResult(),result);
  o.setResult(result);o.setUpdatedAt(ActivityService.now());buddy.updateOutcome(o);reports.verification(s,r.getPostId(),r.getTargetId(),"confirmed",ActivityService.now());
  for(long report:reports.openIds(s,r.getPostId(),r.getTargetId()))activities.finish(s,"report",report,ActivityService.now());
  reports.resolve(s,r.getPostId(),r.getTargetId(),UserContext.requireUserId(),result,req.reason(),ActivityService.now());
  workflows.notice(s,r.getTargetId(),"attendance-result",id,r.getTitle(),"核实结果："+("attended".equals(result)?"已赴约":"no_show".equals(result)?"缺席":"证据不足，不计缺席")+"。理由："+req.reason()+"；有异议可申诉");
 }
 public List<ReportVO> mine(){return reports.mine(ActivityService.school(),UserContext.requireUserId()).stream().map(this::vo).toList();}
 public List<ReportVO> admin(long s){if(!"admin".equals(UserContext.getRole()))throw new BizException(ErrorCode.FORBIDDEN);return reports.admin(s).stream().map(this::vo).toList();}
 private AttendanceReport require(long s,long id){AttendanceReport r=reports.get(s,id);if(r==null)throw new BizException(ErrorCode.NOT_FOUND);return r;}
 private ReportVO vo(AttendanceReport r){return new ReportVO(r.getId().toString(),r.getPostId().toString(),r.getTitle(),r.getTargetId().toString(),r.getTargetNickname(),r.getReporterId().toString(),r.getKind(),r.getProposedResult(),r.getExplanation(),r.getEvidenceUrl(),r.getReply(),r.getState(),r.getResolution(),r.getReason(),r.getCreatedAt());}
}
