CREATE TABLE school (
    id           BIGINT       NOT NULL PRIMARY KEY,
    name         VARCHAR(64)  NOT NULL,
    email_domain VARCHAR(64)  NOT NULL,
    created_at   DATETIME     NOT NULL,
    updated_at   DATETIME     NOT NULL,
    UNIQUE KEY uk_school_email_domain (email_domain)
);

CREATE TABLE unilink_user (
    id             BIGINT        NOT NULL PRIMARY KEY,
    school_id      BIGINT        NULL,
    email         VARCHAR(128)  NOT NULL,
    verified_email VARCHAR(128) NULL,
    nickname      VARCHAR(32)   NOT NULL,
    real_name     VARCHAR(32)   NOT NULL,
    identity      VARCHAR(16)   NOT NULL DEFAULT 'student',
    auth_status   VARCHAR(16)   NOT NULL DEFAULT 'none',
    auth_type     VARCHAR(16)   NULL,
    role          VARCHAR(16)   NOT NULL DEFAULT 'user',
    college       VARCHAR(64)   NULL,
    academy       VARCHAR(64)   NULL,
    major         VARCHAR(64)   NULL,
    created_at    DATETIME      NOT NULL,
    updated_at    DATETIME      NOT NULL,
    UNIQUE KEY uk_user_email (email),
    KEY idx_user_school (school_id)
);

CREATE TABLE verification_code (
    id         BIGINT       NOT NULL PRIMARY KEY,
    email      VARCHAR(128) NOT NULL,
    scene      VARCHAR(16)  NOT NULL,
    code       VARCHAR(8)   NOT NULL,
    expires_at DATETIME     NOT NULL,
    used       TINYINT      NOT NULL DEFAULT 0,
    created_at DATETIME     NOT NULL,
    updated_at DATETIME     NOT NULL,
    KEY idx_vcode_email_scene (email, scene)
);

CREATE TABLE verification_record (
    id          BIGINT       NOT NULL PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    type        VARCHAR(16)  NOT NULL,
    status      VARCHAR(16)  NOT NULL,
    content     MEDIUMTEXT   NULL,
    school_id   BIGINT       NULL,
    reviewer_id BIGINT       NULL,
    created_at  DATETIME     NOT NULL,
    updated_at  DATETIME     NOT NULL,
    KEY idx_vrecord_user (user_id),
    KEY idx_vrecord_status (status)
);

INSERT INTO school (id, name, email_domain, created_at, updated_at) VALUES
(1, 'A大学', 'a.edu.cn', '2026-10-02 00:00:00', '2026-10-02 00:00:00'),
(2, 'B大学', 'b.edu.cn', '2026-10-02 00:00:00', '2026-10-02 00:00:00');

INSERT INTO unilink_user (id, school_id, email, nickname, real_name, identity, auth_status, auth_type, role, created_at, updated_at) VALUES
(100, NULL, 'admin@unilink.local', '管理员', '管理员', 'student', 'approved', 'email', 'admin', '2026-10-02 00:00:00', '2026-10-02 00:00:00');
