<template>
  <view class="page ul-page">
    <view class="ul-page-header">
      <view><text class="ul-eyebrow">UNILINK · 校友回校</text><text class="ul-title">回母校看看</text><text class="ul-subtitle">约上同届老友，回到熟悉的校园，重温一段旧时光。</text></view>
      <button v-if="alumni" class="ul-primary publish-btn" @click="publish"><text>＋</text> 发起回校局</button>
    </view>
    <view class="campus-banner">
      <view><text class="banner-title">毕业了，也常回来看看</text><text class="banner-copy">由校友发起的返校小聚，可以欢迎在校生同行。</text><view class="banner-tags"><text>✓ 校友发起</text><text>✓ 到点自动结束</text><text>✓ 可邀请在校生</text></view></view>
      <view class="banner-art" aria-hidden="true"><view class="art-ticket ticket-alumni">🎓<text>校友返校</text></view><view class="art-ticket ticket-school">🏫<text>母校之约</text></view></view>
    </view>
    <view class="list-controls">
      <view class="ul-row control-top"><view class="tabs"><button v-for="tab in tabs" :key="tab.value" :class="{ selected: mode === tab.value }" @click="switchMode(tab.value)">{{ tab.label }}</button></view><button class="ul-secondary refresh-btn" :disabled="loading" @click="load(false)">↻ 刷新</button></view>
    </view>
    <view class="ul-row list-caption"><text class="ul-section-title">{{ tabs.find(tab => tab.value === mode)?.label }}</text><text class="ul-muted">北京时间 · 人数含发起人</text></view>
    <view v-if="loadError" class="ul-panel ul-state"><text class="ul-state-symbol">↻</text><text class="ul-state-title">暂时没加载出来</text><text class="ul-muted">请重试，或稍后再来看看。</text><button class="ul-secondary" @click="load(false)">重新加载</button></view>
    <view v-else class="post-grid">
      <view v-for="post in posts" :key="post.id" class="ul-panel post-card" @click="open(post.id)">
        <view class="ul-row"><view class="category-label"><text class="category-symbol">🏫</text><text>校友回校局</text></view><text class="ul-tag" :class="hasStarted(post.activityTime) ? 'ul-tag--gray' : post.status === 'full' ? 'ul-tag--amber' : 'ul-tag--green'">{{ hasStarted(post.activityTime) ? '已结束' : post.status === 'full' ? '已满' : '招募中' }}</text></view>
        <text class="post-title">{{ post.title }}</text>
        <view class="post-tags"><text v-if="post.allowStudent" class="ul-tag">🎒 欢迎在校生</text></view>
        <view class="post-meta"><view><text class="meta-symbol">◷</text><text>{{ beijingTime(post.activityTime) }}</text></view><view><text class="meta-symbol">⌖</text><text>{{ post.locationText }}</text></view></view>
        <view class="capacity-row"><text>已加入 <text class="capacity-number">{{ post.joinedCount }}</text> / {{ post.capacity }} 人</text><text>{{ hasStarted(post.activityTime) ? '活动已结束' : post.capacity - post.joinedCount > 0 ? `还差 ${post.capacity - post.joinedCount} 位` : '人已集结' }}</text></view>
        <view class="ul-progress"><view class="ul-progress-fill" :style="{ width: `${Math.min(post.joinedCount / post.capacity * 100, 100)}%` }" /></view>
        <view class="post-footer"><view class="author"><text class="ul-avatar">{{ nameInitial(post.authorNickname) }}</text><view><text class="author-name">{{ post.authorNickname }}</text><text class="ul-muted">发起人</text></view></view><button class="card-link" @click.stop="open(post.id)">查看 <text>↗</text></button></view>
      </view>
    </view>
    <view v-if="!posts.length && !loading && !loadError" class="ul-panel ul-state"><text class="ul-state-symbol">{{ mode === 'active' ? '🎓' : '◷' }}</text><text class="ul-state-title">{{ mode === 'active' ? '下一场返校之约，等你发起' : '这里还没有回校局' }}</text><text class="ul-muted">{{ mode === 'active' ? (alumni ? '约上老同学，回母校看看。' : '回校局由校友发起，可以回来看望学弟学妹。') : '发起或参加的回校局，会在这里留下记录。' }}</text><button v-if="alumni && mode === 'active'" class="ul-primary" @click="publish">发起回校局</button></view>
    <button v-if="posts.length < total && !loadError" class="ul-secondary load-more" :disabled="loading" @click="load(true)">加载更多回校局</button>
    <text v-if="loading" class="loading-text">正在寻找返校的伙伴…</text>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { beijingTime, hasStarted, nameInitial } from '@/api/buddy'
import { listReunions, type ReunionPost } from '@/api/map'
import { ensureCampus } from '@/pages/buddy/guard'
type ReunionMode = 'active' | 'mine' | 'participating'
const tabs: { value: ReunionMode; label: string }[] = [
  { value: 'active', label: '进行中' }, { value: 'participating', label: '我参加的' }, { value: 'mine', label: '我发起的' },
]
const mode = ref<ReunionMode>('active')
const alumni = ref(false)
const posts = ref<ReunionPost[]>([])
const loading = ref(false)
const loadError = ref(false)
const total = ref(0)
let page = 0
let revision = 0
let timer: ReturnType<typeof setInterval> | undefined
async function load(more = false) {
  const requestRevision = ++revision
  const nextPage = more ? page + 1 : 1
  loading.value = true
  loadError.value = false
  try {
    const result = await listReunions(mode.value, nextPage)
    if (requestRevision !== revision) return
    posts.value = more ? [...posts.value, ...result.items] : result.items
    total.value = result.total; page = nextPage
  } catch (error) { if (requestRevision === revision) loadError.value = true; console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
function switchMode(value: ReunionMode) { mode.value = value; load(false) }
function publish() { uni.navigateTo({ url: '/pages/reunion/create' }) }
function open(id: string) { uni.navigateTo({ url: `/pages/reunion/detail?id=${id}` }) }
function stopTimer() { if (timer) clearInterval(timer); timer = undefined }
onShow(async () => {
  try {
    const user = await ensureCampus()
    if (!user) return
    alumni.value = user.identity === 'alumni'
    await load(false); stopTimer()
    timer = setInterval(() => { if (!loading.value) load(false) }, 60000)
  } catch (error) { console.error(error) }
})
onHide(stopTimer)
onUnload(stopTimer)
</script>

<style scoped src="../map/map-ui.css"></style>
<style scoped>
.ticket-alumni { left: 25px; top: 5px; }.ticket-school { right: 10px; top: 17px; background: #f0fbf7; transform: rotate(12deg); }
</style>
