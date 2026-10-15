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
  hainan-base.osm.pbf / .geojson     # 全省主干要素中间产物
  haidian*.osm.pbf / .geojson        # 海甸岛裁剪中间产物
  tools/                             # micromamba + osmium-tool 环境
app/src/static/map/hainan.json       # 全省主干数据（低 zoom 层，约 13.4 MB，gitignore）
app/src/static/map/campus.json       # 海甸岛细节数据（minzoom 13 层，约 2.5 MB，gitignore）
app/src/pages/map/viewer.vue         # 地图页（MapLibre GL，H5）
```

## 数据管道（已落地）

一条命令重建：`node scripts/build-map.mjs`（脚本固化以下步骤）：

1. **工具准备**（Windows，一次性）：下载 micromamba 单文件到 `data/tools/`，从 conda-forge 安装 osmium-tool：
   ```powershell
   & "data\tools\mm\Library\bin\micromamba.exe" create -y -p "$PWD\data\tools\osmium-env" -c conda-forge osmium-tool
   ```
2. **hainan.json（全省主干）**：tags-filter 过滤 motorway~secondary 主干道 / 水域 / 海岸线 / 森林 / city·county·town 地名节点 → 导出 GeoJSON
3. **campus.json（海甸岛细节）**：bbox 裁剪（110.27,20.01 - 110.37,20.09，complete_ways）→ 全量道路 / 建筑 / 水域 / 绿地 / 地名节点 → 导出
4. **海岸线拼岛环**：coastline LineStrings 按首尾坐标拼接成闭合环生成陆地多边形（`properties.land=island`；hainan 端含海南本岛 + 394 个离岛，campus 端 6 个）——背景为海蓝色、陆地多边形覆盖其上，海面即背景色
5. **瘦身**：properties 走 tag 白名单（name/highway/natural/waterway/landuse/leisure/place/building/land），坐标降为 5 位小数（约 1.1 米精度）

地名标注：MapLibre GL JS ≥ 5.11 支持省略 `glyphs` 用**本地字体**渲染（本项目 maplibre-gl 6.x），中文无需 SDF 字体文件。symbol 层按 zoom 分级：市级地名 5.5+ / 县镇 8+ / 主干道名 10+ / 校园区地名 12+ / 水域名 13+ / 道路名 15.2+ / 建筑名 16+。地图页不再单独标注预设地点（OSM 原生地名已覆盖），仅保留帖子 pin。

部署提示：`hainan.json` 约 13.4 MB，生产环境 web 服务器务必开启 gzip（JSON 重复结构压缩率高，通常可压至 4 MB 左右）；开发环境本地传输无影响。

## 三端策略

- **H5：已实现**（`app/src/pages/map/viewer.vue`，地图帖列表页「🗺 地图视图」进入）
- 安卓 / iOS / 鸿蒙：当前降级显示预设地点列表；后续计划 web-view 嵌 H5 地图页，若鸿蒙 ArkWeb WebGL 受限则维持降级方案
- PMTiles 矢量瓦片（TileMaker）为后续数据量增长时的可选升级路线

## 迁移边界

- `/map/places` 预设地点库接口与帖子接口不动；本方案只替换地图渲染层
- 预设地点坐标已由北京 mock 修正为海南大学海甸校区真实位置（`V2026101501__fix_map_place_coords.sql`，坐标取自 OSM）
- `MapService.list` 空标签校验修复：空 tag 视为「全部」而非非法（前端「全部」筛选与地图页拉帖依赖此行为）
