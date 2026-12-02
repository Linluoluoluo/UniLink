<template>
  <view class="page refined-page ul-page buddy-detail">
    <view v-if="post" class="dt-layout">
      <view class="dt-hero">
        <view class="dt-hero-top">
          <view class="dt-category"><view class="dt-category-icon"><RecruitmentIcon :name="activityIcon(post.category)" /></view><text>{{ categoryLabel(post.category) }}邀约</text></view>
          <text class="dt-status" :class="`is-${statusTone}`">{{ statusLabel }}</text>
        </view>
        <text class="dt-title">{{ post.title }}</text>
        <view class="dt-tags">
          <t-tag v-if="post.activityProject" variant="dark" theme="primary">{{ post.activityProject }}</t-tag>
          <t-tag variant="light">{{ thresholdLabel(post.threshold) }}</t-tag>
          <t-tag v-for="keyword in post.keywords" :key="keyword" variant="light">{{ keyword }}</t-tag>
          <t-tag v-if="post.smartRecruitment" variant="light" theme="success" icon="lightbulb">智能招募</t-tag>
        </view>
        <view class="dt-facts">
          <view class="dt-fact"><view class="dt-fact-icon"><RecruitmentIcon name="clock" /></view><view class="dt-fact-text"><text class="dt-fact-label">活动时间 · 北京时间</text><text class="dt-fact-value">{{ timeRange }}</text></view></view>
          <view class="dt-fact"><view class="dt-fact-icon"><RecruitmentIcon name="place" /></view><view class="dt-fact-text"><text class="dt-fact-label">集合地点</text><text class="dt-fact-value">{{ post.locationText }}</text></view></view>
        </view>
      </view>

      <view class="dt-side">
        <view class="dt-card dt-join">
          <view class="dt-join-head">
            <view class="dt-count"><text class="dt-count-number">{{ post.joinedCount }}</text><text class="dt-count-total">/ {{ post.capacity }} 人</text></view>
            <text v-if="seatsLeft > 0 && statusTone === 'open'" class="dt-seats">剩 {{ seatsLeft }} 位</text>
          </view>
          <view class="dt-progress" role="progressbar" :aria-valuenow="post.joinedCount" :aria-valuemax="post.capacity"><view class="dt-progress-fill" :style="{ width: `${Math.min(post.joinedCount / post.capacity * 100, 100)}%` }" /></view>
          <text class="dt-join-tip">{{ joinTip }}</text>
          <view class="dt-organizer">
            <UserAvatar :user-id="organizerId" :nickname="post.authorNickname" :size="44" />
            <view class="dt-organizer-text"><text class="dt-organizer-name">{{ post.authorNickname }}</text><text class="dt-organizer-role">{{ post.organizer ? '你是本局发起人' : '本局发起人' }}</text></view>
            <t-button v-if="organizerId && organizerId !== meId" size="small" variant="outline" icon="chat" @click="openChat(organizerId)">私聊</t-button>
          </view>
          <view v-if="post.members.length" class="dt-avatars" @click="membersOpen = true">
            <view class="dt-avatar-stack"><UserAvatar v-for="member in post.members.slice(0, 5)" :key="member.userId" class="dt-avatar" :user-id="member.userId" :nickname="member.nickname" :size="30" /></view>
            <text class="dt-avatars-label">{{ post.members.length }} 人已加入</text>
          </view>
        </view>
      </view>

      <view class="dt-body">
        <view v-if="post.content" class="dt-card"><text class="dt-section-title">活动说明</text><text class="dt-content">{{ post.content }}</text></view>
        <view v-if="post.organizer && post.leaveRequests.length" class="dt-card dt-leave">
          <text class="dt-section-title">待确认退局申请 · {{ post.leaveRequests.length }}</text>
          <text class="dt-help">成员在距离开场不足 2 小时申请退出，理由已同步发送至私聊，同意后才释放名额。</text>
          <view v-for="req in post.leaveRequests" :key="req.id" class="dt-leave-card">
            <view class="dt-person-row">
              <UserAvatar :user-id="req.userId" :nickname="req.nickname" :size="38" />
              <view class="dt-person-text"><text class="dt-person-name">{{ req.nickname }}</text><text class="dt-person-role">申请临期退出</text></view>
              <t-button size="small" variant="outline" icon="chat" @click="openChat(req.userId)">私聊</t-button>
            </view>
            <text class="dt-leave-reason">理由：{{ req.reason }}</text>
            <view class="dt-leave-actions">
              <t-button variant="outline" :disabled="busy" @click="decideLeave(req.id, 'reject')">不同意</t-button>
              <t-button theme="primary" :disabled="busy" @click="decideLeave(req.id, 'accept')">同意退出</t-button>
            </view>
          </view>
        </view>
        <view v-else-if="!post.organizer && myLeaveRequest" class="dt-card dt-leave">
          <text class="dt-section-title">退局申请待发起人确认</text>
          <text class="dt-leave-reason">已向发起人私聊发送退局理由：{{ myLeaveRequest.reason }}</text>
          <text class="dt-help">发起人确认同意后将完成退出并释放名额。</text>
        </view>
        <view v-if="!post.organizer && !unavailable" class="dt-card" aria-label="退出规则">
          <text class="dt-section-title">退出规则</text>
          <view class="dt-rules">
            <view class="dt-rule" :class="{ 'is-current': !withinTwoHours }"><view class="dt-rule-dot" /><view><text class="dt-rule-title">{{ freeExitDeadline }} 前</text><text class="dt-help">可随时无责退出，名额立即释放给其他同学</text></view></view>
            <view class="dt-rule" :class="{ 'is-current': withinTwoHours }"><view class="dt-rule-dot" /><view><text class="dt-rule-title">开场前 2 小时内</text><text class="dt-help">需填写理由，系统私聊发给发起人，发起人同意后才退出</text></view></view>
            <view class="dt-rule"><view class="dt-rule-dot" /><view><text class="dt-rule-title">活动开始后</text><text class="dt-help">不可再加入或退出；发起人修改时间地点时可直接退出</text></view></view>
          </view>
        </view>
        <view class="dt-card">
          <button class="dt-disclosure" :aria-expanded="membersOpen" @click="membersOpen = !membersOpen"><text class="dt-section-title">参与成员 · {{ post.members.length }}</text><text class="dt-disclosure-action">{{ membersOpen ? '收起' : '查看全部' }}<RecruitmentIcon :name="membersOpen ? 'down' : 'next'" /></text></button>
          <template v-if="membersOpen">
            <view class="dt-members">
              <view v-for="member in post.members" :key="member.userId" class="dt-person-row dt-member">
                <UserAvatar :user-id="member.userId" :nickname="member.nickname" :size="38" />
                <view class="dt-person-text"><text class="dt-person-name">{{ member.nickname }}</text><text class="dt-person-role">{{ member.organizer ? '本局发起人' : '同行伙伴' }}</text></view>
                <t-button v-if="member.userId !== meId" size="small" variant="outline" icon="chat" @click="openChat(member.userId)">私聊</t-button>
              </view>
            </view>
            <t-button size="small" variant="text" icon="refresh" :disabled="loading" @click="load">刷新状态</t-button>
          </template>
        </view>
      </view>
    </view>
    <t-popup :visible="leaveModalOpen && !!post" placement="center" @visible-change="onLeaveVisible">
      <view class="leave-card">
        <text class="td-subtitle">临期退局说明</text>
        <text class="td-muted">距离开场已不足 2 小时，退出需填写理由。提交后系统将通过私聊发给发起人，经发起人同意后完成退出。</text>
        <t-textarea v-model:value="leaveReason" :maxlength="300" indicator bordered placeholder="请向发起人说明无法参加的原因（必填）" :autosize="{ minHeight: 96 }" />
        <view class="leave-card-actions">
          <t-button variant="outline" @click="leaveModalOpen = false">取消</t-button>
          <t-button theme="primary" :disabled="busy || !leaveReason.trim()" :loading="busy" @click="submitLeaveRequest">私聊发送并申请退出</t-button>
        </view>
      </view>
    </t-popup>
    <ActivityActions v-if="post" :id="post.id" :organizer="post.organizer" :phase="post.status" :start-time="post.activityTime" :end-time="post.endTime || post.activityTime" :location="post.locationText" :members="post.members" :me-id="meId" @updated="load" />
    <view v-if="post && !post.organizer" class="rf-dock">
      <t-button v-if="!post.joined" theme="primary" size="large" block :disabled="busy || !student || unavailable || post.joinedCount >= post.capacity" @click="join">{{ busy ? '正在加入…' : unavailable ? '当前不可加入' : post.joinedCount >= post.capacity ? '人数已满' : !student ? '仅在校生可加入' : '加入邀约' }}</t-button>
      <t-button v-else-if="myLeaveRequest" variant="outline" size="large" block disabled>等待发起人确认退局</t-button>
      <t-button v-else variant="outline" size="large" block :disabled="busy || unavailable" @click="leave">{{ busy ? '处理中…' : unavailable ? '活动已开始，不可退出' : withinTwoHours ? '申请退出（需私聊说明理由）' : '退出邀约' }}</t-button>
    </view>
    <view v-if="!post" class="td-block">
      <view v-if="loading" class="td-loading"><t-loading theme="dots" text="正在加载邀约" /></view>
      <template v-else>
        <t-empty icon="error-circle" description="暂时没有获取到活动，可能已被取消或下架" />
        <view class="td-actions"><t-button variant="outline" @click="load">重新加载</t-button></view>
      </template>
    </view>
    <UserCardPopup />
  </view>
