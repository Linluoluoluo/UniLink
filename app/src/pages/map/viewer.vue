<template>
  <view class="page viewer-page">
    <!-- #ifdef H5 -->
    <view class="map-shell">
      <view id="map-canvas" class="map-canvas" />
      <view class="map-topbar">
        <view class="map-topbar-text">
          <text class="map-title">海南大学海甸校区</text>
        </view>
        <button class="ul-secondary reset-btn" @click="resetView">⌖ 回到校园</button>
      </view>
      <view v-if="selectedPost" class="map-selection">
        <view class="map-selection-info"><text class="map-title">{{ selectedPost.title }}</text><text>{{ selectedPost.locationName || selectedPost.locationText }}</text></view>
        <button class="ul-secondary" @click="openPost(selectedPost.id)">查看详情</button>
        <button class="map-dismiss" aria-label="关闭地点卡片" @click="selectedPost = null">×</button>
      </view>
      <view class="map-legend">
        <text class="legend-item"><text class="legend-dot legend-post" /> 地图帖</text>
        <text class="legend-note">© OpenMapTiles · © OpenStreetMap contributors</text>
      </view>
      <button v-if="loadError" class="map-feedback" @click="refresh">地图暂不可用 · 重试</button>
      <text v-else-if="!mapReady" class="map-feedback" role="status">正在加载地图…</text>
    </view>
    <!-- #endif -->
    <!-- #ifndef H5 -->
    <web-view v-if="mobileMapUrl" :src="mobileMapUrl" />
    <view v-if="!mobileMapUrl" class="ul-panel ul-state fallback-panel">
      <text class="ul-state-symbol">📍</text>
      <text class="ul-state-title">校园地点</text>
      <text class="ul-muted">地图暂不可用，可查看校园预设地点。</text>
    </view>
    <view v-if="!mobileMapUrl" class="ul-panel place-panel">
      <view class="place-heading"><text class="ul-section-title">校园预设地点</text><text class="ul-muted">共 {{ places.length }} 处</text></view>
      <view v-for="place in places" :key="place.id" class="place-row">
        <text class="meta-symbol">⌖</text><text class="place-name">{{ place.name }}</text>
      </view>
    </view>
    <!-- #endif -->
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onShow, onUnload, onReady } from '@dcloudio/uni-app'
import { listMapPosts, listPlaces, type MapPlace, type MapPost } from '@/api/map'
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
import { Map as MlMap, Marker, NavigationControl, AttributionControl, addProtocol } from 'maplibre-gl'
import type { StyleSpecification, ExpressionSpecification } from 'maplibre-gl'
import { Protocol } from 'pmtiles'
import 'maplibre-gl/dist/maplibre-gl.css'

const selectedPost = ref<MapPost | null>(null)
let focusId = ''
onLoad(options => { focusId = String(options?.focus ?? '') })
const mapReady = ref(false)
function openPost(id: string) { uni.navigateTo({ url: '/pages/map/detail?id=' + encodeURIComponent(id) }) }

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
    map.on('load', () => { mapReady.value = true; loadError.value = false })
    map.on('error', (e) => {
      if (!mapReady.value) loadError.value = true
      console.error('map error', e.error)
    })
    loadError.value = false
  } catch (error) {
    console.error(error)
    loadError.value = true
  }
}

function postElement(post: MapPost): HTMLElement {
  const el = document.createElement('button')
  el.type = 'button'
  el.className = 'ul-map-post'
  const symbol = document.createElement('span')
  symbol.className = 'ul-map-post-symbol'
  el.classList.toggle('ul-map-post--capsule', post.visibilityMode === 'capsule')
  symbol.textContent = post.visibilityMode === 'capsule' ? '◷' : '•'
  el.appendChild(symbol)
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
    const element = postElement(post)
    element.setAttribute('aria-label', post.title)
    element.addEventListener('click', () => { selectedPost.value = post })
    const marker = new Marker({ element, anchor: 'bottom' })
      .setLngLat([post.lng, post.lat])

      .addTo(map)
    postMarkers.push(marker)
  }
}

function resetView() {
  if (map) map.flyTo({ center: CAMPUS_CENTER, zoom: CAMPUS_ZOOM })
}

