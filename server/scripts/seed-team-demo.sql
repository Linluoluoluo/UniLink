-- UniLink 课堂演示：竞赛与科研组队数据（海南大学）。仅用于本地开发库，不通过 Flyway 自动执行。
-- 依赖：已执行 seed-buddy-demo.sql（演示用户 7300000000000000001..16 位于学校 1）。
-- 可重复运行：先删除固定主键范围内的队伍及其岗位、成员、申请、待办，再按「当前时间」重新生成；
--            彩排时现场产生的申请与邀请也会一并清掉。
-- 内容：
--   · 4 支竞赛队伍（数模 / 挑战杯 / 互联网+ / 程序设计）+ 4 支科研队伍（导师科研课题 / 实验室项目 / 学术论文合作 / 创新创业训练）
--   · 林夏、陈屿、周宁的技能卡；林夏目标为「实验室项目」，匹配推荐时「近海水质传感器数据平台」排第一
--   · 林夏当队长的「校园活动推荐算法」：陈屿、周宁各有一条待审岗位申请，林夏「我的安排 → 待处理」有「岗位申请」待办
-- 用法：Get-Content server/scripts/seed-team-demo.sql | mysql -uroot --default-character-set=utf8mb4 unilink_leo

SET NAMES utf8mb4;
SET @school_id := 1;
SET @now := DATE_ADD(UTC_TIMESTAMP(), INTERVAL 8 HOUR);
SET @deadline := TIMESTAMP(DATE_ADD(DATE(@now), INTERVAL 14 DAY), '21:00:00');
SET @team_min := 7800000000000000001;
SET @team_max := 7800000000000000099;

-- ===== 清理旧演示数据（含彩排时现场产生的申请、邀请与待办） =====
DELETE FROM workflow_audit WHERE school_id=@school_id AND kind IN ('team-decision', 'invitation') AND ref_id IN (
    SELECT id FROM (SELECT id FROM team_application WHERE team_id BETWEEN @team_min AND @team_max) x);
DELETE FROM workflow_audit WHERE school_id=@school_id AND kind='team-cancel' AND ref_id BETWEEN @team_min AND @team_max;
DELETE FROM workflow_notice WHERE school_id=@school_id AND kind='invitation' AND ref_id IN (
    SELECT id FROM (SELECT id FROM team_application WHERE team_id BETWEEN @team_min AND @team_max) x);
DELETE FROM workflow_notice WHERE school_id=@school_id AND kind IN ('application', 'team-cancelled')
    AND ref_id BETWEEN @team_min AND @team_max;
DELETE FROM team_application WHERE team_id BETWEEN @team_min AND @team_max;
DELETE FROM team_member WHERE team_id BETWEEN @team_min AND @team_max;
DELETE FROM team_gap WHERE team_id BETWEEN @team_min AND @team_max;
DELETE FROM team WHERE id BETWEEN @team_min AND @team_max;

-- ===== 技能卡（匹配推荐依据） =====
INSERT INTO team_profile (user_id, school_id, skill_tags, weekly_hours, target_event, created_at, updated_at) VALUES
(7300000000000000001, @school_id, JSON_ARRAY('Python', '数据分析', '后端开发'), 8, '实验室项目', @now, @now),
(7300000000000000002, @school_id, JSON_ARRAY('前端开发', 'Java'), 6, '互联网+', @now, @now),
(7300000000000000003, @school_id, JSON_ARRAY('演讲答辩', '论文写作', 'PPT/Demo'), 4, '挑战杯', @now, @now)
ON DUPLICATE KEY UPDATE school_id=VALUES(school_id), skill_tags=VALUES(skill_tags), weekly_hours=VALUES(weekly_hours),
    target_event=VALUES(target_event), updated_at=VALUES(updated_at);

-- ===== 队伍：竞赛 1–4，科研 5–8，林夏的队伍 9 =====
-- created_at 依次错开，列表按发布时间倒序时竞赛与科研穿插出现。
INSERT INTO team (id, school_id, owner_id, competition_id, name, intro, status, hidden,
    weekly_hours, duration_weeks, recruit_deadline, created_at, updated_at)
SELECT d.id, @school_id, d.owner_id, c.id, d.name, d.intro, 'recruiting', FALSE,
       d.hours, d.weeks, @deadline, DATE_SUB(@now, INTERVAL d.age_minutes MINUTE), @now
