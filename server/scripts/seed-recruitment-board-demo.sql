-- 本地联调的招募板展示数据，不通过 Flyway 自动执行。
-- 只有一个具备已认证学生的学校时自动选定；多校环境先在同一连接中设定 @recruitment_school_id。
-- 固定演示主键，重复执行不会覆盖已存在的活动、队伍或报名记录（演示用户的昵称会刷新为下方列表）。
SET NAMES utf8mb4;
SET @board_school := (
    SELECT IF(@recruitment_school_id IS NULL, IF(COUNT(DISTINCT school_id) = 1, MIN(school_id), NULL), MAX(school_id))
    FROM unilink_user
    WHERE identity = 'student' AND auth_status = 'approved' AND role = 'user'
      AND school_id BETWEEN 1 AND 999999 AND email NOT LIKE '%@unilink.local'
      AND (@recruitment_school_id IS NULL OR school_id = @recruitment_school_id)
);
SET @board_base := CAST(7400000000000000000 AS UNSIGNED) + @board_school * 10000;
SET @board_now := DATE_ADD(UTC_TIMESTAMP(), INTERVAL 8 HOUR);
SET @board_tomorrow := DATE_ADD(DATE(@board_now), INTERVAL 1 DAY);
SET @board_saturday := DATE_ADD(DATE(@board_now), INTERVAL MOD(12 - WEEKDAY(@board_now), 7) DAY);
SET @board_evening := GREATEST(DATE_ADD(@board_now, INTERVAL 60 MINUTE), TIMESTAMP(DATE(@board_now), '18:30:00'));

-- 昵称避开 seed-buddy-demo.sql 的课堂演示账号（林夏、陈屿、唐可、苏禾、陆川等），台上不会出现两个同名用户。
CREATE TEMPORARY TABLE recruitment_demo_people (seq INT PRIMARY KEY, nickname VARCHAR(24) NOT NULL);
INSERT INTO recruitment_demo_people VALUES
    (1, '何沐'), (2, '简宁'), (3, '孟秋'), (4, '方默'),
    (5, '许晴'), (6, '钟岚'), (7, '罗溪'), (8, '韩笙');

CREATE TEMPORARY TABLE recruitment_demo_posts (
    seq INT PRIMARY KEY, author_seq INT NOT NULL, category VARCHAR(20) NOT NULL,
    project VARCHAR(40) NOT NULL, title VARCHAR(80) NOT NULL, content VARCHAR(200) NOT NULL,
    activity_at DATETIME NOT NULL, location VARCHAR(100) NOT NULL, joined_count INT NOT NULL, capacity INT NOT NULL
);
INSERT INTO recruitment_demo_posts VALUES
    (1, 1, 'sport', '羽毛球双打', '傍晚打场羽毛球', '欢迎新手，提前十分钟在球场入口集合。', @board_evening, '东区羽毛球场', 3, 4),
    (2, 2, 'meal', '食堂约饭', '晚饭一起尝尝新窗口', '约在二楼楼梯口碰面，吃完可以散步。', DATE_ADD(@board_evening, INTERVAL 30 MINUTE), '一食堂二楼', 2, 4),
    (3, 3, 'study', '期末自习', '找位同伴一起复习', '各自复习，最后留半小时交流疑难题。', TIMESTAMP(@board_tomorrow, '09:00:00'), '图书馆三楼', 3, 3),
    (4, 4, 'leisure', '桌游', '下课后的轻松桌游局', '准备了卡坦岛和一些短局，现场投票。', TIMESTAMP(@board_tomorrow, '17:30:00'), '学生活动中心 201', 3, 6),
    (5, 5, 'carpool', '高铁站接驳', '结伴去高铁站', '有两件小行李，在校门口集合后一起出发。', TIMESTAMP(@board_tomorrow, '16:10:00'), '南门公交站', 2, 3),
    (6, 6, 'campus', '听讲座', '结伴听一场科研分享', '提前十分钟到，结束后可以交流做笔记。', TIMESTAMP(@board_tomorrow, '19:00:00'), '大学生活动中心', 2, 5),
    (7, 7, 'sport', '跑步', '周末环校慢跑三公里', '轻松配速，带水，路线上有两处休息点。', GREATEST(TIMESTAMP(@board_saturday, '08:30:00'), TIMESTAMP(@board_tomorrow, '08:30:00')), '西区操场入口', 4, 6),
    (8, 8, 'leisure', '摄影', '带着相机散步拍银杏', '手机和相机都可以，沿图书馆走到北门。', GREATEST(TIMESTAMP(@board_saturday, '15:00:00'), TIMESTAMP(@board_tomorrow, '15:00:00')), '图书馆正门', 3, 4);

