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
        <text class="legend-note">地名随缩放显示 · © OpenStreetMap contributors</text>
      </view>
      <view v-if="loadError" class="map-error" @click="refresh"><text>地图数据加载失败，点击重试</text></view>
    </view>
    <!-- #endif -->
    <!-- #ifndef H5 -->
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

const ISLAND_CENTER: [number, number] = [109.8, 19.1]
const ISLAND_ZOOM = 7.4
const CAMPUS_CENTER: [number, number] = [110.324, 20.058]
const CAMPUS_ZOOM = 15.1
const posts = ref<MapPost[]>([])
const places = ref<MapPlace[]>([])
const loadError = ref(false)

// #ifdef H5
import { Map as MlMap, Marker, Popup, NavigationControl, AttributionControl } from 'maplibre-gl'
import type { StyleSpecification } from 'maplibre-gl'
import type { FeatureCollection } from 'geojson'
import 'maplibre-gl/dist/maplibre-gl.css'

let map: MlMap | undefined
let postMarkers: Marker[] = []

const FONTS = ['Noto Sans SC', 'PingFang SC', 'Microsoft YaHei', 'sans-serif']

function mapStyle(hainan: FeatureCollection, campus: FeatureCollection): StyleSpecification {
  return {
    version: 8,
    sources: {
      hainan: { type: 'geojson', data: hainan },
      campus: { type: 'geojson', data: campus },
    },
    layers: [
      { id: 'bg', type: 'background', paint: { 'background-color': '#a5c8e1' } },
      {
        id: 'land', type: 'fill', source: 'hainan',
        filter: ['==', ['get', 'land'], 'island'],
        paint: { 'fill-color': '#edf0e8', 'fill-outline-color': '#c9d4c0' },
      },
      {
        id: 'forest', type: 'fill', source: 'hainan', minzoom: 6,
        filter: ['any', ['==', ['get', 'landuse'], 'forest'], ['==', ['get', 'natural'], 'wood']],
        paint: { 'fill-color': '#cfe4c3', 'fill-outline-color': '#bcd6ae' },
      },
      {
        id: 'water-base', type: 'fill', source: 'hainan',
        filter: ['==', ['get', 'natural'], 'water'],
        paint: { 'fill-color': '#9fc6e8', 'fill-outline-color': '#8ab8de' },
      },
      {
        id: 'green', type: 'fill', source: 'campus', minzoom: 13,
        filter: ['any',
          ['==', ['get', 'leisure'], 'park'],
          ['==', ['get', 'leisure'], 'pitch'],
          ['==', ['get', 'leisure'], 'garden'],
          ['==', ['get', 'landuse'], 'grass'],
          ['==', ['get', 'landuse'], 'recreation_ground'],
          ['==', ['get', 'landuse'], 'forest'],
          ['==', ['get', 'landuse'], 'meadow'],
          ['==', ['get', 'natural'], 'wood'],
          ['==', ['get', 'natural'], 'scrub']],
        paint: { 'fill-color': '#c9e3bd', 'fill-outline-color': '#b4d5a5' },
      },
      {
        id: 'water', type: 'fill', source: 'campus', minzoom: 13,
        filter: ['==', ['get', 'natural'], 'water'],
        paint: { 'fill-color': '#9fc6e8', 'fill-outline-color': '#8ab8de' },
      },
      {
        id: 'buildings', type: 'fill', source: 'campus', minzoom: 13,
        filter: ['has', 'building'],
        paint: { 'fill-color': '#d9dde6', 'fill-outline-color': '#bfc6d4' },
      },
      {
        id: 'roads-major-base', type: 'line', source: 'hainan', minzoom: 7,
        filter: ['has', 'highway'],
        paint: { 'line-color': '#ffffff', 'line-width': ['interpolate', ['linear'], ['zoom'], 7, 0.6, 12, 1.8, 16, 3.5] },
      },
      {
        id: 'roads-major', type: 'line', source: 'campus', minzoom: 13,
        filter: ['match', ['get', 'highway'], ['trunk', 'primary', 'secondary', 'tertiary'], true, false],
        paint: { 'line-color': '#ffffff', 'line-width': 3.5 },
      },
      {
        id: 'roads-minor', type: 'line', source: 'campus', minzoom: 13,
        filter: ['match', ['get', 'highway'], ['unclassified', 'residential', 'living_street', 'service'], true, false],
        paint: { 'line-color': '#f5f6f8', 'line-width': 2 },
      },
      {
        id: 'roads-foot', type: 'line', source: 'campus', minzoom: 14,
        filter: ['match', ['get', 'highway'], ['footway', 'path', 'pedestrian', 'steps', 'cycleway'], true, false],
        paint: { 'line-color': '#e2e5ea', 'line-width': 1, 'line-dasharray': [2, 2] },
      },
      {
        id: 'label-place-city', type: 'symbol', source: 'hainan', minzoom: 5.5,
        filter: ['==', ['get', 'place'], 'city'],
        layout: {
          'text-field': ['get', 'name'],
          'text-size': ['interpolate', ['linear'], ['zoom'], 5.5, 12, 10, 15],
          'text-font': FONTS,
          'text-letter-spacing': 0.25,
        },
        paint: { 'text-color': '#33465e', 'text-halo-color': '#eef3f8', 'text-halo-width': 1.6 },
      },
      {
        id: 'label-place-county', type: 'symbol', source: 'hainan', minzoom: 8,
        filter: ['match', ['get', 'place'], ['county', 'town'], true, false],
        layout: {
          'text-field': ['get', 'name'],
          'text-size': 12,
          'text-font': FONTS,
        },
        paint: { 'text-color': '#41506b', 'text-halo-color': '#eef3f8', 'text-halo-width': 1.5 },
      },
      {
        id: 'label-roads-base', type: 'symbol', source: 'hainan', minzoom: 10,
        filter: ['all', ['has', 'highway'], ['has', 'name']],
        layout: {
          'symbol-placement': 'line',
          'text-field': ['get', 'name'],
          'text-size': 11,
          'text-font': FONTS,
        },
        paint: { 'text-color': '#3d4a63', 'text-halo-color': '#ffffff', 'text-halo-width': 1.5 },
      },
      {
        id: 'label-place', type: 'symbol', source: 'campus', minzoom: 12,
        filter: ['all', ['has', 'place'], ['has', 'name']],
        layout: {
          'text-field': ['get', 'name'],
          'text-size': 13,
          'text-font': FONTS,
          'text-letter-spacing': 0.2,
        },
        paint: { 'text-color': '#33465e', 'text-halo-color': '#eef3f8', 'text-halo-width': 1.6 },
      },
      {
        id: 'label-water', type: 'symbol', source: 'campus', minzoom: 13,
        filter: ['all', ['==', ['get', 'natural'], 'water'], ['has', 'name']],
        layout: {
          'text-field': ['get', 'name'],
          'text-size': 12,
          'text-font': FONTS,
          'text-letter-spacing': 0.3,
        },
        paint: { 'text-color': '#2c6692', 'text-halo-color': '#cfe3f2', 'text-halo-width': 1.4 },
      },
      {
        id: 'label-roads', type: 'symbol', source: 'campus', minzoom: 15.2,
        filter: ['all', ['has', 'highway'], ['has', 'name']],
        layout: {
          'symbol-placement': 'line',
          'text-field': ['get', 'name'],
          'text-size': 11,
          'text-font': FONTS,
        },
        paint: { 'text-color': '#3d4a63', 'text-halo-color': '#ffffff', 'text-halo-width': 1.5 },
      },
      {
        id: 'label-buildings', type: 'symbol', source: 'campus', minzoom: 16,
        filter: ['all', ['has', 'building'], ['has', 'name']],
        layout: {
          'text-field': ['get', 'name'],
          'text-size': 10.5,
          'text-font': FONTS,
          'text-optional': true,
        },
        paint: { 'text-color': '#5b687e', 'text-halo-color': '#ffffff', 'text-halo-width': 1.3 },
      },
    ],
  }
}