FROM (
    SELECT 7800000000000000001 AS id, 7300000000000000010 AS owner_id, '数学建模竞赛' AS comp, '台风路径与降雨量预测' AS name,
           '用海南近十年台风公开数据做路径与降雨预测，目标国赛和美赛。' AS intro, 8 AS hours, 6 AS weeks, 300 AS age_minutes
    UNION ALL SELECT 7800000000000000002, 7300000000000000006, '挑战杯', '自贸港跨境数据合规调研',
           '法学和计算机交叉，调研自贸港企业跨境数据流动的合规痛点并给出建议。', 5, 10, 240
    UNION ALL SELECT 7800000000000000003, 7300000000000000007, '互联网+', '校园二手教材循环平台',
           '按课程把每学期闲置教材匹配给下一届，验证定价与回收模式。', 6, 8, 180
    UNION ALL SELECT 7800000000000000004, 7300000000000000011, '程序设计竞赛', 'ICPC 区域赛训练队',
           '每周两次模拟赛，轮流讲题，维护队内题解库。', 6, 12, 120
    UNION ALL SELECT 7800000000000000005, 7300000000000000008, '导师科研课题', '热带作物病害图像识别',
           '跟随植保方向导师，用深度学习识别橡胶树和槟榔叶片病害。', 6, 16, 270
    UNION ALL SELECT 7800000000000000006, 7300000000000000016, '实验室项目', '近海水质传感器数据平台',
           '实验室在东寨港布设了水质传感器，需要把实时数据接入监测平台。', 8, 12, 210
    UNION ALL SELECT 7800000000000000007, 7300000000000000005, '学术论文合作', '大学生睡眠与学业表现实证研究',
           '基于问卷和课程成绩做计量分析，目标投稿校级学报。', 4, 10, 150
    UNION ALL SELECT 7800000000000000008, 7300000000000000014, '创新创业训练', '教学楼共享雨伞借还',
           '在教学楼之间投放共享雨伞，用小程序扫码借还，申报大创项目。', 5, 8, 90
    UNION ALL SELECT 7800000000000000009, 7300000000000000001, '实验室项目', '校园活动推荐算法',
           '实验室的图神经网络推荐课题，模型已跑通，需要补齐演示页面和中期答辩。', 6, 10, 60
) d
JOIN competition c ON c.school_id=@school_id AND c.name=d.comp;

-- ===== 招募岗位（技能 + 职责 + 名额）=====
INSERT INTO team_gap (id, school_id, team_id, skill_tag_id, count, filled, reserved, note, created_at, updated_at)
SELECT d.id, @school_id, d.team_id, s.id, d.seats, d.filled, 0, d.note, @now, @now
FROM (
    SELECT 7810000000000000011 AS id, 7800000000000000001 AS team_id, 'Python' AS skill, 1 AS seats, 0 AS filled, '数据清洗与预测模型实现' AS note
    UNION ALL SELECT 7810000000000000012, 7800000000000000001, '论文写作', 1, 0, '英文论文撰写与排版'
    UNION ALL SELECT 7810000000000000021, 7800000000000000002, '数据分析', 2, 1, '问卷与访谈数据整理'
    UNION ALL SELECT 7810000000000000022, 7800000000000000002, 'PPT/Demo', 1, 0, '成果展示与答辩材料'
    UNION ALL SELECT 7810000000000000031, 7800000000000000003, '前端开发', 1, 0, '小程序页面与交互'
    UNION ALL SELECT 7810000000000000032, 7800000000000000003, '后端开发', 1, 0, '订单与匹配接口'
    UNION ALL SELECT 7810000000000000041, 7800000000000000004, '算法竞赛', 2, 1, '图论与动态规划方向'
    UNION ALL SELECT 7810000000000000042, 7800000000000000004, 'Java', 1, 0, '维护 Java 模板库'
    UNION ALL SELECT 7810000000000000051, 7800000000000000005, 'Python', 1, 0, '训练与评估图像分类模型'
    UNION ALL SELECT 7810000000000000052, 7800000000000000005, '数据分析', 1, 0, '标注质量检查与结果统计'
    UNION ALL SELECT 7810000000000000061, 7800000000000000006, '后端开发', 1, 0, '传感器数据接入与存储'
    UNION ALL SELECT 7810000000000000062, 7800000000000000006, '前端开发', 1, 0, '水质监测大屏'
    UNION ALL SELECT 7810000000000000071, 7800000000000000007, '数据分析', 1, 0, '回归分析与稳健性检验'
    UNION ALL SELECT 7810000000000000072, 7800000000000000007, '论文写作', 1, 0, '文献综述与讨论部分'
    UNION ALL SELECT 7810000000000000081, 7800000000000000008, '前端开发', 1, 0, '扫码借还页面与交互'
    UNION ALL SELECT 7810000000000000082, 7800000000000000008, 'PPT/Demo', 1, 0, '路演材料'
    UNION ALL SELECT 7810000000000000091, 7800000000000000009, '前端开发', 1, 0, '推荐结果演示页面'
    UNION ALL SELECT 7810000000000000092, 7800000000000000009, '演讲答辩', 1, 0, '中期答辩与汇报'
) d
JOIN skill_tag s ON s.school_id=@school_id AND s.name=d.skill;