CREATE TEMPORARY TABLE recruitment_demo_teams (seq INT PRIMARY KEY, competition_name VARCHAR(64) NOT NULL, name VARCHAR(64) NOT NULL, intro VARCHAR(200) NOT NULL, hours INT NOT NULL, weeks INT NOT NULL);
INSERT INTO recruitment_demo_teams VALUES
    (1, '数学建模竞赛', '校园出行需求预测', '用公开出行数据练习时序预测、可视化和论文协作。', 6, 5),
    (2, '数学建模竞赛', '图书馆座位调度模型', '以合成数据比较不同的预约和候补策略。', 8, 4),
    (3, '挑战杯', '无障碍校园导览', '做可访问的校园路线原型和使用测试。', 5, 8),
    (4, '挑战杯', '校园旧物循环调研', '梳理校内旧物交换流程，验证线下协作方案。', 4, 7),
    (5, '互联网+', '跨校区拼车协作工具', '设计通勤信息和改期通知，完成可用原型。', 7, 6),
    (6, '程序设计竞赛', '算法训练小队', '每周复盘比赛，轮流讲题和维护题解。', 6, 6),
    (7, '创新创业训练', '社团展演排期助手', '验证场地预约、场次冲突和参与者通知。', 4, 8),
    (8, '创新创业训练', '宿舍能耗可视化', '从公开样例数据做成可解释的能耗面板。', 5, 7);

CREATE TEMPORARY TABLE recruitment_demo_roles (
    team_seq INT NOT NULL, seq INT NOT NULL, skill_name VARCHAR(32) NOT NULL,
    opening_count INT NOT NULL, note VARCHAR(200) NOT NULL, PRIMARY KEY (team_seq, seq)
);
INSERT INTO recruitment_demo_roles VALUES
    (1, 1, 'Python', 1, '负责数据清洗与预测基线'), (1, 2, '论文写作', 1, '负责报告结构与结果解释'),
    (2, 1, '数学建模', 1, '建立优化模型并验证约束'), (2, 2, '数据分析', 1, '生成和核对仿真样例'),
    (3, 1, '前端开发', 1, '制作可访问的路线页面'), (3, 2, 'PPT/Demo', 1, '制作成果演示'), (3, 3, '演讲答辩', 1, '整理材料与展示'),
    (4, 1, '数据分析', 1, '整理问卷与访谈样本'),
    (5, 1, '后端开发', 2, '负责匹配状态和消息接口'), (5, 2, '前端开发', 1, '实现乘车与改期页面'),
    (6, 1, '算法竞赛', 2, '维护题库并轮流讲评'), (6, 2, 'Java', 1, '提供 Java 题解'),
    (7, 1, '前端开发', 1, '制作排期界面'), (7, 2, '后端开发', 1, '实现冲突校验'),
    (8, 1, '数据分析', 1, '核对指标和图表'), (8, 2, 'Python', 1, '转换和整理输入数据');

START TRANSACTION;

INSERT INTO unilink_user (id, school_id, email, verified_email, nickname, real_name, identity, auth_status, auth_type, role, created_at, updated_at)
SELECT @board_base + seq, @board_school, CONCAT('demo.buddy.board.', @board_school, '.', seq, '@unilink.local'),
       CONCAT('demo.buddy.board.', @board_school, '.', seq, '@unilink.local'), nickname, CONCAT('招募演示', seq),
       'student', 'approved', 'email', 'user', @board_now, @board_now
