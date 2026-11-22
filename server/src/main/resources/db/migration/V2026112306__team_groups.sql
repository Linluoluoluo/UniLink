ALTER TABLE chat_group ADD COLUMN source_team_id BIGINT NULL;
ALTER TABLE chat_group ADD UNIQUE KEY uk_group_team (school_id,source_team_id);
