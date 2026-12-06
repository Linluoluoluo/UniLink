-- 智能成局：选择候选组改为只锁定该组里的意向 / 帖子，同一用户可以为不同意向各选一个组。
-- 原唯一键 (school_id, user_id) 让用户选了一个组后其他意向全部无法再选，改为按 (用户, 候选组) 唯一。
ALTER TABLE buddy_match_commitment
    DROP INDEX uk_match_commitment_user,
    ADD UNIQUE KEY uk_match_commitment_user_group (school_id, user_id, group_id);
