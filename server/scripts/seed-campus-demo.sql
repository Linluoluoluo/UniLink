-- UniLink 校园模块演示数据（海南大学海甸校区）。仅用于本地开发库，不通过 Flyway 自动执行。
-- 依赖：已执行 seed-buddy-demo.sql（演示用户 7300000000000000001..16 位于学校 1）。
-- 可重复运行：先删除固定主键范围内的旧数据，再按「当前时间」重新生成。
-- 用法：mysql -uroot unilink_leo < server/scripts/seed-campus-demo.sql

SET NAMES utf8mb4;
SET @school_id := 1;

-- 演示用户学院改为海南大学真实学院名称，供时间胶囊标签与破冰卡使用
UPDATE unilink_user SET college='计算机科学与技术学院', major='软件工程' WHERE id=7300000000000000001;
UPDATE unilink_user SET college='信息与通信工程学院', major='通信工程' WHERE id=7300000000000000002;
UPDATE unilink_user SET college='外国语学院', major='英语' WHERE id=7300000000000000003;
UPDATE unilink_user SET college='材料科学与工程学院', major='材料科学与工程' WHERE id=7300000000000000004;
UPDATE unilink_user SET college='经济学院', major='金融学' WHERE id=7300000000000000005;
UPDATE unilink_user SET college='法学院', major='法学' WHERE id=7300000000000000006;
UPDATE unilink_user SET college='管理学院', major='工商管理' WHERE id=7300000000000000007;
UPDATE unilink_user SET college='海洋科学与工程学院', major='海洋科学' WHERE id=7300000000000000008;
UPDATE unilink_user SET college='土木建筑工程学院', major='城乡规划' WHERE id=7300000000000000009;
UPDATE unilink_user SET college='理学院', major='数学与应用数学' WHERE id=7300000000000000010;
UPDATE unilink_user SET college='热带农林学院', major='林学' WHERE id=7300000000000000011;
UPDATE unilink_user SET college='人文学院', major='汉语言文学' WHERE id=7300000000000000012;
UPDATE unilink_user SET college='机电工程学院', major='机械设计制造及其自动化' WHERE id=7300000000000000013;
UPDATE unilink_user SET college='美术与设计学院', major='视觉传达设计' WHERE id=7300000000000000014;
UPDATE unilink_user SET college='国际旅游与公共管理学院', major='行政管理' WHERE id=7300000000000000015;
UPDATE unilink_user SET college='生态与环境学院', major='环境工程' WHERE id=7300000000000000016;

-- 两位校友：用于回校局演示
INSERT INTO unilink_user (id, school_id, email, verified_email, nickname, real_name, identity, auth_status,
    auth_type, role, college, major, graduation_year, created_at, updated_at) VALUES
(7300000000000000051, @school_id, 'demo.alumni.01@unilink.local', 'demo.alumni.01@unilink.local', '老周', '演示校友01', 'alumni', 'approved', 'email', 'user', '计算机科学与技术学院', '计算机科学与技术', 2016, NOW(), NOW()),
(7300000000000000052, @school_id, 'demo.alumni.02@unilink.local', 'demo.alumni.02@unilink.local', '阿雯', '演示校友02', 'alumni', 'approved', 'email', 'user', '外国语学院', '英语', 2018, NOW(), NOW())
ON DUPLICATE KEY UPDATE school_id=VALUES(school_id), nickname=VALUES(nickname), identity='alumni',
    auth_status='approved', role='user', college=VALUES(college), major=VALUES(major),
    graduation_year=VALUES(graduation_year), updated_at=NOW();

-- 清理旧演示数据
DELETE FROM post_like WHERE post_id BETWEEN 7500000000000000001 AND 7799999999999999999;
DELETE FROM post_comment WHERE post_id BETWEEN 7500000000000000001 AND 7799999999999999999;
DELETE FROM treehole_hug WHERE post_id BETWEEN 7500000000000000001 AND 7799999999999999999;
DELETE FROM post_member WHERE post_id BETWEEN 7500000000000000001 AND 7799999999999999999;
DELETE FROM post WHERE id BETWEEN 7500000000000000001 AND 7799999999999999999;

