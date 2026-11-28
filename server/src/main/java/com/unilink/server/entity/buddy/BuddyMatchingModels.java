package com.unilink.server.entity.buddy;

import com.baomidou.mybatisplus.annotation.TableName;
import com.unilink.server.entity.BaseEntity;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

public final class BuddyMatchingModels {
    private BuddyMatchingModels() { }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @TableName("buddy_intent")
    public static class Intent extends BaseEntity {
        private Long schoolId;
        private Long ownerId;
        private String activityCategory;
        private String activityProject;
        private String timeWindows;
        private Integer minimumPeople;
        private Integer maximumPeople;
        private LocalDateTime matchingDeadline;
        private Boolean organizerWillingness;
        private String keywords;
        private String status;
        private Long committedGroupId;
        private Integer version;
    }

    @Data
    public static class CandidateGroup {
        private Long id;
        private Long schoolId;
        private String activityCategory;
        private String activityProject;
        private LocalDateTime suggestedStart;
        private LocalDateTime suggestedEnd;
        private Integer minimumPeople;
        private Integer maximumPeople;
        private BigDecimal score;
        private BigDecimal timeScore;
        private String status;
        private Integer version;
        private String policyName;
        private String activeSignature;
        private LocalDateTime expiresAt;
        private LocalDateTime formalizedAt;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    public static class CandidateMember {
        private Long userId;
        private String nickname;
        private String entityType;
        private Long entityId;
        private String title;
        private String activityProject;
        private String keywords;
        private String decision;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    public static class CandidateAdminRow extends CandidateGroup {
        private Integer memberCount;
        private Integer acceptedCount;
    }
}
