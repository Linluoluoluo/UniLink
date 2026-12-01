-- UniLink 本地找同伴演示数据。仅用于开发数据库，不通过 Flyway 自动执行。
-- 脚本可重复运行：固定 demo 主键会更新为相对当前日期的未来时间。

SET NAMES utf8mb4;

SET @viewer_id := (
    SELECT id
    FROM unilink_user
    WHERE school_id IS NOT NULL
      AND role = 'user'
      AND auth_status = 'approved'
      AND email NOT LIKE 'demo.buddy.%@unilink.local'
    ORDER BY created_at DESC, id DESC
    LIMIT 1
);
SET @school_id := (SELECT school_id FROM unilink_user WHERE id = @viewer_id);

SET @sport_start := TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 1 DAY), '19:00:00');
SET @sport_end := DATE_ADD(@sport_start, INTERVAL 2 HOUR);
SET @sport_deadline := TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 1 DAY), '12:00:00');
SET @day2_evening := TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 2 DAY), '18:30:00');
SET @day3_afternoon := TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 3 DAY), '14:00:00');

INSERT INTO unilink_user (
    id, school_id, email, verified_email, nickname, real_name, identity, auth_status,
    auth_type, role, college, academy, major, created_at, updated_at
) VALUES
(7300000000000000001,@school_id,'demo.buddy.01@unilink.local','demo.buddy.01@unilink.local','林夏','演示用户01','student','approved','email','user','计算机学院',NULL,'软件工程',NOW(),NOW()),
(7300000000000000002,@school_id,'demo.buddy.02@unilink.local','demo.buddy.02@unilink.local','陈屿','演示用户02','student','approved','email','user','电子信息学院',NULL,'通信工程',NOW(),NOW()),
(7300000000000000003,@school_id,'demo.buddy.03@unilink.local','demo.buddy.03@unilink.local','周宁','演示用户03','student','approved','email','user','外国语学院',NULL,'英语',NOW(),NOW()),
(7300000000000000004,@school_id,'demo.buddy.04@unilink.local','demo.buddy.04@unilink.local','许言','演示用户04','student','approved','email','user','材料学院',NULL,'材料科学',NOW(),NOW()),
(7300000000000000005,@school_id,'demo.buddy.05@unilink.local','demo.buddy.05@unilink.local','沈星','演示用户05','student','approved','email','user','经济学院',NULL,'金融学',NOW(),NOW()),
(7300000000000000006,@school_id,'demo.buddy.06@unilink.local','demo.buddy.06@unilink.local','唐可','演示用户06','student','approved','email','user','法学院',NULL,'法学',NOW(),NOW()),
(7300000000000000007,@school_id,'demo.buddy.07@unilink.local','demo.buddy.07@unilink.local','顾安','演示用户07','student','approved','email','user','商学院',NULL,'工商管理',NOW(),NOW()),
(7300000000000000008,@school_id,'demo.buddy.08@unilink.local','demo.buddy.08@unilink.local','苏禾','演示用户08','student','approved','email','user','生命学院',NULL,'生物科学',NOW(),NOW()),
(7300000000000000009,@school_id,'demo.buddy.09@unilink.local','demo.buddy.09@unilink.local','江野','演示用户09','student','approved','email','user','建筑学院',NULL,'城乡规划',NOW(),NOW()),
(7300000000000000010,@school_id,'demo.buddy.10@unilink.local','demo.buddy.10@unilink.local','叶青','演示用户10','student','approved','email','user','数学学院',NULL,'数学与应用数学',NOW(),NOW()),
(7300000000000000011,@school_id,'demo.buddy.11@unilink.local','demo.buddy.11@unilink.local','程澈','演示用户11','student','approved','email','user','物理学院',NULL,'应用物理',NOW(),NOW()),
(7300000000000000012,@school_id,'demo.buddy.12@unilink.local','demo.buddy.12@unilink.local','夏语','演示用户12','student','approved','email','user','人文学院',NULL,'汉语言文学',NOW(),NOW()),
(7300000000000000013,@school_id,'demo.buddy.13@unilink.local','demo.buddy.13@unilink.local','陆川','演示用户13','student','approved','email','user','机械学院',NULL,'机械工程',NOW(),NOW()),
(7300000000000000014,@school_id,'demo.buddy.14@unilink.local','demo.buddy.14@unilink.local','温然','演示用户14','student','approved','email','user','艺术学院',NULL,'视觉传达',NOW(),NOW()),
(7300000000000000015,@school_id,'demo.buddy.15@unilink.local','demo.buddy.15@unilink.local','白榆','演示用户15','student','approved','email','user','公共管理学院',NULL,'行政管理',NOW(),NOW()),
(7300000000000000016,@school_id,'demo.buddy.16@unilink.local','demo.buddy.16@unilink.local','宋遥','演示用户16','student','approved','email','user','环境学院',NULL,'环境工程',NOW(),NOW())
ON DUPLICATE KEY UPDATE
    school_id=VALUES(school_id), verified_email=VALUES(verified_email), nickname=VALUES(nickname),
    real_name=VALUES(real_name), identity='student', auth_status='approved', auth_type='email',
    role='user', college=VALUES(college), major=VALUES(major), updated_at=NOW();

