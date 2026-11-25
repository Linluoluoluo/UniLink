package com.unilink.server.entity.buddy;

import com.baomidou.mybatisplus.annotation.TableName;
import com.unilink.server.entity.BaseEntity;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

public final class BuddyModels {
    private BuddyModels() { }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @TableName("post")
    public static class Post extends BaseEntity {
        private Long schoolId;
        private Long authorId;
        private String type;
        private String title;
        private String content;
        private String category;
        private LocalDateTime activityTime;
        private LocalDateTime activityEndTime;
        private Integer activityVersion;
        private String locationText;
        private Integer capacity;
        private Integer joinedCount;
        private String threshold;
        private String activityProject;
        private Integer minimumPeople;
        private Boolean smartRecruitment;
        private LocalDateTime matchingDeadline;
        private Boolean organizerWillingness;
        private String matchKeywords;
        private String status;
        private Boolean hidden;
        private String moderationReason;
        private String visibilityMode;
        // 功能 1（地图帖/时间胶囊）与组队回校字段，仅新增
        private String locationName;
        private BigDecimal lng;
        private BigDecimal lat;
        private LocalDateTime capsuleVisibleAt;
        private String tags;
        private LocalDateTime expiresAt;
        private Boolean allowStudent;
        private String images;
        // 功能 9（树洞）字段，仅新增
        private String anonymousNickname;
        private Integer hugCount;
    }

    @Data
    public static class Profile {
        private Long id;
        private Long schoolId;
        private String nickname;
        private String identity;
        private String authStatus;
        private Integer successCount;
        private Integer noShowCount;
        private Boolean exemptUsed;
        private String exemptMonth;
    }

    @Data
    public static class Member {
        private Long userId;
        private String nickname;
    }

    @Data
    public static class Vote {
        private Long targetId;
        private Long markerId;
        private String result;
    }

    @Data
    public static class Outcome {
        private Long id;
        private Long schoolId;
        private Long postId;
        private Long userId;
        private String result;
        private String nickname;
        private String title;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    public static class Notice {
        private Long id;
        private String message;
        private LocalDateTime createdAt;
    }

    @Data
    public static class AuditVote {
        private Long targetId;
        private String targetNickname;
        private Long markerId;
        private String markerNickname;
        private String result;
        private LocalDateTime createdAt;
    }
}
