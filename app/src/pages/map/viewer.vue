<template>
  <view class="page viewer-page">
    <!-- #ifdef H5 -->
    <view class="map-shell">
      <view id="map-canvas" class="map-canvas" />
      <view class="map-topbar">
        <view class="map-topbar-text">
          <text class="ul-eyebrow">UNILINK · 校园地图</text>
          <text class="map-title">海南大学海甸校区</text>
        </view>
        <button class="ul-secondary reset-btn" @click="resetView">⌖ 回到校园</button>
      </view>
      <view class="map-legend">
        <text class="legend-item"><text class="legend-dot legend-post" /> 地图帖</text>
        <text class="legend-note">地名随缩放显示 · © OpenMapTiles © OpenStreetMap contributors</text>
      </view>
      <view v-if="loadError" class="map-error" @click="refresh"><text>地图数据加载失败，点击重试</text></view>
    </view>
    <!-- #endif -->
    <!-- #ifndef H5 -->
    <web-view v-if="mobileMapUrl" :src="mobileMapUrl" />
    <view class="ul-panel ul-state fallback-panel">
      <text class="ul-state-symbol">📍</text>
      <text class="ul-state-title">当前平台暂不支持地图渲染</text>
      <text class="ul-muted">App 端地图正在接入中，可先查看预设地点列表。</text>
    </view>
    <view class="ul-panel place-panel">
      <view class="place-heading"><text class="ul-section-title">校园预设地点</text><text class="ul-muted">共 {{ places.length }} 处</text></view>
      <view v-for="place in places" :key="place.id" class="place-row">
        <text class="meta-symbol">⌖</text><text class="place-name">{{ place.name }}</text>
        <text class="ul-muted">{{ place.lng.toFixed(5) }}, {{ place.lat.toFixed(5) }}</text>
      </view>
    </view>
    <!-- #endif -->
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow, onUnload, onReady } from '@dcloudio/uni-app'
import { listMapPosts, listPlaces, type MapPlace, type MapPost } from '@/api/map'
import { beijingTime } from '@/api/buddy'
import { ensureCampus } from '@/pages/buddy/guard'

const CAMPUS_CENTER: [number, number] = [110.324, 20.058]
const CAMPUS_ZOOM = 15.1
const posts = ref<MapPost[]>([])
const places = ref<MapPlace[]>([])
const loadError = ref(false)
const mobileMapUrl = ref('')

// #ifndef H5
import { watch } from 'vue'
watch([posts, places], () => {
  const tilesUrl = import.meta.env.VITE_MAP_TILES_URL || ''
  mobileMapUrl.value = '/static/mobile-map/index.html#' + encodeURIComponent(JSON.stringify({ posts: posts.value.map(p => ({ id: p.id, title: p.title, content: (p.content || '').slice(0, 200), locationName: p.locationName, locationText: p.locationText, lng: p.lng, lat: p.lat })), places: places.value, tilesUrl }))
})
// #endif
// #ifdef H5
import { Map as MlMap, Marker, Popup, NavigationControl, AttributionControl, addProtocol } from 'maplibre-gl'
import type { StyleSpecification, ExpressionSpecification } from 'maplibre-gl'
import { Protocol } from 'pmtiles'
import 'maplibre-gl/dist/maplibre-gl.css'

const pmtilesProtocol = new Protocol()
addProtocol('pmtiles', pmtilesProtocol.tile)

const FONTS = ['Noto Sans SC', 'PingFang SC', 'Microsoft YaHei', 'sans-serif']
const TILES_URL = 'pmtiles:///static/map/hainan.pmtiles'

const lineWidth = (...stops: number[]): ExpressionSpecification => [
  'interpolate', ['linear'], ['zoom'], ...stops,
] as ExpressionSpecification
const textSize = (z0: number, s0: number, z1: number, s1: number): ExpressionSpecification => [
  'interpolate', ['linear'], ['zoom'], z0, s0, z1, s1,
] as ExpressionSpecification

