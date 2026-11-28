<template>
  <view class="page ul-page activity-page">
    <CoreProductNav active="activity" :student="student" />
    <view class="ul-page-header activity-header"><view><text class="ul-eyebrow">MY CAMPUS PLAN</text><text class="ul-title">我的活动与待办</text><text class="ul-subtitle">按时间查看接下来要做什么，变更、邀请和反馈集中处理。</text></view><button class="ul-secondary refresh-action" :disabled="loading" @click="load">{{ loading ? '刷新中…' : '↻ 刷新' }}</button></view>
    <view class="activity-summary">
      <view><text>待我处理</text><strong>{{ pending.length }}</strong></view>
      <view><text>即将开始</text><strong>{{ upcomingCount }}</strong></view>
      <view><text>历史记录</text><strong>{{ historyCount }}</strong></view>
    </view>
    <view class="activity-tabs"><button v-for="t in tabs" :key="t.key" :class="{ active: tab === t.key }" @click="tab = t.key">{{ t.label }}<text v-if="t.key === 'pending' && pending.length">{{ pending.length }}</text></button></view>
    <template v-if="tab === 'pending'">
      <view v-if="pending.length" class="timeline-list">
        <view v-for="n in pending" :key="n.id" class="timeline-item task-item"><view class="timeline-marker">!</view><view class="timeline-content"><text class="timeline-kicker">需要你的确认</text><text class="timeline-title">{{ n.title }}</text><text class="timeline-copy">{{ n.message }}</text><button class="ul-primary timeline-action" @click="openNotice(n)">查看并处理 →</button></view></view>
      </view>
      <view v-else-if="!loading" class="ul-panel ul-state"><text class="ul-state-symbol">✓</text><text class="ul-state-title">暂时没有待办</text><text class="ul-muted">{{ student ? '新的活动变更、岗位邀请或赴约反馈会出现在这里。' : '新的活动变更或赴约反馈会出现在这里。' }}</text></view>
    </template>
    <template v-else>
      <view v-if="filtered.length || visibleTeams.length" class="timeline-list">
        <view v-for="a in filtered" :key="a.id" class="timeline-item" @click="openActivity(a)"><view class="timeline-date"><strong>{{ monthDay(a.startTime) }}</strong><text>{{ clockTime(a.startTime) }}</text></view><view class="timeline-content"><view class="timeline-top"><text class="timeline-kicker">{{ activityTypeLabel(a.type) }} · {{ a.organizer ? '我发起' : '我加入' }}</text><text class="ul-tag" :class="a.phase === 'cancelled' || a.phase === 'ended' ? 'ul-tag--gray' : 'ul-tag--green'">{{ phaseLabel[a.phase] || a.phase }}</text></view><text class="timeline-title">{{ a.title }}</text><text class="timeline-copy">⌖ {{ a.location }}<template v-if="a.participation === 'left'"> · 已退出</template></text><text class="timeline-link">查看详情 →</text></view></view>
        <view v-for="t in visibleTeams" :key="t.id" class="timeline-item team-timeline" @click="openTeam(t.id)"><view class="timeline-marker">◇</view><view class="timeline-content"><view class="timeline-top"><text class="timeline-kicker">科研竞赛组队</text><text class="ul-tag">{{ t.owner ? '队长' : '队员' }}</text></view><text class="timeline-title">{{ t.name }}</text><text class="timeline-copy">{{ t.openSlots > 0 ? `仍有 ${t.openSlots} 个岗位开放` : '队伍岗位已补满' }}</text><text class="timeline-link">查看队伍与岗位 →</text></view></view>
      </view>
      <view v-else-if="!loading" class="ul-panel ul-state"><text class="ul-state-symbol">◷</text><text class="ul-state-title">这里还没有活动记录</text><text class="ul-muted">加入搭子局或科研队伍后，会按时间出现在这里。</text></view>
    </template>
    <template v-if="other.length"><view class="section-heading"><text class="ul-section-title">其他通知</text><text class="ul-muted">普通互动集中展示</text></view><view class="notice-list"><view v-for="n in other" :key="n.id" class="notice-row"><view><text>{{ n.title }}</text><text>{{ n.message }}</text></view><button v-if="n.state === 'pending'" class="ul-secondary" @click="read(n.id)">标为已读</button></view></view></template>
  </view>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import CoreProductNav from '@/components/CoreProductNav.vue'