FROM recruitment_demo_people WHERE @board_school IS NOT NULL
ON DUPLICATE KEY UPDATE nickname = VALUES(nickname);

INSERT INTO post (id, school_id, author_id, type, title, content, category, activity_time, activity_end_time, location_text,
                  capacity, joined_count, threshold, status, hidden, visibility_mode, activity_project, minimum_people,
                  smart_recruitment, organizer_willingness, match_keywords, created_at, updated_at)
SELECT @board_base + 100 + p.seq, @board_school, @board_base + p.author_seq, 'buddy', p.title, p.content,
       p.category, p.activity_at, DATE_ADD(p.activity_at, INTERVAL 90 MINUTE), p.location, p.capacity,
       p.joined_count, 'any', IF(p.joined_count = p.capacity, 'full', 'recruiting'), FALSE,
       'normal', p.project, 2, FALSE, TRUE, JSON_ARRAY(), @board_now, @board_now
FROM recruitment_demo_posts p WHERE @board_school IS NOT NULL
ON DUPLICATE KEY UPDATE id = post.id;

INSERT INTO post_member (id, school_id, post_id, user_id, state, created_at)
SELECT @board_base + 300 + p.seq * 10 + a.seq, @board_school, @board_base + 100 + p.seq,
       @board_base + a.seq, 'joined', @board_now
FROM recruitment_demo_posts p
JOIN recruitment_demo_people a ON MOD(a.seq - p.author_seq + 8, 8) < p.joined_count
WHERE @board_school IS NOT NULL
ON DUPLICATE KEY UPDATE id = post_member.id;

INSERT INTO team (id, school_id, owner_id, competition_id, name, intro, status, hidden, weekly_hours, duration_weeks, recruit_deadline, created_at, updated_at)
SELECT @board_base + 600 + t.seq, @board_school, @board_base + t.seq, c.id, t.name, t.intro,
       'recruiting', FALSE, t.hours, t.weeks, TIMESTAMP(DATE_ADD(DATE(@board_now), INTERVAL 10 DAY), '21:00:00'),
       @board_now, @board_now
FROM recruitment_demo_teams t JOIN competition c ON c.school_id = @board_school AND c.name = t.competition_name
ON DUPLICATE KEY UPDATE id = team.id;

INSERT INTO team_gap (id, school_id, team_id, skill_tag_id, count, filled, reserved, note, created_at, updated_at)
SELECT @board_base + 800 + r.team_seq * 10 + r.seq, @board_school, t.id, tag.id, r.opening_count, 0, 0, r.note, @board_now, @board_now
FROM recruitment_demo_roles r
JOIN team t ON t.school_id = @board_school AND t.id = @board_base + 600 + r.team_seq
JOIN skill_tag tag ON tag.school_id = @board_school AND tag.name = r.skill_name
ON DUPLICATE KEY UPDATE id = team_gap.id;

INSERT INTO team_member (id, school_id, team_id, user_id, owner, created_at, updated_at)
SELECT @board_base + 700 + seed.seq, @board_school, t.id, t.owner_id, TRUE, @board_now, @board_now
FROM recruitment_demo_teams seed JOIN team t ON t.school_id = @board_school AND t.id = @board_base + 600 + seed.seq
ON DUPLICATE KEY UPDATE id = team_member.id;

COMMIT;

SELECT @board_school AS demo_school_id,
       (SELECT COUNT(*) FROM post WHERE school_id = @board_school AND id BETWEEN @board_base + 101 AND @board_base + 108) AS demo_buddy_posts,
       (SELECT COUNT(*) FROM team WHERE school_id = @board_school AND id BETWEEN @board_base + 601 AND @board_base + 608) AS demo_teams,
       (SELECT COUNT(*) FROM team_gap WHERE school_id = @board_school AND id BETWEEN @board_base + 811 AND @board_base + 889) AS demo_team_roles;
