package com.unilink.server.dto.chat;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public final class ChatDtos {

    private ChatDtos() {
    }

    public record PeerReq(@NotNull @Positive Long peerUserId) {
    }

    /** 文字与图片二选一：图片消息先上传拿到 imageUrl，再随消息一起发送。 */
    public record SendReq(@Size(max = 500) String content, @Size(max = 80) String imageUrl, @Size(max = 80) String clientId) {
        public SendReq(String content) {
            this(content, null, null);
        }
    }

    public record ReadReq(Long messageId) {
    }

    public record PageVO<T>(List<T> items, long total, int page, int pageSize) {
    }

    public record BlockVO(String id, String userId, String nickname, LocalDateTime createdAt) {
    }

    /**
     * 发送权限。state 为会话的陌生人确认状态：new（还没发过）/ pending（已发一条，等对方确认）/
     * accepted（已确认，可正常互聊）/ rejected（被拒绝）。陌生人确认前只能发文字。
     */
    public record SendLimitVO(boolean allowed, boolean imageAllowed, String state) {
    }

    public record ConversationItemVO(String id, String peerUserId, String peerNickname, String peerAvatar,
            boolean blockedByMe, boolean blockedByPeer, String state, boolean awaitingMyReply,
            String lastContent, LocalDateTime lastAt, int unreadCount) {
    }

    public record ConversationDetailVO(String id, String peerUserId, String peerNickname, String peerAvatar,
            boolean blockedByMe, boolean blockedByPeer, SendLimitVO sendLimit) {
    }

    public record MessageVO(String id, String conversationId, String senderId, String senderNickname, String content,
            String imageUrl, LocalDateTime createdAt) {
    }

    public record MessagePageVO(List<MessageVO> items, boolean hasMore) {
    }

    public record SendResultVO(MessageVO message, SendLimitVO sendLimit) {
    }

    /** 用 int：全局 Jackson 把 long 序列化成字符串（防 JS 精度丢失），计数用数字更直观。 */
    public record UnreadVO(int total) {
    }

    public record ImageVO(String imageUrl) {
    }

    public record AdminConversationVO(String id, String userLowNickname, String userHighNickname, String lastContent,
            LocalDateTime lastAt, long messageCount) {
    }

    public record AdminBlockVO(String id, String blockerId, String blockerNickname, String blockedId,
            String blockedNickname, LocalDateTime createdAt) {
    }
}