function mapStyle(): StyleSpecification {
  return {
    version: 8,
    sources: {
      hainan: { type: 'vector', url: TILES_URL },
    },
    layers: [
      { id: 'bg', type: 'background', paint: { 'background-color': '#edf0e8' } },
      {
        id: 'water', type: 'fill', source: 'hainan', 'source-layer': 'water',
        paint: { 'fill-color': '#a5c8e1', 'fill-outline-color': '#8ab8de' },
      },
      {
        id: 'landcover', type: 'fill', source: 'hainan', 'source-layer': 'landcover',
        filter: ['match', ['get', 'class'], ['wood', 'grass'], true, false],
        paint: { 'fill-color': ['match', ['get', 'class'], 'wood', '#cfe4c3', '#d8ebcd'] },
      },
      {
        id: 'landcover-sand', type: 'fill', source: 'hainan', 'source-layer': 'landcover',
        filter: ['==', ['get', 'class'], 'sand'],
        paint: { 'fill-color': '#ece5cf' },
      },
      {
        id: 'landuse', type: 'fill', source: 'hainan', 'source-layer': 'landuse',
        filter: ['match', ['get', 'class'], ['residential', 'education', 'industrial', 'commercial'], true, false],
        paint: { 'fill-color': '#e4e0d2' },
      },
      {
        id: 'park', type: 'fill', source: 'hainan', 'source-layer': 'park',
        paint: { 'fill-color': '#c9e3bd' },
      },
      {
        id: 'building', type: 'fill', source: 'hainan', 'source-layer': 'building',
        paint: { 'fill-color': '#d9dde6', 'fill-outline-color': '#bfc6d4' },
      },
      {
        id: 'waterway', type: 'line', source: 'hainan', 'source-layer': 'waterway',
        paint: { 'line-color': '#a5c8e1', 'line-width': lineWidth(10, 0.6, 16, 3) },
      },
      {
        id: 'boundary', type: 'line', source: 'hainan', 'source-layer': 'boundary',
        filter: ['<=', ['get', 'admin_level'], 6],
        paint: { 'line-color': '#b0a4c4', 'line-width': 0.8, 'line-dasharray': [4, 3] },
      },
      {
        id: 'roads-motorway', type: 'line', source: 'hainan', 'source-layer': 'transportation',
        filter: ['match', ['get', 'class'], ['motorway', 'trunk'], true, false],
        paint: { 'line-color': '#f9c66f', 'line-width': lineWidth(6, 0.5, 12, 2.2, 16, 5) },
      },
      {
        id: 'roads-primary', type: 'line', source: 'hainan', 'source-layer': 'transportation',
        filter: ['==', ['get', 'class'], 'primary'],
        paint: { 'line-color': '#fdd79f', 'line-width': lineWidth(8, 0.5, 13, 1.8, 16, 4) },
      },
      {
        id: 'roads-secondary', type: 'line', source: 'hainan', 'source-layer': 'transportation',
        filter: ['==', ['get', 'class'], 'secondary'],
        paint: { 'line-color': '#fde9c4', 'line-width': lineWidth(9, 0.4, 13, 1.4, 16, 3) },
      },
      {
        id: 'roads-tertiary', type: 'line', source: 'hainan', 'source-layer': 'transportation',
        filter: ['==', ['get', 'class'], 'tertiary'],
        paint: { 'line-color': '#ffffff', 'line-width': lineWidth(10, 0.4, 13, 1, 16, 2.5) },
      },
      {
        id: 'roads-minor', type: 'line', source: 'hainan', 'source-layer': 'transportation',
        filter: ['match', ['get', 'class'], ['minor', 'service'], true, false],
        paint: { 'line-color': '#ffffff', 'line-width': lineWidth(12, 0.5, 16, 2) },
      },
      {
        id: 'roads-path', type: 'line', source: 'hainan', 'source-layer': 'transportation',
        filter: ['match', ['get', 'class'], ['path', 'track'], true, false],
        paint: { 'line-color': '#e2d9c9', 'line-width': lineWidth(14, 0.5, 16, 1.4), 'line-dasharray': [3, 2] },
      },
      {
        id: 'roads-footway', type: 'line', source: 'hainan', 'source-layer': 'transportation',
        filter: ['==', ['get', 'class'], 'footway'],
        paint: { 'line-color': '#e8e3d9', 'line-width': lineWidth(15, 0.6, 17, 1.2), 'line-dasharray': [2, 2] },
      },
      {
        id: 'label-place-city', type: 'symbol', source: 'hainan', 'source-layer': 'place',
        filter: ['==', ['get', 'class'], 'city'],
        layout: {
          'text-field': ['get', 'name'],
          'text-size': textSize(6, 12, 10, 16),
          'text-font': FONTS,
          'text-letter-spacing': 0.25,
        },
        paint: { 'text-color': '#33465e', 'text-halo-color': '#eef3f8', 'text-halo-width': 1.6 },
      },
      {
        id: 'label-place-town', type: 'symbol', source: 'hainan', 'source-layer': 'place',
        filter: ['==', ['get', 'class'], 'town'],
        layout: {
          'text-field': ['get', 'name'],
          'text-size': textSize(8, 11, 12, 13),
          'text-font': FONTS,
        },
        paint: { 'text-color': '#41506b', 'text-halo-color': '#eef3f8', 'text-halo-width': 1.5 },
      },
      {
        id: 'label-place-village', type: 'symbol', source: 'hainan', 'source-layer': 'place',
        filter: ['match', ['get', 'class'], ['village', 'suburb', 'neighbourhood', 'hamlet'], true, false],
        layout: {
          'text-field': ['get', 'name'],
          'text-size': 11,
          'text-font': FONTS,
          'text-optional': true,
        },
        paint: { 'text-color': '#526179', 'text-halo-color': '#ffffff', 'text-halo-width': 1.4 },
      },
      {
        id: 'label-water', type: 'symbol', source: 'hainan', 'source-layer': 'water',
        filter: ['has', 'name'],
        layout: {
          'text-field': ['get', 'name'],
          'text-size': 12,
          'text-font': FONTS,
          'text-letter-spacing': 0.3,
        },
        paint: { 'text-color': '#2c6692', 'text-halo-color': '#cfe3f2', 'text-halo-width': 1.4 },
      },
      {
        id: 'label-waterway', type: 'symbol', source: 'hainan', 'source-layer': 'waterway',
        filter: ['has', 'name'],
        layout: {
          'symbol-placement': 'line',
          'text-field': ['get', 'name'],
          'text-size': 11,
          'text-font': FONTS,
        },
        paint: { 'text-color': '#2c6692', 'text-halo-color': '#cfe3f2', 'text-halo-width': 1.3 },
      },
      {
        id: 'label-roads', type: 'symbol', source: 'hainan', 'source-layer': 'transportation_name',
        filter: ['has', 'name'],
        layout: {
          'symbol-placement': 'line',
          'text-field': ['get', 'name'],
          'text-size': 11,
          'text-font': FONTS,
        },
        paint: { 'text-color': '#3d4a63', 'text-halo-color': '#ffffff', 'text-halo-width': 1.5 },
      },
      {
        id: 'label-poi', type: 'symbol', source: 'hainan', 'source-layer': 'poi',
        filter: ['has', 'name'],
        layout: {
          'text-field': ['get', 'name'],
          'text-size': 10.5,
          'text-font': FONTS,
          'text-optional': true,
        },
        paint: { 'text-color': '#4a5568', 'text-halo-color': '#ffffff', 'text-halo-width': 1.2 },
      },
    ],
  }
}

