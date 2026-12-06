package com.unilink.server.dto.treehole;

import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.List;

public final class TreeholeDtos {
    private TreeholeDtos() { }

    /** 正文与配图至少有一项；images 为上传接口返回的图片地址（或文件名），最多 3 张 */
    public record CreateReq(@Size(max = 2000) String content, @Size(max = 16) String topic,
            @Size(max = 3, message = "最多上传 3 张图片") List<@NotBlank @Size(max = 80) String> images) {
        public CreateReq(String content) { this(content, null, null); }
        public CreateReq(String content, String topic) { this(content, topic, null); }
    }

    public record ImageVO(String imageUrl) { }

    public record CommentReq(@NotBlank @Size(max = 500) String content, Long replyToId) { }

    public record ReportReq(@NotBlank @Size(max = 100) String reason) { }

    public record PageVO<T>(List<T> items, long total, int page, int pageSize) { }

    public record ResolveReq(@NotNull @Positive Long schoolId,
            @NotBlank String action, @Size(max = 200) String note) { }

    /** 红线：前台 VO 只允许匿名字段，禁止出现任何真实身份字段 */
    public record TreeholePostVO(String id, String anonymousNickname, String content,
            int hugCount, boolean huggedByMe, LocalDateTime createdAt, String topic, int commentCount,
            List<String> images) { }

    /** 红线：评论 VO 同样只有匿名称呼；host 表示洞主本人回复，mine 仅告诉当前用户「这是你」 */
    public record TreeholeCommentVO(String id, String anonymousName, String content, String replyToName,
            boolean host, boolean mine, LocalDateTime createdAt) { }

    /** 管理后台专用：举报人可溯源（前台无此接口） */
    /**
     * 管理后台举报队列：带上被举报帖子的原文、状态与真实发帖人，管理员据此判断是否违规。
     * targetType 为 comment 时举报的是帖下某条回复，comment* 字段为该回复的内容与真实作者；
     * reportCount 为同一对象（帖子或该回复）累计被举报次数。
     */
    public record TreeholeReportVO(String id, String postId, String reporterId, String reporterNickname,
            String anonymousNickname, String reason, String status, String action, String note, LocalDateTime createdAt,
            String postContent, String postTopic, boolean postHidden, String postModerationReason,
            LocalDateTime postCreatedAt, String postAuthorId, String postAuthorNickname, String postAuthorEmail,
            long reportCount, String targetType, String commentId, String commentContent,
            String commentAnonymousName, boolean commentHidden, LocalDateTime commentCreatedAt,
            String commentAuthorNickname, String commentAuthorEmail, List<String> postImages) { }

    public record TreeholeAdminPostVO(String id, String authorId, String authorNickname,
            String authorEmail, String anonymousNickname, String content, int hugCount,
            boolean hidden, String moderationReason, LocalDateTime createdAt, String topic, int commentCount,
            List<String> images) { }

    public record TreeholeAdminCommentVO(String id, String postId, String authorId, String authorNickname,
            String authorEmail, String anonymousName, String content, boolean hidden, LocalDateTime createdAt) { }
}
