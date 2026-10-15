package com.unilink.server.dto.treehole;

import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.List;

public final class TreeholeDtos {
    private TreeholeDtos() { }

    public record CreateReq(@NotBlank @Size(max = 2000) String content) { }

    public record ReportReq(@NotBlank @Size(max = 100) String reason) { }

    public record PageVO<T>(List<T> items, long total, int page, int pageSize) { }

    public record ResolveReq(@NotNull @Positive Long schoolId,
            @NotBlank String action, @Size(max = 200) String note) { }

    /** 红线：前台 VO 只允许匿名字段，禁止出现任何真实身份字段 */
    public record TreeholePostVO(String id, String anonymousNickname, String content,
            int hugCount, boolean huggedByMe, LocalDateTime createdAt) { }

    /** 管理后台专用：举报人可溯源（前台无此接口） */
    public record TreeholeReportVO(String id, String postId, String reporterId, String reporterNickname,
            String anonymousNickname, String reason, String status, String action, String note, LocalDateTime createdAt) { }

    public record TreeholeAdminPostVO(String id, String authorId, String authorNickname,
            String authorEmail, String anonymousNickname, String content, int hugCount,
            boolean hidden, String moderationReason, LocalDateTime createdAt) { }
}
