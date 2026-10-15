# 01 地图：OpenStreetMap 自建瓦片方案

> 2026-10-15 队长决策：地图渲染由原「高德开放平台 App 端 map 组件」改为 OpenStreetMap 数据自建。本文档记录数据管道、目录约定与实施状态；实现位于 `feat/01-map`。

## 数据来源

- OpenStreetMap，ODbL 协议：可自由使用与再分发，产品需保留「© OpenStreetMap contributors」署名（地图页右下角已展示）
- 源数据：`data/hainan-261014.osm.pbf`（Geofabrik 海南提取，2026-10-14，约 9.4 MB）
- 源数据与工具**均不入 git**（`data/` 已在根 `.gitignore`），新环境按本文管道重新生成

## 目录约定（实际落地）

```
data/                                # 本地数据与工具（gitignore）
  hainan-261014.osm.pbf              # OSM 源数据（海南提取）
  haidian.osm.pbf                    # 海甸岛 bbox 裁剪结果
  haidian-filtered.osm.pbf           # 要素类型过滤结果
  haidian-slim.geojson               # 导出的 GeoJSON（去 attributes）
  tools/                             # micromamba + osmium-tool 环境
app/src/static/map/campus.json       # 前端消费的地图数据（gitignore，构建时原样复制到产物 static/map/）
app/src/pages/map/viewer.vue         # 地图页（MapLibre GL，H5）
```

## 数据管道（已落地）

采用 **GeoJSON 路线**（单校园范围数据量小，无需瓦片服务器与 CJK 字体资源）：

1. **工具准备**（Windows）：下载 micromamba 单文件到 `data/tools/`，从 conda-forge 安装 osmium-tool：
   ```powershell
   & "data\tools\mm\Library\bin\micromamba.exe" create -y -p "$PWD\data\tools\osmium-env" -c conda-forge osmium-tool
   ```
2. **bbox 裁剪**（海甸岛）：
   ```powershell
   & "data\tools\mm\Library\bin\micromamba.exe" run -p "$PWD\data\tools\osmium-env" osmium extract --bbox 110.27,20.01,110.37,20.09 data\hainan-261014.osm.pbf -o data\haidian.osm.pbf --strategy complete_ways --overwrite
   ```
3. **要素过滤**（道路 / 建筑 / 水域 / 绿地）：
   ```powershell
   ... osmium tags-filter data\haidian.osm.pbf w/highway w/building w/natural=water w/natural=wood w/natural=scrub w/landuse=grass w/landuse=forest w/landuse=meadow w/landuse=recreation_ground w/leisure=park w/leisure=pitch w/leisure=garden w/waterway -o data\haidian-filtered.osm.pbf --overwrite
   ```
4. **导出 GeoJSON**（`data/tools/export-config.json` 关闭 id/版本等 attributes）→ 复制为 `app/src/static/map/campus.json`（约 2.9 MB）

地名与帖子标注用 MapLibre DOM Marker/Popup 渲染（浏览器字体，无 glyphs 依赖）。

## 三端策略

- **H5：已实现**（`app/src/pages/map/viewer.vue`，地图帖列表页「🗺 地图视图」进入）
- 安卓 / iOS / 鸿蒙：当前降级显示预设地点列表；后续计划 web-view 嵌 H5 地图页，若鸿蒙 ArkWeb WebGL 受限则维持降级方案
- PMTiles 矢量瓦片（TileMaker）为后续数据量增长时的可选升级路线

## 迁移边界

- `/map/places` 预设地点库接口与帖子接口不动；本方案只替换地图渲染层
- 预设地点坐标已由北京 mock 修正为海南大学海甸校区真实位置（`V2026101501__fix_map_place_coords.sql`，坐标取自 OSM）
- `MapService.list` 空标签校验修复：空 tag 视为「全部」而非非法（前端「全部」筛选与地图页拉帖依赖此行为）
