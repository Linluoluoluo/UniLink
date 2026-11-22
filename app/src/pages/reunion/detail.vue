<template>
  <view class="page ul-page">
    <view v-if="post" class="detail-grid">
      <view class="ul-panel event-panel">
        <view class="ul-row"><view class="event-category"><text class="event-icon">🏫</text><text>校友回校局</text></view><text class="ul-tag" :class="ended ? 'ul-tag--gray' : post.status === 'full' ? 'ul-tag--amber' : 'ul-tag--green'">{{ ended ? '已结束' : post.status === 'full' ? '已满员' : '正在招募' }}</text></view><text class="ul-title event-title">{{ post.title }}</text><view class="event-tags"><text v-if="post.allowStudent" class="ul-tag">🎒 欢迎在校生</text><text v-else class="ul-tag ul-tag--gray">仅限校友参加</text></view>
        <view class="event-facts"><view><text class="fact-icon">◷</text><view><text class="fact-label">回校时间 · 北京时间</text><text class="fact-value">{{ beijingTime(post.activityTime) }}</text></view></view><view><text class="fact-icon">⌖</text><view><text class="fact-label">集合地点</text><text class="fact-value">{{ post.locationText }}</text></view></view></view>
        <view class="description-block"><text class="ul-section-title">关于这次回校局</text><text class="content">{{ post.content || '发起人还没有补充说明，按约定的时间和地点集合吧。' }}</text></view>
      </view>
      <view class="ul-panel join-panel">
        <text class="ul-eyebrow">BACK TO CAMPUS</text><view class="join-count"><text class="joined-number">{{ post.joinedCount }}</text><text> / {{ post.capacity }} 人</text></view><text class="ul-help">人数包含发起人</text><view class="ul-progress"><view class="ul-progress-fill" :style="{ width: `${Math.min(post.joinedCount / post.capacity * 100, 100)}%` }" /></view>
        <text class="join-tip">{{ joinTip }}</text>
        <view v-if="post.organizer" class="organizer-note">✓ 你是本局发起人</view>
        <button v-else-if="!post.joined && joinVisible" class="ul-primary" :disabled="busy || ended || post.joinedCount >= post.capacity" @click="join">{{ busy ? '正在加入…' : ended ? '活动已结束' : post.joinedCount >= post.capacity ? '人数已满' : '加入回校局 →' }}</button>
        <button v-else-if="post.joined" class="ul-secondary" :disabled="busy || ended" @click="leave">{{ busy ? '处理中…' : ended ? '活动已结束' : '退出回校局' }}</button>
        <view v-else class="organizer-note">🎓 该回校局未开放给在校生</view>
        <view class="organizer-profile"><text class="ul-avatar">{{ nameInitial(post.authorNickname) }}</text><view><text class="organizer-name">{{ post.authorNickname }}</text><text class="ul-muted">本局发起人</text></view></view>
      </view>
      <view class="ul-panel members-panel">
        <view class="ul-row"><view><text class="ul-section-title">一起回校的人 <text class="member-count">{{ post.members.length }}</text></text><text class="ul-subtitle">{{ ended ? '这次返校之约，已经画上句号。' : '加入的人，会在这里集结。' }}</text></view><button class="ul-secondary refresh-state" :disabled="loading" @click="load">↻ 刷新状态</button></view>
        <view class="member-grid"><view v-for="member in post.members" :key="member.userId" class="member"><view class="member-profile"><text class="ul-avatar">{{ nameInitial(member.nickname) }}</text><view><text class="member-name">{{ member.nickname }}</text><text class="ul-muted">同行校友</text></view></view></view></view>
      </view>
    </view>
    <button v-if="post?.joined" class="ul-secondary" @click="openActivityGroup">进入活动群聊</button><ActivityActions v-if="post" :id="post.id" :organizer="post.organizer" :phase="post.status" :start-time="post.activityTime" :end-time="post.endTime || post.activityTime" :location="post.locationText" :members="post.members" :me-id="String(storeUserId)" @updated="load" />
    <view v-if="!post" class="ul-panel ul-state"><text class="ul-state-symbol">{{ loading ? '◷' : '↻' }}</text><text class="ul-state-title">{{ loading ? '正在加载这次回校局' : '暂时没有获取到活动' }}</text><text class="ul-muted">{{ loading ? '马上就好，稍等一下。' : '活动可能已下架，也可以重新加载试试。' }}</text><button v-if="!loading" class="ul-secondary" @click="load">重新加载</button></view>
  </view>
</template>

