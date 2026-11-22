ALTER TABLE post ADD COLUMN activity_end_time DATETIME NULL;
ALTER TABLE post ADD COLUMN activity_version INT NOT NULL DEFAULT 0;
UPDATE post SET activity_end_time=DATE_ADD(activity_time, INTERVAL 2 HOUR) WHERE type IN ('buddy','reunion');
UPDATE post SET status='recruiting' WHERE type IN ('buddy','reunion') AND status='full';
ALTER TABLE post_member ADD COLUMN state VARCHAR(16) NOT NULL DEFAULT 'joined';
ALTER TABLE post_member ADD COLUMN exit_reason VARCHAR(40) NULL;

CREATE TABLE activity_change (
 id BIGINT PRIMARY KEY, school_id BIGINT NOT NULL, post_id BIGINT NOT NULL,
 version INT NOT NULL, kind VARCHAR(16) NOT NULL, target_user_id BIGINT NULL,
 old_time DATETIME NOT NULL, new_time DATETIME NOT NULL,
 old_end_time DATETIME NULL, new_end_time DATETIME NULL,
 old_location VARCHAR(120) NOT NULL, new_location VARCHAR(120) NOT NULL,
 deadline DATETIME NOT NULL, state VARCHAR(16) NOT NULL DEFAULT 'pending',
 created_by BIGINT NOT NULL, created_at DATETIME NOT NULL,
 KEY idx_change_school_post (school_id,post_id,state)
) ENGINE=InnoDB;
CREATE TABLE activity_response (
 id BIGINT PRIMARY KEY, school_id BIGINT NOT NULL, change_id BIGINT NOT NULL,
 post_id BIGINT NOT NULL, user_id BIGINT NOT NULL, state VARCHAR(16) NOT NULL DEFAULT 'pending',
 updated_at DATETIME NOT NULL, UNIQUE KEY uk_response (change_id,user_id),
 KEY idx_response_user (school_id,user_id,state)
) ENGINE=InnoDB;
CREATE TABLE workflow_notice (
 id BIGINT PRIMARY KEY, school_id BIGINT NOT NULL, user_id BIGINT NOT NULL,
 kind VARCHAR(24) NOT NULL, ref_id BIGINT NOT NULL, title VARCHAR(120) NOT NULL,
 message VARCHAR(500) NOT NULL, state VARCHAR(16) NOT NULL DEFAULT 'pending',
 created_at DATETIME NOT NULL, updated_at DATETIME NOT NULL,
 UNIQUE KEY uk_notice_ref (school_id,user_id,kind,ref_id),
 KEY idx_notice_user (school_id,user_id,state,created_at)
) ENGINE=InnoDB;
CREATE TABLE workflow_audit (
 id BIGINT PRIMARY KEY, school_id BIGINT NOT NULL, actor_id BIGINT NOT NULL,
 kind VARCHAR(32) NOT NULL, ref_id BIGINT NOT NULL, reason VARCHAR(500) NOT NULL,
 before_value VARCHAR(1000) NULL, after_value VARCHAR(1000) NULL, created_at DATETIME NOT NULL,
 KEY idx_audit_school (school_id,kind,ref_id,created_at)
) ENGINE=InnoDB;
