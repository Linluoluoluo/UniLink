package com.unilink.server.dto.buddy;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public final class BuddyMatchingDtos {
    private BuddyMatchingDtos() { }

    public record ActivityOptionVO(String value, String label, List<String> projects, List<String> keywords) { }

    public record TimeWindowReq(@NotNull LocalDateTime start, @NotNull LocalDateTime end) { }

    public record IntentReq(
            @NotBlank @Size(max = 16) String activityCategory,
            @NotBlank @Size(max = 40) String activityProject,
            @NotEmpty @Size(max = 3) List<@Valid TimeWindowReq> timeWindows,
            @NotNull @Min(2) @Max(100) Integer minimumPeople,
            @NotNull @Min(2) @Max(100) Integer maximumPeople,
            @NotNull LocalDateTime matchingDeadline,
            @NotNull Boolean organizerWillingness,
            @NotEmpty @Size(max = 5) List<@NotBlank @Size(max = 20) String> keywords) { }

    public record TimeWindowVO(LocalDateTime start, LocalDateTime end) { }

    public record IntentVO(
            String id, String activityCategory, String activityProject,
            List<TimeWindowVO> timeWindows, int minimumPeople, int maximumPeople,
            LocalDateTime matchingDeadline, boolean organizerWillingness, List<String> keywords,
            String status, String committedGroupId, int version, LocalDateTime createdAt) { }

    public record CandidateMemberVO(
            String userId, String nickname, String entityType, String entityId,
            String title, String activityProject, List<String> keywords, boolean accepted) { }

    public record CandidateGroupVO(
            String id, String activityCategory, String activityProject,
            LocalDateTime suggestedStart, LocalDateTime suggestedEnd,
            int minimumPeople, int maximumPeople, double score, double timeScore,
            String status, int version, String policyName, LocalDateTime expiresAt,
            String myDecision, boolean selectedElsewhere, List<CandidateMemberVO> members) { }

    public record CandidateDecisionReq(
            @NotBlank @Pattern(regexp = "accept|reject") String decision,
            @NotNull @Min(1) Integer expectedVersion) { }

    public record CandidateAdminVO(
            String id, String activityProject, String status, double score, String policyName,
            int version, int memberCount, int acceptedCount, LocalDateTime expiresAt,
            LocalDateTime createdAt) { }

    public record MatchingPolicyStatusVO(
            String configuredPolicy, String activePolicy, boolean modelReady,
            boolean usingFallback, String detail) { }
}
