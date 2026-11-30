-- UniLink 课堂演示：智能成局（算法匹配）展示数据。仅用于本地开发库，不通过 Flyway 自动执行。
-- 依赖：已执行 seed-buddy-demo.sql（演示用户 7300000000000000001..16 位于学校 1）。
-- 可重复运行：重置下列演示意向，并清掉林夏彩排时发布的意向及相关候选组，候选组会在下次打开「智能成局」时由策略重新生成。
-- 内容：其他演示同学在「期末复习 / 食堂约饭 / 跑步 / 桌游」上的活跃匹配意向，时间段互相重叠、关键词相近。
-- 录制时林夏现场发布意向即可立刻看到候选组，例如：
--   学习自习 · 期末复习 · 明天 19:00–22:00 · 2–5 人 · 关键词「安静复习」「互相答疑」
-- 用法：Get-Content server/scripts/seed-matching-demo.sql | mysql -uroot -p --default-character-set=utf8mb4 unilink_leo

SET NAMES utf8mb4;
SET @school_id := 1;
SET @lin := 7300000000000000001;
SET @intent_min := 7340000000000000001;
SET @intent_max := 7340000000000000099;
SET @d1 := DATE_ADD(CURDATE(), INTERVAL 1 DAY);
SET @d2 := DATE_ADD(CURDATE(), INTERVAL 2 DAY);
SET @d3 := DATE_ADD(CURDATE(), INTERVAL 3 DAY);

-- ===== 清理：本脚本的演示意向、林夏彩排时发布的意向，以及涉及它们或林夏的候选组 =====
DROP TEMPORARY TABLE IF EXISTS demo_matching_group_ids;
CREATE TEMPORARY TABLE demo_matching_group_ids (id BIGINT PRIMARY KEY)
SELECT DISTINCT group_id AS id
FROM buddy_candidate_entity
WHERE school_id=@school_id
  AND (owner_id=@lin OR entity_id BETWEEN @intent_min AND @intent_max);

DELETE FROM buddy_candidate_choice WHERE group_id IN (SELECT id FROM demo_matching_group_ids);
DELETE FROM buddy_match_commitment WHERE group_id IN (SELECT id FROM demo_matching_group_ids);
DELETE FROM buddy_policy_audit WHERE group_id IN (SELECT id FROM demo_matching_group_ids);
DELETE FROM buddy_candidate_entity WHERE group_id IN (SELECT id FROM demo_matching_group_ids);
DELETE FROM buddy_candidate_group WHERE id IN (SELECT id FROM demo_matching_group_ids);
DROP TEMPORARY TABLE demo_matching_group_ids;

DELETE FROM buddy_intent WHERE school_id=@school_id AND owner_id=@lin;

-- ===== 活跃匹配意向 =====
INSERT INTO buddy_intent (
    id, school_id, owner_id, activity_category, activity_project, time_windows,
    minimum_people, maximum_people, matching_deadline, organizer_willingness,
    keywords, status, committed_group_id, version, created_at, updated_at
)
SELECT d.id, @school_id, d.owner_id, d.category, d.project,
       JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(d.window_start, '%Y-%m-%dT%H:%i:%s'), DATE_FORMAT(d.window_end, '%Y-%m-%dT%H:%i:%s'))),
       d.min_people, d.max_people, d.deadline, d.willing, d.keywords, 'active', NULL, 1,
       DATE_SUB(NOW(), INTERVAL d.age_minutes MINUTE), NOW()
