package com.unilink.server.controller.chat;
import com.unilink.server.common.*;
import com.unilink.server.entity.chat.ConversationGate;
import com.unilink.server.dto.activity.ActivityDtos.RespondReq;
import com.unilink.server.service.chat.ChatFlowService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
@RestController public class ChatFlowController {
 private final ChatFlowService service;
 public ChatFlowController(ChatFlowService service){this.service=service;}
 public record ContextReq(Long postId){}
 public record GateVO(String id,String state,String initiatorId,String postId,String title,String summary){}
 @GetMapping("/chat/consultations/{id}") public R<GateVO> detail(@PathVariable long id){ConversationGate g=service.detail(id);return R.ok(new GateVO(g.getId().toString(),g.getRequestState(),g.getInitiatorId()==null?null:g.getInitiatorId().toString(),g.getContextPostId()==null?null:g.getContextPostId().toString(),g.getContextTitle(),g.getContextSummary()));}
 @PostMapping("/chat/consultations/{id}/context") public R<Void> attach(@PathVariable long id,@RequestBody ContextReq req){if(req.postId()==null)throw new BizException(ErrorCode.BAD_REQUEST);service.attach(id,req.postId());return R.ok();}
 @PostMapping("/chat/consultations/{id}/response") public R<Void> respond(@PathVariable long id,@Valid @RequestBody RespondReq req){service.respond(id,req.action());return R.ok();}
}
