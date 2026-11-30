-- 功能精简：去掉群聊 / 好友 / 破冰卡 / 地图 / 回校局与校友 / 校园资讯，只保留私聊。
-- 旧功能的数据表保留不删（无代码再读写），需要时可人工清理，避免误删数据。

-- 1) 私聊未读：每个会话分别记录两侧已读到的最后一条消息 id。
ALTER TABLE conversation
    ADD COLUMN low_read_id BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN high_read_id BIGINT NOT NULL DEFAULT 0;

-- 已有消息视为已读，避免上线后突然出现大量历史未读。
UPDATE conversation c
SET c.low_read_id = COALESCE((SELECT MAX(m.id) FROM chat_message m
                              WHERE m.school_id = c.school_id AND m.conversation_id = c.id), 0),
    c.high_read_id = COALESCE((SELECT MAX(m.id) FROM chat_message m
                               WHERE m.school_id = c.school_id AND m.conversation_id = c.id), 0);

-- 2) 私聊图片：图片文件存服务器磁盘，消息只记录文件名（content 存「[图片]」作为预览文案）。
ALTER TABLE chat_message ADD COLUMN image_url VARCHAR(80) NULL;

-- 3) 校友身份随回校局一起下线，已标记的校友恢复为学生，避免被挡在所有功能之外。
UPDATE unilink_user SET identity = 'student', updated_at = NOW() WHERE identity = 'alumni';

-- 4) 组队区分「竞赛 / 科研」，并预置科研方向（固定 id 段：86000000 + 学校 id * 10 + 5..7）。
ALTER TABLE competition ADD COLUMN category VARCHAR(16) NOT NULL DEFAULT 'competition';

UPDATE competition SET category = 'research', updated_at = NOW() WHERE name = '创新创业训练';

INSERT IGNORE INTO competition (id, school_id, name, custom, category, created_at, updated_at)
SELECT 86000000 + s.id * 10 + r.seq, s.id, r.name, FALSE, 'research', NOW(), NOW()
FROM school s
CROSS JOIN (
    SELECT 5 AS seq, '导师科研课题' AS name
    UNION ALL SELECT 6, '实验室项目'
    UNION ALL SELECT 7, '学术论文合作'
) r;

-- 5) 历史遗留：队长审完全部岗位申请后「有新的岗位申请」待办未被关闭，一次性补正。
UPDATE workflow_notice n
SET n.state = 'done', n.updated_at = NOW()
WHERE n.kind = 'application' AND n.state = 'pending'
  AND NOT EXISTS (SELECT 1 FROM team_application a
                  WHERE a.school_id = n.school_id AND a.team_id = n.ref_id AND a.status = 'pending');
