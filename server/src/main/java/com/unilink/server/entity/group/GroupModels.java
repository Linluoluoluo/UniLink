package com.unilink.server.entity.group;

import java.time.LocalDateTime;
import lombok.Data;

public final class GroupModels {

    private GroupModels() {
    }

    @Data
    public static class Peer {
        private Long id;
        private Long schoolId;
        private String nickname;
        private String authStatus;
    }

    @Data
    public static class BuddyPost {
        private Long id;
        private String title;
        private Boolean hidden;
    }

    @Data
    public static class GroupRow {
        private Long id;
        private Long schoolId;
        private String name;
        private Long ownerId;
        private Long sourcePostId;
        private Integer memberLimit;
        private LocalDateTime lastActiveAt;
        private String status;
    }

    @Data
    public static class GroupItemRow {
        private Long id;
        private String name;
        private Long ownerId;
        private Integer memberCount;
        private Integer memberLimit;
        private String status;
        private String lastContent;
        private LocalDateTime lastActiveAt;
    }

    @Data
    public static class MemberRow {
        private Long userId;
        private String nickname;
    }

    @Data
    public static class MessageRow {
        private Long id;
        private Long groupId;
        private Long senderId;
        private String senderNickname;
        private String content;
        private LocalDateTime createdAt;
    }

    @Data
    public static class AdminGroupRow {
        private Long id;
        private String name;
        private String ownerNickname;
        private Integer memberCount;
        private String status;
        private LocalDateTime lastActiveAt;
        private String sourceTitle;
    }
}