let map: MlMap | undefined
let postMarkers: Marker[] = []

function initMap() {
  if (map) return
  const container = document.getElementById('map-canvas')
  if (!container) return
  try {
    map = new MlMap({
      container,
      style: mapStyle(),
      center: CAMPUS_CENTER,
      zoom: CAMPUS_ZOOM,
      attributionControl: false,
    })
    map.addControl(new AttributionControl({ compact: true }))
    map.addControl(new NavigationControl({ showCompass: false }))
    map.on('error', (e) => { console.error('map error', e.error) })
    loadError.value = false
  } catch (error) {
    console.error(error)
    loadError.value = true
  }
}

function postElement(post: MapPost): HTMLElement {
  const el = document.createElement('div')
  el.className = 'ul-map-post'
  const symbol = document.createElement('span')
  symbol.className = 'ul-map-post-symbol'
  symbol.textContent = post.visibilityMode === 'capsule' ? '⏳' : '📍'
  el.appendChild(symbol)
  if (post.title) {
    const label = document.createElement('span')
    label.className = 'ul-map-post-label'
    label.textContent = post.title
    el.appendChild(label)
  }
  return el
}

function popupElement(post: MapPost): HTMLElement {
  const el = document.createElement('div')
  el.className = 'ul-map-popup'
  const kind = post.visibilityMode === 'capsule' ? '时间胶囊' : '地图帖'
  const place = post.locationName || post.locationText || '未选择地点'
  const rows: Array<[string, string]> = [
    [kind, post.title],
    ['地点', place],
    ['发布', beijingTime(post.createdAt)],
  ]
  for (const [key, value] of rows) {
    const row = document.createElement('div')
    row.className = 'ul-map-popup-row'
    const k = document.createElement('span')
    k.className = 'ul-map-popup-key'
    k.textContent = key
    const v = document.createElement('span')
    v.className = 'ul-map-popup-value'
    v.textContent = value
    row.appendChild(k)
    row.appendChild(v)
    el.appendChild(row)
  }
  const button = document.createElement('button')
  button.className = 'ul-map-popup-btn'
  button.type = 'button'
  button.textContent = '查看详情 ↗'
  button.addEventListener('click', () => {
    uni.navigateTo({ url: `/pages/map/detail?id=${post.id}` })
  })
  el.appendChild(button)
  return el
}

function clearMarkers() {
  postMarkers.forEach(marker => marker.remove())
  postMarkers = []
}

function renderMarkers() {
  if (!map) return
  clearMarkers()
  for (const post of posts.value) {
    if (post.lng === null || post.lat === null) continue
    const marker = new Marker({ element: postElement(post), anchor: 'bottom' })
      .setLngLat([post.lng, post.lat])
      .setPopup(new Popup({ offset: 24, closeButton: true }).setDOMContent(popupElement(post)))
      .addTo(map)
    postMarkers.push(marker)
  }
}