import { listActivities, listNotices, readNotice, type ActivityItem, type ActivityNotice } from '@/api/activity'
import { listTeams, type Team } from '@/api/team'
import { ensureCampus } from '../buddy/guard'
const activities = ref<ActivityItem[]>([]), notices = ref<ActivityNotice[]>([]), teams = ref<Team[]>([]), loading = ref(false), tab = ref('pending'), student = ref(true)
const tabs = [{ key: 'pending', label: '待我处理' }, { key: 'upcoming', label: '即将开始' }, { key: 'history', label: '历史' }]
const phaseLabel: Record<string, string> = { recruiting: '即将开始', ongoing: '进行中', ended: '已结束', cancelled: '已取消' }
const taskKinds = ['change', 'transfer', 'invitation', 'report', 'consultation', 'application']
const visibleNotices = computed(() => student.value ? notices.value : notices.value.filter(n => !['invitation', 'application'].includes(n.kind)))
const pending = computed(() => visibleNotices.value.filter(n => n.state === 'pending' && taskKinds.includes(n.kind)))
const other = computed(() => visibleNotices.value.filter(n => !taskKinds.includes(n.kind)))
const upcomingCount = computed(() => activities.value.filter(a => a.participation === 'joined' && ['recruiting', 'ongoing'].includes(a.phase)).length + teams.value.filter(t => t.status !== 'cancelled').length)
const historyCount = computed(() => activities.value.filter(a => a.participation !== 'joined' || ['ended', 'cancelled'].includes(a.phase)).length + teams.value.filter(t => t.status === 'cancelled').length)
const visibleTeams = computed(() => teams.value.filter(t => tab.value === 'history' ? t.status === 'cancelled' : t.status !== 'cancelled'))
const filtered = computed(() => activities.value.filter(a => tab.value === 'upcoming' ? a.participation === 'joined' && ['recruiting', 'ongoing'].includes(a.phase) : a.participation !== 'joined' || ['ended', 'cancelled'].includes(a.phase)))
async function load() { if (loading.value) return; loading.value = true; try { const user = await ensureCampus(); if (!user) return; student.value = user.identity === 'student'; [activities.value, notices.value] = await Promise.all([listActivities(), listNotices()]); teams.value = student.value ? (await listTeams('joined', '', 1)).items : [] } catch (e) { console.error(e) } finally { loading.value = false } }
function openActivity(a: ActivityItem) { uni.navigateTo({ url: `/pages/${a.type === 'reunion' ? 'reunion' : 'buddy'}/detail?id=${a.id}` }) }
function openTeam(id: string) { uni.navigateTo({ url: `/pages/team/detail?id=${id}` }) }
function monthDay(value: string) { return value.slice(5, 10).replace('-', '/') }
function clockTime(value: string) { return value.slice(11, 16) }
function activityTypeLabel(value: string) { return value === 'reunion' ? '回校局' : '找搭子' }
function openNotice(n: ActivityNotice) { if (n.kind === 'application') { openTeam(n.refId); return } const page = n.kind === 'change' || n.kind === 'transfer' ? 'activity/change' : n.kind === 'invitation' ? 'team/invitation' : n.kind === 'report' ? 'activity/report' : 'chat/consultation'; uni.navigateTo({ url: `/pages/${page}?id=${n.refId}` }) }
async function read(id: string) { try { await readNotice(id); await load() } catch (e) { console.error(e) } }
onLoad(options => { if (options?.tab && tabs.some(item => item.key === options.tab)) tab.value = options.tab })
onShow(load)
</script>

