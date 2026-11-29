<template>
  <view class="page refined-page ul-page">
    <view v-if="post" class="detail-grid">
      <view class="ul-panel event-panel">
        <view class="ul-row"><view class="event-category"><text class="event-icon">{{ categoryIcon(post.category) }}</text><text>{{ categoryLabel(post.category) }}搭子</text></view><text class="ul-tag" :class="ended ? 'ul-tag--gray' : post.status === 'full' ? 'ul-tag--amber' : 'ul-tag--green'">{{ ended ? '已结束' : post.status === 'full' ? '已满员' : '正在招募' }}</text></view><text class="ul-title event-title">{{ post.title }}</text><view class="event-tags"><text v-if="post.activityProject" class="ul-tag">{{ post.activityProject }}</text><text class="ul-tag ul-tag--gray">{{ thresholdLabel(post.threshold) }}</text><text v-for="keyword in post.keywords" :key="keyword" class="ul-tag ul-tag--gray">{{ keyword }}</text><text v-if="post.smartRecruitment" class="ul-tag ul-tag--green">智能招募</text><text v-if="post.pinned" class="ul-tag">✦ 靠谱置顶</text></view>
        <view class="event-facts"><view><text class="fact-icon">◷</text><view><text class="fact-label">活动时间 · 北京时间</text><text class="fact-value">{{ beijingTime(post.activityTime) }}<template v-if="post.endTime"> 至 {{ beijingTime(post.endTime) }}</template></text></view></view><view><text class="fact-icon">⌖</text><view><text class="fact-label">集合地点</text><text class="fact-value">{{ post.locationText }}</text></view></view></view>
      </view>
      <view class="ul-panel join-panel">
        <view class="join-count"><text class="joined-number">{{ post.joinedCount }}</text><text> / {{ post.capacity }} 人</text></view><view class="ul-progress"><view class="ul-progress-fill" :style="{ width: `${Math.min(post.joinedCount / post.capacity * 100, 100)}%` }" /></view>
        <text class="join-tip">{{ joinTip }}</text>
        <view v-if="post.organizer" class="rf-tag">你是发起人</view><view class="organizer-profile"><text class="ul-avatar">{{ nameInitial(post.authorNickname) }}</text><view><text class="organizer-name">{{ post.authorNickname }}</text><text class="ul-muted">赴约 {{ post.authorSuccessCount }} 次 · 缺席 {{ post.authorNoShowCount }} 次</text></view></view>
        <button v-if="organizerId && organizerId !== meId" class="ul-secondary organizer-chat" @click="openChat(organizerId)">咨询发起人</button>
        <button v-if="post.joined" class="ul-secondary organizer-chat" :disabled="groupBusy" @click="openGroup">{{ groupBusy ? '正在打开…' : '活动群聊' }}</button>
      </view>
      <view v-if="post.content" class="ul-panel description-block"><text class="ul-section-title">活动说明</text><text class="content">{{ post.content }}</text></view>
      <view class="ul-panel members-panel">
        <button class="rf-disclosure" :aria-expanded="membersOpen" @click="membersOpen = !membersOpen"><text>参与成员 · {{ post.members.length }}</text><text>{{ membersOpen ? '收起' : '查看 ›' }}</text></button><template v-if="membersOpen">
          <view v-if="ended" class="confirmation-rule"><text>确认截止：{{ beijingTime(post.confirmDeadline) }}（北京时间）</text><text>情况报告经核实后确认；有异议可提交申诉。</text></view>
          <view class="member-grid"><view v-for="member in post.members" :key="member.userId" class="member"><view class="ul-row"><view class="member-profile"><text class="ul-avatar">{{ nameInitial(member.nickname) }}</text><view><text class="member-name">{{ member.nickname }}</text><text class="ul-muted">{{ member.organizer ? '本局发起人' : '同行伙伴' }}</text></view></view><text class="ul-tag" :class="member.result === 'attended' ? 'ul-tag--green' : member.result === 'exempt' ? 'ul-tag--amber' : 'ul-tag--gray'">{{ outcomeLabel(member.result) }}</text></view><text v-if="member.myMark" class="my-mark">✓ 你已标记：{{ member.myMark === 'attended' ? '赴约' : '缺席' }}</text><button v-if="member.userId !== meId" class="ul-secondary member-chat" @click="openChat(member.userId)">私聊</button><view v-if="member.canEvaluate && evaluationOpen" class="member-actions"><button class="ul-secondary attended-action" :disabled="busy" @click="mark(member.userId, 'attended')">✓ TA 赴约了</button><button class="ul-secondary ul-danger" :disabled="busy" @click="confirmAbsent(member.userId)">TA 缺席了</button></view></view></view>
          <button class="rf-link" :disabled="loading" @click="load">刷新状态</button>
        </template>
      </view>
    </view>
    <view v-if="naming && post" class="name-mask">
      <view class="ul-panel name-card">
        <text class="ul-section-title">活动群聊</text>
        <input v-model="groupName" class="ul-input" maxlength="40" aria-label="建群时使用的群名" :placeholder="post.title">
        <view class="name-actions">
          <button class="ul-secondary" @click="naming = false">取消</button>
          <button class="ul-primary" :disabled="groupBusy" @click="createGroup">{{ groupBusy ? '正在打开…' : '进入群聊' }}</button>
        </view>
      </view>
    </view>
    <AttendanceActions v-if="post && post.joined && ended && post.status !== 'cancelled'" :post-id="post.id" :me-id="meId" :members="post.members" />
    <ActivityActions v-if="post" :id="post.id" :organizer="post.organizer" :phase="post.status" :start-time="post.activityTime" :end-time="post.endTime || post.activityTime" :location="post.locationText" :members="post.members" :me-id="meId" @updated="load" />
    <view v-if="post && !post.organizer" class="rf-dock">
      <button v-if="!post.joined" class="ul-primary" :disabled="busy || !student || unavailable || post.joinedCount >= post.capacity" @click="join">{{ busy ? '正在加入…' : unavailable ? '当前不可加入' : post.joinedCount >= post.capacity ? '人数已满' : !student ? '校友不可加入' : '加入搭子局 →' }}</button>
      <button v-else-if="!post.organizer" class="ul-secondary" :disabled="busy || unavailable" @click="leave">{{ busy ? '处理中…' : unavailable ? '当前不可加入' : '退出搭子局' }}</button>
    </view>
    <view v-if="!post" class="ul-panel ul-state"><text class="ul-state-symbol">{{ loading ? '◷' : '↻' }}</text><text class="ul-state-title">{{ loading ? '正在加载这场小计划' : '暂时没有获取到活动' }}</text><text class="ul-muted">{{ loading ? '马上就好，稍等一下。' : '活动可能已下架，也可以重新加载试试。' }}</text><button v-if="!loading" class="ul-secondary" @click="load">重新加载</button></view>
  </view>
