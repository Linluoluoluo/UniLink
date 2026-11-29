<template>
  <view class="page refined-page rf-campus ul-page map-page">
    <view class="map-toolbar">
      <view class="tabs rf-tabs" aria-label="内容类型">
        <button v-for="tab in tabs" :key="tab.value" :aria-pressed="mode === tab.value" @click="switchMode(tab.value)">{{ tab.label }}</button>
      </view>
      <button class="ul-primary" @click="publish"><text aria-hidden="true">＋</text>{{ mode === 'capsule' ? '写胶囊' : '发布地图帖' }}</button>
    </view>
    <button v-if="mode === 'all'" class="rf-map-preview" @click="openViewer">
      <view class="rf-map-pin" aria-hidden="true"><RecruitmentIcon name="place" /></view>
      <text class="rf-map-label">打开地图 <text aria-hidden="true">›</text></text>
    </button>
    <CompactChoicePicker v-else label="标签筛选" :options="tagOptions" :selected="[tag]" :summary="tag || '全部标签'" @choose="selectTag" />
    <view class="map-count">
      <text class="ul-muted" aria-live="polite">{{ loading && !posts.length ? '加载中…' : (mode === 'capsule' ? '已解锁 · ' : '') + total + ' 条' }}</text>
      <button class="rf-link" :disabled="loading" @click="load(false)">刷新</button>
    </view>
    <view v-if="loadError" class="ul-panel ul-state">
      <text class="ul-state-title">校园内容加载失败</text><button class="ul-secondary" @click="load(false)">重试</button>
    </view>
    <view v-else-if="posts.length" class="map-feed">
      <button v-for="post in posts" :key="post.id" class="map-entry" @click="open(post.id)">
        <image v-if="post.images.length" class="map-entry-mark map-entry-image" :src="post.images[0]" mode="aspectFill" />
        <view v-else class="map-entry-mark" :class="{ 'map-entry-mark--capsule': post.visibilityMode === 'capsule' }"><RecruitmentIcon :name="post.visibilityMode === 'capsule' ? 'calendar' : 'place'" /></view>
        <view class="map-entry-body">
          <text class="map-entry-title">{{ post.title }}</text>
          <text class="ul-muted">{{ post.locationName || post.locationText || '校园' }} · {{ cardDate(post) }}</text>
          <text class="map-entry-stats">{{ post.authorNickname || '同学' }} · ♥ {{ post.likeCount }} · 💬 {{ post.commentCount }}</text>
          <view v-if="post.tags.length" class="map-entry-tags">
            <text v-for="label in post.tags.slice(0, 2)" :key="label">{{ label }}</text>
            <text v-if="post.tags.length > 2">+{{ post.tags.length - 2 }}</text>
          </view>
        </view>
        <RecruitmentIcon name="next" />
      </button>
    </view>
    <view v-else-if="!loading" class="ul-panel ul-state">
      <text class="ul-state-title">{{ tag ? '这个标签下暂无胶囊' : mode === 'capsule' ? '暂无已解锁的胶囊' : '暂无地图帖' }}</text>
      <button v-if="tag" class="ul-secondary" @click="selectTag('')">查看全部胶囊</button>
    </view>
    <button v-if="posts.length < total && !loadError" class="ul-secondary load-more" :disabled="loading" @click="load(true)">加载更多{{ mode === 'capsule' ? '胶囊' : '地图帖' }}</button>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import CompactChoicePicker from '@/components/CompactChoicePicker.vue'
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { beijingTime } from '@/api/buddy'
import { listMapPosts, listTags, listUnlockedCapsules, type MapMode, type MapPost } from '@/api/map'
import { ensureCampus } from '@/pages/buddy/guard'

