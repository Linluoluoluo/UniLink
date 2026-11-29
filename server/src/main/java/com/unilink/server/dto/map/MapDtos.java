package com.unilink.server.dto.map;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class MapDtos {
    private MapDtos() { }

    public record CreateReq(
            @NotBlank @Size(max = 80) String title,
            @Size(max = 2000) String content,
            @Pattern(regexp = "normal|capsule") String visibilityMode,
            LocalDateTime capsuleVisibleAt,
            @Size(max = 120) String locationName,
            @Size(max = 120) String locationText,
            BigDecimal lng,
            BigDecimal lat,
            @Size(max = 3) List<@Size(max = 300000) String> images,
            @Size(max = 5) List<@Size(max = 32) String> tags) { }

    public record MapPostVO(String id, String title, String content, String locationName,
            String locationText, BigDecimal lng, BigDecimal lat, List<String> tags,
            List<String> images, String visibilityMode, LocalDateTime capsuleVisibleAt,
            LocalDateTime expiresAt, LocalDateTime createdAt, String authorNickname,
            int likeCount, boolean likedByMe, int commentCount, boolean mine) { }

    public record CommentReq(@NotBlank @Size(max = 500) String content, Long replyToId) { }

    public record MapCommentVO(String id, String nickname, String content, String replyToName,
            boolean mine, LocalDateTime createdAt) { }

    public record MapPlaceVO(String id, String name, BigDecimal lng, BigDecimal lat) { }

    public record PageVO<T>(List<T> items, long total, int page, int pageSize) { }

    public record ReunionCreateReq(
            @NotBlank @Size(max = 80) String title,
            @Size(max = 2000) String content,
            @NotNull LocalDateTime activityTime,
            @NotBlank @Size(max = 120) String locationText,
            @NotNull @Min(2) @Max(100) Integer capacity,
            Boolean allowStudent, LocalDateTime endTime) {
        public ReunionCreateReq(String title,String content,LocalDateTime activityTime,String locationText,Integer capacity,Boolean allowStudent) {
            this(title,content,activityTime,locationText,capacity,allowStudent,null);
        }
    }

    public record ReunionMemberVO(String userId, String nickname) { }

    public record ReunionPostVO(String id, String title, String content,
            LocalDateTime activityTime, String locationText, int capacity, int joinedCount,
            boolean allowStudent, String status, boolean joined, boolean organizer,
            String authorNickname, LocalDateTime endTime, List<ReunionMemberVO> members) { }

    public record AlumniUserVO(String userId, String nickname, String realName, String email,
            String identity, Integer graduationYear, String authStatus) { }

    public record IdentityReq(@NotNull @Positive Long schoolId,
            @NotBlank @Pattern(regexp = "student|alumni") String identity,
            Integer graduationYear) { }

    public record GraduateReq(@NotNull @Positive Long schoolId, @NotNull Integer year) { }

    public record GraduateResult(int updated) { }
}