-- ===== 成员：每队队长 + 两个已补上的岗位 =====
INSERT INTO team_member (id, school_id, team_id, user_id, owner, gap_id, created_at, updated_at)
SELECT 7820000000000000000 + (t.id - 7800000000000000000) * 10, @school_id, t.id, t.owner_id, TRUE, NULL, t.created_at, @now
FROM team t WHERE t.id BETWEEN @team_min AND @team_max;

INSERT INTO team_member (id, school_id, team_id, user_id, owner, gap_id, created_at, updated_at) VALUES
(7820000000000000021, @school_id, 7800000000000000002, 7300000000000000015, FALSE, 7810000000000000021, DATE_SUB(@now, INTERVAL 200 MINUTE), @now),
(7820000000000000041, @school_id, 7800000000000000004, 7300000000000000013, FALSE, 7810000000000000041, DATE_SUB(@now, INTERVAL 100 MINUTE), @now);

-- ===== 林夏队伍的两条待审申请 + 队长待办 =====
INSERT INTO team_application (id, school_id, team_id, user_id, skill_tags, statement, status, gap_id,
    availability, portfolio_url, created_at, updated_at) VALUES
(7830000000000000001, @school_id, 7800000000000000009, 7300000000000000002, JSON_ARRAY('前端开发', 'Java'),
 '做过两个 Vue 项目，可以负责推荐结果的演示页面。', 'pending', 7810000000000000091,
 '周二、周四晚上，周末全天', NULL, DATE_SUB(@now, INTERVAL 40 MINUTE), DATE_SUB(@now, INTERVAL 40 MINUTE)),
(7830000000000000002, @school_id, 7800000000000000009, 7300000000000000003, JSON_ARRAY('演讲答辩', '论文写作'),
 '外院辩论队成员，可以负责中期答辩和英文摘要。', 'pending', 7810000000000000092,
 '工作日 19:00 以后', NULL, DATE_SUB(@now, INTERVAL 25 MINUTE), DATE_SUB(@now, INTERVAL 25 MINUTE));

INSERT INTO workflow_notice (id, school_id, user_id, kind, ref_id, title, message, state, created_at, updated_at) VALUES
(7840000000000000001, @school_id, 7300000000000000001, 'application', 7800000000000000009, '校园活动推荐算法',
 '有新的岗位申请，请前往队伍审批', 'pending', DATE_SUB(@now, INTERVAL 25 MINUTE), DATE_SUB(@now, INTERVAL 25 MINUTE))
ON DUPLICATE KEY UPDATE title=VALUES(title), message=VALUES(message), state='pending', updated_at=VALUES(updated_at);

SELECT
    (SELECT COUNT(*) FROM team t JOIN competition c ON c.id=t.competition_id
      WHERE t.id BETWEEN @team_min AND @team_max AND c.category='competition') AS competition_teams,
    (SELECT COUNT(*) FROM team t JOIN competition c ON c.id=t.competition_id
      WHERE t.id BETWEEN @team_min AND @team_max AND c.category='research') AS research_teams,
    (SELECT COUNT(*) FROM team_gap WHERE team_id BETWEEN @team_min AND @team_max) AS roles,
    (SELECT COUNT(*) FROM team_application WHERE team_id BETWEEN @team_min AND @team_max AND status='pending') AS pending_applications;