<script setup lang="ts">
import { useUserStore } from '@/stores/user'
import { createGroupFromBuddy } from '@/api/group'
import ActivityActions from '@/components/ActivityActions.vue'
const userStore = useUserStore()
const storeUserId = computed(() => userStore.me?.id || '')
async function openActivityGroup() { if (!post.value) return; try { const group = await createGroupFromBuddy(post.value.id, post.value.title.slice(0, 40)); uni.navigateTo({ url: `/pages/group/room?id=${group.id}` }) } catch (e) { console.error(e) } }
import { computed, ref } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { beijingTime, hasStarted, nameInitial } from '@/api/buddy'
import { getReunion, joinReunion, leaveReunion, type ReunionPost } from '@/api/map'
import { ensureCampus } from '@/pages/buddy/guard'
const post = ref<ReunionPost | null>(null)
const busy = ref(false)
const loading = ref(true)
const student = ref(false)
const clockNow = ref(Date.now())
const ended = computed(() => post.value ? ['ended', 'cancelled', 'ongoing'].includes(post.value.status) || clockNow.value >= new Date(`${post.value.activityTime}+08:00`).getTime() : true)
const joinVisible = computed(() => !post.value || !student.value || post.value.allowStudent)
const joinTip = computed(() => {
  const activity = post.value
  if (!activity) return ''
  if (ended.value) return '这次回校局已经结束'
  return activity.capacity > activity.joinedCount
    ? `还差 ${activity.capacity - activity.joinedCount} 位返校伙伴`
    : '人已集结，期待这次回校相见'
})
let pulse: ReturnType<typeof setInterval> | undefined
function stopPulse() { if (pulse) clearInterval(pulse); pulse = undefined }
onHide(stopPulse)
onUnload(stopPulse)
let id = ''
onLoad(options => { id = String(options?.id ?? '') })
onShow(async () => {
  try {
    const user = await ensureCampus(); if (!user) return
    student.value = user.identity === 'student'
    await load()
    stopPulse(); pulse = setInterval(() => {
      clockNow.value = Date.now()
      if (post.value && hasStarted(post.value.activityTime) && post.value.status !== 'ended' && !loading.value) load()
    }, 1000)
  } catch (error) { loading.value = false; console.error(error) }
})
async function load() {
  if (!id) return
  loading.value = true
  try { post.value = await getReunion(id) }
  catch (error) { post.value = null; console.error(error) }
  finally { loading.value = false }
}
async function join() {
  if (busy.value) return
  busy.value = true
  try { post.value = await joinReunion(id) } catch (error) { console.error(error); await load() }
  finally { busy.value = false }
}
async function leave() {
  if (busy.value) return
  busy.value = true
  try { post.value = await leaveReunion(id) } catch (error) { console.error(error); await load() }
  finally { busy.value = false }
}
</script>

<style scoped src="../map/map-ui.css"></style>
<style scoped>
.detail-grid { display: grid; grid-template-columns: minmax(0, 1fr) 285px; align-items: start; gap: 22px; }.event-panel { padding: 30px; }.event-category { display: flex; align-items: center; gap: 11px; color: #8591ac; font-size: 12px; }.event-icon { display: flex; align-items: center; justify-content: center; width: 44px; height: 44px; border-radius: 13px; background: #f4f6fc; font-size: 25px; }.event-title { margin-top: 23px; font-size: 26px; }.event-tags { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 15px; }
.event-facts { display: grid; grid-template-columns: minmax(0, 1fr); gap: 22px; margin-top: 29px; padding: 23px 0; border-top: 1px solid #edf0f6; border-bottom: 1px solid #edf0f6; }.event-facts > view { display: flex; gap: 13px; align-items: flex-start; }.fact-icon { color: #91a0c8; font-size: 23px; width: 25px; line-height: 1.5; flex-shrink: 0; }.fact-label { display: block; color: #7b899f; font-size: 10px; }.fact-value { display: block; margin-top: 6px; color: #66738e; font-size: 14px; overflow-wrap: anywhere; }.description-block { margin-top: 25px; }.description-block .ul-section-title { font-size: 15px; }.content { display: block; margin-top: 14px; color: #6c7b93; font-size: 13px; line-height: 1.9; white-space: pre-wrap; overflow-wrap: anywhere; }
.join-panel { padding: 26px; }.join-panel .ul-eyebrow { font-size: 9px; letter-spacing: 1px; }.join-count { margin-top: 16px; color: #a6aec0; font-size: 14px; }.joined-number { color: #5a6fe0; font-size: 38px; font-weight: 700; line-height: 1.4; }.join-panel .ul-progress { margin-top: 18px; }.join-tip { display: block; margin: 12px 0 23px; color: #708099; font-size: 11px; }.organizer-note { padding: 12px; background: #eef7f3; border-radius: 11px; color: #66a188; font-size: 12px; text-align: center; }.organizer-profile { display: flex; align-items: center; gap: 10px; padding-top: 22px; margin-top: 24px; border-top: 1px solid #edf0f6; }.organizer-name { display: block; color: #76829b; font-size: 12px; font-weight: 600; }.organizer-profile .ul-muted { display: block; margin-top: 4px; font-size: 9px; }
.members-panel { grid-column: 1 / -1; padding: 28px 30px; }.members-panel .ul-subtitle { font-size: 12px; }.member-count { margin-left: 5px; color: #a1acce; font-size: 13px; }.refresh-state { min-height: 35px; padding: 0 13px; font-size: 11px; flex-shrink: 0; }.member-grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 16px; margin-top: 23px; }.member { padding: 18px; border: 1px solid #ecf0f6; border-radius: 14px; }.member-profile { display: flex; align-items: center; gap: 10px; min-width: 0; }.member-name { display: block; color: #66738c; font-size: 13px; overflow-wrap: anywhere; }.member-profile .ul-muted { display: block; margin-top: 3px; font-size: 10px; }
@media (max-width: 780px) { .detail-grid { grid-template-columns: minmax(0, 1fr); }.members-panel { grid-column: auto; }.join-panel { display: flex; flex-direction: column; }.organizer-profile { margin-top: 20px; }.member-grid { grid-template-columns: minmax(0, 1fr); } }
@media (max-width: 600px) { .event-panel { padding: 24px; }.event-title { font-size: 23px; }.members-panel { padding: 22px; }.members-panel > .ul-row { flex-wrap: wrap; }.member { padding: 15px; } }
</style>
