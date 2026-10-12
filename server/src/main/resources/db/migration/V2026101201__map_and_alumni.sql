-- 功能 1：地图帖 / 时间胶囊 + 校友体系与组队回校。
-- 帖子表补 images（地图帖配图），用户表补 graduation_year（校友批量流转 mock），新增预设校园地点库。

ALTER TABLE post
    ADD COLUMN images JSON NULL;

ALTER TABLE unilink_user
    ADD COLUMN graduation_year INT NULL;

CREATE TABLE map_place (
    id         BIGINT        NOT NULL PRIMARY KEY,
    school_id  BIGINT        NOT NULL,
    name       VARCHAR(64)   NOT NULL,
    lng        DECIMAL(10,7) NOT NULL,
    lat        DECIMAL(10,7) NOT NULL,
    sort       INT           NOT NULL DEFAULT 0,
    created_at DATETIME      NOT NULL,
    updated_at DATETIME      NOT NULL,
    KEY idx_place_school (school_id, sort)
) ENGINE=InnoDB;

-- 为每个已有学校预置通用校园地点（固定 id 段 9xxxxxxx，避免与运行时雪花 id 冲突）
INSERT INTO map_place (id, school_id, name, lng, lat, sort, created_at, updated_at)
SELECT 90000000 + s.id * 10 + p.seq, s.id, p.name, p.lng, p.lat, p.seq, NOW(), NOW()
FROM school s
CROSS JOIN (
    SELECT 0 seq, '图书馆' name, 116.3100000 lng, 39.9600000 lat
    UNION ALL SELECT 1, '第一食堂', 116.3110000, 39.9610000
    UNION ALL SELECT 2, '操场',     116.3120000, 39.9620000
    UNION ALL SELECT 3, '南门',     116.3090000, 39.9590000
    UNION ALL SELECT 4, '教学楼A',  116.3130000, 39.9630000
    UNION ALL SELECT 5, '体育馆',   116.3140000, 39.9640000
    UNION ALL SELECT 6, '湖边',     116.3150000, 39.9650000
    UNION ALL SELECT 7, '礼堂',     116.3160000, 39.9660000
) p;
