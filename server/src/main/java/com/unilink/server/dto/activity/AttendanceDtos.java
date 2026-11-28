package com.unilink.server.dto.activity;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
public final class AttendanceDtos {
 private AttendanceDtos(){}
 public record ReportReq(@NotNull Long targetId,@Pattern(regexp="attended|absent") @NotBlank String result,@NotBlank @Size(max=500) String explanation,@Size(max=500) @Pattern(regexp="^$|https?://[^\\s]+") String evidenceUrl){}
 public record ReplyReq(@NotBlank @Size(max=500) String explanation){}
 public record ResolveReq(@NotNull Long schoolId,@NotBlank @Pattern(regexp="attended|absent|unknown") String result,@NotBlank @Size(max=500) String reason){}
 public record ReportVO(String id,String postId,String title,String targetId,String targetNickname,String reporterId,String kind,String proposedResult,String explanation,String evidenceUrl,String reply,String state,String resolution,String reason,LocalDateTime createdAt){}
}
