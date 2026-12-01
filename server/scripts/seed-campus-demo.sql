-- UniLink 树洞演示数据（海南大学海甸校区）。仅用于本地开发库，不通过 Flyway 自动执行。
-- 依赖：已执行 seed-buddy-demo.sql（演示用户 7300000000000000001..16 位于学校 1）。
-- 可重复运行：先删除固定主键范围内的旧数据（含已下线的地图帖、时间胶囊与回校局），再按「当前时间」重新生成。
-- 用法：Get-Content server/scripts/seed-campus-demo.sql | mysql -uroot --default-character-set=utf8mb4 unilink_leo

SET NAMES utf8mb4;
SET @school_id := 1;

-- 演示用户学院改为海南大学真实学院名称（名片上展示）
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

-- 校友体系已下线：旧版本插入的两位演示校友统一恢复为在校生（与迁移 V2026113004 一致）
UPDATE unilink_user SET identity='student', updated_at=NOW()
WHERE id IN (7300000000000000051, 7300000000000000052) AND identity='alumni';

-- 清理旧演示数据
DELETE FROM post_like WHERE post_id BETWEEN 7500000000000000001 AND 7799999999999999999;
DELETE FROM post_comment WHERE post_id BETWEEN 7500000000000000001 AND 7799999999999999999;
DELETE FROM treehole_hug WHERE post_id BETWEEN 7500000000000000001 AND 7799999999999999999;
DELETE FROM post_member WHERE post_id BETWEEN 7500000000000000001 AND 7799999999999999999;
DELETE FROM post WHERE id BETWEEN 7500000000000000001 AND 7799999999999999999;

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
(7620000000000000003, @school_id, 7600000000000000001, 7300000000000000011, '找同伴里有期末复习邀约，可以一起去自习，互相监督。', '同学B', NULL, FALSE, DATE_SUB(NOW(), INTERVAL 100 MINUTE)),
(7620000000000000004, @school_id, 7600000000000000002, 7300000000000000001, '计算机学院可以帮忙做数据处理那部分，组队科研里发个队伍吧！', '同学A', NULL, FALSE, DATE_SUB(NOW(), INTERVAL 6 HOUR)),
(7620000000000000005, @school_id, 7600000000000000002, 7300000000000000006, '好的，我这就去组队科研里发岗位～', '洞主', '同学A', FALSE, DATE_SUB(NOW(), INTERVAL 5 HOUR)),
(7620000000000000006, @school_id, 7600000000000000004, 7300000000000000005, '可以试试约室友一起吃顿饭，先聊点轻松的，再提作息。', '同学A', NULL, FALSE, DATE_SUB(NOW(), INTERVAL 20 HOUR)),
(7620000000000000007, @school_id, 7600000000000000004, 7300000000000000012, '买个床帘和耳塞，物理隔绝真的有用 hhh', '同学B', NULL, FALSE, DATE_SUB(NOW(), INTERVAL 18 HOUR)),
(7620000000000000008, @school_id, 7600000000000000003, 7300000000000000001, '是我的！太感谢了，马上去拿！', '同学A', '洞主', FALSE, DATE_SUB(NOW(), INTERVAL 8 HOUR));

-- 计数与明细保持一致
UPDATE post p SET
    hug_count = (SELECT COUNT(*) FROM treehole_hug h WHERE h.post_id = p.id),
    comment_count = (SELECT COUNT(*) FROM post_comment c WHERE c.post_id = p.id AND c.hidden = FALSE),
    last_commented_at = (SELECT MAX(c.created_at) FROM post_comment c WHERE c.post_id = p.id AND c.hidden = FALSE)
WHERE p.id BETWEEN 7600000000000000001 AND 7699999999999999999;
