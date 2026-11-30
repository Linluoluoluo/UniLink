package com.unilink.server.controller.chat;

import com.unilink.server.common.R;
import com.unilink.server.dto.chat.ChatDtos.BlockVO;
import com.unilink.server.dto.chat.ChatDtos.ConversationDetailVO;
import com.unilink.server.dto.chat.ChatDtos.ConversationItemVO;
import com.unilink.server.dto.chat.ChatDtos.ImageVO;
import com.unilink.server.dto.chat.ChatDtos.MessagePageVO;
import com.unilink.server.dto.chat.ChatDtos.PageVO;
import com.unilink.server.dto.chat.ChatDtos.PeerReq;
import com.unilink.server.dto.chat.ChatDtos.ReadReq;
import com.unilink.server.dto.chat.ChatDtos.SendReq;
import com.unilink.server.dto.chat.ChatDtos.SendResultVO;
import com.unilink.server.dto.chat.ChatDtos.UnreadVO;
import com.unilink.server.service.chat.ChatImageStorage;
import com.unilink.server.service.chat.ChatService;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/chat")
public class ChatController {

    private final ChatService service;

    public ChatController(ChatService service) {
        this.service = service;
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

    @GetMapping("/unread")
    public R<UnreadVO> unread() {
        return R.ok(service.unread());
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
        return R.ok(service.send(id, request.content(), request.imageUrl(), request.clientId()));
    }

    @PostMapping("/conversations/{id}/read")
    public R<UnreadVO> read(@PathVariable Long id, @RequestBody(required = false) ReadReq request) {
        return R.ok(service.markRead(id, request == null ? null : request.messageId()));
    }

    @PostMapping(value = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<ImageVO> upload(@RequestPart("file") MultipartFile file) {
        return R.ok(service.uploadImage(file));
    }

    /**
     * 图片按随机文件名公开读取（img 标签无法携带登录头），文件名 128 位随机不可枚举；
     * 内容不可变，允许客户端长期缓存。该路径在 WebMvcConfig 中免登录。
     */
    @GetMapping("/images/{name}")
    public ResponseEntity<byte[]> image(@PathVariable String name) {
        ChatImageStorage.StoredImage image = service.image(name);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .header("X-Content-Type-Options", "nosniff")
                .body(image.bytes());
    }
}
