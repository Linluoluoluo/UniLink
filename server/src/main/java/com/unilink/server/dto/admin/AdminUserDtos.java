package com.unilink.server.dto.admin;

import com.unilink.server.dto.chat.ChatDtos.AdminConversationVO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

/** 管理后台「成员管理」的出入参。ID 统一转字符串，避免前端丢失 Long 精度。 */
public final class AdminUserDtos {

    private AdminUserDtos() {
    }

    public record AdminUserVO(String id, Long schoolId, String email, String nickname, String realName,
            String identity, String authStatus, String role, String college, String major, String grade,
            String avatar, LocalDateTime createdAt, long messageCount, long postCount,
            boolean banned, LocalDateTime bannedUntil, boolean muted, LocalDateTime mutedUntil,
            String moderationNote, boolean treeholeBanned) {
    }

    public record AdminUserStatsVO(long total, long approved, long pending, long banned, long muted,
            long newThisWeek) {
    }

    public record AdminUserPostVO(String id, String type, String title, String content,
            LocalDateTime activityTime, boolean hidden, String moderationReason, LocalDateTime createdAt) {
    }

    public record AdminUserDetailVO(AdminUserVO user, List<AdminConversationVO> conversations,
            List<AdminUserPostVO> posts) {
    }

    /**
     * 禁言 / 封号请求。days：0 表示解除，-1 表示永久，1..3650 表示从现在起的天数。
     */
    public record ModerationReq(
            @NotNull(message = "请选择学校") @Min(value = 0, message = "学校不合法") Long schoolId,
            @NotNull(message = "请选择时长") @Min(value = -1, message = "时长不合法")
            @Max(value = 3650, message = "时长最多 3650 天") Integer days,
            @Size(max = 200, message = "原因不超过 200 字") String reason) {
    }
}
