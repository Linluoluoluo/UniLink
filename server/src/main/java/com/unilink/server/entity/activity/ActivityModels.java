package com.unilink.server.entity.activity;

import java.time.LocalDateTime;
import lombok.Data;

public final class ActivityModels {
    private ActivityModels() { }
    @Data public static class Change {
        private Long id, schoolId, postId, targetUserId, createdBy;
        private Integer version;
        private String kind, oldLocation, newLocation, reason, applicantNickname, state, title;
        private LocalDateTime oldTime, newTime, oldEndTime, newEndTime, deadline, createdAt;
    }
    @Data public static class Response {
        private Long id, schoolId, changeId, postId, userId;
        private String state;
    }
    @Data public static class Notice {
        private Long id, schoolId, userId, refId;
        private String kind, title, message, state;
        private LocalDateTime createdAt;
    }
    @Data public static class Audit {
        private Long id, actorId, refId;
        private String kind, reason, beforeValue, afterValue;
        private LocalDateTime createdAt;
    }
    @Data public static class Participation {
        private Long id, authorId;
        private String type, title, locationText, status, state;
        private LocalDateTime activityTime, activityEndTime;
    }
}
