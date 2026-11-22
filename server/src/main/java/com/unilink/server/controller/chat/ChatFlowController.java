package com.unilink.server.controller.chat;
import com.unilink.server.common.*;
import com.unilink.server.entity.chat.ConversationGate;
import com.unilink.server.dto.activity.ActivityDtos.RespondReq;
import com.unilink.server.mapper.chat.ChatFlowMapper;
import com.unilink.server.service.chat.ChatFlowService;
import com.unilink.server.service.group.GroupService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
@RestController public class ChatFlowController {
 private final ChatFlowService service;private final ChatFlowMapper mapper;private final GroupService groups;
 public ChatFlowController(ChatFlowService service,ChatFlowMapper mapper,GroupService groups){this.service=service;this.mapper=mapper;this.groups=groups;}
 public record ContextReq(Long postId){} public record MuteReq(boolean muted){}
 public record GateVO(String id,String state,String initiatorId,String postId,String title,String summary){}
 @GetMapping("/chat/consultations/{id}") public R<GateVO> detail(@PathVariable long id){ConversationGate g=service.detail(id);return R.ok(new GateVO(g.getId().toString(),g.getRequestState(),g.getInitiatorId()==null?null:g.getInitiatorId().toString(),g.getContextPostId()==null?null:g.getContextPostId().toString(),g.getContextTitle(),g.getContextSummary()));}
 @PostMapping("/chat/consultations/{id}/context") public R<Void> attach(@PathVariable long id,@RequestBody ContextReq req){if(req.postId()==null)throw new BizException(ErrorCode.BAD_REQUEST);service.attach(id,req.postId());return R.ok();}
 @PostMapping("/chat/consultations/{id}/response") public R<Void> respond(@PathVariable long id,@Valid @RequestBody RespondReq req){service.respond(id,req.action());return R.ok();}
 @PostMapping("/groups/from-team/{id}") public R<com.unilink.server.dto.group.GroupDtos.GroupDetailVO> fromTeam(@PathVariable long id){return R.ok(groups.createFromTeam(id));}
 @PutMapping("/groups/{id}/mute") public R<Void> mute(@PathVariable long id,@RequestBody MuteReq req){groups.detail(id);mapper.mute(UserContext.requireSchoolId(),id,UserContext.requireUserId(),req.muted());return R.ok();}
 @GetMapping("/groups/{id}/mute") public R<Boolean> muted(@PathVariable long id){groups.detail(id);return R.ok(Boolean.TRUE.equals(mapper.muted(UserContext.requireSchoolId(),id,UserContext.requireUserId())));}
}
