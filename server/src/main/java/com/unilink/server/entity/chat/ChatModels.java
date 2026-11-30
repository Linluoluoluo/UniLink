package com.unilink.server.entity.chat;

import java.time.LocalDateTime;
import lombok.Data;

public final class ChatModels {

    private ChatModels() {
    }

    @Data
    public static class Peer {
        private Long id;
        private Long schoolId;
        private String nickname;
        private String avatar;
        private String college;
        private String academy;
        private String major;
        private String authStatus;
        private String role;
    }

    @Data
    public static class BlockRow {
        private Long id;
        private Long blockerId;
        private Long blockedId;
    }

    @Data
    public static class BlockItemRow {
        private Long id;
        private Long peerId;
        private String peerNickname;
        private LocalDateTime createdAt;
    }

    @Data
    public static class ConversationRow {
        private Long id;
        private Long schoolId;
        private Long userLow;
        private Long userHigh;
        private String requestState;
        private Long initiatorId;
        private Long lowReadId;
        private Long highReadId;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    public static class ConversationListRow {
        private Long id;
        private Long peerId;
        private String peerNickname;
        private String peerAvatar;
        private String requestState;
        private Long initiatorId;
        private String lastContent;
        private LocalDateTime lastAt;
        private Long unreadCount;
    }

    @Data
    public static class MessageRow {
        private Long id;
        private Long conversationId;
        private Long senderId;
        private String senderNickname;
        private String content;
        private String imageUrl;
        private LocalDateTime createdAt;
    }

    @Data
    public static class AdminConversationRow {
        private Long id;
        private String lowNickname;
        private String highNickname;
        private String lastContent;
        private LocalDateTime lastAt;
        private Long messageCount;
    }

    @Data
    public static class AdminBlockRow {
        private Long id;
        private Long blockerId;
        private Long blockedId;
        private String blockerNickname;
        private String blockedNickname;
        private LocalDateTime createdAt;
    }
}
