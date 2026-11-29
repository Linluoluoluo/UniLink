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
        private String locationName;
        private BigDecimal lng;
        private BigDecimal lat;
        private LocalDateTime capsuleVisibleAt;
        private String tags;
        private LocalDateTime expiresAt;
        private Boolean allowStudent;
        private String images;
        private String anonymousNickname;
        private Integer hugCount;
        private String topic;
        private Integer likeCount;
        private Integer commentCount;
        private LocalDateTime lastCommentedAt;
    }

    @Data
    public static class Profile {
        private Long id;
        private Long schoolId;
        private String nickname;
        private String identity;
        private String authStatus;
    }

    @Data
    public static class Member {
        private Long userId;
        private String nickname;
    }
}