function refresh() {
  if (!map || !mapReady.value) {
    clearMarkers()
    map?.remove()
    map = undefined
    loadError.value = false
    initMap()
  }
  void loadPosts()
}

async function loadPosts() {
  try {
    const postPage = await listMapPosts('all', '', 1)
    posts.value = postPage.items
    if (selectedPost.value) selectedPost.value = posts.value.find(post => post.id === selectedPost.value?.id) ?? null
    renderMarkers()
    if (focusId) {
      const target = posts.value.find(post => post.id === focusId)
      if (target && target.lng !== null && target.lat !== null) {
        selectedPost.value = target
        map?.flyTo({ center: [target.lng, target.lat], zoom: 17 })
      }
      focusId = ''
    }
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

// #ifndef H5
async function loadNativePosts() {
  try {
    const result = await listMapPosts('all', '', 1)
    posts.value = result.items
  } catch (error) {
    console.error(error)
  }
}

async function loadPlaces() {
  try {
    places.value = await listPlaces()
  } catch (error) {
    console.error(error)
  }
}

// #endif

onShow(async () => {
  const user = await ensureCampus()
  if (!user) return
  // #ifndef H5
  await Promise.all([loadPlaces(), loadNativePosts()])
  // #endif
  // #ifdef H5
  await loadPosts()
  // #endif
})
</script>

<style scoped>
.viewer-page { padding: 0; }

.map-shell { position: relative; width: 100%; height: calc(100vh - var(--window-top, 44px)); }

.map-selection { position: absolute; z-index: 3; bottom: 74px; left: 13px; right: 13px; display: flex; align-items: center; gap: 9px; padding: 10px; border-radius: 13px; background: #fffdf4; border: 1px solid #dfdfcf; color: #334e39; }
.map-selection-info { display: grid; flex: 1; min-width: 0; font-size: 12px; overflow-wrap: anywhere; }
.map-selection button { flex-shrink: 0; margin: 0; }
.map-selection .map-dismiss { padding: 3px 5px; background: transparent; color: #334e39; font-size: 17px; line-height: 1.2; }
.map-canvas { position: absolute; inset: 0; }

.map-topbar {
  position: absolute; top: 14px; left: 14px; right: 14px; z-index: 2;
  display: flex; align-items: center; justify-content: space-between; gap: 12px;
  padding: 12px 16px; border-radius: 14px; background: rgba(255, 255, 255, 0.92);
  box-shadow: 0 6px 18px rgba(38, 50, 77, 0.12);
}

.map-topbar-text { display: flex; flex-direction: column; gap: 3px; }

.map-title { color: #26324d; font-size: 16px; font-weight: 700; }

.reset-btn { min-height: 40px; margin: 0; padding: 0 11px; border-radius: 8px; background: #e6ecd8; color: #345140; font-size: 12px; font-weight: 650; flex-shrink: 0; }
.reset-btn::after { border: 0; }
.map-shell :deep(.maplibregl-ctrl-top-right) { top: 76px; right: 3px; }

.map-legend {
  position: absolute; left: 14px; bottom: 18px; z-index: 2;
  display: flex; align-items: center; gap: 14px; flex-wrap: wrap;
  padding: 8px 14px; border-radius: 999px; background: rgba(255, 255, 255, 0.92);
  box-shadow: 0 4px 12px rgba(38, 50, 77, 0.12); font-size: 11px; color: #687aa0;
}

.legend-item { display: inline-flex; align-items: center; gap: 5px; }

.legend-dot { width: 9px; height: 9px; border-radius: 50%; display: inline-block; }

.legend-post { background: #345140; }

.legend-note { color: #aab1c0; font-size: 10px; }

.map-feedback {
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
.map-shell :deep(.ul-map-post) {
  display: grid; place-items: center; width: 26px; height: 26px; padding: 0;
  border: 2px solid #fffdf4; border-radius: 50%; background: #345140; color: #fff;
  box-shadow: 0 3px 7px #24352746; cursor: pointer;
}

.map-shell :deep(.ul-map-post--capsule) { background: #684679; }
.map-shell :deep(.ul-map-post:focus-visible) { outline: 2px solid #345140; outline-offset: 2px; }
.map-shell :deep(.ul-map-post-symbol) { font-size: 16px; line-height: 1; }

.map-shell :deep(.maplibregl-ctrl-attrib) { font-size: 10px; }
</style>
