ALTER TABLE activity_change ADD COLUMN reason VARCHAR(300) NULL;

DELETE FROM workflow_notice WHERE kind IN ('report', 'attendance-result');

DROP TABLE IF EXISTS attendance_report;
DROP TABLE IF EXISTS punctuality_notice;
DROP TABLE IF EXISTS punctuality_vote;
DROP TABLE IF EXISTS punctuality_record;

ALTER TABLE unilink_user
    DROP COLUMN success_count,
    DROP COLUMN no_show_count,
    DROP COLUMN exempt_used,
    DROP COLUMN exempt_month;