FROM (
    -- 学习自习 · 期末复习（明天晚上）：叶青、程澈、夏语、白榆
    SELECT 7340000000000000001 AS id, 7300000000000000010 AS owner_id, 'study' AS category, '期末复习' AS project,
           TIMESTAMP(@d1, '18:30:00') AS window_start, TIMESTAMP(@d1, '21:30:00') AS window_end,
           2 AS min_people, 5 AS max_people, TIMESTAMP(@d1, '17:00:00') AS deadline, TRUE AS willing,
           JSON_ARRAY('安静复习', '互相答疑', '番茄钟') AS keywords, 300 AS age_minutes
    UNION ALL SELECT 7340000000000000002, 7300000000000000011, 'study', '期末复习',
           TIMESTAMP(@d1, '19:00:00'), TIMESTAMP(@d1, '22:00:00'), 2, 4, TIMESTAMP(@d1, '17:00:00'), FALSE,
           JSON_ARRAY('刷题', '互相答疑', '冲刺'), 280
    UNION ALL SELECT 7340000000000000003, 7300000000000000012, 'study', '期末复习',
           TIMESTAMP(@d1, '19:30:00'), TIMESTAMP(@d1, '22:30:00'), 2, 5, TIMESTAMP(@d1, '17:00:00'), FALSE,
           JSON_ARRAY('安静复习', '番茄钟'), 260
    UNION ALL SELECT 7340000000000000004, 7300000000000000015, 'study', '期末复习',
           TIMESTAMP(@d1, '20:00:00'), TIMESTAMP(@d1, '22:00:00'), 2, 5, TIMESTAMP(@d1, '17:00:00'), TRUE,
           JSON_ARRAY('资料共享', '互相答疑'), 240
    -- 吃饭 · 食堂约饭（后天傍晚）：顾安、江野、温然
    UNION ALL SELECT 7340000000000000011, 7300000000000000007, 'meal', '食堂约饭',
           TIMESTAMP(@d2, '17:30:00'), TIMESTAMP(@d2, '19:00:00'), 2, 4, TIMESTAMP(@d2, '15:00:00'), TRUE,
           JSON_ARRAY('聊天', '轻松交流'), 220
    UNION ALL SELECT 7340000000000000012, 7300000000000000009, 'meal', '食堂约饭',
           TIMESTAMP(@d2, '18:00:00'), TIMESTAMP(@d2, '19:30:00'), 2, 4, TIMESTAMP(@d2, '15:00:00'), FALSE,
           JSON_ARRAY('快速用餐', '聊天'), 200
    UNION ALL SELECT 7340000000000000013, 7300000000000000014, 'meal', '食堂约饭',
           TIMESTAMP(@d2, '18:00:00'), TIMESTAMP(@d2, '20:00:00'), 2, 5, TIMESTAMP(@d2, '15:00:00'), FALSE,
           JSON_ARRAY('小范围', '轻松交流', '尝鲜'), 180
    -- 运动 · 跑步（明天夜跑）：陆川、宋遥
    UNION ALL SELECT 7340000000000000021, 7300000000000000013, 'sport', '跑步',
           TIMESTAMP(@d1, '20:30:00'), TIMESTAMP(@d1, '22:00:00'), 2, 6, TIMESTAMP(@d1, '18:00:00'), TRUE,
           JSON_ARRAY('轻松', '规律训练'), 160
    UNION ALL SELECT 7340000000000000022, 7300000000000000016, 'sport', '跑步',
           TIMESTAMP(@d1, '21:00:00'), TIMESTAMP(@d1, '22:30:00'), 2, 6, TIMESTAMP(@d1, '18:00:00'), FALSE,
           JSON_ARRAY('规律训练', '互相指导'), 140
    -- 休闲娱乐 · 桌游（大后天下午）：江野、白榆
    UNION ALL SELECT 7340000000000000031, 7300000000000000009, 'leisure', '桌游',
           TIMESTAMP(@d3, '14:00:00'), TIMESTAMP(@d3, '17:00:00'), 3, 6, TIMESTAMP(@d3, '11:00:00'), TRUE,
           JSON_ARRAY('新手友好', '轻松聊天'), 120
    UNION ALL SELECT 7340000000000000032, 7300000000000000015, 'leisure', '桌游',
           TIMESTAMP(@d3, '14:30:00'), TIMESTAMP(@d3, '17:30:00'), 3, 6, TIMESTAMP(@d3, '11:00:00'), FALSE,
           JSON_ARRAY('新手友好', '小范围'), 100
) d
ON DUPLICATE KEY UPDATE
    school_id=VALUES(school_id), owner_id=VALUES(owner_id), activity_category=VALUES(activity_category),
    activity_project=VALUES(activity_project), time_windows=VALUES(time_windows),
    minimum_people=VALUES(minimum_people), maximum_people=VALUES(maximum_people),
    matching_deadline=VALUES(matching_deadline), organizer_willingness=VALUES(organizer_willingness),
    keywords=VALUES(keywords), status='active', committed_group_id=NULL, version=version+1,
    created_at=VALUES(created_at), updated_at=NOW();

SELECT activity_project, COUNT(*) AS active_intents
FROM buddy_intent
WHERE id BETWEEN @intent_min AND @intent_max AND status='active'
GROUP BY activity_project;
