-- 校园互动与信息聚合：
-- 1) 统一评论表（树洞匿名评论 / 地图帖实名评论共用，延续「统一帖子底座」）
-- 2) 地图帖点赞、树洞话题、评论计数
-- 3) 功能 7 校园信息聚合（教务 / 讲座 / 招聘 / 后勤）+ 预置演示数据
-- 4) 演示学校名称落地为海南大学（地图点位本就是海甸校区坐标）

ALTER TABLE post ADD COLUMN topic VARCHAR(16) NULL;
ALTER TABLE post ADD COLUMN like_count INT NOT NULL DEFAULT 0;
ALTER TABLE post ADD COLUMN comment_count INT NOT NULL DEFAULT 0;
ALTER TABLE post ADD COLUMN last_commented_at DATETIME NULL;

CREATE TABLE post_like (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    post_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    UNIQUE KEY uk_like_post_user (post_id, user_id),
    KEY idx_like_school_user_post (school_id, user_id, post_id)
) ENGINE=InnoDB;

CREATE TABLE post_comment (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    post_id BIGINT NOT NULL,
    author_id BIGINT NOT NULL,
    content VARCHAR(500) NOT NULL,
    anonymous_name VARCHAR(32) NULL,
    reply_to_name VARCHAR(32) NULL,
    hidden BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME NOT NULL,
    KEY idx_comment_post_time (school_id, post_id, created_at, id),
    KEY idx_comment_post_author (school_id, post_id, author_id)
) ENGINE=InnoDB;

CREATE TABLE info_item (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    category VARCHAR(16) NOT NULL,
    source VARCHAR(64) NOT NULL,
    title VARCHAR(120) NOT NULL,
    content TEXT NULL,
    link VARCHAR(500) NULL,
    location_text VARCHAR(120) NULL,
    event_time DATETIME NULL,
    pinned BOOLEAN NOT NULL DEFAULT FALSE,
    hidden BOOLEAN NOT NULL DEFAULT FALSE,
    favorite_count INT NOT NULL DEFAULT 0,
    published_at DATETIME NOT NULL,
    created_by BIGINT NULL,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    KEY idx_info_school_category_time (school_id, hidden, category, published_at),
    KEY idx_info_school_event (school_id, event_time)
) ENGINE=InnoDB;

CREATE TABLE info_favorite (
    id BIGINT NOT NULL PRIMARY KEY,
    school_id BIGINT NOT NULL,
    info_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    UNIQUE KEY uk_info_favorite (info_id, user_id),
    KEY idx_info_favorite_user (school_id, user_id, created_at)
) ENGINE=InnoDB;

UPDATE school SET name='海南大学', email_domain='hainanu.edu.cn', updated_at=NOW() WHERE id=1;
UPDATE school SET name='海南师范大学', email_domain='hainnu.edu.cn', updated_at=NOW() WHERE id=2;

-- 预置 mock 信息（功能 7 要求「管理后台录入 + 预置 mock 数据」），时间相对迁移执行日计算
INSERT INTO info_item (id, school_id, category, source, title, content, link, location_text, event_time, pinned, published_at, created_at, updated_at) VALUES
(88000000000000101, 1, 'academic', '教务处', '关于本学期期末考试安排及考场纪律的通知',
 '各学院、各位同学：本学期期末考试将于第 18 周起陆续进行。请同学们登录教务系统查询个人考试安排，携带学生证与身份证按时参加考试。考试期间严禁携带手机等电子设备进入考场，违纪行为将按学校相关规定处理。', NULL, NULL, NULL, TRUE,
 DATE_SUB(NOW(), INTERVAL 3 HOUR), NOW(), NOW()),
(88000000000000102, 1, 'academic', '教务处', '辅修专业与微专业报名开始',
 '面向全日制本科二年级学生开放辅修专业、微专业报名，涵盖人工智能、数字经济、国际旅游管理等方向。报名截止时间请留意教务系统公告，名额有限。', NULL, NULL, NULL, FALSE,
 DATE_SUB(NOW(), INTERVAL 1 DAY), NOW(), NOW()),
