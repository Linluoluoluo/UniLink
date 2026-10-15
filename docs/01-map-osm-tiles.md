# 01 地图：OpenStreetMap 自建瓦片方案

> 2026-10-15 队长决策：地图渲染由原「高德开放平台 App 端 map 组件」改为 OpenStreetMap 数据自建瓦片。本文档记录数据管道与目录约定，实现随 `feat/01-map` 分支推进，未完成项以「待办」标注。

## 数据来源

- OpenStreetMap，ODbL 协议：可自由使用与再分发，产品需保留「© OpenStreetMap contributors」署名
- 当前源数据：`data/hainan-261014.osm.pbf`（海南地区提取，约 9.4 MB）
- 源数据与瓦片产物**均不入 git**（`data/` 已加入 `.gitignore`），新环境按本文管道重新获取/生成

## 目录约定

```
data/                      # 本地数据目录（gitignore，不入库）
  hainan-261014.osm.pbf    # OSM 源数据（海南提取）
  hainan.pmtiles           # TileMaker 生成的矢量瓦片（构建产物，待生成）
```

## 数据管道（待办）

1. **范围提取**：如需缩小到校园周边，用 osmium 按 bbox 从海南提取中裁剪
2. **生成瓦片**：TileMaker + OpenMapTiles schema 输出单文件 PMTiles（支持 HTTP Range 请求，无需瓦片服务器）
3. **托管**：开发期由静态目录直接提供（vite dev server 或 server 静态资源）；App 三端可内置 PMTiles 实现离线
4. **前端渲染**：MapLibre GL JS + pmtiles 协议插件

## 三端策略

- H5：直接渲染（日常联调入口）
- 安卓 / iOS：web-view 嵌同一 H5 地图页
- 鸿蒙：同上；若 ArkWeb 的 WebGL 实测受限，按 functions.md 降级为「预设地点库 + 列表展示」

## 迁移边界

- 现有 `/map/places` 预设地点库接口与帖子接口**不动**，本方案只替换地图渲染层
- 原高德方案废弃，不再申请 key；帖子数据模型无变化