-- 清理上一次运行后由这些演示需求产生的候选组，确保重新执行时可重新体验 AI 成局。
DROP TEMPORARY TABLE IF EXISTS demo_buddy_group_ids;
CREATE TEMPORARY TABLE demo_buddy_group_ids (id BIGINT PRIMARY KEY)
SELECT DISTINCT group_id AS id
FROM buddy_candidate_entity
WHERE owner_id BETWEEN 7300000000000000001 AND 7300000000000000016
   OR entity_id BETWEEN 7310000000000000001 AND 7320000000000000099;

DELETE FROM buddy_candidate_choice WHERE group_id IN (SELECT id FROM demo_buddy_group_ids);
DELETE FROM buddy_match_commitment WHERE group_id IN (SELECT id FROM demo_buddy_group_ids);
DELETE FROM buddy_policy_audit WHERE group_id IN (SELECT id FROM demo_buddy_group_ids);
DELETE FROM buddy_candidate_entity WHERE group_id IN (SELECT id FROM demo_buddy_group_ids);
DELETE FROM buddy_candidate_group WHERE id IN (SELECT id FROM demo_buddy_group_ids);
DROP TEMPORARY TABLE demo_buddy_group_ids;

INSERT INTO post (
    id,school_id,author_id,type,title,content,category,activity_time,activity_end_time,
    location_text,capacity,joined_count,threshold,status,hidden,visibility_mode,
    activity_project,minimum_people,smart_recruitment,matching_deadline,
    organizer_willingness,match_keywords,created_at,updated_at
) VALUES
(7310000000000000001,@school_id,7300000000000000001,'buddy','明晚羽毛球双打，缺两位','新手也可以，现场按水平分组。','sport',@sport_start,@sport_end,'体育馆羽毛球场',4,1,'新手友好','recruiting',FALSE,'normal','羽毛球',4,TRUE,@sport_deadline,TRUE,JSON_ARRAY('新手','双打','轻松'),DATE_SUB(NOW(),INTERVAL 12 HOUR),NOW()),
(7310000000000000002,@school_id,7300000000000000002,'buddy','下课后练一小时羽毛球','想练发球和后场，有球拍。','sport',DATE_ADD(@sport_start,INTERVAL 30 MINUTE),DATE_ADD(@sport_end,INTERVAL 30 MINUTE),'体育馆二楼',4,1,'不限门槛','recruiting',FALSE,'normal','羽毛球',2,TRUE,@sport_deadline,TRUE,JSON_ARRAY('练发球','互相指导','轻松'),DATE_SUB(NOW(),INTERVAL 11 HOUR),NOW()),
(7310000000000000003,@school_id,7300000000000000003,'buddy','羽毛球新手局','不计分，主要活动一下。','sport',DATE_SUB(@sport_start,INTERVAL 30 MINUTE),DATE_ADD(@sport_start,INTERVAL 90 MINUTE),'东区体育馆',6,1,'零基础可来','recruiting',FALSE,'normal','羽毛球',3,TRUE,@sport_deadline,TRUE,JSON_ARRAY('新手','轻松','小范围'),DATE_SUB(NOW(),INTERVAL 10 HOUR),NOW()),
(7310000000000000004,@school_id,7300000000000000007,'buddy','二食堂晚饭同伴邀约','想边吃边聊最近的课程。','meal',@day2_evening,DATE_ADD(@day2_evening,INTERVAL 90 MINUTE),'二食堂一楼',4,1,'都可以','recruiting',FALSE,'normal','食堂约饭',2,FALSE,DATE_SUB(@day2_evening,INTERVAL 6 HOUR),TRUE,JSON_ARRAY('聊天','轻松交流','小范围'),DATE_SUB(NOW(),INTERVAL 9 HOUR),NOW()),
(7310000000000000005,@school_id,7300000000000000008,'buddy','周末一起探店','学校东门新开的店，准备去尝尝。','meal',@day3_afternoon,DATE_ADD(@day3_afternoon,INTERVAL 2 HOUR),'学校东门',5,1,'AA','recruiting',FALSE,'normal','探店',3,FALSE,DATE_SUB(@day3_afternoon,INTERVAL 8 HOUR),TRUE,JSON_ARRAY('尝鲜','拍照','聊天'),DATE_SUB(NOW(),INTERVAL 8 HOUR),NOW()),
(7310000000000000006,@school_id,7300000000000000010,'buddy','图书馆期末复习小组','各自学习，中间集中答疑。','study',DATE_ADD(@sport_start,INTERVAL 1 DAY),DATE_ADD(@sport_end,INTERVAL 1 DAY),'图书馆四楼',5,1,'保持安静','recruiting',FALSE,'normal','期末复习',3,FALSE,DATE_ADD(@sport_deadline,INTERVAL 1 DAY),TRUE,JSON_ARRAY('安静复习','互相答疑','番茄钟'),DATE_SUB(NOW(),INTERVAL 7 HOUR),NOW()),
(7310000000000000007,@school_id,7300000000000000011,'buddy','英语口语互练','准备四六级口语，每人准备两个话题。','study',DATE_ADD(@day2_evening,INTERVAL 30 MINUTE),DATE_ADD(@day2_evening,INTERVAL 2 HOUR),'外语楼公共空间',4,1,'英语基础即可','recruiting',FALSE,'normal','语言学习',2,FALSE,DATE_SUB(@day2_evening,INTERVAL 5 HOUR),TRUE,JSON_ARRAY('互相答疑','资料共享','冲刺'),DATE_SUB(NOW(),INTERVAL 6 HOUR),NOW()),
(7310000000000000008,@school_id,7300000000000000013,'buddy','桌游新手欢乐局','规则现场讲，想玩卡坦岛或阿瓦隆。','leisure',DATE_ADD(@sport_start,INTERVAL 1 DAY),DATE_ADD(@sport_end,INTERVAL 1 DAY),'学生活动中心',6,1,'新手友好','recruiting',FALSE,'normal','桌游',4,FALSE,DATE_ADD(@sport_deadline,INTERVAL 1 DAY),TRUE,JSON_ARRAY('新手友好','轻松聊天','周末'),DATE_SUB(NOW(),INTERVAL 5 HOUR),NOW()),
(7310000000000000009,@school_id,7300000000000000014,'buddy','周末观影同伴邀约','片单见面再选，看完可以一起吃饭。','leisure',DATE_ADD(@day3_afternoon,INTERVAL 4 HOUR),DATE_ADD(@day3_afternoon,INTERVAL 7 HOUR),'校外影院',4,1,'口味不限','recruiting',FALSE,'normal','看电影',2,FALSE,DATE_ADD(@day3_afternoon,INTERVAL 1 HOUR),TRUE,JSON_ARRAY('周末','轻松聊天','小范围'),DATE_SUB(NOW(),INTERVAL 4 HOUR),NOW()),
(7310000000000000010,@school_id,7300000000000000015,'buddy','人工智能讲座结伴','提前半小时到场占座，结束后交流。','campus',DATE_ADD(@day2_evening,INTERVAL 1 HOUR),DATE_ADD(@day2_evening,INTERVAL 3 HOUR),'大学生活动中心报告厅',5,1,'准时即可','recruiting',FALSE,'normal','听讲座',2,FALSE,DATE_SUB(@day2_evening,INTERVAL 4 HOUR),TRUE,JSON_ARRAY('结伴参加','现场学习','会后交流'),DATE_SUB(NOW(),INTERVAL 3 HOUR),NOW()),
(7310000000000000011,@school_id,7300000000000000016,'buddy','周五去高铁站拼车','行李不多，时间可以前后微调。','carpool',DATE_ADD(@day3_afternoon,INTERVAL 2 HOUR),DATE_ADD(@day3_afternoon,INTERVAL 3 HOUR),'校门口集合',4,1,'费用平摊','recruiting',FALSE,'normal','高铁站接驳',2,FALSE,DATE_SUB(@day3_afternoon,INTERVAL 3 HOUR),TRUE,JSON_ARRAY('少量行李','准时出发','可分摊'),DATE_SUB(NOW(),INTERVAL 2 HOUR),NOW()),
(7310000000000000012,@school_id,7300000000000000012,'buddy','夜跑三公里','配速六分半左右，操场集合。','sport',DATE_ADD(@day2_evening,INTERVAL 3 HOUR),DATE_ADD(@day2_evening,INTERVAL 4 HOUR),'西操场',6,1,'能连续跑三公里','recruiting',FALSE,'normal','跑步',3,FALSE,DATE_SUB(@day2_evening,INTERVAL 2 HOUR),TRUE,JSON_ARRAY('轻松','规律训练','互相指导'),DATE_SUB(NOW(),INTERVAL 1 HOUR),NOW())
ON DUPLICATE KEY UPDATE
    school_id=VALUES(school_id),author_id=VALUES(author_id),title=VALUES(title),content=VALUES(content),
    category=VALUES(category),activity_time=VALUES(activity_time),activity_end_time=VALUES(activity_end_time),
    location_text=VALUES(location_text),capacity=VALUES(capacity),joined_count=1,threshold=VALUES(threshold),
    status='recruiting',hidden=FALSE,moderation_reason=NULL,activity_project=VALUES(activity_project),
    minimum_people=VALUES(minimum_people),smart_recruitment=VALUES(smart_recruitment),matching_deadline=VALUES(matching_deadline),
    organizer_willingness=TRUE,match_keywords=VALUES(match_keywords),updated_at=NOW();