(88000000000000103, 1, 'academic', '学生工作部', '国家奖学金、国家励志奖学金评审结果公示',
 '经个人申请、学院推荐、学校评审，现将本学年国家奖学金、国家励志奖学金拟获奖学生名单予以公示，公示期 5 个工作日。如有异议，请在公示期内向学生工作部反映。', NULL, NULL, NULL, FALSE,
 DATE_SUB(NOW(), INTERVAL 2 DAY), NOW(), NOW()),
(88000000000000201, 1, 'lecture', '计算机科学与技术学院', '人工智能前沿讲座：大模型如何走进科研与课堂',
 '本期讲座介绍大语言模型的基本原理、在科研辅助与课程学习中的应用案例，以及使用中的学术规范问题。现场设互动问答环节，欢迎各专业同学参加。', NULL, '思源学堂', TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 2 DAY), '19:00:00'), FALSE,
 DATE_SUB(NOW(), INTERVAL 5 HOUR), NOW(), NOW()),
(88000000000000202, 1, 'lecture', '海洋科学与工程学院', '热带海洋与珊瑚礁生态保护公开课',
 '结合海南岛周边海域的科考经历，讲述珊瑚礁生态系统现状与保护行动，现场可报名参与下学期海岸志愿清洁活动。', NULL, '图书馆报告厅', TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 3 DAY), '15:00:00'), FALSE,
 DATE_SUB(NOW(), INTERVAL 1 DAY), NOW(), NOW()),
(88000000000000203, 1, 'lecture', '研究生院', '考研与保研经验分享会',
 '邀请往届成功上岸和推免的学长学姐分享备考规划、复试准备与导师联系经验，会后可自由交流。', NULL, '大学生活动中心', TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 4 DAY), '19:30:00'), FALSE,
 DATE_SUB(NOW(), INTERVAL 2 DAY), NOW(), NOW()),
(88000000000000301, 1, 'job', '就业指导中心', '冬季校园综合双选会（海甸校区）',
 '本次双选会预计邀请百余家用人单位进场，涵盖互联网、旅游、金融、教育、农业科技等行业。请同学们提前准备简历，着正装参加。', NULL, '体育馆', TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 5 DAY), '09:00:00'), TRUE,
 DATE_SUB(NOW(), INTERVAL 6 HOUR), NOW(), NOW()),
(88000000000000302, 1, 'job', '就业指导中心', '自贸港重点企业寒假实习岗位征集',
 '汇总海南自由贸易港多家企业的寒假实习岗位，方向包括软件开发、数据分析、跨境电商运营、酒店管理等，可在就业信息网投递。', NULL, NULL, NULL, FALSE,
 DATE_SUB(NOW(), INTERVAL 3 DAY), NOW(), NOW()),
(88000000000000401, 1, 'logistics', '后勤保障处', '海甸校区部分宿舍区计划停水通知',
 '因供水管网检修，部分宿舍区将于本周六 8:00—14:00 暂停供水，请同学们提前做好储水准备，给大家带来不便敬请谅解。', NULL, '学生宿舍区', TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 5 DAY), '08:00:00'), FALSE,
 DATE_SUB(NOW(), INTERVAL 8 HOUR), NOW(), NOW()),
(88000000000000402, 1, 'logistics', '饮食服务中心', '五号食堂二楼新窗口试营业',
 '五号食堂二楼新增海南特色粉面与轻食窗口，试营业期间部分菜品享受优惠，欢迎同学们品尝并提出意见。', NULL, '五号食堂', NULL, FALSE,
 DATE_SUB(NOW(), INTERVAL 1 DAY), NOW(), NOW()),
(88000000000000403, 1, 'logistics', '网络与信息中心', '校园网核心设备夜间维护公告',
 '为提升校园网稳定性，将于本周三 0:00—6:00 对核心网络设备进行维护，期间校园网可能出现短时中断。', NULL, NULL, TIMESTAMP(DATE_ADD(CURDATE(), INTERVAL 3 DAY), '00:00:00'), FALSE,
 DATE_SUB(NOW(), INTERVAL 2 DAY), NOW(), NOW()),
(88000000000000901, 2, 'academic', '教务处', '【海南师范大学】期末考试安排通知',
 '此条用于演示跨校数据隔离：海南大学账号不应看到本条信息。', NULL, NULL, NULL, FALSE,
 DATE_SUB(NOW(), INTERVAL 1 DAY), NOW(), NOW());
