ALTER TABLE team ADD COLUMN weekly_hours INT NULL;
ALTER TABLE team ADD COLUMN duration_weeks INT NULL;
ALTER TABLE team ADD COLUMN recruit_deadline DATETIME NULL;
ALTER TABLE team_gap ADD COLUMN reserved INT NOT NULL DEFAULT 0;
ALTER TABLE team_application ADD COLUMN gap_id BIGINT NULL;
ALTER TABLE team_application ADD COLUMN availability VARCHAR(200) NULL;
ALTER TABLE team_application ADD COLUMN portfolio_url VARCHAR(500) NULL;
ALTER TABLE team_application ADD COLUMN confirm_deadline DATETIME NULL;
ALTER TABLE team_application ADD COLUMN close_reason VARCHAR(40) NULL;
-- 历史申请不猜测意向岗位，等待申请者重新选择。
UPDATE team_application SET status='closed',close_reason='requires_role' WHERE status='pending';
