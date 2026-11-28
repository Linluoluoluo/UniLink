package com.unilink.server.dto.chat;

import jakarta.validation.constraints.NotBlank;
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

    public record SendReq(@NotBlank @Size(max = 500) String content,@Size(max=80) String clientId) {
        public SendReq(String content) { this(content,null); }
    }

    public record TopicReq(@NotBlank @Size(max = 120) String topic) {
    }

    public record PageVO<T>(List<T> items, long total, int page, int pageSize) {
    }

    public record UserBriefVO(String userId, String nickname, String college, String academy, String major) {
    }

    public record FriendRequestVO(String id, String userId, String nickname, String status, LocalDateTime createdAt) {
    }

    public record FriendVO(String userId, String nickname, LocalDateTime since) {
    }

    public record BlockVO(String id, String userId, String nickname, LocalDateTime createdAt) {
    }

    public record SendLimitVO(boolean allowed, long retryAfterSeconds, boolean friend) {
    }

    public record ConversationItemVO(String id, String peerUserId, String peerNickname, boolean friend,
            boolean blockedByMe, boolean blockedByPeer, String lastContent, LocalDateTime lastAt) {
    }

    public record ConversationDetailVO(String id, String peerUserId, String peerNickname, boolean friend,
            boolean blockedByMe, boolean blockedByPeer, SendLimitVO sendLimit, List<String> topics) {
    }

    public record MessageVO(String id, String conversationId, String senderId, String senderNickname, String content,
            LocalDateTime createdAt) {
    }

    public record MessagePageVO(List<MessageVO> items, boolean hasMore) {
    }

    public record SendResultVO(MessageVO message, SendLimitVO sendLimit, List<String> topics) {
    }

    public record AdminConversationVO(String id, String userLowNickname, String userHighNickname, String lastContent,
            LocalDateTime lastAt, long messageCount) {
    }

    public record AdminFriendVO(String id, String userLowId, String userLowNickname, String userHighId,
            String userHighNickname, String status, LocalDateTime updatedAt) {
    }

    public record AdminBlockVO(String id, String blockerId, String blockerNickname, String blockedId,
            String blockedNickname, LocalDateTime createdAt) {
    }
}
