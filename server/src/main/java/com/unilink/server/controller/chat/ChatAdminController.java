package com.unilink.server.controller.chat;

import com.unilink.server.common.R;
import com.unilink.server.dto.chat.ChatDtos.AdminBlockVO;
import com.unilink.server.dto.chat.ChatDtos.AdminConversationVO;
import com.unilink.server.dto.chat.ChatDtos.AdminFriendVO;
import com.unilink.server.dto.chat.ChatDtos.MessagePageVO;
import com.unilink.server.dto.chat.ChatDtos.PageVO;
import com.unilink.server.service.chat.ChatService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/chat")
public class ChatAdminController {

    private final ChatService service;

    public ChatAdminController(ChatService service) {
        this.service = service;
    }

    @GetMapping("/conversations")
    public R<PageVO<AdminConversationVO>> conversations(@RequestParam Long schoolId,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.adminConversations(schoolId, page, pageSize));
    }

    @GetMapping("/conversations/{id}/messages")
    public R<MessagePageVO> messages(@RequestParam Long schoolId, @PathVariable Long id,
            @RequestParam(defaultValue = "50") int limit) {
        return R.ok(service.adminMessages(schoolId, id, limit));
    }

    @GetMapping("/friendships")
    public R<PageVO<AdminFriendVO>> friendships(@RequestParam Long schoolId,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.adminFriends(schoolId, page, pageSize));
    }

    @GetMapping("/blocks")
    public R<PageVO<AdminBlockVO>> blocks(@RequestParam Long schoolId,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return R.ok(service.adminBlocks(schoolId, page, pageSize));
    }
}
