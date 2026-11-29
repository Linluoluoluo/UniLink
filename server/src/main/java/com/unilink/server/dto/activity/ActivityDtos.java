package com.unilink.server.dto.activity;

import jakarta.validation.constraints.*;
import java.time.LocalDateTime;

public final class ActivityDtos {
    private ActivityDtos() { }
    public record ChangeReq(@NotNull LocalDateTime startTime, @NotNull LocalDateTime endTime,
            @NotBlank @Size(max=120) String location, @NotNull LocalDateTime deadline,
            @NotBlank @Size(max=300) String reason) { }
    public record ReasonReq(@NotBlank @Size(max=300) String reason) { }
    public record TransferReq(@NotNull Long userId, @NotNull LocalDateTime deadline) { }
    public record RespondReq(@NotBlank @Pattern(regexp="accept|exit|reject") String action) { }
    public record ChangeVO(String id, String postId, String title, String kind,
            String oldLocation, String newLocation, LocalDateTime oldTime, LocalDateTime newTime,
            LocalDateTime oldEndTime, LocalDateTime newEndTime, LocalDateTime deadline, String state,
            String reason, String applicantId, String applicantNickname) { }
    public record NoticeVO(String id, String kind, String refId, String title, String message,
            String state, LocalDateTime createdAt) { }
    public record ActivityVO(String id, String type, String title, LocalDateTime startTime,
            LocalDateTime endTime, String location, String phase, String participation, boolean organizer) { }
    public record AuditVO(String id, String actorId, String kind, String refId, String reason,
            String beforeValue, String afterValue, LocalDateTime createdAt) { }
}
