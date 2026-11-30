package com.unilink.server.entity.team;

import com.baomidou.mybatisplus.annotation.TableName;
import com.unilink.server.entity.BaseEntity;
import java.time.LocalDateTime;
import lombok.Data;
import lombok.EqualsAndHashCode;

public final class TeamModels {
    private TeamModels() { }

    /** 用户个人资料扩展（表 team_profile），主键即 user_id，不继承 BaseEntity。 */
    @Data
    public static class Profile {
        private Long userId;
        private Long schoolId;
        private String skillTags;
        private Integer weeklyHours;
        private String targetEvent;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
    }

    @Data
    @EqualsAndHashCode(callSuper = true)
    @TableName("team")
    public static class Team extends BaseEntity {
        private Long schoolId;
        private Long ownerId;
        private Long competitionId;
        private String name;
        private String intro;
        private String status;
        private Boolean hidden;
        private String moderationReason;
        private Integer weeklyHours, durationWeeks;
        private LocalDateTime recruitDeadline;
    }

    @Data
    public static class Competition {
        private Long id;
        private Long schoolId;
        private String name;
        private Boolean custom;
        /** competition（竞赛）/ research（科研项目） */
        private String category;
    }

    @Data
    public static class SkillTag {
        private Long id;
        private Long schoolId;
        private String name;
        private Boolean preset;
    }

    @Data
    public static class Member {
        private Long id;
        private Long schoolId;
        private Long teamId;
        private Long userId;
        private Boolean owner;
        private Long gapId;
        private String nickname;
    }

    @Data
    public static class Gap {
        private Long id;
        private Long schoolId;
        private Long teamId;
        private Long skillTagId;
        private String tagName;
        private Integer count;
        private Integer filled;
        private Integer reserved;
        private String note;
    }

    @Data
    public static class Application {
        private Long id;
        private Long schoolId;
        private Long teamId;
        private Long userId;
        private String nickname;
        private String skillTags;
        private String statement;
        private String status;
        private Long decidedBy;
        private Long gapId;
        private String availability, portfolioUrl, closeReason;
        private LocalDateTime confirmDeadline;
        private LocalDateTime createdAt;
    }

    /** 队伍行（含聚合字段），供列表查询。 */
    @Data
    public static class TeamRow {
        private Long id;
        private Long schoolId;
        private Long ownerId;
        private Long competitionId;
        private String competitionName;
        private String competitionCategory;
        private String name;
        private String intro;
        private String status;
        private Boolean hidden;
        private String moderationReason;
        private Integer weeklyHours, durationWeeks;
        private LocalDateTime recruitDeadline;
        private Integer memberCount;
        private Integer openSlots;
        private LocalDateTime createdAt;
    }

    /** 反向匹配行：「这 N 个队缺你」。 */
    @Data
    public static class Candidate {
        private Long teamId;
        private String teamName;
        private String competitionName;
        private String category;
        private Integer matches;
        private String missingTags;
    }

    @Data
    public static class RecruitmentSlot {
        private Long teamId, ownerId, gapId;
        private String teamName, competitionName, category, tagName;
        private Integer weeklyHours, durationWeeks, seats, filled, reserved;
        private LocalDateTime createdAt, recruitDeadline;
    }
}
