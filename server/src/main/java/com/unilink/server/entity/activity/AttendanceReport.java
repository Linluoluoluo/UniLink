package com.unilink.server.entity.activity;
import java.time.LocalDateTime;
import lombok.Data;
@Data public class AttendanceReport {
 private Long id,schoolId,postId,targetId,reporterId,resolvedBy;
 private String kind,proposedResult,explanation,evidenceUrl,reply,state,resolution,reason,title,targetNickname;
 private LocalDateTime createdAt,updatedAt;
}
