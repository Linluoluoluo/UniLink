-- 课堂演示前 5 分钟执行：生成两场以「当前时间」为基准的搭子局，用于演示两小时退局保护。
--   A. 「演示·90 分钟后开打的羽毛球」：开场前 ≤ 2 小时 → 陈屿退出需填理由，林夏确认后才释放名额
--   B. 「演示·明天的图书馆自习」：开场前 > 2 小时 → 周宁可直接无责退出
-- 发起人均为林夏（demo.buddy.01）。可重复执行，会重置这两场的成员与待办。
-- 同时重置私聊演示：删除周宁与林夏之间的会话和拉黑记录（陌生人私聊从头演示），并把林夏已有会话标为已读（「消息」红点从 0 开始）。
-- 用法：Get-Content server/scripts/demo-prep-exit-protection.sql | mysql -uroot -p --default-character-set=utf8mb4 unilink_leo

SET NAMES utf8mb4;
SET @school_id := 1;
SET @soon := DATE_ADD(NOW(), INTERVAL 90 MINUTE);
SET @tomorrow := TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 1 DAY), '19:00:00');

DELETE FROM workflow_notice WHERE school_id=@school_id AND ref_id IN (
    SELECT id FROM (SELECT id FROM activity_change WHERE post_id IN (7390000000000000001, 7390000000000000002)) x);
DELETE FROM activity_response WHERE post_id IN (7390000000000000001, 7390000000000000002);
DELETE FROM activity_change WHERE post_id IN (7390000000000000001, 7390000000000000002);
DELETE FROM post_member WHERE post_id IN (7390000000000000001, 7390000000000000002);
DELETE FROM post WHERE id IN (7390000000000000001, 7390000000000000002);

INSERT INTO post (
    id,school_id,author_id,type,title,content,category,activity_time,activity_end_time,
    location_text,capacity,joined_count,threshold,status,hidden,visibility_mode,
    activity_project,minimum_people,smart_recruitment,matching_deadline,
    organizer_willingness,match_keywords,created_at,updated_at
) VALUES
(7390000000000000001,@school_id,7300000000000000001,'buddy','演示·90 分钟后开打的羽毛球','用于演示开场前 2 小时内退出需发起人同意。','sport',
 @soon,DATE_ADD(@soon, INTERVAL 2 HOUR),'体育馆羽毛球场',4,2,'新手友好','recruiting',FALSE,'normal','羽毛球',2,FALSE,NULL,TRUE,
 JSON_ARRAY('新手','双打'),DATE_SUB(NOW(), INTERVAL 1 DAY),NOW()),
(7390000000000000002,@school_id,7300000000000000001,'buddy','演示·明天的图书馆自习','用于演示开场前 2 小时以上可自由退出。','study',
 @tomorrow,DATE_ADD(@tomorrow, INTERVAL 3 HOUR),'思源学堂二楼',4,2,'不限门槛','recruiting',FALSE,'normal','期末复习',2,FALSE,NULL,TRUE,
 JSON_ARRAY('安静复习','番茄钟'),DATE_SUB(NOW(), INTERVAL 1 DAY),NOW());

INSERT INTO post_member (id,school_id,post_id,user_id,created_at,state,exit_reason) VALUES
(7391000000000000001,@school_id,7390000000000000001,7300000000000000001,DATE_SUB(NOW(), INTERVAL 1 DAY),'joined',NULL),
(7391000000000000002,@school_id,7390000000000000001,7300000000000000002,DATE_SUB(NOW(), INTERVAL 20 HOUR),'joined',NULL),
(7391000000000000003,@school_id,7390000000000000002,7300000000000000001,DATE_SUB(NOW(), INTERVAL 1 DAY),'joined',NULL),
(7391000000000000004,@school_id,7390000000000000002,7300000000000000003,DATE_SUB(NOW(), INTERVAL 20 HOUR),'joined',NULL);

-- ===== 私聊演示重置 =====
-- 林夏与陈屿的会话会因退局理由自动私聊而变成「已确认」，所以陌生人私聊改用周宁 → 林夏演示。
SET @lin := 7300000000000000001;
SET @zhou := 7300000000000000003;
DELETE FROM chat_message WHERE school_id=@school_id AND conversation_id IN (
    SELECT id FROM (SELECT id FROM conversation WHERE school_id=@school_id
        AND user_low=LEAST(@lin, @zhou) AND user_high=GREATEST(@lin, @zhou)) x);
DELETE FROM conversation WHERE school_id=@school_id AND user_low=LEAST(@lin, @zhou) AND user_high=GREATEST(@lin, @zhou);
DELETE FROM blocklist WHERE school_id=@school_id
    AND ((blocker_id=@lin AND blocked_id=@zhou) OR (blocker_id=@zhou AND blocked_id=@lin));

-- 林夏已有会话全部标为已读，录制时未读红点从 0 开始增加。
UPDATE conversation c
JOIN (SELECT conversation_id, MAX(id) AS last_id FROM chat_message
      WHERE school_id=@school_id AND conversation_id IS NOT NULL GROUP BY conversation_id) m ON m.conversation_id=c.id
SET c.low_read_id = IF(c.user_low=@lin, m.last_id, c.low_read_id),
    c.high_read_id = IF(c.user_high=@lin, m.last_id, c.high_read_id)
WHERE c.school_id=@school_id AND (c.user_low=@lin OR c.user_high=@lin);
