// 01 地图数据管道：从 data/hainan-261014.osm.pbf 生成 app/src/static/map/campus.json
// 用法：node data/tools/build-map.mjs（详见 docs/01-map-osm-tiles.md）
import { spawnSync } from 'node:child_process'
import { existsSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = join(dirname(fileURLToPath(import.meta.url)), '..')
const mm = join(root, 'data', 'tools', 'mm', 'Library', 'bin', 'micromamba.exe')
const env = join(root, 'data', 'tools', 'osmium-env')
const source = join(root, 'data', 'hainan-261014.osm.pbf')
const clipped = join(root, 'data', 'haidian.osm.pbf')
const filtered = join(root, 'data', 'haidian-filtered.osm.pbf')
const geojson = join(root, 'data', 'haidian-slim.geojson')
const exportConfig = join(root, 'data', 'tools', 'export-config.json')
const output = join(root, 'app', 'src', 'static', 'map', 'campus.json')

// 海甸岛 bbox
const BBOX = '110.27,20.01,110.37,20.09'

function osmium(...args) {
  const result = spawnSync(mm, ['run', '-p', env, 'osmium', ...args], { cwd: root, encoding: 'utf8' })
  if (result.status !== 0) {
    throw new Error(`osmium ${args.join(' ')} failed: ${result.stderr}`)
  }
}

if (!existsSync(source)) {
  throw new Error(`missing source file: ${source}（下载方式见 docs/01-map-osm-tiles.md）`)
}

// osmium export 配置：关闭 id/版本/时间戳等 attributes，减小产物体积
writeFileSync(exportConfig, JSON.stringify({
  attributes: {
    type: false, id: false, version: false,
    timestamp: false, changeset: false, user: false, uid: false,
  },
}))

console.log('1/4 extract bbox:', BBOX)
osmium('extract', '--bbox', BBOX, source, '-o', clipped, '--strategy', 'complete_ways', '--overwrite')

console.log('2/4 tags filter')
osmium('tags-filter', clipped,
  'w/highway', 'w/building',
  'w/natural=water', 'w/natural=wood', 'w/natural=scrub', 'w/natural=coastline',
  'w/landuse=grass', 'w/landuse=forest', 'w/landuse=meadow', 'w/landuse=recreation_ground',
  'w/leisure=park', 'w/leisure=pitch', 'w/leisure=garden', 'w/waterway',
  'n/place',
  '-o', filtered, '--overwrite')

console.log('3/4 export geojson')
osmium('export', filtered, '-o', geojson, '--config', join(root, 'data', 'tools', 'export-config.json'), '--overwrite')

console.log('4/4 build land polygons from coastline')
const data = JSON.parse(readFileSync(geojson, 'utf8'))

// 把 coastline LineStrings 拼成闭合环，环内即陆地（岛）；过大的环（海南本岛残段）丢弃
const coastlines = data.features.filter(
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

const ISLAND_MAX_SQ_DEG = 0.02 // 海甸岛约 0.005 平方度；超过视为大陆残段丢弃
const landFeatures = []
for (const ring of rings) {
  let minLng = Infinity, maxLng = -Infinity, minLat = Infinity, maxLat = -Infinity
  for (const [lng, lat] of ring) {
    if (lng < minLng) minLng = lng
    if (lng > maxLng) maxLng = lng
    if (lat < minLat) minLat = lat
    if (lat > maxLat) maxLat = lat
  }
  const area = (maxLng - minLng) * (maxLat - minLat)
  if (area > 0 && area <= ISLAND_MAX_SQ_DEG) {
    landFeatures.push({
      type: 'Feature',
      geometry: { type: 'Polygon', coordinates: [[...ring, ring[0]]] },
      properties: { land: 'island' },
    })
  }
}
console.log(`coastline ways=${coastlines.length}, closed rings=${rings.length}, islands=${landFeatures.length}`)

// 海岸线要素本身不再作为线绘制（已转为陆地多边形）
const features = data.features.filter((f) => !(f.properties && f.properties.natural === 'coastline'))
features.push(...landFeatures)

const collection = { type: 'FeatureCollection', features }
writeFileSync(output, JSON.stringify(collection))
console.log(`written ${output} (${(JSON.stringify(collection).length / 1024 / 1024).toFixed(2)} MB, features=${features.length})`)