</template>

<script setup lang="ts">
import ActivityActions from '@/components/ActivityActions.vue'
import { computed, ref } from 'vue'
import { onLoad, onShow, onHide, onUnload } from '@dcloudio/uni-app'
import { thresholdLabel, getBuddy, joinBuddy, leaveBuddy, requestLeaveBuddy, categoryLabel, beijingTime, hasStarted, type BuddyPost } from '@/api/buddy'
import { respondChange } from '@/api/activity'
import UserAvatar from '@/components/UserAvatar.vue'
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import UserCardPopup from '@/components/UserCardPopup.vue'
import { ensureCampus } from './guard'

const membersOpen = ref(false)
const post = ref<BuddyPost | null>(null), busy = ref(false), loading = ref(true), student = ref(false), meId = ref('')
const leaveModalOpen = ref(false)
const leaveReason = ref('')
const clockNow = ref(Date.now())
const startMs = computed(() => post.value ? new Date(`${post.value.activityTime}+08:00`).getTime() : 0)
const unavailable = computed(() => !post.value || post.value.status === 'cancelled' || clockNow.value >= startMs.value)
const withinTwoHours = computed(() => Boolean(post.value && !unavailable.value && startMs.value - clockNow.value <= 2 * 3600 * 1000))
const freeExitDeadline = computed(() => {
  if (!startMs.value) return ''
  const deadline = new Date(startMs.value - 2 * 3600 * 1000 + 8 * 3600 * 1000).toISOString()
  return `${Number(deadline.slice(5, 7))}月${Number(deadline.slice(8, 10))}日 ${deadline.slice(11, 16)}`
})
const ended = computed(() => post.value ? post.value.status === 'ended' || clockNow.value >= new Date(`${post.value.endTime || post.value.activityTime}+08:00`).getTime() : true)
const organizerId = computed(() => post.value?.members.find(member => member.organizer)?.userId ?? '')
const seatsLeft = computed(() => post.value ? Math.max(0, post.value.capacity - post.value.joinedCount) : 0)
const statusLabel = computed(() => {
  const activity = post.value
  if (!activity) return ''
  if (activity.status === 'cancelled') return '已取消'
  if (ended.value) return '已结束'
  return activity.joinedCount >= activity.capacity ? '已满员' : '正在招募'
})
const statusTone = computed(() => statusLabel.value === '正在招募' ? 'open' : statusLabel.value === '已满员' ? 'full' : 'closed')
/** 同一天只写一次日期：2026-12-01 19:30 – 21:30。 */
const timeRange = computed(() => {
  const activity = post.value
  if (!activity) return ''
  const start = beijingTime(activity.activityTime)
  if (!activity.endTime) return start
  const end = beijingTime(activity.endTime)
  return end.slice(0, 10) === start.slice(0, 10) ? `${start} – ${end.slice(11)}` : `${start} – ${end}`
})
const activityIcons = { sport: 'sport', meal: 'meal', study: 'study', carpool: 'travel', leisure: 'leisure', campus: 'campus' } as const
function activityIcon(value: string) { return activityIcons[value as keyof typeof activityIcons] ?? 'people' }
const myLeaveRequest = computed(() => post.value?.leaveRequests.find(item => item.userId === meId.value && item.state === 'pending') ?? null)
const joinTip = computed(() => {
  const activity = post.value
  if (!activity) return ''
  if (activity.status === 'cancelled') return '这场邀约已取消'
  if (ended.value) return '这场邀约已结束'
  if (activity.joined && !activity.organizer) {
    return withinTwoHours.value ? '距离开场不足 2 小时，如需退出须私聊说明理由并经发起人同意' : '开场前 2 小时以上可自由退出'
  }
  return activity.capacity > activity.joinedCount
    ? `还差 ${activity.capacity - activity.joinedCount} 人满员`
    : '人已满'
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
  if (withinTwoHours.value) {
    leaveReason.value = ''
    leaveModalOpen.value = true
    return
  }
  busy.value = true
  try {
    post.value = await leaveBuddy(id)
    uni.showToast({ title: '已退出邀约', icon: 'none' })
  } catch (error) {
    console.error(error)
    await load()
    if (withinTwoHours.value) {
      leaveReason.value = ''
      leaveModalOpen.value = true
    }
  } finally { busy.value = false }
}
async function submitLeaveRequest() {
  const reason = leaveReason.value.trim()
  if (busy.value || !reason) return
  busy.value = true
  try {
    post.value = await requestLeaveBuddy(id, reason)
    leaveModalOpen.value = false
    leaveReason.value = ''
    uni.showToast({ title: '已私聊发送理由，等待发起人确认', icon: 'none' })
  } catch (error) {
    console.error(error)
    await load()
  } finally { busy.value = false }
}
async function decideLeave(changeId: string, action: 'accept' | 'reject') {
  if (busy.value) return
  busy.value = true
  try {
    await respondChange(changeId, action)
    uni.showToast({ title: action === 'accept' ? '已同意退出并释放名额' : '已拒绝退局申请', icon: 'none' })
    await load()
  } catch (error) {
    console.error(error)
    await load()
  } finally { busy.value = false }
}
function openChat(peerId: string) { uni.navigateTo({ url: `/pages/chat/room?peerId=${peerId}${peerId === organizerId.value ? `&activityId=${id}` : ''}` }) }
function onLeaveVisible(context: { visible: boolean }) { leaveModalOpen.value = context.visible }
</script>

<style scoped src="./buddy-ui.css"></style>
<style scoped>
.dt-layout { display: grid; grid-template-columns: minmax(0, 1fr) 320px; grid-template-areas: "hero side" "body side"; align-items: start; gap: 16px; }
.dt-hero { grid-area: hero; padding: 24px; border: 1px solid var(--rf-line); border-radius: 18px; background: var(--rf-soft); }
.dt-hero-top { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.dt-category { display: inline-flex; align-items: center; gap: 8px; color: var(--rf-accent); font-size: 13px; font-weight: 700; }
.dt-category-icon { display: grid; place-items: center; width: 36px; height: 36px; border-radius: 10px; background: var(--rf-surface); --recruit-icon-size: 19px; }
.dt-status { padding: 4px 10px; border-radius: 999px; font-size: 12px; font-weight: 700; }
.dt-status.is-open { background: var(--rf-surface); color: var(--rf-accent); }
.dt-status.is-full { background: var(--rf-warm); color: var(--rf-warm-ink); }
.dt-status.is-closed { background: #ecece6; color: #5c6656; }
.dt-title { display: block; margin-top: 16px; color: var(--rf-ink); font-size: 26px; font-weight: 800; line-height: 1.35; overflow-wrap: anywhere; }
.dt-tags { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 12px; }
.dt-tag { display: inline-flex; align-items: center; gap: 4px; padding: 4px 10px; border-radius: 8px; background: rgba(255, 255, 255, .55); color: var(--rf-muted); font-size: 12px; line-height: 1.4; --recruit-icon-size: 12px; }
.dt-tag.is-strong { background: var(--rf-surface); color: var(--rf-accent); font-weight: 700; }
.dt-tag.is-smart { background: var(--rf-action); color: #fff; }
.dt-facts { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; margin-top: 20px; }
.dt-fact { display: flex; align-items: center; gap: 12px; min-width: 0; padding: 12px 14px; border-radius: 12px; background: var(--rf-surface); }
.dt-fact-icon { display: grid; flex-shrink: 0; place-items: center; width: 36px; height: 36px; border-radius: 10px; background: var(--rf-soft); color: var(--rf-accent); --recruit-icon-size: 18px; }
.dt-fact-text { min-width: 0; }
.dt-fact-label { display: block; color: var(--rf-muted); font-size: 12px; }
.dt-fact-value { display: block; margin-top: 2px; color: var(--rf-ink); font-size: 15px; font-weight: 700; overflow-wrap: anywhere; }

.dt-side { grid-area: side; position: sticky; top: 16px; }
.dt-card { padding: 20px 22px; border: 1px solid var(--rf-line); border-radius: 18px; background: var(--rf-surface); }
.dt-join-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.dt-count { display: flex; align-items: baseline; gap: 6px; }
.dt-count-number { color: var(--rf-accent); font-size: 40px; font-weight: 800; line-height: 1; }
.dt-count-total { color: var(--rf-muted); font-size: 15px; }
.dt-seats { padding: 3px 9px; border-radius: 999px; background: var(--rf-soft); color: var(--rf-accent); font-size: 12px; font-weight: 700; }
.dt-progress { height: 8px; margin-top: 14px; overflow: hidden; border-radius: 999px; background: var(--rf-line); }
.dt-progress-fill { height: 100%; border-radius: inherit; background: var(--rf-action); transition: width .3s ease; }
.dt-join-tip { display: block; margin-top: 10px; color: var(--rf-muted); font-size: 13px; line-height: 1.6; }
.dt-organizer { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 12px; margin-top: 18px; padding-top: 18px; border-top: 1px solid var(--rf-line); }
.dt-organizer-text, .dt-person-text { min-width: 0; }
.dt-organizer-name, .dt-person-name { display: block; overflow: hidden; color: var(--rf-ink); font-size: 15px; font-weight: 700; text-overflow: ellipsis; white-space: nowrap; }
.dt-organizer-role, .dt-person-role { display: block; margin-top: 2px; overflow: hidden; color: var(--rf-muted); font-size: 12px; text-overflow: ellipsis; white-space: nowrap; }
.dt-chat-button { display: inline-flex; flex-shrink: 0; align-items: center; justify-content: center; gap: 5px; min-width: 76px; min-height: 44px; margin: 0; padding: 0 14px; border: 1px solid var(--rf-line); border-radius: 12px; background: var(--rf-soft); color: var(--rf-accent); font-size: 13px; font-weight: 700; line-height: 1; transition: background-color .15s ease, border-color .15s ease; --recruit-icon-size: 16px; }
.dt-chat-button::after { border: none; }
.dt-chat-button:active { border-color: var(--rf-accent); }
.dt-avatars { display: flex; align-items: center; gap: 10px; min-height: 44px; margin-top: 14px; padding: 7px 10px; border-radius: 12px; background: var(--rf-paper); cursor: pointer; }
.dt-avatar-stack { display: flex; }
.dt-avatar { margin-left: -8px; border: 2px solid var(--rf-paper); border-radius: 50%; }
.dt-avatar:first-child { margin-left: 0; }
.dt-avatars-label { color: var(--rf-muted); font-size: 13px; }

.dt-body { grid-area: body; display: flex; flex-direction: column; gap: 16px; min-width: 0; }
.dt-section-title { display: block; color: var(--rf-ink); font-size: 16px; font-weight: 800; }
.dt-content { display: block; margin-top: 10px; color: var(--rf-ink); font-size: 14px; line-height: 1.85; white-space: pre-wrap; overflow-wrap: anywhere; }
.dt-help { display: block; margin-top: 4px; color: var(--rf-muted); font-size: 13px; line-height: 1.6; }
.dt-rules { position: relative; display: flex; flex-direction: column; gap: 14px; margin-top: 14px; }
.dt-rules::before { position: absolute; top: 10px; bottom: 10px; left: 5px; width: 2px; background: var(--rf-line); content: ''; }
.dt-rule { position: relative; display: grid; grid-template-columns: 12px minmax(0, 1fr); gap: 12px; align-items: start; opacity: .62; }
.dt-rule.is-current { opacity: 1; }
.dt-rule-dot { width: 12px; height: 12px; margin-top: 4px; border-radius: 50%; background: #c7d0c8; }
.dt-rule.is-current .dt-rule-dot { background: var(--rf-accent); box-shadow: 0 0 0 4px var(--rf-soft); }
.dt-rule-title { display: block; color: var(--rf-ink); font-size: 14px; font-weight: 700; }
.dt-disclosure { display: flex; width: 100%; min-height: 44px; align-items: center; justify-content: space-between; margin: 0; padding: 0; border: 0; background: transparent; line-height: 1.4; text-align: left; }
.dt-disclosure::after { border: none; }
.dt-disclosure-action { display: inline-flex; align-items: center; gap: 2px; color: var(--rf-accent); font-size: 13px; font-weight: 700; --recruit-icon-size: 14px; }
/* 每张成员卡至少 260px（头像 + 名字 + 私聊按钮放得下），容器窄时自动变成单列，避免名字被挤成竖排。 */
.dt-members { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(260px, 100%), 1fr)); gap: 10px; margin-top: 12px; }
.dt-person-row { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 12px; }
.dt-member { padding: 12px; border: 1px solid var(--rf-line); border-radius: 14px; background: var(--rf-paper); }
.dt-leave { display: flex; flex-direction: column; gap: 10px; }
.dt-leave-card { padding: 14px; border: 1px solid var(--rf-line); border-radius: 14px; background: var(--rf-paper); }
.dt-leave-reason { display: block; margin-top: 10px; color: var(--rf-ink); font-size: 13px; line-height: 1.7; overflow-wrap: anywhere; }
.dt-leave-actions { display: flex; gap: 10px; margin-top: 12px; }
.dt-leave-actions button { flex: 1; min-height: 44px; font-size: 13px; }
.leave-card { box-sizing: border-box; display: flex; flex-direction: column; gap: 12px; width: min(340px, 86vw); padding: 20px; border-radius: 12px; background: var(--td-bg-color-container); }
.leave-card-actions { display: flex; gap: 8px; }
.leave-card-actions > * { flex: 1; }
.dt-tags :deep(.t-tag) { flex: none; }
.name-mask { position: fixed; inset: 0; z-index: 20; display: flex; align-items: center; justify-content: center; padding: 24px; background: rgba(32, 43, 69, .35); }
.name-card { width: min(440px, 100%); display: flex; flex-direction: column; gap: 12px; }
.name-actions { display: flex; justify-content: flex-end; gap: 10px; }
.name-actions button { min-height: 44px; }
@media (max-width: 860px) {
  .dt-layout { grid-template-columns: minmax(0, 1fr); grid-template-areas: "hero" "side" "body"; gap: 12px; }
  .dt-side { position: static; }
  .dt-body { gap: 12px; }
}
@media (max-width: 600px) {
  .dt-hero { padding: 18px; border-radius: 16px; }
  .dt-title { font-size: 22px; }
  .dt-facts { grid-template-columns: minmax(0, 1fr); }
  .dt-card { padding: 16px; border-radius: 16px; }
}
@media (prefers-reduced-motion: reduce) { .dt-progress-fill, .dt-chat-button { transition: none; } }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
