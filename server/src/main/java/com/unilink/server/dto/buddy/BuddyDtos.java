package com.unilink.server.dto.buddy;

import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.List;

public final class BuddyDtos {
    private BuddyDtos() { }

    public record CreateReq(
            @NotBlank @Size(max = 80) String title,
            @Size(max = 2000) String content,
            @NotBlank @Pattern(regexp = "meal|sport|study|carpool|leisure|campus|other") String category,
            @NotNull LocalDateTime activityTime,
            @NotBlank @Size(max = 120) String locationText,
            @NotNull @Min(2) @Max(100) Integer capacity,
            @Size(max = 80) String threshold, LocalDateTime endTime,
            @Size(max = 40) String activityProject,
            @Min(2) @Max(100) Integer minimumPeople,
            Boolean smartRecruitment,
            LocalDateTime matchingDeadline,
            @Size(max = 5) List<@NotBlank @Size(max = 20) String> keywords) {
        public CreateReq(String title,String content,String category,LocalDateTime activityTime,String locationText,Integer capacity,String threshold) {
            this(title,content,category,activityTime,locationText,capacity,threshold,null,null,null,false,null,List.of());
        }
        public CreateReq(String title,String content,String category,LocalDateTime activityTime,String locationText,Integer capacity,String threshold,LocalDateTime endTime) {
            this(title,content,category,activityTime,locationText,capacity,threshold,endTime,null,null,false,null,List.of());
        }
    }

    public record LeaveReq(@NotBlank @Size(max = 300) String reason) { }

    public record ModerateReq(@NotNull @Positive Long schoolId, @NotNull Boolean hidden,
            @NotBlank @Size(max = 200) String reason) { }

    public record PageVO<T>(List<T> items, long total, int page, int pageSize) { }

    public record MemberVO(String userId, String nickname, boolean organizer) { }

    public record LeaveRequestVO(String id, String userId, String nickname, String reason,
            LocalDateTime createdAt, LocalDateTime deadline, String state) { }

    public record PostVO(String id, String title, String content, String category,
            LocalDateTime activityTime, String locationText, int capacity, int joinedCount,
            String threshold, String status, String authorNickname, boolean joined, boolean organizer,
            boolean hidden, String moderationReason, LocalDateTime endTime, List<MemberVO> members,
            List<LeaveRequestVO> leaveRequests,
            String activityProject, int minimumPeople, boolean smartRecruitment,
            LocalDateTime matchingDeadline, boolean organizerWillingness, List<String> keywords) { }
}
