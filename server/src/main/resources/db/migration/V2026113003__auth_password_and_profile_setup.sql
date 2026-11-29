-- 账号密码登录、头像、年级与首次资料引导标记
ALTER TABLE unilink_user
    ADD COLUMN avatar MEDIUMTEXT NULL,
    ADD COLUMN password_hash VARCHAR(255) NULL,
    ADD COLUMN profile_initialized TINYINT(1) NOT NULL DEFAULT 1,
    ADD COLUMN grade VARCHAR(32) NULL;
