// 01 地图数据管道：从 data/hainan-261014.osm.pbf 生成
//   app/src/static/map/hainan.json（全省主干，低 zoom）与 app/src/static/map/campus.json（海甸岛细节，高 zoom）
// 用法：node scripts/build-map.mjs（详见 docs/01-map-osm-tiles.md）
import { spawnSync } from 'node:child_process'
import { existsSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = join(dirname(fileURLToPath(import.meta.url)), '..')
const mm = join(root, 'data', 'tools', 'mm', 'Library', 'bin', 'micromamba.exe')
const env = join(root, 'data', 'tools', 'osmium-env')
const source = join(root, 'data', 'hainan-261014.osm.pbf')
const exportConfig = join(root, 'data', 'tools', 'export-config.json')
const staticDir = join(root, 'app', 'src', 'static', 'map')

// 海甸岛 bbox
const BBOX = '110.27,20.01,110.37,20.09'
// GeoJSON 输出保留的 tag 白名单
const KEEP_TAGS = ['name', 'highway', 'natural', 'waterway', 'landuse', 'leisure', 'place', 'building']
// 坐标精度（小数位，5 位约 1.1 米）
const COORD_PRECISION = 5

function osmium(...args) {
  const result = spawnSync(mm, ['run', '-p', env, 'osmium', ...args], { cwd: root, encoding: 'utf8' })
  if (result.status !== 0) {
    throw new Error(`osmium ${args.join(' ')} failed: ${result.stderr}`)
  }
}

function loadExportConfig() {
  writeFileSync(exportConfig, JSON.stringify({
    attributes: {
      type: false, id: false, version: false,
      timestamp: false, changeset: false, user: false, uid: false,
    },
  }))
}

// 精简 properties（白名单）+ 坐标降精度
function slimFeatures(features) {
  const round = (value) => Math.round(value * 10 ** COORD_PRECISION) / 10 ** COORD_PRECISION
  const slimCoords = (coords) => {
    if (typeof coords[0] === 'number') return [round(coords[0]), round(coords[1])]
    return coords.map(slimCoords)
  }
  return features.map((feature) => {
    const properties = {}
    for (const key of KEEP_TAGS) {
      if (feature.properties && feature.properties[key] !== undefined) properties[key] = feature.properties[key]
    }
    if (feature.properties && feature.properties.land) properties.land = feature.properties.land
    return {
      type: 'Feature',
      geometry: { type: feature.geometry.type, coordinates: slimCoords(feature.geometry.coordinates) },
      properties,
    }
  })
}

// 把 coastline LineStrings 拼成闭合环；环内即陆地。maxSqDeg 过滤过大的残段（裁剪切碎的大陆岸线）
function buildLandPolygons(features, maxSqDeg) {
  const coastlines = features.filter(
    (f) => f.properties && f.properties.natural === 'coastline' && f.geometry && f.geometry.type === 'LineString',
  )
  const segments = coastlines.map((f) => f.geometry.coordinates.slice())
  const key = (point) => `${point[0]},${point[1]}`
  const rings = []
  while (segments.length) {
    const chain = segments.pop()
    let extended = true
    while (extended) {
      extended = false
      for (let i = 0; i < segments.length; i++) {
        const other = segments[i]
        const head = chain[0]
        const tail = chain[chain.length - 1]
        const oHead = other[0]
        const oTail = other[other.length - 1]
        if (key(tail) === key(oHead)) {
          chain.push(...other.slice(1))
          segments.splice(i, 1)
          extended = true
          break
        }
        if (key(head) === key(oTail)) {
          chain.unshift(...other.slice(0, -1))
          segments.splice(i, 1)
          extended = true
          break
        }
      }
    }
    if (chain.length > 3 && key(chain[0]) === key(chain[chain.length - 1])) {
      rings.push(chain.slice(0, -1))
    }
  }
  const lands = []
  for (const ring of rings) {
    let minLng = Infinity, maxLng = -Infinity, minLat = Infinity, maxLat = -Infinity
    for (const [lng, lat] of ring) {
      if (lng < minLng) minLng = lng
      if (lng > maxLng) maxLng = lng
      if (lat < minLat) minLat = lat
      if (lat > maxLat) maxLat = lat
    }
    const area = (maxLng - minLng) * (maxLat - minLat)
    if (area > 0 && area <= maxSqDeg) {
      lands.push({
        type: 'Feature',
        geometry: { type: 'Polygon', coordinates: [[...ring, ring[0]]] },
        properties: { land: 'island' },
      })
    }
  }
  console.log(`coastline ways=${coastlines.length}, closed rings=${rings.length}, islands=${lands.length}`)
  return lands
}

function dropCoastlines(features) {
  return features.filter((f) => !(f.properties && f.properties.natural === 'coastline'))
}

function writeCollection(path, features, label) {
  const collection = { type: 'FeatureCollection', features }
  const json = JSON.stringify(collection)
  writeFileSync(path, json)
  console.log(`written ${label}: ${path} (${(json.length / 1024 / 1024).toFixed(2)} MB, features=${features.length})`)
}

if (!existsSync(source)) {
  throw new Error(`missing source file: ${source}（下载方式见 docs/01-map-osm-tiles.md）`)
}
loadExportConfig()

console.log('1/4 hainan base: filter + export')
osmium('tags-filter', source,
  'w/highway=motorway', 'w/highway=trunk', 'w/highway=primary', 'w/highway=secondary',
  'w/natural=water', 'w/natural=coastline', 'w/waterway',
  'w/landuse=forest', 'w/natural=wood',
  'n/place=city', 'n/place=county', 'n/place=town',
  '-o', join(root, 'data', 'hainan-base.osm.pbf'), '--overwrite')
osmium('export', join(root, 'data', 'hainan-base.osm.pbf'), '-o', join(root, 'data', 'hainan-base.geojson'),
  '--config', exportConfig, '--overwrite')
const hainan = JSON.parse(readFileSync(join(root, 'data', 'hainan-base.geojson'), 'utf8'))
const hainanFeatures = dropCoastlines(hainan.features)
hainanFeatures.push(...buildLandPolygons(hainan.features, 6))
writeCollection(join(staticDir, 'hainan.json'), slimFeatures(hainanFeatures), 'hainan')

console.log('2/4 campus clip:', BBOX)
osmium('extract', '--bbox', BBOX, source, '-o', join(root, 'data', 'haidian.osm.pbf'),
  '--strategy', 'complete_ways', '--overwrite')

console.log('3/4 campus: filter + export')
osmium('tags-filter', join(root, 'data', 'haidian.osm.pbf'),
  'w/highway', 'w/building',
  'w/natural=water', 'w/natural=wood', 'w/natural=scrub', 'w/natural=coastline',
  'w/landuse=grass', 'w/landuse=forest', 'w/landuse=meadow', 'w/landuse=recreation_ground',
  'w/leisure=park', 'w/leisure=pitch', 'w/leisure=garden', 'w/waterway',
  'n/place',
  '-o', join(root, 'data', 'haidian-filtered.osm.pbf'), '--overwrite')
osmium('export', join(root, 'data', 'haidian-filtered.osm.pbf'), '-o', join(root, 'data', 'haidian-slim.geojson'),
  '--config', exportConfig, '--overwrite')

console.log('4/4 campus land polygons')
const campus = JSON.parse(readFileSync(join(root, 'data', 'haidian-slim.geojson'), 'utf8'))
const campusFeatures = dropCoastlines(campus.features)
campusFeatures.push(...buildLandPolygons(campus.features, 0.02))
writeCollection(join(staticDir, 'campus.json'), slimFeatures(campusFeatures), 'campus')
