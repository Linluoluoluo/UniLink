package com.unilink.server.entity.treehole;

import java.time.LocalDateTime;
import lombok.Data;

public final class TreeholeModels {
    private TreeholeModels() { }

    /** 前台查询行：仅匿名字段，绝不携带真实身份 */
    @Data
    public static class TreeholeRow {
        private Long id;
        private String anonymousNickname;
        private String content;
        private Integer hugCount;
        private Boolean hidden;
        private LocalDateTime createdAt;
        private String topic;
        private Integer commentCount;
        private String images;
    }

    /** 管理后台查询行：可溯源真实发帖人 */
    @Data
    public static class AdminPostRow {
        private Long id;
        private Long authorId;
        private String authorNickname;
        private String authorEmail;
        private String anonymousNickname;
        private String content;
        private Integer hugCount;
        private Boolean hidden;
        private String moderationReason;
        private LocalDateTime createdAt;
        private String topic;
        private Integer commentCount;
        private String images;
    }

    /** 举报查询行：前台不暴露，仅供管理后台 */
    @Data
    public static class ReportRow {
        private Long id;
        private Long postId;
        private Long reporterId;
        private String reporterNickname;
        private String anonymousNickname;
        private String reason;
        private String status;
        private String action;
        private String note;
        private LocalDateTime createdAt;
        /** 以下为被举报帖子的内容与真实发帖人，仅管理后台使用。 */
        private String postContent;
        private String postTopic;
        private Boolean postHidden;
        private String postModerationReason;
        private LocalDateTime postCreatedAt;
        private Long postAuthorId;
        private String postAuthorNickname;
        private String postAuthorEmail;
        /** 同一举报对象（帖子或某条回复）累计被举报次数。 */
        private Long reportCount;
        /** 举报的是回复时有值，以下为该回复的内容与真实作者。 */
        private Long commentId;
        private String commentContent;
        private String commentAnonymousName;
        private Boolean commentHidden;
        private LocalDateTime commentCreatedAt;
        private Long commentAuthorId;
        private String commentAuthorNickname;
        private String commentAuthorEmail;
        private String postImages;
    }
}