const tabs: { value: MapMode; label: string }[] = [
  { value: 'all', label: '地图帖' }, { value: 'capsule', label: '时间胶囊' },
]
const mode = ref<MapMode>('all')
const tags = ref<string[]>([])
const capsuleTags = ref<string[]>([])
const tag = ref('')
const tagOptions = computed(() => [
  { value: '', label: '全部标签' },
  ...[...new Set([...capsuleTags.value, ...tags.value, tag.value].filter(Boolean))].map(value => ({ value, label: value })),
])
const posts = ref<MapPost[]>([])
const loading = ref(false)
const loadError = ref(false)
const total = ref(0)
onLoad(options => { if (options?.mode === 'capsule') mode.value = 'capsule' })
let page = 0
let revision = 0
let timer: ReturnType<typeof setInterval> | undefined
async function load(more = false) {
  const requestRevision = ++revision
  const nextPage = more ? page + 1 : 1
  loading.value = true
  loadError.value = false
  try {
    const result = await listMapPosts(mode.value, tag.value, nextPage)
    if (requestRevision !== revision) return
    const visibleCapsuleTags = result.items.filter(post => post.visibilityMode === 'capsule').flatMap(post => post.tags)
    capsuleTags.value = [...new Set([...capsuleTags.value, ...visibleCapsuleTags])]
    posts.value = more ? [...posts.value, ...result.items] : result.items
    total.value = result.total; page = nextPage
  } catch (error) { if (requestRevision === revision) loadError.value = true; console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
async function loadTags() {
  if (tags.value.length) return
  try { tags.value = await listTags() } catch (error) { console.error(error) }
}
function switchMode(value: MapMode) {
  if (value === mode.value) return
  mode.value = value
  selectTag('')
}
function selectTag(value: string) {
  tag.value = value
  posts.value = []
  total.value = 0
  void load(false)
}
function cardDate(post: MapPost) {
  if (post.visibilityMode === 'capsule' && post.capsuleVisibleAt) return beijingTime(post.capsuleVisibleAt).slice(5, 10) + ' 解锁'
  return beijingTime(post.createdAt).slice(5, 10)
}
function publish() { uni.navigateTo({ url: `/pages/map/create?mode=${mode.value}` }) }
function openViewer() { uni.navigateTo({ url: '/pages/map/viewer' }) }
function open(id: string) { uni.navigateTo({ url: `/pages/map/detail?id=${id}` }) }
async function checkUnlockedCapsules() {
  try {
    const capsules = await listUnlockedCapsules()
    const unseen = capsules.filter(capsule => !uni.getStorageSync(`unilink_capsule_seen_${capsule.id}`))
    if (!unseen.length) return
    unseen.forEach(capsule => uni.setStorageSync(`unilink_capsule_seen_${capsule.id}`, '1'))
    const content = unseen.length === 1
      ? `你的时间胶囊「${unseen[0].title}」已解锁，现在可以回看它了。`
      : `你有 ${unseen.length} 个时间胶囊已解锁，现在可以回看它们了。`
    uni.showModal({ title: '⏳ 时间胶囊已解锁', content, showCancel: false })
  } catch (error) { console.error(error) }
}
function stopTimer() { if (timer) clearInterval(timer); timer = undefined }
onShow(async () => {
  try {
    const user = await ensureCampus()
    if (!user) return
    await Promise.all([load(false), loadTags()])
    await checkUnlockedCapsules()
    stopTimer()
    timer = setInterval(() => { if (!loading.value) load(false) }, 60000)
  } catch (error) { console.error(error) }
})
onHide(stopTimer)
onUnload(stopTimer)
</script>

<style scoped src="./map-ui.css"></style>

<style scoped src="../../components/refined-mobile.css"></style>
<style scoped>
.map-toolbar, .map-count { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
.map-toolbar .tabs { flex: 1; min-width: 0; }
.map-toolbar .tabs button { min-height: 36px; white-space: nowrap; }
.map-toolbar .ul-primary { flex-shrink: 0; }
.map-count .rf-link { min-height: 32px; }
.map-feed { display: grid; gap: 8px; }
.map-entry { width: 100%; min-width: 0; display: grid; grid-template-columns: 44px minmax(0,1fr) auto; gap: 10px; align-items: center; margin: 0; padding: 12px; border: 1px solid var(--rf-line); border-radius: 13px; background: var(--rf-surface); color: var(--rf-accent); text-align: left; line-height: 1.35; }
.map-entry-body { display: grid; gap: 4px; min-width: 0; }
.map-entry-title { color: var(--rf-ink); font-size: 15px; font-weight: 700; overflow-wrap: anywhere; }
.map-entry-mark { display: grid; place-items: center; width: 44px; height: 44px; border-radius: 10px; background: var(--rf-soft); }
.map-entry-mark--capsule { background: #f0e6f1; color: #624572; }
.map-entry-image { display: block; }
.map-entry-tags { display: flex; flex-wrap: wrap; gap: 4px; color: var(--rf-accent); font-size: 11px; }
.map-entry-tags text { padding: 2px 5px; border-radius: 5px; background: var(--rf-paper); overflow-wrap: anywhere; }
@media (min-width: 680px) { .map-feed { grid-template-columns: repeat(2, minmax(0,1fr)); } }
</style>
<style scoped>
.map-entry-stats { display: block; margin-top: 3px; color: #6f7c76; font-size: 11px; }
</style>
