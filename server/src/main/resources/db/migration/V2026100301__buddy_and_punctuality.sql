-- Row locks and rollback are required even when the local MySQL default engine is MyISAM.
ALTER TABLE unilink_user ENGINE=InnoDB;

ALTER TABLE unilink_user
    ADD COLUMN success_count INT NOT NULL DEFAULT 0,
    ADD COLUMN no_show_count INT NOT NULL DEFAULT 0,
    ADD COLUMN exempt_used BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN exempt_month CHAR(7) NULL;

CREATE TABLE post (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    author_id BIGINT NOT NULL,
    type VARCHAR(16) NOT NULL,
    title VARCHAR(80) NOT NULL,
    content TEXT NULL,
    category VARCHAR(16) NULL,
    activity_time DATETIME NULL,
    location_text VARCHAR(120) NULL,
    capacity INT NULL,
    joined_count INT NOT NULL DEFAULT 0,
    threshold VARCHAR(16) NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'recruiting',
    hidden BOOLEAN NOT NULL DEFAULT FALSE,
    moderation_reason VARCHAR(200) NULL,
    location_name VARCHAR(120) NULL,
    lng DECIMAL(10,7) NULL,
    lat DECIMAL(10,7) NULL,
    visibility_mode VARCHAR(16) NOT NULL DEFAULT 'normal',
    capsule_visible_at DATETIME NULL,
    tags JSON NULL,
    expires_at DATETIME NULL,
    allow_student BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    KEY idx_post_school_type_time (school_id, type, hidden, activity_time),
    KEY idx_post_school_author (school_id, author_id),
    KEY idx_post_expiration (school_id, status, expires_at)
) ENGINE=InnoDB;

CREATE TABLE post_member (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    post_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    UNIQUE KEY uk_member_post_user (post_id, user_id),
    KEY idx_member_school_user (school_id, user_id, post_id)
) ENGINE=InnoDB;

CREATE TABLE punctuality_vote (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    post_id BIGINT NOT NULL,
    target_id BIGINT NOT NULL,
    marker_id BIGINT NOT NULL,
    result VARCHAR(16) NOT NULL,
    created_at DATETIME NOT NULL,
    UNIQUE KEY uk_vote_post_target_marker (post_id, target_id, marker_id),
    KEY idx_vote_school_post (school_id, post_id, target_id)
) ENGINE=InnoDB;

CREATE TABLE punctuality_record (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    post_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    result VARCHAR(16) NOT NULL DEFAULT 'pending',
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    UNIQUE KEY uk_record_post_user (post_id, user_id),
    KEY idx_record_school_user (school_id, user_id, created_at)
) ENGINE=InnoDB;

CREATE TABLE punctuality_notice (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    post_id BIGINT NOT NULL,
    message VARCHAR(200) NOT NULL,
    read_at DATETIME NULL,
    created_at DATETIME NOT NULL,
    KEY idx_notice_school_user (school_id, user_id, read_at)
) ENGINE=InnoDB;