-- ===== 地图帖（普通 + 已解锁胶囊 + 未解锁胶囊） =====
INSERT INTO post (id, school_id, author_id, type, title, content, status, hidden, visibility_mode,
    location_name, lng, lat, capsule_visible_at, tags, expires_at, images, like_count, comment_count, created_at, updated_at) VALUES
(7500000000000000001, @school_id, 7300000000000000003, 'map', '东坡湖边的晚霞今天绝了',
 '下课路过东坡湖，整片天都是粉紫色，湖边坐满了拍照的同学。推荐 18:20 左右来，光线最好。', 'visible', FALSE, 'normal',
 '东坡湖', 110.3291670, 20.0603360, NULL, NULL, DATE_ADD(DATE_SUB(NOW(), INTERVAL 2 HOUR), INTERVAL 7 DAY), NULL, 0, 0,
 DATE_SUB(NOW(), INTERVAL 2 HOUR), NOW()),
(7500000000000000002, @school_id, 7300000000000000001, 'map', '思源学堂自习位实况',
 '期末周思源学堂三楼几乎满座，二楼东侧还有空位，插座比较多。记得带水杯。', 'visible', FALSE, 'normal',
 '思源学堂', 110.3222300, 20.0592640, NULL, NULL, DATE_ADD(DATE_SUB(NOW(), INTERVAL 5 HOUR), INTERVAL 7 DAY), NULL, 0, 0,
 DATE_SUB(NOW(), INTERVAL 5 HOUR), NOW()),
(7500000000000000003, @school_id, 7300000000000000005, 'map', '五号食堂新开的海南粉窗口',
 '二楼新窗口的腌粉很正宗，加一份酸菜和花生，12 块钱吃得很满足。中午 11:50 前人少。', 'visible', FALSE, 'normal',
 '五号食堂', 110.3241470, 20.0584500, NULL, NULL, DATE_ADD(DATE_SUB(NOW(), INTERVAL 1 DAY), INTERVAL 7 DAY), NULL, 0, 0,
 DATE_SUB(NOW(), INTERVAL 1 DAY), NOW()),
(7500000000000000004, @school_id, 7300000000000000008, 'map', '体育馆羽毛球场周三下午人少',
 '周三下午两点到四点基本有空场，适合新手练球。场地需要提前在小程序预约。', 'visible', FALSE, 'normal',
 '体育馆', 110.3195350, 20.0560170, NULL, NULL, DATE_ADD(DATE_SUB(NOW(), INTERVAL 30 HOUR), INTERVAL 7 DAY), NULL, 0, 0,
 DATE_SUB(NOW(), INTERVAL 30 HOUR), NOW()),
(7500000000000000005, @school_id, 7300000000000000012, 'map', '南门有一只橘猫常驻',
 '南门保安亭旁边的橘猫很亲人，大家路过别喂太咸的东西哦。', 'visible', FALSE, 'normal',
 '南门', 110.3322700, 20.0528230, NULL, NULL, DATE_ADD(DATE_SUB(NOW(), INTERVAL 2 DAY), INTERVAL 7 DAY), NULL, 0, 0,
 DATE_SUB(NOW(), INTERVAL 2 DAY), NOW()),
-- 已解锁的时间胶囊（去年写下，近日解锁）
(7500000000000000011, @school_id, 7300000000000000001, 'map', '给一年后在东坡湖边的自己',
 '去年的今天第一次在东坡湖边背单词，希望一年后的你已经过了六级，也找到了一起自习的朋友。', 'visible', FALSE, 'capsule',
 '东坡湖', 110.3291670, 20.0603360, DATE_SUB(NOW(), INTERVAL 6 HOUR), JSON_ARRAY('计算机科学与技术学院', '软件工程'),
 DATE_ADD(DATE_SUB(NOW(), INTERVAL 6 HOUR), INTERVAL 7 DAY), NULL, 0, 0, DATE_SUB(NOW(), INTERVAL 365 DAY), NOW()),
