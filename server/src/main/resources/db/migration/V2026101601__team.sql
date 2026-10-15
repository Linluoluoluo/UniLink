-- 功能 4：组队科研竞赛。
-- SkillTag（预置 + 自定义）、Competition（数模/挑战杯/互联网+/自定义）、
-- Team / TeamMember / TeamGap / team_application（申请技能卡片 + 队长审批）。
-- 说明：功能 4 数据模型为独立表（Team/TeamMember/TeamGap），不占用统一帖子表
-- （AGENTS.md §5 的帖子表清单为地图/搭子/组队回校/树洞）。

CREATE TABLE skill_tag (
    id         BIGINT      NOT NULL PRIMARY KEY,
    school_id  BIGINT      NOT NULL,
    name       VARCHAR(32) NOT NULL,
    preset     BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at DATETIME    NOT NULL,
    updated_at DATETIME    NOT NULL,
    UNIQUE KEY uk_skill_school_name (school_id, name)
) ENGINE=InnoDB;

-- UserProfile 扩展：技能标签 / 每周可投入时长 / 目标赛事（个人维度，离开队伍也保留）
CREATE TABLE team_profile (
    user_id      BIGINT      NOT NULL PRIMARY KEY,
    school_id    BIGINT      NOT NULL,
    skill_tags   JSON        NULL,
    weekly_hours INT         NULL,
    target_event VARCHAR(64) NULL,
    created_at   DATETIME    NOT NULL,
    updated_at   DATETIME    NOT NULL,
    KEY idx_team_profile_school (school_id)
) ENGINE=InnoDB;

-- 预置学校级技能标签（固定 id 段 88xxxx，避免与雪花 id 冲突）
INSERT INTO skill_tag (id, school_id, name, preset, created_at, updated_at)
SELECT 88000000 + s.id * 100 + t.seq, s.id, t.name, TRUE, NOW(), NOW()
FROM school s
CROSS JOIN (
    SELECT 0 seq, '数学建模' name
    UNION ALL SELECT 1, 'Python' UNION ALL SELECT 2, 'Java'
    UNION ALL SELECT 3, '论文写作' UNION ALL SELECT 4, '数据分析'
    UNION ALL SELECT 5, '前端开发' UNION ALL SELECT 6, '后端开发'
    UNION ALL SELECT 7, 'PPT/Demo' UNION ALL SELECT 8, '算法竞赛'
    UNION ALL SELECT 9, '演讲答辩'
) t;

CREATE TABLE competition (
    id          BIGINT       NOT NULL PRIMARY KEY,
    school_id   BIGINT       NOT NULL,
    name        VARCHAR(64)  NOT NULL,
    custom      BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  DATETIME     NOT NULL,
    updated_at  DATETIME     NOT NULL,
    UNIQUE KEY uk_comp_school_name (school_id, name)
) ENGINE=InnoDB;

-- 预置赛事（固定 id 段 86xxxx）
INSERT INTO competition (id, school_id, name, custom, created_at, updated_at)
SELECT 86000000 + s.id * 10 + c.seq, s.id, c.name, FALSE, NOW(), NOW()
FROM school s
CROSS JOIN (
    SELECT 0 seq, '数学建模竞赛' name
    UNION ALL SELECT 1, '挑战杯' UNION ALL SELECT 2, '互联网+'
    UNION ALL SELECT 3, '程序设计竞赛' UNION ALL SELECT 4, '创新创业训练'
) c;

CREATE TABLE team (
    id                BIGINT       NOT NULL PRIMARY KEY,
    school_id         BIGINT       NOT NULL,
    owner_id          BIGINT       NOT NULL,
    competition_id    BIGINT       NOT NULL,
    name              VARCHAR(64)  NOT NULL,
    intro             VARCHAR(500) NULL,
    status            VARCHAR(16)  NOT NULL DEFAULT 'recruiting',
    hidden            BOOLEAN      NOT NULL DEFAULT FALSE,
    moderation_reason VARCHAR(200) NULL,
    created_at        DATETIME     NOT NULL,
    updated_at        DATETIME     NOT NULL,
    KEY idx_team_school_comp (school_id, competition_id, status),
    KEY idx_team_owner (school_id, owner_id)
) ENGINE=InnoDB;

-- gap_id：该成员补上的缺口（回补用；队长为 NULL）
CREATE TABLE team_member (
    id         BIGINT      NOT NULL PRIMARY KEY,
    school_id  BIGINT      NOT NULL,
    team_id    BIGINT      NOT NULL,
    user_id    BIGINT      NOT NULL,
    owner      BOOLEAN     NOT NULL DEFAULT FALSE,
    gap_id     BIGINT      NULL,
    created_at DATETIME    NOT NULL,
    updated_at DATETIME    NOT NULL,
    UNIQUE KEY uk_team_member (team_id, user_id),
    KEY idx_team_member_user (school_id, user_id, team_id)
) ENGINE=InnoDB;

-- 结构化缺口："缺一个会建模的"
CREATE TABLE team_gap (
    id           BIGINT       NOT NULL PRIMARY KEY,
    school_id    BIGINT       NOT NULL,
    team_id      BIGINT       NOT NULL,
    skill_tag_id BIGINT       NOT NULL,
    count        INT          NOT NULL DEFAULT 1,
    filled       INT          NOT NULL DEFAULT 0,
    note         VARCHAR(200) NULL,
    created_at   DATETIME     NOT NULL,
    updated_at   DATETIME     NOT NULL,
    KEY idx_gap_team (school_id, team_id)
) ENGINE=InnoDB;

-- 申请：以技能卡片展示，队长审批通过即入队并补缺口
CREATE TABLE team_application (
    id         BIGINT       NOT NULL PRIMARY KEY,
    school_id  BIGINT       NOT NULL,
    team_id    BIGINT       NOT NULL,
    user_id    BIGINT       NOT NULL,
    skill_tags JSON         NULL,
    statement  VARCHAR(300) NULL,
    status     VARCHAR(16)  NOT NULL DEFAULT 'pending',
    decided_by BIGINT       NULL,
    created_at DATETIME     NOT NULL,
    updated_at DATETIME     NOT NULL,
    UNIQUE KEY uk_application_team_user (team_id, user_id),
    KEY idx_application_team (school_id, team_id, status)
) ENGINE=InnoDB;