</template>

<script setup lang="ts">
import AttendanceActions from '@/components/AttendanceActions.vue'
import ActivityActions from '@/components/ActivityActions.vue'
import { computed, ref } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { thresholdLabel, getBuddy, joinBuddy, leaveBuddy, categoryIcon, categoryLabel, nameInitial, beijingTime, hasStarted, outcomeLabel, type BuddyPost } from '@/api/buddy'
import { markAttendance } from '@/api/punctuality'
import { createGroupFromBuddy } from '@/api/group'
import { ensureCampus } from './guard'
const membersOpen = ref(false)
const post = ref<BuddyPost | null>(null), busy = ref(false), loading = ref(true), student = ref(false), meId = ref(''), groupBusy = ref(false)
const naming = ref(false)
const groupName = ref('')
const clockNow = ref(Date.now())
const unavailable = computed(() => !post.value || post.value.status === 'cancelled' || clockNow.value >= new Date(`${post.value.activityTime}+08:00`).getTime())
const ended = computed(() => post.value ? post.value.status === 'ended' || clockNow.value >= new Date(`${post.value.endTime || post.value.activityTime}+08:00`).getTime() : true)
const evaluationOpen = computed(() => post.value ? clockNow.value < new Date(`${post.value.confirmDeadline}+08:00`).getTime() : false)
const organizerId = computed(() => post.value?.members.find(member => member.organizer)?.userId ?? '')
const joinTip = computed(() => {
  const activity = post.value
  if (!activity) return ''
  if (ended.value) {
    if (!activity.joined) return '这场小计划已经结束'
    return evaluationOpen.value ? '活动已结束，可以在下方确认赴约' : '确认期已结束，本次记录已保留'
  }
  return activity.capacity > activity.joinedCount
    ? `还差 ${activity.capacity - activity.joinedCount} 位同频伙伴`
    : '伙伴已集结，期待这次相遇'
})
let pulse: ReturnType<typeof setInterval> | undefined
function stopPulse() { if (pulse) clearInterval(pulse); pulse = undefined }
onHide(stopPulse)
onUnload(stopPulse)
let id = ''
onLoad(options => { id = String(options?.id ?? '') })
onShow(async () => {
  try {
    const user = await ensureCampus(); if (!user) return; student.value = user.identity === 'student'; meId.value = String(user.id); await load()
    stopPulse(); pulse = setInterval(() => {
      clockNow.value = Date.now()
      if (post.value && hasStarted(post.value.endTime || post.value.activityTime) && post.value.status !== 'ended' && !loading.value) load()
    }, 1000)
  }
  catch (error) { loading.value = false; console.error(error) }
})
async function load() {
  if (!id) return
  loading.value = true
  try { post.value = await getBuddy(id) }
  catch (error) { post.value = null; console.error(error) }
  finally { loading.value = false }
}
async function join() {
  if (busy.value) return
  busy.value = true
  try { post.value = await joinBuddy(id) } catch (error) { console.error(error); await load() }
  finally { busy.value = false }
}
async function leave() {
  if (busy.value) return
  busy.value = true
  try { post.value = await leaveBuddy(id) } catch (error) { console.error(error); await load() }
  finally { busy.value = false }
}
function openChat(peerId: string) { uni.navigateTo({ url: `/pages/chat/room?peerId=${peerId}${peerId === organizerId.value ? `&activityId=${id}` : ''}` }) }
function openGroup() {
  groupName.value = ''
  if (post.value?.organizer) naming.value = true
  else void createGroup()
}
async function createGroup() {
  if (!id || groupBusy.value) return
  groupBusy.value = true
  try {
    const group = await createGroupFromBuddy(id, groupName.value.trim())
    naming.value = false
    uni.navigateTo({ url: `/pages/group/room?id=${group.id}` })
  } catch (error) { console.error(error) }
  finally { groupBusy.value = false }
}
function confirmAbsent(targetId: string) {
  uni.showModal({ title: '确认缺席', content: '请根据实际到场情况标记。报告后先核实，不直接计为缺席。', success: result => { if (result.confirm) mark(targetId, 'absent') } })
}
async function mark(targetId: string, result: 'attended' | 'absent') {
  if (busy.value) return
  busy.value = true
  try {
    const outcome = await markAttendance(id, targetId, result)
    uni.showToast({ title: outcome.result === 'pending' ? '已报告，等待核实' : '已提交核实', icon: 'none' })
    await load()
  } catch (error) { console.error(error) }
  finally { busy.value = false }
}
</script>

