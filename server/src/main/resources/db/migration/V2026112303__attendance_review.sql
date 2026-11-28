ALTER TABLE punctuality_record ADD COLUMN verification_state VARCHAR(16) NOT NULL DEFAULT 'pending';
UPDATE punctuality_record SET verification_state='confirmed' WHERE result IN ('attended','no_show','exempt');
CREATE TABLE attendance_report (
 id BIGINT PRIMARY KEY, school_id BIGINT NOT NULL, post_id BIGINT NOT NULL,
 target_id BIGINT NOT NULL, reporter_id BIGINT NOT NULL, kind VARCHAR(16) NOT NULL,
 proposed_result VARCHAR(16) NOT NULL, explanation VARCHAR(500) NOT NULL,
 evidence_url VARCHAR(500) NULL, reply VARCHAR(500) NULL, state VARCHAR(16) NOT NULL DEFAULT 'pending',
 resolved_by BIGINT NULL, resolution VARCHAR(16) NULL, reason VARCHAR(500) NULL,
 created_at DATETIME NOT NULL, updated_at DATETIME NOT NULL,
 KEY idx_report_review (school_id,state,created_at), KEY idx_report_member (school_id,post_id,target_id)
) ENGINE=InnoDB;
