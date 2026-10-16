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

    public record CompetitionVO(String id, String name, boolean custom) { }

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
            @NotEmpty @Valid List<GapReq> gaps) { }

    public record GapVO(String id, String skillTagId, String tagName, int count,
            int filled, String note) { }

    public record MemberVO(String userId, String nickname, boolean owner) { }

    public record TeamVO(String id, String competitionId, String competitionName, String name,
            String intro, String status, boolean joined, boolean owner, boolean hidden,
            String moderationReason, int memberCount, int openSlots, List<GapVO> gaps,
            List<MemberVO> members) { }

    public record ApplyReq(@NotEmpty @Size(max = 10) List<@NotBlank @Size(max = 32) String> skillTags,
            @Size(max = 300) String statement) { }

    public record ApplicationVO(String id, String teamId, String userId, String nickname,
            List<String> skillTags, String statement, String status, LocalDateTime createdAt) { }

    public record DecideReq(@NotBlank @Pattern(regexp = "accept|reject") String action) { }

    public record ModerateReq(@NotNull @Positive Long schoolId, @NotNull Boolean hidden,
            @NotBlank @Size(max = 200) String reason) { }

    public record MatchingVO(String teamId, String teamName, String competitionName,
            int matches, List<String> missingTags) { }
}