<style scoped>
@import '../buddy/buddy-ui.css';
.activity-page { max-width: 860px; }
.activity-header { align-items: flex-end; }
.refresh-action { flex-shrink: 0; min-height: 40px; font-size: 12px; }
.activity-summary { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); padding: 16px 10px; border-radius: 17px; background: #fff; box-shadow: 0 8px 26px rgba(31, 66, 50, .05); }
.activity-summary view { padding: 2px 18px; border-left: 1px solid var(--ul-border, #e1e7e2); }
.activity-summary view:first-child { border-left: 0; }
.activity-summary text, .activity-summary strong { display: block; }
.activity-summary text { color: var(--ul-text-soft, #627168); font-size: 10px; }
.activity-summary strong { margin-top: 3px; color: #31483d; font-size: 22px; }
.activity-summary view:first-child strong { color: var(--ul-coral, #eb745f); }
.activity-tabs { display: flex; gap: 4px; padding: 5px; border-radius: 14px; background: #e9eeea; }
.activity-tabs button { position: relative; flex: 1; min-height: 40px; margin: 0; color: #748078; background: transparent; border-radius: 10px; font-size: 12px; }
.activity-tabs button::after { border: 0; }
.activity-tabs button.active { color: var(--ul-primary, #247258); background: #fff; box-shadow: 0 4px 13px rgba(36, 72, 56, .07); font-weight: 650; }
.activity-tabs button text { display: inline-flex; align-items: center; justify-content: center; min-width: 18px; height: 18px; margin-left: 6px; color: #fff; background: var(--ul-coral, #eb745f); border-radius: 999px; font-size: 9px; }
.timeline-list { position: relative; display: flex; flex-direction: column; gap: 13px; }
.timeline-list::before { content: ''; position: absolute; top: 28px; bottom: 28px; left: 45px; width: 1px; background: #dce5df; }
.timeline-item { position: relative; display: grid; grid-template-columns: 90px minmax(0, 1fr); gap: 18px; align-items: start; cursor: pointer; }
.timeline-date, .timeline-marker { z-index: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; min-height: 76px; color: #5c6e64; background: var(--ul-surface-soft, #f0f4f0); border: 5px solid var(--ul-bg, #f7f8f3); border-radius: 18px; }
.timeline-date strong { color: var(--ul-primary, #247258); font-size: 17px; }
.timeline-date text { margin-top: 3px; font-size: 11px; }
.timeline-marker { color: #fff; background: var(--ul-blue, #4d83d1); font-size: 24px; }
.task-item .timeline-marker { background: var(--ul-coral, #eb745f); }
.timeline-content { min-width: 0; padding: 20px 22px; border: 1px solid var(--ul-border, #e1e7e2); border-radius: 18px; background: #fff; box-shadow: 0 8px 24px rgba(33, 67, 52, .045); }
.timeline-top { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.timeline-kicker { color: var(--ul-primary, #247258); font-size: 10px; letter-spacing: .7px; }
.timeline-title { display: block; margin-top: 8px; color: #2c4036; font-size: 17px; font-weight: 700; overflow-wrap: anywhere; }
.timeline-copy { display: block; margin-top: 7px; color: var(--ul-text-soft, #627168); font-size: 12px; line-height: 1.75; overflow-wrap: anywhere; }
.timeline-link { display: block; margin-top: 11px; color: var(--ul-primary, #247258); font-size: 11px; font-weight: 650; }
.timeline-action { align-self: flex-start; min-height: 40px; margin-top: 14px; font-size: 12px; }
.section-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-top: 8px; }
.notice-list { border-top: 1px solid var(--ul-border, #e1e7e2); }
.notice-row { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 15px 2px; border-bottom: 1px solid var(--ul-border, #e1e7e2); }
.notice-row view { min-width: 0; }
.notice-row view text { display: block; }
.notice-row view text:first-child { color: #35483e; font-size: 13px; font-weight: 650; }
.notice-row view text:last-child { margin-top: 3px; color: var(--ul-text-soft, #627168); font-size: 11px; }
.notice-row button { flex-shrink: 0; min-height: 36px; font-size: 11px; }

@media (max-width: 600px) {
  .activity-header { align-items: flex-start; flex-direction: column; }
  .activity-summary view { padding: 2px 11px; }
  .activity-summary strong { font-size: 19px; }
  .timeline-list::before { left: 34px; }
  .timeline-item { grid-template-columns: 68px minmax(0, 1fr); gap: 10px; }
  .timeline-date, .timeline-marker { min-height: 66px; border-width: 4px; border-radius: 15px; }
  .timeline-date strong { font-size: 14px; }
  .timeline-content { padding: 16px; }
  .timeline-title { font-size: 15px; }
  .notice-row { align-items: flex-start; flex-direction: column; }
}
</style>
