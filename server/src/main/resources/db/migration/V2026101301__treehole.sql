-- 功能 9（树洞）：匿名昵称、抱抱计数、抱抱记录、举报队列
ALTER TABLE post ADD COLUMN anonymous_nickname VARCHAR(64) NULL;
ALTER TABLE post ADD COLUMN hug_count INT NOT NULL DEFAULT 0;

CREATE TABLE treehole_hug (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    post_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    UNIQUE KEY uk_hug_post_user (post_id, user_id),
    KEY idx_hug_school_user_post (school_id, user_id, post_id)
) ENGINE=InnoDB;

CREATE TABLE post_report (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    post_id BIGINT NOT NULL,
    reporter_id BIGINT NOT NULL,
    reason VARCHAR(200) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'pending',
    action VARCHAR(16) NULL,
    note VARCHAR(200) NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    KEY idx_report_school_status (school_id, status, created_at),
    KEY idx_report_post_reporter (post_id, reporter_id)
) ENGINE=InnoDB;