<style scoped src="./buddy-ui.css"></style>
<style scoped>
.detail-grid { display: grid; grid-template-columns: minmax(0, 1fr) 285px; align-items: start; gap: 22px; }.event-panel { padding: 30px; }.event-category { display: flex; align-items: center; gap: 11px; color: #8591ac; font-size: 12px; }.event-icon { display: flex; align-items: center; justify-content: center; width: 44px; height: 44px; border-radius: 13px; background: #f4f6fc; font-size: 25px; }.event-title { margin-top: 23px; font-size: 26px; }.event-tags { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 15px; }
.event-facts { display: grid; grid-template-columns: minmax(0, 1fr); gap: 22px; margin-top: 29px; padding: 23px 0; border-top: 1px solid #edf0f6; border-bottom: 1px solid #edf0f6; }.event-facts > view { display: flex; gap: 13px; align-items: flex-start; }.fact-icon { color: #91a0c8; font-size: 23px; width: 25px; line-height: 1.5; flex-shrink: 0; }.fact-label { display: block; color: #7b899f; font-size: 10px; }.fact-value { display: block; margin-top: 6px; color: #66738e; font-size: 14px; overflow-wrap: anywhere; }.description-block { margin-top: 25px; }.description-block .ul-section-title { font-size: 15px; }.content { display: block; margin-top: 14px; color: #6c7b93; font-size: 13px; line-height: 1.9; white-space: pre-wrap; overflow-wrap: anywhere; }
.join-panel { padding: 26px; }.join-panel .ul-eyebrow { font-size: 9px; letter-spacing: 1px; }.join-count { margin-top: 16px; color: #a6aec0; font-size: 14px; }.joined-number { color: #5a6fe0; font-size: 38px; font-weight: 700; line-height: 1.4; }.join-panel .ul-progress { margin-top: 18px; }.join-tip { display: block; margin: 12px 0 23px; color: #708099; font-size: 11px; }.organizer-note { padding: 12px; background: #eef7f3; border-radius: 11px; color: #66a188; font-size: 12px; text-align: center; }.organizer-profile { display: flex; align-items: center; gap: 10px; padding-top: 22px; margin-top: 24px; border-top: 1px solid #edf0f6; }.organizer-name { display: block; color: #76829b; font-size: 12px; font-weight: 600; }.organizer-profile .ul-muted { display: block; margin-top: 4px; font-size: 9px; }.organizer-chat, .member-chat { margin-top: 14px; min-height: 36px; font-size: 12px; }
.members-panel { grid-column: 1 / -1; padding: 28px 30px; }.members-panel .ul-subtitle { font-size: 12px; }.member-count { margin-left: 5px; color: #a1acce; font-size: 13px; }.refresh-state { min-height: 35px; padding: 0 13px; font-size: 11px; flex-shrink: 0; }.confirmation-rule { display: flex; flex-direction: column; gap: 5px; padding: 14px 17px; margin-top: 20px; background: #f7f9fd; border-radius: 11px; color: #77879f; font-size: 11px; }.member-grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 16px; margin-top: 23px; }.member { padding: 18px; border: 1px solid #ecf0f6; border-radius: 14px; }.member-profile { display: flex; align-items: center; gap: 10px; min-width: 0; }.member-name { display: block; color: #66738c; font-size: 13px; overflow-wrap: anywhere; }.member-profile .ul-muted { display: block; margin-top: 3px; font-size: 10px; }.member .ul-row { gap: 8px; }.member .ul-tag { flex-shrink: 0; font-size: 10px; }.my-mark { display: block; margin-top: 14px; color: #97a2b8; font-size: 10px; }.member-actions { display: flex; gap: 10px; margin-top: 17px; }.member-actions button { flex: 1; padding: 0 6px; min-height: 36px; font-size: 11px; }.attended-action { background: #f0f8f5; color: #669d86; border-color: #dceee5; }
.description-block { grid-column: 1 / -1; margin-top: 0; }
.join-panel .ul-primary:not([disabled]) { background: #b84061; }
@media (max-width: 780px) { .detail-grid { grid-template-columns: minmax(0, 1fr); }.members-panel { grid-column: auto; }.join-panel { display: flex; flex-direction: column; }.organizer-profile { margin-top: 20px; }.member-grid { grid-template-columns: minmax(0, 1fr); } }
@media (max-width: 600px) { .event-panel { padding: 24px; }.event-title { font-size: 23px; }.members-panel { padding: 22px; }.members-panel > .ul-row { flex-wrap: wrap; }.member { padding: 15px; } }
.name-mask { position: fixed; inset: 0; z-index: 20; display: flex; align-items: center; justify-content: center; padding: 24px; background: rgba(32, 43, 69, .35); }
.name-card { width: min(420px, 100%); display: flex; flex-direction: column; gap: 12px; }
.name-actions { display: flex; justify-content: flex-end; gap: 10px; }
.name-actions button { min-height: 40px; }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