-- 重置为「只有发起人」：清掉演示期间其他人加入的成员与未处理的退局 / 变更申请，
-- 否则 joined_count 被重置为 1 而成员列表仍显示多人，人数对不上。
DELETE FROM activity_change
WHERE post_id BETWEEN 7310000000000000001 AND 7310000000000000012 AND state = 'pending';
DELETE FROM post_member
WHERE post_id BETWEEN 7310000000000000001 AND 7310000000000000012
  AND id NOT BETWEEN 7330000000000000001 AND 7330000000000000012;

INSERT INTO post_member (id,school_id,post_id,user_id,created_at,state,exit_reason) VALUES
(7330000000000000001,@school_id,7310000000000000001,7300000000000000001,NOW(),'joined',NULL),
(7330000000000000002,@school_id,7310000000000000002,7300000000000000002,NOW(),'joined',NULL),
(7330000000000000003,@school_id,7310000000000000003,7300000000000000003,NOW(),'joined',NULL),
(7330000000000000004,@school_id,7310000000000000004,7300000000000000007,NOW(),'joined',NULL),
(7330000000000000005,@school_id,7310000000000000005,7300000000000000008,NOW(),'joined',NULL),
(7330000000000000006,@school_id,7310000000000000006,7300000000000000010,NOW(),'joined',NULL),
(7330000000000000007,@school_id,7310000000000000007,7300000000000000011,NOW(),'joined',NULL),
(7330000000000000008,@school_id,7310000000000000008,7300000000000000013,NOW(),'joined',NULL),
(7330000000000000009,@school_id,7310000000000000009,7300000000000000014,NOW(),'joined',NULL),
(7330000000000000010,@school_id,7310000000000000010,7300000000000000015,NOW(),'joined',NULL),
(7330000000000000011,@school_id,7310000000000000011,7300000000000000016,NOW(),'joined',NULL),
(7330000000000000012,@school_id,7310000000000000012,7300000000000000012,NOW(),'joined',NULL)
ON DUPLICATE KEY UPDATE school_id=VALUES(school_id),user_id=VALUES(user_id),state='joined',exit_reason=NULL,created_at=NOW();

