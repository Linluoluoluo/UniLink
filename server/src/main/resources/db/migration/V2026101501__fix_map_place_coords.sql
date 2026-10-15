-- 功能 1 修正：预设校园地点库坐标由北京 mock 值改为海南大学海甸校区真实位置
-- （坐标取自 OpenStreetMap 海南提取 data/hainan-261014.osm.pbf，见 docs/01-map-osm-tiles.md）
-- 原 V2026101201 迁移已合入 main 不可修改，按增量修正；sort 对应每校 8 个地点。

UPDATE map_place SET name = '一号教学楼', lng = 110.3276060, lat = 20.0607100 WHERE sort = 0;
UPDATE map_place SET name = '五号食堂',   lng = 110.3241470, lat = 20.0584500 WHERE sort = 1;
UPDATE map_place SET name = '思源学堂',   lng = 110.3222300, lat = 20.0592640 WHERE sort = 2;
UPDATE map_place SET name = '南门',       lng = 110.3322700, lat = 20.0528230 WHERE sort = 3;
UPDATE map_place SET name = '行政楼',     lng = 110.3281860, lat = 20.0602660 WHERE sort = 4;
UPDATE map_place SET name = '体育馆',     lng = 110.3195350, lat = 20.0560170 WHERE sort = 5;
UPDATE map_place SET name = '东坡湖',     lng = 110.3291670, lat = 20.0603360 WHERE sort = 6;
UPDATE map_place SET name = '西门',       lng = 110.3157060, lat = 20.0593940 WHERE sort = 7;
