package com.unilink.server.dto.team;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.List;

public final class TeamDtos {
    private TeamDtos() { }

    public record PageVO<T>(List<T> items, long total, int page, int pageSize) { }

    public record NameReq(@NotBlank @Size(max = 64) String name) { }

    public record SkillTagVO(String id, String name, boolean preset) { }

    public record CompetitionVO(String id, String name, boolean custom, String category) { }

    /** category：competition（竞赛）/ research（科研项目），缺省为竞赛。 */
    public record CompetitionReq(@NotBlank @Size(max = 64) String name,
            @Pattern(regexp = "competition|research") String category) { }

    public record SaveProfileReq(
            @NotNull @Size(min = 1, max = 10) List<@NotBlank @Size(max = 32) String> skillTags,
            @NotNull @Min(0) @Max(80) Integer weeklyHours,
            @NotBlank @Size(max = 40) String targetEvent) { }

    public record ProfileVO(String userId, List<String> skillTags, int weeklyHours,
            String targetEvent) { }

    public record GapReq(@NotNull Long skillTagId, @NotNull @Min(1) @Max(9) Integer count,
            @Size(max = 200) String note) { }

    public record CreateTeamReq(
            @NotBlank @Size(max = 40) String name,
            @Size(max = 500) String intro,
            @NotNull Long competitionId,
            @NotEmpty @Valid List<GapReq> gaps, @Min(1) @Max(80) Integer weeklyHours,
            @Min(1) @Max(104) Integer durationWeeks, LocalDateTime recruitDeadline) {
        public CreateTeamReq(String name,String intro,Long competitionId,List<GapReq> gaps) { this(name,intro,competitionId,gaps,null,null,null); }
    }

    public record GapVO(String id, String skillTagId, String tagName, int count,
            int filled, String note, int reserved) { }

    public record MemberVO(String userId, String nickname, boolean owner) { }

    public record TeamVO(String id, String competitionId, String competitionName, String category, String name,
            String intro, String status, boolean joined, boolean owner, boolean hidden,
            String moderationReason, int memberCount, int openSlots, List<GapVO> gaps,
            List<MemberVO> members, Integer weeklyHours, Integer durationWeeks, LocalDateTime recruitDeadline) { }

    public record ApplyReq(@NotEmpty @Size(max = 10) List<@NotBlank @Size(max = 32) String> skillTags,
            @Size(max = 300) String statement, @NotNull Long gapId,
            @NotBlank @Size(max=200) String availability,
            @Size(max=500) @Pattern(regexp="^$|https?://[^\\s]+") String portfolioUrl) {
        public ApplyReq(List<String> skillTags,String statement) { this(skillTags,statement,null,null,null); }
    }

    public record ApplicationVO(String id, String teamId, String userId, String nickname,
            List<String> skillTags, String statement, String status, LocalDateTime createdAt, String gapId, String availability, String portfolioUrl, LocalDateTime confirmDeadline, String closeReason) { }

    public record DecideReq(@NotBlank @Pattern(regexp = "accept|reject") String action, LocalDateTime confirmDeadline) {
        public DecideReq(String action) { this(action,null); }
    }

    public record ModerateReq(@NotNull @Positive Long schoolId, @NotNull Boolean hidden,
            @NotBlank @Size(max = 200) String reason) { }

    public record MatchingVO(String teamId, String teamName, String competitionName, String category,
            int matches, List<String> missingTags) { }

    public record MatchingStatusVO(boolean enabled, boolean available, String policyName, String error) { }
}