function resetView() {
  if (map) map.flyTo({ center: CAMPUS_CENTER, zoom: CAMPUS_ZOOM })
}

function refresh() {
  if (!map) { loadError.value = false; initMap() }
  void loadPosts()
}

async function loadPosts() {
  try {
    const postPage = await listMapPosts('all', '', 1)
    posts.value = postPage.items
    renderMarkers()
  } catch (error) {
    console.error(error)
  }
}

onReady(() => { initMap() })
onUnload(() => {
  clearMarkers()
  map?.remove()
  map = undefined
})
// #endif

async function loadPlaces() {
  try {
    places.value = await listPlaces()
  } catch (error) {
    console.error(error)
  }
}

onShow(async () => {
  const user = await ensureCampus()
  if (!user) return
  // #ifndef H5
  await loadPlaces()
  // #endif
  // #ifdef H5
  await loadPosts()
  // #endif
})
</script>

<style scoped>
.viewer-page { padding: 0; }

.map-shell { position: relative; width: 100%; height: 100vh; }

.map-canvas { position: absolute; inset: 0; }

.map-topbar {
  position: absolute; top: 14px; left: 14px; right: 14px; z-index: 2;
  display: flex; align-items: center; justify-content: space-between; gap: 12px;
  padding: 12px 16px; border-radius: 14px; background: rgba(255, 255, 255, 0.92);
  box-shadow: 0 6px 18px rgba(38, 50, 77, 0.12);
}

.map-topbar-text { display: flex; flex-direction: column; gap: 3px; }

.map-title { color: #26324d; font-size: 16px; font-weight: 700; }

.reset-btn { min-height: 36px; padding: 0 14px; font-size: 12px; flex-shrink: 0; }

.map-legend {
  position: absolute; left: 14px; bottom: 18px; z-index: 2;
  display: flex; align-items: center; gap: 14px; flex-wrap: wrap;
  padding: 8px 14px; border-radius: 999px; background: rgba(255, 255, 255, 0.92);
  box-shadow: 0 4px 12px rgba(38, 50, 77, 0.12); font-size: 11px; color: #687aa0;
}

.legend-item { display: inline-flex; align-items: center; gap: 5px; }

.legend-dot { width: 9px; height: 9px; border-radius: 50%; display: inline-block; }

.legend-post { background: #e0742c; }

.legend-note { color: #aab1c0; font-size: 10px; }

.map-error {
  position: absolute; top: 50%; left: 50%; transform: translate(-50%, -50%); z-index: 3;
  padding: 14px 22px; border-radius: 12px; background: #fff; color: #26324d;
  font-size: 13px; box-shadow: 0 8px 24px rgba(38, 50, 77, 0.18);
}

.fallback-panel { margin: 18px; }

.place-panel { margin: 18px; padding: 22px; display: flex; flex-direction: column; gap: 12px; }

.place-heading { display: flex; justify-content: space-between; align-items: baseline; }

.place-row {
  display: flex; align-items: center; gap: 10px; padding: 10px 12px;
  border-radius: 10px; background: #f7f8fc; font-size: 13px; color: #26324d;
}

.place-name { font-weight: 600; flex: 1; }
</style>

<style>
.ul-map-post {
  display: flex; align-items: center; gap: 4px; padding: 4px 10px;
  border-radius: 999px; background: rgba(224, 116, 44, 0.94); color: #fff;
  font-size: 11px; font-weight: 600; white-space: nowrap;
  box-shadow: 0 3px 8px rgba(120, 62, 20, 0.3); cursor: pointer;
}

.ul-map-post-symbol { font-size: 12px; line-height: 1; }

.ul-map-post-label { max-width: 96px; overflow: hidden; text-overflow: ellipsis; }

.ul-map-popup { min-width: 180px; display: flex; flex-direction: column; gap: 6px; }

.ul-map-popup-row { display: flex; align-items: baseline; gap: 8px; font-size: 12px; }

.ul-map-popup-key {
  flex-shrink: 0; padding: 1px 8px; border-radius: 6px; background: #eef0ff;
  color: #5665cf; font-size: 10px; font-weight: 600;
}

.ul-map-popup-value { color: #26324d; line-height: 1.5; overflow-wrap: anywhere; }

.ul-map-popup-btn {
  margin-top: 4px; padding: 7px 12px; border: none; border-radius: 9px;
  background: #5665cf; color: #fff; font-size: 12px; font-weight: 600; cursor: pointer;
}

.ul-map-popup-btn:active { background: #4753b5; }

.maplibregl-popup-content { border-radius: 12px; padding: 12px 14px; }

.maplibregl-popup-tip { border-top-color: #fff; }

.maplibregl-ctrl-attrib { font-size: 10px; }
</style>