(7500000000000000012, @school_id, 7300000000000000003, 'map', '外院 2025 级的我们',
 '军训结束那天全班在一号教学楼前拍了合照。写给毕业时的大家：别忘了那个一起背演讲稿的夜晚。', 'visible', FALSE, 'capsule',
 '一号教学楼', 110.3276060, 20.0607100, DATE_SUB(NOW(), INTERVAL 1 DAY), JSON_ARRAY('外国语学院', '英语'),
 DATE_ADD(DATE_SUB(NOW(), INTERVAL 1 DAY), INTERVAL 7 DAY), NULL, 0, 0, DATE_SUB(NOW(), INTERVAL 200 DAY), NOW()),
-- 未解锁胶囊：到期前任何接口都查不到（验收点）
(7500000000000000013, @school_id, 7300000000000000001, 'map', '毕业那天再打开',
 '这颗胶囊在毕业典礼当天解锁，演示时可用于证明「到期前对所有人不可见」。', 'locked', FALSE, 'capsule',
 '行政楼', 110.3281860, 20.0602660, DATE_ADD(NOW(), INTERVAL 180 DAY), JSON_ARRAY('计算机科学与技术学院'),
 DATE_ADD(DATE_ADD(NOW(), INTERVAL 180 DAY), INTERVAL 7 DAY), NULL, 0, 0, DATE_SUB(NOW(), INTERVAL 1 HOUR), NOW());

INSERT INTO post_like (id, school_id, post_id, user_id, created_at) VALUES
(7510000000000000001, @school_id, 7500000000000000001, 7300000000000000001, NOW()),
(7510000000000000002, @school_id, 7500000000000000001, 7300000000000000002, NOW()),
(7510000000000000003, @school_id, 7500000000000000001, 7300000000000000005, NOW()),
(7510000000000000004, @school_id, 7500000000000000001, 7300000000000000009, NOW()),
(7510000000000000005, @school_id, 7500000000000000003, 7300000000000000002, NOW()),
(7510000000000000006, @school_id, 7500000000000000003, 7300000000000000007, NOW()),
(7510000000000000007, @school_id, 7500000000000000002, 7300000000000000010, NOW()),
(7510000000000000008, @school_id, 7500000000000000011, 7300000000000000003, NOW()),
(7510000000000000009, @school_id, 7500000000000000005, 7300000000000000014, NOW());

INSERT INTO post_comment (id, school_id, post_id, author_id, content, anonymous_name, reply_to_name, hidden, created_at) VALUES
(7520000000000000001, @school_id, 7500000000000000001, 7300000000000000002, '刚好路过也看到了，太美了！', NULL, NULL, FALSE, DATE_SUB(NOW(), INTERVAL 90 MINUTE)),
(7520000000000000002, @school_id, 7500000000000000001, 7300000000000000003, '明天傍晚还可以约一波拍照', NULL, '陈屿', FALSE, DATE_SUB(NOW(), INTERVAL 80 MINUTE)),
(7520000000000000003, @school_id, 7500000000000000003, 7300000000000000007, '酸菜是自取的吗？', NULL, NULL, FALSE, DATE_SUB(NOW(), INTERVAL 20 HOUR)),
(7520000000000000004, @school_id, 7500000000000000003, 7300000000000000005, '对，窗口右手边自取', NULL, '顾安', FALSE, DATE_SUB(NOW(), INTERVAL 19 HOUR)),
(7520000000000000005, @school_id, 7500000000000000011, 7300000000000000002, '一年后的你做到了吗？', NULL, NULL, FALSE, DATE_SUB(NOW(), INTERVAL 5 HOUR));

-- ===== 树洞（话题 + 匿名评论：洞主 / 同学A / 同学B…） =====
INSERT INTO post (id, school_id, author_id, type, title, content, topic, status, hidden, visibility_mode,
    anonymous_nickname, hug_count, comment_count, created_at, updated_at) VALUES
