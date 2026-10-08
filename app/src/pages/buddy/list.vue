<template>
  <view class="page ul-page">
    <view class="ul-page-header">
      <view><text class="ul-eyebrow">UNILINK · 校园搭子</text><text class="ul-title">找个搭子，一起出发</text><text class="ul-subtitle">把想做的事，变成有人一起的小计划。</text></view>
      <button v-if="student" class="ul-primary publish-btn" @click="publish"><text>＋</text> 发起搭子局</button>
    </view>
    <view class="campus-banner">
      <view><text class="banner-title">同一个校园，找到同频的你</text><text class="banner-copy">从一顿饭、一场球，到一次顺路的拼车。</text><view class="banner-tags"><text>✓ 同校伙伴</text><text>✓ 真实认证</text><text>✓ 赴约有记录</text></view></view>
      <view class="banner-art" aria-hidden="true"><view class="art-ticket ticket-study">📖<text>一起自习</text></view><view class="art-ticket ticket-car">🚘<text>顺路同行</text></view></view>
    </view>
    <view class="list-controls">
      <view class="ul-row control-top"><view class="tabs"><button v-for="tab in tabs" :key="tab.value" :class="{ selected: mode === tab.value }" @click="switchMode(tab.value)">{{ tab.label }}</button></view><button class="ul-secondary refresh-btn" :disabled="loading" @click="load(false)">↻ 刷新</button></view>
      <view class="category-chips"><button v-for="(category, index) in filters" :key="category.value" class="ul-chip" :class="{ 'is-active': categoryIndex === index }" @click="selectCategory(index)"><text v-if="category.icon">{{ category.icon }}</text>{{ category.label }}</button></view>
    </view>
    <view class="ul-row list-caption"><text class="ul-section-title">{{ tabs.find(tab => tab.value === mode)?.label }}</text><text class="ul-muted">北京时间 · 人数含发起人</text></view>
    <view v-if="loadError" class="ul-panel ul-state"><text class="ul-state-symbol">↻</text><text class="ul-state-title">暂时没加载出来</text><text class="ul-muted">请重试，或稍后再来看看。</text><button class="ul-secondary" @click="load(false)">重新加载</button></view>
    <view v-else class="post-grid">
      <view v-for="post in visiblePosts" :key="post.id" class="ul-panel post-card" @click="open(post.id)">
        <view class="ul-row"><view class="category-label"><text class="category-symbol">{{ categoryIcon(post.category) }}</text><text>{{ categoryLabel(post.category) }}</text></view><text class="ul-tag" :class="hasStarted(post.activityTime) ? 'ul-tag--gray' : post.status === 'full' ? 'ul-tag--amber' : 'ul-tag--green'">{{ statusLabel(post) }}</text></view>
        <text class="post-title">{{ post.title }}</text>
        <view class="post-tags"><text class="ul-tag ul-tag--gray">{{ thresholdLabel(post.threshold) }}</text><text v-if="post.pinned" class="ul-tag">✦ 靠谱置顶</text></view>
        <view class="post-meta"><view><text class="meta-symbol">◷</text><text>{{ beijingTime(post.activityTime) }}</text></view><view><text class="meta-symbol">⌖</text><text>{{ post.locationText }}</text></view></view>
        <view class="capacity-row"><text>已加入 <text class="capacity-number">{{ post.joinedCount }}</text> / {{ post.capacity }} 人</text><text>{{ hasStarted(post.activityTime) ? '活动已结束' : post.capacity - post.joinedCount > 0 ? `还差 ${post.capacity - post.joinedCount} 位搭子` : '伙伴已集结' }}</text></view>
        <view class="ul-progress"><view class="ul-progress-fill" :style="{ width: `${Math.min(post.joinedCount / post.capacity * 100, 100)}%` }" /></view>
        <view class="post-footer"><view class="author"><text class="ul-avatar">{{ nameInitial(post.authorNickname) }}</text><view><text class="author-name">{{ post.authorNickname }}</text><text class="ul-muted">赴约 {{ post.authorSuccessCount }} 次 · 鸽过 {{ post.authorNoShowCount }} 次</text></view></view><button class="card-link" @click.stop="open(post.id)">查看 <text>↗</text></button></view>
      </view>
    </view>
    <view v-if="!visiblePosts.length && !loading && !loadError" class="ul-panel ul-state"><text class="ul-state-symbol">{{ mode === 'active' ? '✦' : '◷' }}</text><text class="ul-state-title">{{ mode === 'active' ? '下一场相遇，等你发起' : '这里还没有搭子局' }}</text><text class="ul-muted">{{ mode === 'active' ? '换个活动类型看看，或邀请同校伙伴一起出发。' : '参加或发起的活动，会在这里留下记录。' }}</text><button v-if="student && mode === 'active'" class="ul-primary" @click="publish">发起一个搭子局</button></view>
    <button v-if="posts.length < total && !loadError" class="ul-secondary load-more" :disabled="loading" @click="load(true)">加载更多搭子局</button>
    <text v-if="loading" class="loading-text">正在寻找同频的伙伴…</text>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { categories, thresholdLabel, categoryIcon, categoryLabel, nameInitial, beijingTime, hasStarted, listBuddies, type BuddyMode, type BuddyPost } from '@/api/buddy'