async function initMap() {
  if (map) return
  const container = document.getElementById('map-canvas')
  if (!container) return
  try {
    const [hainanResponse, campusResponse] = await Promise.all([
      fetch('/static/map/hainan.json'),
      fetch('/static/map/campus.json'),
    ])
    if (!hainanResponse.ok || !campusResponse.ok) throw new Error(`HTTP ${hainanResponse.status}/${campusResponse.status}`)
    const [hainanData, campusData] = await Promise.all([
      hainanResponse.json() as Promise<FeatureCollection>,
      campusResponse.json() as Promise<FeatureCollection>,
    ])
    map = new MlMap({
      container,
      style: mapStyle(hainanData, campusData),
      center: ISLAND_CENTER,
      zoom: ISLAND_ZOOM,
      attributionControl: false,
    })
    map.addControl(new AttributionControl({ compact: true }))
    map.addControl(new NavigationControl({ showCompass: false }))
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

async function refresh() {
  try {
    const postPage = await listMapPosts('all', '', 1)
    posts.value = postPage.items
    renderMarkers()
  } catch (error) {
    console.error(error)
  }
}

onReady(() => { void initMap() })
onUnload(() => {
  clearMarkers()
  map?.remove()
  map = undefined
})
// #endif

onShow(async () => {
  const user = await ensureCampus()
  if (!user) return
  try {
    // #ifndef H5
    places.value = await listPlaces()
    // #endif
    const postPage = await listMapPosts('all', '', 1)
    posts.value = postPage.items
    // #ifdef H5
    renderMarkers()
    // #endif
  } catch (error) {
    console.error(error)
    loadError.value = true
  }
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
