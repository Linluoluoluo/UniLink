# 01 地图：OpenStreetMap 矢量瓦片（PMTiles）方案

> 2026-10-15 队长决策：地图渲染由原「高德开放平台 App 端 map 组件」改为 OpenStreetMap 数据自建，并升级为**矢量瓦片按需加载**（与 openstreetmap.org 同机制：z0-14 瓦片 + 高 zoom overzoom，视野移动/缩放时实时加载）。实现位于 `feat/01-map`。

## 数据来源与许可

- OpenStreetMap，ODbL 协议：可自由使用与再分发
- 瓦片按 OpenMapTiles schema 生成（Planetiler openmaptiles profile），**地图页面必须展示署名「© OpenMapTiles © OpenStreetMap contributors」**（已在地图页 legend 与 AttributionControl 中展示）
- 源数据：`data/hainan-261014.osm.pbf`（Geofabrik 海南提取，2026-10-14，约 9.4 MB，**不入库**，仅用于重建瓦片）
- **矢量瓦片 `app/src/static/map/hainan.pmtiles`（25 MB）已入库，clone 后无需任何额外步骤即可直接使用地图**；下方「瓦片生成管道」仅在需要用新数据重建时执行
- 源数据与工具（pbf、JDK、Planetiler jar、水域多边形）**均不入 git**（`data/` 在根 `.gitignore`），新环境需要重建时按本文管道操作

## 目录约定（实际落地）

```
data/                                # 本地数据与工具（gitignore，仅重建时需要）
  hainan-261014.osm.pbf              # OSM 源数据（海南提取）
  hainan.pmtiles                     # 生成的矢量瓦片（约 25 MB，z0-14 全要素）
  sources/water-polygons-split-3857.zip  # Planetiler 水域多边形资源（约 888 MB）
  tools/planetiler.jar               # Planetiler v0.10.2 fat jar（需 Java 21）
  tools/jdk21/                       # 免安装 JDK 21（仅用于跑 Planetiler）
  tools/mm/ + osmium-env/            # 早期 GeoJSON 方案残留，可删除
app/src/static/map/hainan.pmtiles    # 矢量瓦片（**已入库**，clone 即用）
app/src/pages/map/viewer.vue         # 地图页（MapLibre GL + pmtiles 协议，H5）
```

## 瓦片生成管道（仅在需要重建时执行）

1. **工具准备**（Windows）：
   - Planetiler fat jar：从 https://github.com/onthegomap/planetiler/releases 下载 `planetiler.jar` 到 `data/tools/`（校验 sha256）
   - JDK 21（Planetiler 0.10.2 需要，系统仅有 JDK 8/17）：从 Adoptium 下载 zip 版解压到 `data/tools/jdk21/`（免安装，不污染系统）
2. **水域多边形资源**（海面渲染依赖，约 888 MB；直连 osmdata.openstreetmap.de 下载约 78 秒，走代理仅 ~370KB/s 不推荐）：
   ```powershell
   $ProgressPreference='SilentlyContinue'
   Invoke-WebRequest -Uri "https://osmdata.openstreetmap.de/download/water-polygons-split-3857.zip" -OutFile "data\sources\water-polygons-split-3857.zip" -UseBasicParsing
   ```
3. **生成 PMTiles**（约 2 分钟）：
   ```powershell
   & "data\tools\jdk21\bin\java.exe" -Xmx3g -jar "data\tools\planetiler.jar" `
     --download --osm-path "data\hainan-261014.osm.pbf" --output "data\hainan.pmtiles"
   ```
   （`--download` 会校验 `data/sources/` 缓存；其余小资源直连下载）
4. **部署到前端**：复制为 `app/src/static/map/hainan.pmtiles` 并提交

## 前端实现

- `pmtiles` npm 包：`addProtocol('pmtiles', new Protocol().tile)`，source 为 `{ type: 'vector', url: 'pmtiles:///static/map/hainan.pmtiles' }`
- MapLibre 按**视野与缩放级别实时请求瓦片**（HTTP Range，vite dev server 原生支持 206 Partial Content，生产部署需确认 web 服务器支持 Range）
- style 自建（OpenMapTiles 图层：water / landcover / landuse / park / building / waterway / boundary / transportation / place / poi / transportation_name）
- 地名用 MapLibre ≥ 5.11 的**本地字体**渲染（省略 glyphs，无需 SDF 字体文件）；瓦片内相邻建筑自动合并为 multipolygon（视觉不变）
- 帖子 pin 用 DOM Marker（业务数据）；地图页不单独标注预设地点
- **vite.config.ts 注意**：`optimizeDeps.exclude: ['maplibre-gl']` 必须保留——预构建会破坏 MapLibre 的 Web Worker 导致地图空白（2026-10-15 实测）

## 三端策略

- **H5：已实现**（`app/src/pages/map/viewer.vue`，地图帖列表页「🗺 地图视图」进入；初始视野全岛，「⌖ 回到校园」一键飞回海甸校区）
- 安卓 / iOS / 鸿蒙：当前降级显示预设地点列表；后续计划 web-view 嵌 H5 地图页，若鸿蒙 ArkWeb WebGL 受限则维持降级方案