(7600000000000000001, @school_id, 7300000000000000004, 'treehole', '',
 '期末周压力好大，高数还有三章没看，晚上在思源学堂坐到闭馆，回宿舍的路上突然很想家。', '学业', 'visible', FALSE, 'normal',
 '「图书馆的刺猬 #218」', 0, 0, DATE_SUB(NOW(), INTERVAL 3 HOUR), NOW()),
(7600000000000000002, @school_id, 7300000000000000006, 'treehole', '',
 '有没有人一起组队准备下学期的挑战杯？我是法学院的，想做一个关于海南自贸港数据合规的项目。', '求助', 'visible', FALSE, 'normal',
 '「湖边的狐狸 #042」', 0, 0, DATE_SUB(NOW(), INTERVAL 7 HOUR), NOW()),
(7600000000000000003, @school_id, 7300000000000000010, 'treehole', '',
 '在体育馆捡到一张校园卡，名字开头是“林”，已经交给体育馆前台了，失主记得去拿。', '失物招领', 'visible', FALSE, 'normal',
 '「操场的企鹅 #503」', 0, 0, DATE_SUB(NOW(), INTERVAL 10 HOUR), NOW()),
(7600000000000000004, @school_id, 7300000000000000014, 'treehole', '',
 '和室友因为作息问题闹得有点僵，我早睡她熬夜打游戏，不知道该怎么开口沟通才不伤感情。', '情感', 'visible', FALSE, 'normal',
 '「天台的考拉 #777」', 0, 0, DATE_SUB(NOW(), INTERVAL 1 DAY), NOW()),
(7600000000000000005, @school_id, 7300000000000000009, 'treehole', '',
 '今天在东坡湖看到有人求婚成功了！全场起哄，太浪漫了，祝福这对学长学姐～', '日常', 'visible', FALSE, 'normal',
 '「林荫道的海豚 #126」', 0, 0, DATE_SUB(NOW(), INTERVAL 2 DAY), NOW());

INSERT INTO treehole_hug (id, school_id, post_id, user_id, created_at) VALUES
(7610000000000000001, @school_id, 7600000000000000001, 7300000000000000002, NOW()),
(7610000000000000002, @school_id, 7600000000000000001, 7300000000000000003, NOW()),
(7610000000000000003, @school_id, 7600000000000000001, 7300000000000000007, NOW()),
(7610000000000000004, @school_id, 7600000000000000001, 7300000000000000011, NOW()),
(7610000000000000005, @school_id, 7600000000000000001, 7300000000000000013, NOW()),
(7610000000000000006, @school_id, 7600000000000000004, 7300000000000000005, NOW()),
(7610000000000000007, @school_id, 7600000000000000004, 7300000000000000012, NOW()),
(7610000000000000008, @school_id, 7600000000000000005, 7300000000000000008, NOW()),
(7610000000000000009, @school_id, 7600000000000000002, 7300000000000000013, NOW());

INSERT INTO post_comment (id, school_id, post_id, author_id, content, anonymous_name, reply_to_name, hidden, created_at) VALUES
(7620000000000000001, @school_id, 7600000000000000001, 7300000000000000002, '抱抱！高数可以先刷历年题，重点就那几类。', '同学A', NULL, FALSE, DATE_SUB(NOW(), INTERVAL 150 MINUTE)),
(7620000000000000002, @school_id, 7600000000000000001, 7300000000000000004, '谢谢，明天开始刷真题！', '洞主', '同学A', FALSE, DATE_SUB(NOW(), INTERVAL 140 MINUTE)),
(7620000000000000003, @school_id, 7600000000000000001, 7300000000000000011, '找搭子里有期末复习局，可以一起去自习，互相监督。', '同学B', NULL, FALSE, DATE_SUB(NOW(), INTERVAL 100 MINUTE)),
(7620000000000000004, @school_id, 7600000000000000002, 7300000000000000001, '计算机学院可以帮忙做数据处理那部分，组队科研里发个队伍吧！', '同学A', NULL, FALSE, DATE_SUB(NOW(), INTERVAL 6 HOUR)),
(7620000000000000005, @school_id, 7600000000000000002, 7300000000000000006, '好的，我这就去组队科研里发岗位～', '洞主', '同学A', FALSE, DATE_SUB(NOW(), INTERVAL 5 HOUR)),
(7620000000000000006, @school_id, 7600000000000000004, 7300000000000000005, '可以试试约室友一起吃顿饭，先聊点轻松的，再提作息。', '同学A', NULL, FALSE, DATE_SUB(NOW(), INTERVAL 20 HOUR)),
(7620000000000000007, @school_id, 7600000000000000004, 7300000000000000012, '买个床帘和耳塞，物理隔绝真的有用 hhh', '同学B', NULL, FALSE, DATE_SUB(NOW(), INTERVAL 18 HOUR)),
(7620000000000000008, @school_id, 7600000000000000003, 7300000000000000001, '是我的！太感谢了，马上去拿！', '同学A', '洞主', FALSE, DATE_SUB(NOW(), INTERVAL 8 HOUR));

