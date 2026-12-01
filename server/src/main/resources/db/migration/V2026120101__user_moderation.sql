-- 管理员对成员的禁言与封号：到期时间为空或已过期即视为未处罚；永久处罚记为 9999-12-31。
ALTER TABLE unilink_user
    ADD COLUMN banned_until DATETIME NULL COMMENT '封号到期时间（北京时间）',
    ADD COLUMN muted_until DATETIME NULL COMMENT '禁言到期时间（北京时间）',
    ADD COLUMN moderation_note VARCHAR(200) NULL COMMENT '最近一次禁言或封号的原因';
