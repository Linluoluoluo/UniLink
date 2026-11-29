package com.unilink.server.service.chat;
import com.unilink.server.common.*;
import com.unilink.server.entity.chat.ConversationGate;
import com.unilink.server.mapper.chat.*;
import com.unilink.server.mapper.activity.ActivityMapper;
import com.unilink.server.service.activity.ActivityService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service public class ChatFlowService {
 private final ChatFlowMapper mapper;private final ChatMapper chat;private final ActivityService workflows;private final ActivityMapper notices;
 public ChatFlowService(ChatFlowMapper mapper,ChatMapper chat,ActivityService workflows,ActivityMapper notices){this.mapper=mapper;this.chat=chat;this.workflows=workflows;this.notices=notices;}
 public boolean allowed(long s,long id,long user,boolean friend){ConversationGate g=mapper.gate(s,id);if(g==null)throw new BizException(ErrorCode.NOT_FOUND);if("rejected".equals(g.getRequestState()))return false;return friend||!"pending".equals(g.getRequestState())||g.getInitiatorId()!=user;}
 public void beforeSend(long s,long id,long self,long peer,boolean friend){
  ConversationGate g=mapper.gate(s,id);if(g==null)throw new BizException(ErrorCode.NOT_FOUND);
  if(!allowed(s,id,self,friend))throw new BizException(ErrorCode.FORBIDDEN,"咨询待回应或已拒绝，不能重复发送");
  if(friend||"pending".equals(g.getRequestState())){mapper.state(s,id,"accepted",self);notices.finish(s,"consultation",id,ActivityService.now());}
  else if("new".equals(g.getRequestState())){mapper.state(s,id,"pending",self);workflows.notice(s,peer,"consultation",id,g.getContextTitle()==null?"新的咨询":g.getContextTitle(),"收到咨询，可接受、回复或拒绝");}
 }
 public ConversationGate detail(long id){long s=ActivityService.school();ConversationGate g=mapper.gate(s,id);if(g==null||(g.getUserLow().longValue()!=UserContext.requireUserId().longValue()&&g.getUserHigh().longValue()!=UserContext.requireUserId().longValue()))throw new BizException(ErrorCode.NOT_FOUND);return g;}
 @Transactional public void attach(long id,long postId){long s=ActivityService.school();ConversationGate g=detail(id);var p=mapper.post(s,postId);long me=UserContext.requireUserId();long peer=g.getUserLow()==me?g.getUserHigh():g.getUserLow();if(p==null||p.getAuthorId()!=peer)throw new BizException(ErrorCode.BAD_REQUEST,"咨询对象不是该活动发起人");if("new".equals(g.getRequestState()))mapper.attach(s,id,postId,p.getTitle(),p.getActivityTime()+" · "+p.getLocationText());}
 @Transactional public void respond(long id,String action){long s=ActivityService.school();chat.lockById(s,id);ConversationGate g=detail(id);long me=UserContext.requireUserId();if(g.getInitiatorId()==null||g.getInitiatorId()==me)throw new BizException(ErrorCode.FORBIDDEN);if(!"pending".equals(g.getRequestState()))return;if(chat.blockEither(s,g.getUserLow(),g.getUserHigh())>0)throw new BizException(ErrorCode.FORBIDDEN);mapper.state(s,id,"accept".equals(action)?"accepted":"rejected",me);notices.finish(s,"consultation",id,ActivityService.now());}
 public void openForMember(long s,long id,long senderId,Long postId,String title,String summary){ConversationGate g=mapper.gate(s,id);if(g==null)return;if("new".equals(g.getRequestState())&&postId!=null&&title!=null)mapper.attach(s,id,postId,title,summary);if(!"accepted".equals(g.getRequestState())){mapper.state(s,id,"accepted",senderId);notices.finish(s,"consultation",id,ActivityService.now());}}
}