-- ===== 回校局（校友发起） =====
INSERT INTO post (id, school_id, author_id, type, title, content, status, hidden, visibility_mode, activity_time,
    activity_end_time, location_text, capacity, joined_count, allow_student, created_at, updated_at) VALUES
(7700000000000000001, @school_id, 7300000000000000051, 'reunion', '计科 2016 届毕业十周年回校聚会',
 '十年了！约大家回海甸校区走走：上午逛校园、拍合照，中午五号食堂聚餐，下午和在校学弟学妹做一场职业分享。', 'recruiting', FALSE, 'normal',
 TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 6 DAY), '09:30:00'), TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 6 DAY), '17:00:00'),
 '南门集合', 30, 3, TRUE, DATE_SUB(NOW(), INTERVAL 2 DAY), NOW()),
(7700000000000000002, @school_id, 7300000000000000052, 'reunion', '外院校友东坡湖边下午茶',
 '在海口工作的外院校友周末小聚，聊聊近况，也欢迎在校同学来聊求职与读研。', 'recruiting', FALSE, 'normal',
 TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 4 DAY), '15:00:00'), TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 4 DAY), '17:30:00'),
 '东坡湖畔', 12, 2, TRUE, DATE_SUB(NOW(), INTERVAL 1 DAY), NOW());

INSERT INTO post_member (id, school_id, post_id, user_id, created_at, state) VALUES
(7710000000000000001, @school_id, 7700000000000000001, 7300000000000000051, DATE_SUB(NOW(), INTERVAL 2 DAY), 'joined'),
(7710000000000000002, @school_id, 7700000000000000001, 7300000000000000052, DATE_SUB(NOW(), INTERVAL 1 DAY), 'joined'),
(7710000000000000003, @school_id, 7700000000000000001, 7300000000000000003, DATE_SUB(NOW(), INTERVAL 5 HOUR), 'joined'),
(7710000000000000004, @school_id, 7700000000000000002, 7300000000000000052, DATE_SUB(NOW(), INTERVAL 1 DAY), 'joined'),
(7710000000000000005, @school_id, 7700000000000000002, 7300000000000000051, DATE_SUB(NOW(), INTERVAL 3 HOUR), 'joined');

-- 计数与明细保持一致
UPDATE post p SET
    like_count = (SELECT COUNT(*) FROM post_like l WHERE l.post_id = p.id),
    hug_count = (SELECT COUNT(*) FROM treehole_hug h WHERE h.post_id = p.id),
    comment_count = (SELECT COUNT(*) FROM post_comment c WHERE c.post_id = p.id AND c.hidden = FALSE),
    last_commented_at = (SELECT MAX(c.created_at) FROM post_comment c WHERE c.post_id = p.id AND c.hidden = FALSE)
WHERE p.id BETWEEN 7500000000000000001 AND 7799999999999999999;
UPDATE post p SET joined_count = (SELECT COUNT(*) FROM post_member m WHERE m.post_id = p.id AND m.state = 'joined')
WHERE p.type = 'reunion' AND p.id BETWEEN 7700000000000000001 AND 7799999999999999999;