-- 人数一律按实际在局成员回填，保证列表「x / 容量」与成员列表一致。
UPDATE post p
SET p.joined_count = (SELECT COUNT(*) FROM post_member m WHERE m.post_id = p.id AND m.state = 'joined')
WHERE p.id BETWEEN 7310000000000000001 AND 7310000000000000012;

-- 当前账号的演示意向创建得更早，使在线策略优先围绕当前用户寻找候选对象。
INSERT INTO buddy_intent (
    id,school_id,owner_id,activity_category,activity_project,time_windows,
    minimum_people,maximum_people,matching_deadline,organizer_willingness,
    keywords,status,committed_group_id,version,created_at,updated_at
) VALUES
(7320000000000000001,@school_id,@viewer_id,'sport','羽毛球',JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(DATE_SUB(@sport_start,INTERVAL 30 MINUTE),'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(DATE_ADD(@sport_end,INTERVAL 30 MINUTE),'%Y-%m-%dT%H:%i:%s'))),2,5,@sport_deadline,TRUE,JSON_ARRAY('新手','双打','轻松'),'active',NULL,0,DATE_SUB(NOW(),INTERVAL 48 HOUR),NOW()),
(7320000000000000002,@school_id,7300000000000000004,'sport','羽毛球',JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(@sport_start,'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(@sport_end,'%Y-%m-%dT%H:%i:%s'))),2,4,@sport_deadline,FALSE,JSON_ARRAY('新手','双打'),'active',NULL,0,DATE_SUB(NOW(),INTERVAL 7 HOUR),NOW()),
(7320000000000000003,@school_id,7300000000000000005,'sport','羽毛球',JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(DATE_ADD(@sport_start,INTERVAL 30 MINUTE),'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(DATE_ADD(@sport_end,INTERVAL 30 MINUTE),'%Y-%m-%dT%H:%i:%s'))),2,5,@sport_deadline,TRUE,JSON_ARRAY('练发球','互相指导','轻松'),'active',NULL,0,DATE_SUB(NOW(),INTERVAL 6 HOUR),NOW()),
(7320000000000000004,@school_id,7300000000000000006,'sport','羽毛球',JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(DATE_SUB(@sport_start,INTERVAL 1 HOUR),'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(@sport_end,'%Y-%m-%dT%H:%i:%s'))),3,6,@sport_deadline,FALSE,JSON_ARRAY('新手','轻松'),'active',NULL,0,DATE_SUB(NOW(),INTERVAL 5 HOUR),NOW()),
(7320000000000000005,@school_id,7300000000000000007,'meal','食堂约饭',JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(@day2_evening,'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(DATE_ADD(@day2_evening,INTERVAL 2 HOUR),'%Y-%m-%dT%H:%i:%s'))),2,4,DATE_SUB(@day2_evening,INTERVAL 6 HOUR),TRUE,JSON_ARRAY('聊天','小范围'),'cancelled',NULL,0,DATE_SUB(NOW(),INTERVAL 4 HOUR),NOW()),
(7320000000000000006,@school_id,7300000000000000009,'meal','食堂约饭',JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(DATE_ADD(@day2_evening,INTERVAL 30 MINUTE),'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(DATE_ADD(@day2_evening,INTERVAL 90 MINUTE),'%Y-%m-%dT%H:%i:%s'))),2,5,DATE_SUB(@day2_evening,INTERVAL 4 HOUR),FALSE,JSON_ARRAY('快速用餐','聊天'),'cancelled',NULL,0,DATE_SUB(NOW(),INTERVAL 3 HOUR),NOW()),
(7320000000000000007,@school_id,7300000000000000010,'study','期末复习',JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(DATE_ADD(@sport_start,INTERVAL 1 DAY),'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(DATE_ADD(@sport_end,INTERVAL 1 DAY),'%Y-%m-%dT%H:%i:%s'))),2,5,DATE_ADD(@sport_deadline,INTERVAL 1 DAY),TRUE,JSON_ARRAY('安静复习','互相答疑','番茄钟'),'cancelled',NULL,0,DATE_SUB(NOW(),INTERVAL 3 HOUR),NOW()),
(7320000000000000008,@school_id,7300000000000000011,'study','期末复习',JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(DATE_ADD(@sport_start,INTERVAL 23 HOUR),'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(DATE_ADD(@sport_end,INTERVAL 25 HOUR),'%Y-%m-%dT%H:%i:%s'))),3,6,DATE_ADD(@sport_deadline,INTERVAL 1 DAY),FALSE,JSON_ARRAY('刷题','互相答疑','冲刺'),'cancelled',NULL,0,DATE_SUB(NOW(),INTERVAL 2 HOUR),NOW()),
(7320000000000000009,@school_id,7300000000000000013,'leisure','桌游',JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(DATE_ADD(@sport_start,INTERVAL 1 DAY),'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(DATE_ADD(@sport_end,INTERVAL 1 DAY),'%Y-%m-%dT%H:%i:%s'))),4,7,DATE_ADD(@sport_deadline,INTERVAL 1 DAY),TRUE,JSON_ARRAY('新手友好','轻松聊天','周末'),'cancelled',NULL,0,DATE_SUB(NOW(),INTERVAL 2 HOUR),NOW()),
(7320000000000000010,@school_id,7300000000000000014,'leisure','桌游',JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(DATE_ADD(@sport_start,INTERVAL 25 HOUR),'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(DATE_ADD(@sport_end,INTERVAL 27 HOUR),'%Y-%m-%dT%H:%i:%s'))),3,6,DATE_ADD(@sport_deadline,INTERVAL 1 DAY),FALSE,JSON_ARRAY('新手友好','小范围','体验为主'),'cancelled',NULL,0,DATE_SUB(NOW(),INTERVAL 90 MINUTE),NOW()),
(7320000000000000011,@school_id,7300000000000000015,'campus','听讲座',JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(DATE_ADD(@day2_evening,INTERVAL 30 MINUTE),'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(DATE_ADD(@day2_evening,INTERVAL 3 HOUR),'%Y-%m-%dT%H:%i:%s'))),2,5,DATE_SUB(@day2_evening,INTERVAL 4 HOUR),TRUE,JSON_ARRAY('结伴参加','现场学习','会后交流'),'cancelled',NULL,0,DATE_SUB(NOW(),INTERVAL 1 HOUR),NOW()),
(7320000000000000012,@school_id,7300000000000000016,'carpool','高铁站接驳',JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(DATE_ADD(@day3_afternoon,INTERVAL 90 MINUTE),'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(DATE_ADD(@day3_afternoon,INTERVAL 3 HOUR),'%Y-%m-%dT%H:%i:%s'))),2,4,DATE_SUB(@day3_afternoon,INTERVAL 3 HOUR),FALSE,JSON_ARRAY('少量行李','准时出发','可分摊'),'cancelled',NULL,0,DATE_SUB(NOW(),INTERVAL 30 MINUTE),NOW()),
(7320000000000000013,@school_id,7300000000000000012,'sport','跑步',JSON_ARRAY(JSON_ARRAY(DATE_FORMAT(DATE_ADD(@day2_evening,INTERVAL 3 HOUR),'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(DATE_ADD(@day2_evening,INTERVAL 4 HOUR),'%Y-%m-%dT%H:%i:%s'))),3,6,DATE_SUB(@day2_evening,INTERVAL 2 HOUR),TRUE,JSON_ARRAY('轻松','规律训练','互相指导'),'cancelled',NULL,0,NOW(),NOW())
ON DUPLICATE KEY UPDATE
    school_id=VALUES(school_id),owner_id=VALUES(owner_id),activity_category=VALUES(activity_category),
    activity_project=VALUES(activity_project),time_windows=VALUES(time_windows),
    minimum_people=VALUES(minimum_people),maximum_people=VALUES(maximum_people),
    matching_deadline=VALUES(matching_deadline),organizer_willingness=VALUES(organizer_willingness),
    keywords=VALUES(keywords),status=VALUES(status),committed_group_id=NULL,version=version+1,
    created_at=VALUES(created_at),updated_at=NOW();

SELECT @viewer_id AS viewer_id, @school_id AS school_id,
       (SELECT COUNT(*) FROM unilink_user WHERE email LIKE 'demo.buddy.%@unilink.local') AS demo_users,
       (SELECT COUNT(*) FROM post WHERE id BETWEEN 7310000000000000001 AND 7310000000000000099) AS demo_posts,
       (SELECT COUNT(*) FROM buddy_intent WHERE id BETWEEN 7320000000000000001 AND 7320000000000000099) AS demo_intents;