import { ensureCampus } from './guard'

const tabs: { value: BuddyMode; label: string }[] = [
  { value: 'active', label: '正在招募' }, { value: 'participating', label: '我参加的' }, { value: 'mine', label: '我发起的' },
]
const filters = [{ value: '', label: '全部', icon: '' }, ...categories]
const mode = ref<BuddyMode>('active')
const categoryIndex = ref(0)
const student = ref(false)
const posts = ref<BuddyPost[]>([])
const loading = ref(false)
const loadError = ref(false)
const total = ref(0)
const clockNow = ref(Date.now())
const visiblePosts = computed(() => mode.value === 'active'
  ? posts.value.filter(post => new Date(`${post.activityTime}+08:00`).getTime() > clockNow.value)
  : posts.value)
onLoad(options => { if (options?.mode === 'participating') mode.value = 'participating' })
let page = 0
let revision = 0
let timer: ReturnType<typeof setInterval> | undefined
let pulse: ReturnType<typeof setInterval> | undefined
async function load(more = false) {
  const requestRevision = ++revision
  const nextPage = more ? page + 1 : 1
  loading.value = true
  loadError.value = false
  try {
    const result = await listBuddies(mode.value, filters[categoryIndex.value].value, nextPage)
    if (requestRevision !== revision) return
    posts.value = more ? [...posts.value, ...result.items] : result.items
    total.value = result.total; page = nextPage
  } catch (error) { if (requestRevision === revision) loadError.value = true; console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
function switchMode(value: BuddyMode) { mode.value = value; load(false) }
function selectCategory(index: number) { categoryIndex.value = index; load(false) }
function publish() { uni.navigateTo({ url: '/pages/buddy/create' }) }
function open(id: string) { uni.navigateTo({ url: `/pages/buddy/detail?id=${id}` }) }
function statusLabel(post: BuddyPost) {
  if (hasStarted(post.activityTime)) {
    return clockNow.value < new Date(`${post.confirmDeadline}+08:00`).getTime() ? '已结束，可确认赴约' : '已结束'
  }
  return post.status === 'full' ? '已满' : '招募中'
}
function stopTimer() { if (timer) clearInterval(timer); if (pulse) clearInterval(pulse); timer = undefined; pulse = undefined }
onShow(async () => {
  try {
    const user = await ensureCampus()
    if (!user) return
    student.value = user.identity === 'student'
    await load(false); stopTimer()
    timer = setInterval(() => { if (!loading.value) load(false) }, 60000)
    pulse = setInterval(() => { clockNow.value = Date.now() }, 1000)
  } catch (error) { console.error(error) }
})
onHide(stopTimer)
onUnload(stopTimer)
</script>

<style scoped src="./buddy-ui.css"></style>
<style scoped>
.publish-btn { flex-shrink: 0; }
.campus-banner { position: relative; display: flex; align-items: center; justify-content: space-between; gap: 28px; min-height: 178px; padding: 30px 34px; border-radius: 23px; background: linear-gradient(115deg, #eef1ff, #e8ecff 65%, #e7f3fc); overflow: hidden; }
.banner-title { display: block; font-size: 23px; font-weight: 700; color: #3b488a; }
.banner-copy { display: block; margin-top: 9px; font-size: 13px; color: #6a7ba3; }
.banner-tags { display: flex; flex-wrap: wrap; gap: 20px; margin-top: 23px; font-size: 11px; color: #687aa0; }
.banner-art { position: relative; width: 235px; height: 155px; flex-shrink: 0; }
.art-ticket { position: absolute; display: flex; flex-direction: column; align-items: center; justify-content: center; width: 108px; height: 125px; border: 5px solid #fff; border-radius: 18px; background: #fff8e8; box-shadow: 0 14px 30px rgba(78, 94, 160, .1); font-size: 37px; transform: rotate(-12deg); }
.art-ticket text { margin-top: 9px; font-size: 11px; color: #7781a0; }
.ticket-study { left: 25px; top: 5px; }.ticket-car { right: 10px; top: 17px; background: #f0fbf7; transform: rotate(12deg); }
.list-controls { display: flex; flex-direction: column; gap: 18px; }.tabs { display: flex; gap: 4px; padding: 5px; border-radius: 13px; background: #eaeef6; }
.tabs button { margin: 0; padding: 0 21px; height: 37px; line-height: 37px; border-radius: 9px; background: transparent; color: #7e889e; font-size: 13px; }.tabs button::after { border: none; }
.tabs .selected { background: #fff; color: #4b5edb; font-weight: 600; box-shadow: 0 2px 7px rgba(50, 66, 114, .07); }
.refresh-btn { min-height: 39px; padding: 0 15px; font-size: 12px; }.category-chips { display: flex; flex-wrap: wrap; gap: 9px; }.list-caption { margin-top: 3px; }
.post-grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 20px; }.post-grid:empty { display: none; }
.post-card { cursor: pointer; transition: border-color .2s, box-shadow .2s; }.category-label { display: flex; align-items: center; gap: 9px; font-size: 12px; color: #718099; }.category-symbol { display: flex; align-items: center; justify-content: center; width: 35px; height: 35px; border-radius: 10px; background: #f7f8fc; font-size: 20px; }
.post-title { display: block; margin-top: 18px; color: #26324d; font-size: 19px; font-weight: 700; line-height: 1.5; overflow-wrap: anywhere; }.post-tags { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 11px; }
.post-meta { display: flex; flex-direction: column; gap: 10px; margin: 23px 0; color: #66758e; font-size: 13px; }.post-meta view { display: flex; gap: 11px; align-items: flex-start; }.post-meta text:last-child { min-width: 0; overflow-wrap: anywhere; }.meta-symbol { color: #9aa5bc; font-size: 17px; line-height: 1.3; width: 16px; flex-shrink: 0; }
.capacity-row { display: flex; justify-content: space-between; flex-wrap: wrap; gap: 8px; margin-bottom: 10px; color: #7c8ba2; font-size: 11px; }.capacity-number { color: #6473db; font-weight: 700; }
.post-footer { display: flex; justify-content: space-between; align-items: center; gap: 10px; padding-top: 19px; margin-top: 22px; border-top: 1px solid #f0f2f7; }.author { display: flex; align-items: center; gap: 10px; min-width: 0; }.author-name { display: block; color: #627089; font-size: 12px; font-weight: 600; overflow-wrap: anywhere; }.author .ul-muted { display: block; margin-top: 3px; font-size: 10px; }.card-link { flex-shrink: 0; display: flex; gap: 8px; align-items: center; padding: 6px 2px 6px 8px; margin: 0; background: transparent; color: #6979df; font-size: 12px; line-height: 1.5; }.card-link::after { border: none; }
.load-more { align-self: center; }.loading-text { text-align: center; color: #929db3; font-size: 12px; }
@media (hover: hover) { .post-card:hover { border-color: #c9d1ff; box-shadow: 0 9px 30px rgba(61, 80, 145, .08); } }
@media (max-width: 760px) { .post-grid { grid-template-columns: minmax(0, 1fr); }.banner-art { width: 170px; }.art-ticket { width: 88px; height: 105px; }.ticket-study { left: 0; } }
@media (max-width: 600px) { .ul-page-header { flex-direction: column; }.publish-btn { align-self: flex-start; min-height: 42px; }.campus-banner { padding: 20px 22px; min-height: 0; }.banner-title { font-size: 18px; }.banner-copy { max-width: 240px; font-size: 12px; }.banner-art { display: none; }.banner-tags { gap: 12px; font-size: 10px; margin-top: 17px; }.tabs { flex: 1; }.tabs button { flex: 1; padding: 0 8px; font-size: 12px; }.control-top { gap: 8px; }.refresh-btn { padding: 0 10px; }.category-chips { gap: 7px; }.ul-chip { padding: 0 11px; font-size: 12px; }.list-caption .ul-muted { font-size: 10px; }.post-card { padding: 23px; } }
</style>
