package com.unilink.server.controller.chat;

import com.unilink.server.common.R;
import com.unilink.server.dto.chat.ChatDtos.BlockVO;
import com.unilink.server.dto.chat.ChatDtos.ConversationDetailVO;
import com.unilink.server.dto.chat.ChatDtos.ConversationItemVO;
import com.unilink.server.dto.chat.ChatDtos.FriendRequestVO;
import com.unilink.server.dto.chat.ChatDtos.FriendVO;
import com.unilink.server.dto.chat.ChatDtos.MessagePageVO;
import com.unilink.server.dto.chat.ChatDtos.PageVO;
import com.unilink.server.dto.chat.ChatDtos.PeerReq;
import com.unilink.server.dto.chat.ChatDtos.SendReq;
import com.unilink.server.dto.chat.ChatDtos.SendResultVO;
import com.unilink.server.dto.chat.ChatDtos.TopicReq;
import com.unilink.server.dto.chat.ChatDtos.UserBriefVO;
import com.unilink.server.service.chat.ChatService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/chat")
public class ChatController {

    private final ChatService service;

    public ChatController(ChatService service) {
        this.service = service;
    }

    @GetMapping("/users")
    public R<List<UserBriefVO>> search(@RequestParam String keyword) {
        return R.ok(service.searchUsers(keyword));
    }

    @PostMapping("/friends/requests")
    public R<FriendRequestVO> requestFriend(@Valid @RequestBody PeerReq request) {
        return R.ok(service.requestFriend(request.peerUserId()));
    }

    @GetMapping("/friends/requests")
    public R<PageVO<FriendRequestVO>> requests(@RequestParam String box,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.listRequests(box, page, pageSize));
    }

    @PostMapping("/friends/requests/{id}/accept")
    public R<FriendVO> accept(@PathVariable Long id) {
        return R.ok(service.accept(id));
    }

    @PostMapping("/friends/requests/{id}/reject")
    public R<Void> reject(@PathVariable Long id) {
        service.reject(id);
        return R.ok();
    }

    @GetMapping("/friends")
    public R<PageVO<FriendVO>> friends(@RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.listFriends(page, pageSize));
    }

    @DeleteMapping("/friends/{userId}")
    public R<Void> deleteFriend(@PathVariable Long userId) {
        service.deleteFriend(userId);
        return R.ok();
    }

    @PostMapping("/blocks")
    public R<BlockVO> block(@Valid @RequestBody PeerReq request) {
        return R.ok(service.block(request.peerUserId()));
    }

    @GetMapping("/blocks")
    public R<PageVO<BlockVO>> blocks(@RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.listBlocks(page, pageSize));
    }

    @DeleteMapping("/blocks/{userId}")
    public R<Void> unblock(@PathVariable Long userId) {
        service.unblock(userId);
        return R.ok();
    }

    @PostMapping("/conversations")
    public R<ConversationDetailVO> open(@Valid @RequestBody PeerReq request) {
        return R.ok(service.open(request.peerUserId()));
    }

    @GetMapping("/conversations")
    public R<PageVO<ConversationItemVO>> conversations(@RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.listConversations(page, pageSize));
    }

    @GetMapping("/conversations/{id}")
    public R<ConversationDetailVO> detail(@PathVariable Long id) {
        return R.ok(service.detail(id));
    }

    @GetMapping("/conversations/{id}/messages")
    public R<MessagePageVO> messages(@PathVariable Long id, @RequestParam(required = false) Long beforeId,
            @RequestParam(required = false) Long afterId, @RequestParam(defaultValue = "30") int limit) {
        return R.ok(service.messages(id, beforeId, afterId, limit));
    }

    @PostMapping("/conversations/{id}/messages")
    public R<SendResultVO> send(@PathVariable Long id, @Valid @RequestBody SendReq request) {
        return R.ok(service.send(id, request.content(),request.clientId()));
    }

    @PostMapping("/conversations/{id}/icebreaker")
    public R<SendResultVO> icebreaker(@PathVariable Long id, @Valid @RequestBody TopicReq request) {
        return R.ok(service.sendTopic(id, request.topic()));
    }
}
