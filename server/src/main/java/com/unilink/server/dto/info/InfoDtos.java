package com.unilink.server.dto.info;

import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.List;

public final class InfoDtos {
    private InfoDtos() { }

    public record PageVO<T>(List<T> items, long total, int page, int pageSize) { }

    public record InfoItemVO(String id, String category, String source, String title, String content,
            String link, String locationText, LocalDateTime eventTime, boolean pinned, boolean hidden,
            int favoriteCount, boolean favorited, LocalDateTime publishedAt) { }

    /** 「此刻的校园」卡片：kind = buddy / map / reunion，前端按 kind 跳转对应详情页 */
    public record MomentVO(String kind, String id, String title, String subtitle, LocalDateTime time) { }

    public record SaveReq(
            @NotNull @Positive Long schoolId,
            @NotBlank @Pattern(regexp = "academic|lecture|job|logistics") String category,
            @NotBlank @Size(max = 64) String source,
            @NotBlank @Size(max = 120) String title,
            @Size(max = 5000) String content,
            @Size(max = 500) @Pattern(regexp = "^$|^https?://.*", message = "链接需以 http:// 或 https:// 开头") String link,
            @Size(max = 120) String locationText,
            LocalDateTime eventTime,
            Boolean pinned,
            Boolean hidden) { }
}
