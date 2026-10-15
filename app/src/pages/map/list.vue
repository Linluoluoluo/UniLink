<template>
  <view class="page ul-page">
    <view class="ul-page-header">
      <view><text class="ul-eyebrow">UNILINK · 校园地图</text><text class="ul-title">一张地图，写下校园记忆</text><text class="ul-subtitle">把走过的路标成地点，把想说的话寄给未来。</text></view>
      <button class="ul-primary publish-btn" @click="publish"><text>＋</text> {{ mode === 'capsule' ? '写下时间胶囊' : '发布地图帖' }}</button>
    </view>
    <view class="campus-banner">
      <view><text class="banner-title">同一个校园，同一张地图</text><text class="banner-copy">标记常去的角落，或把心事封存成一颗时间胶囊。</text><view class="banner-tags"><text>✓ 地点打卡</text><text>✓ 胶囊定时解锁</text><text>✓ 到期自动淡出</text></view></view>
      <view class="banner-art" aria-hidden="true"><view class="art-ticket ticket-pin">📍<text>地图打卡</text></view><view class="art-ticket ticket-capsule">⏳<text>时间胶囊</text></view></view>
    </view>
    <view class="list-controls">
      <view class="ul-row control-top"><view class="tabs"><button v-for="tab in tabs" :key="tab.value" :class="{ selected: mode === tab.value }" @click="switchMode(tab.value)">{{ tab.label }}</button></view><view class="control-actions"><button class="ul-secondary" @click="openViewer">🗺 地图视图</button><button class="ul-secondary refresh-btn" :disabled="loading" @click="load(false)">↻ 刷新</button></view></view>
      <view v-if="mode === 'capsule'" class="tag-chips"><button v-for="(tag, index) in tagFilters" :key="tag" class="ul-chip" :class="{ 'is-active': tagIndex === index }" @click="selectTag(index)">{{ tag }}</button></view>
    </view>
    <view class="ul-row list-caption"><text class="ul-section-title">{{ tabs.find(tab => tab.value === mode)?.label }}</text><text class="ul-muted">北京时间 · 帖子到期后自动淡出</text></view>
    <view v-if="loadError" class="ul-panel ul-state"><text class="ul-state-symbol">↻</text><text class="ul-state-title">暂时没加载出来</text><text class="ul-muted">请重试，或稍后再来看看。</text><button class="ul-secondary" @click="load(false)">重新加载</button></view>
    <view v-else class="post-grid">
      <view v-for="post in posts" :key="post.id" class="ul-panel post-card" @click="open(post.id)">
        <view class="ul-row"><view class="category-label"><text class="category-symbol">{{ post.visibilityMode === 'capsule' ? '⏳' : '📍' }}</text><text>{{ post.visibilityMode === 'capsule' ? '时间胶囊' : '地图帖' }}</text></view><text v-if="post.visibilityMode === 'capsule'" class="ul-tag ul-tag--amber">已于 {{ beijingTime(post.capsuleVisibleAt || '') }} 解锁</text></view>
        <text class="post-title">{{ post.title }}</text>
        <view v-if="post.tags.length" class="post-tags"><text v-for="tag in post.tags" :key="tag" class="ul-tag ul-tag--gray">{{ tag }}</text></view>
        <view class="post-meta">
          <view v-if="post.locationName || post.locationText"><text class="meta-symbol">⌖</text><text>{{ post.locationName || post.locationText }}</text></view>
          <view><text class="meta-symbol">◷</text><text>{{ beijingTime(post.createdAt) }} 发布</text></view>
          <view><text class="meta-symbol">◴</text><text>{{ beijingTime(post.expiresAt) }} 到期</text></view>
        </view>
        <view class="post-footer"><text class="ul-muted">{{ post.images.length ? `含 ${post.images.length} 张图片` : '纯文字记录' }}</text><button class="card-link" @click.stop="open(post.id)">查看 <text>↗</text></button></view>
      </view>
    </view>
    <view v-if="!posts.length && !loading && !loadError" class="ul-panel ul-state"><text class="ul-state-symbol">{{ mode === 'capsule' ? '⏳' : '📍' }}</text><text class="ul-state-title">{{ mode === 'capsule' ? '还没有解锁的时间胶囊' : '这张地图还没有足迹' }}</text><text class="ul-muted">{{ mode === 'capsule' ? '写下一颗胶囊，到了约定那天它会替你打开。' : '标记一个常去的角落，写下此刻的校园记忆。' }}</text><button class="ul-primary" @click="publish">{{ mode === 'capsule' ? '写下时间胶囊' : '发布地图帖' }}</button></view>
    <button v-if="posts.length < total && !loadError" class="ul-secondary load-more" :disabled="loading" @click="load(true)">加载更多{{ mode === 'capsule' ? '胶囊' : '地图帖' }}</button>
    <text v-if="loading" class="loading-text">正在翻开校园地图…</text>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { beijingTime } from '@/api/buddy'
import { listMapPosts, listTags, listUnlockedCapsules, type MapMode, type MapPost } from '@/api/map'
import { ensureCampus } from '@/pages/buddy/guard'

const tabs: { value: MapMode; label: string }[] = [
  { value: 'all', label: '地图帖' }, { value: 'capsule', label: '时间胶囊' },
]
const mode = ref<MapMode>('all')
const tags = ref<string[]>([])
const tagIndex = ref(0)
const tagFilters = computed(() => ['全部', ...tags.value])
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
    const result = await listMapPosts(mode.value, tagIndex.value === 0 ? '' : tagFilters.value[tagIndex.value], nextPage)
    if (requestRevision !== revision) return
    posts.value = more ? [...posts.value, ...result.items] : result.items
    total.value = result.total; page = nextPage
  } catch (error) { if (requestRevision === revision) loadError.value = true; console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
async function loadTags() {
  if (tags.value.length) return
  try { tags.value = await listTags() } catch (error) { console.error(error) }
}
function switchMode(value: MapMode) { mode.value = value; tagIndex.value = 0; load(false) }
function selectTag(index: number) { tagIndex.value = index; load(false) }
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
