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
        <text class="legend-item"><text class="legend-dot legend-place" /> 预设地点</text>
        <text class="legend-item"><text class="legend-dot legend-post" /> 地图帖</text>
        <text class="legend-note">© OpenStreetMap contributors</text>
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
let placeMarkers: Marker[] = []

function campusStyle(data: FeatureCollection): StyleSpecification {
  return {
    version: 8,
    sources: {
      campus: { type: 'geojson', data },
    },
    layers: [
      { id: 'bg', type: 'background', paint: { 'background-color': '#edf0e8' } },
      {
        id: 'green', type: 'fill', source: 'campus',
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
        id: 'water', type: 'fill', source: 'campus',
        filter: ['==', ['get', 'natural'], 'water'],
        paint: { 'fill-color': '#b7d7f0', 'fill-outline-color': '#9cc4e6' },
      },
      {
        id: 'buildings', type: 'fill', source: 'campus',
        filter: ['has', 'building'],
        paint: { 'fill-color': '#d9dde6', 'fill-outline-color': '#bfc6d4' },
      },
      {
        id: 'roads-major', type: 'line', source: 'campus',
        filter: ['match', ['get', 'highway'], ['trunk', 'primary', 'secondary', 'tertiary'], true, false],
        paint: { 'line-color': '#ffffff', 'line-width': 3.5 },
      },
      {
        id: 'roads-minor', type: 'line', source: 'campus',
        filter: ['match', ['get', 'highway'], ['unclassified', 'residential', 'living_street', 'service'], true, false],
        paint: { 'line-color': '#f5f6f8', 'line-width': 2 },
      },
      {
        id: 'roads-foot', type: 'line', source: 'campus',
        filter: ['match', ['get', 'highway'], ['footway', 'path', 'pedestrian', 'steps', 'cycleway'], true, false],
        paint: { 'line-color': '#e2e5ea', 'line-width': 1, 'line-dasharray': [2, 2] },
      },
    ],
  }
}

async function initMap() {
  if (map) return
  const container = document.getElementById('map-canvas')
  if (!container) return
  try {
    const response = await fetch('/static/map/campus.json')
    if (!response.ok) throw new Error(`HTTP ${response.status}`)
    const data = (await response.json()) as FeatureCollection
    map = new MlMap({
      container,
      style: campusStyle(data),
      center: CAMPUS_CENTER,
      zoom: CAMPUS_ZOOM,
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

function placeElement(name: string): HTMLElement {
  const el = document.createElement('div')
  el.className = 'ul-map-place'
  el.textContent = name
  return el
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
  placeMarkers.forEach(marker => marker.remove())
  postMarkers = []
  placeMarkers = []
}

function renderMarkers() {
  if (!map) return
  clearMarkers()
  for (const place of places.value) {
    const marker = new Marker({ element: placeElement(place.name), anchor: 'bottom' })
      .setLngLat([place.lng, place.lat])
      .addTo(map)
    placeMarkers.push(marker)
  }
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
    const [postPage, placeList] = await Promise.all([listMapPosts('all', '', 1), listPlaces()])
    posts.value = postPage.items
    places.value = placeList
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
    const placeList = await listPlaces()
    places.value = placeList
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

.legend-place { background: #5665cf; }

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
.ul-map-place {
  padding: 3px 10px; border-radius: 999px; background: rgba(86, 101, 207, 0.92);
  color: #fff; font-size: 11px; font-weight: 600; line-height: 1.6;
  white-space: nowrap; box-shadow: 0 3px 8px rgba(38, 50, 77, 0.25);
  transform: translateY(-2px); cursor: default;
}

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
