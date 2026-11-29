<template>
  <view class="page refined-page rf-campus ul-page">
    <view class="ul-page-header reunion-heading">
      <view><text class="ul-title">回校局</text><text v-if="alumni" class="ul-tag ul-tag--amber">校友</text></view>
      <view class="reunion-actions">
        <button v-if="alumni" class="ul-secondary" @click="openCampus">⌖ 校园</button>
        <button v-if="alumni" class="ul-primary" @click="publish">＋ 发起回校局</button>
        <button v-else class="ul-secondary" :disabled="loading" @click="load(false)">刷新</button>
      </view>
    </view>
    <view class="rf-campus-cover">
      <image class="rf-campus-image" src="/static/reunion-campus.jpg" mode="aspectFill" aria-label="校园掠影" />
      <text class="rf-campus-image-label">校园掠影</text>
    </view>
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
    <view v-if="!posts.length && !loading && !loadError" class="ul-panel ul-state"><text class="ul-state-symbol">🎓</text><text class="ul-state-title">暂无回校局</text><button v-if="alumni" class="ul-primary" @click="publish">发起回校局</button></view>
    <button v-if="posts.length < total && !loadError" class="ul-secondary load-more" :disabled="loading" @click="load(true)">加载更多回校局</button>
    <text v-if="loading" class="loading-text">正在加载回校局…</text>
    <CoreProductNav v-if="alumni" active="reunion" :student="false" />
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import CoreProductNav from '@/components/CoreProductNav.vue'
import { onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { beijingTime, hasStarted, nameInitial } from '@/api/buddy'
import { listReunions, type ReunionPost } from '@/api/map'
import { ensureCampus } from '@/pages/buddy/guard'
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
    const result = await listReunions('active', nextPage)
    if (requestRevision !== revision) return
    posts.value = more ? [...posts.value, ...result.items] : result.items
    total.value = result.total; page = nextPage
  } catch (error) { if (requestRevision === revision) loadError.value = true; console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
function openCampus() { uni.navigateTo({ url: '/pages/index/index?view=campus' }) }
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
.reunion-heading { align-items: center; }
.reunion-actions { display: flex; flex-shrink: 0; gap: 6px; }
.reunion-actions button { min-height: 42px; padding: 0 10px; font-size: 12px; }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
