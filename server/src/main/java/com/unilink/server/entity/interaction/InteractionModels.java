package com.unilink.server.entity.interaction;

import java.time.LocalDateTime;
import lombok.Data;

public final class InteractionModels {
    private InteractionModels() { }

    /** 树洞前台评论行：不含任何真实身份字段，只带「是否本人」「是否洞主」两个布尔值 */
    @Data
    public static class AnonymousCommentRow {
        private Long id;
        private String content;
        private String anonymousName;
        private String replyToName;
        private Boolean mine;
        private LocalDateTime createdAt;
    }

    /** 地图帖评论行：地图帖本身实名（前台昵称），评论同样展示昵称 */
    @Data
    public static class NamedCommentRow {
        private Long id;
        private String nickname;
        private String content;
        private String replyToName;
        private Boolean mine;
        private LocalDateTime createdAt;
    }

    /** 管理后台评论行：可溯源真实评论人 */
    @Data
    public static class AdminCommentRow {
        private Long id;
        private Long postId;
        private Long authorId;
        private String authorNickname;
        private String authorEmail;
        private String anonymousName;
        private String content;
        private Boolean hidden;
        private LocalDateTime createdAt;
    }

    /** 回复定位用：仅服务端内部使用 */
    @Data
    public static class CommentRef {
        private Long id;
        private Long postId;
        private Long authorId;
        private String anonymousName;
        private Boolean hidden;
    }

    @Data
    public static class AuthorName {
        private Long userId;
        private String nickname;
    }
}
