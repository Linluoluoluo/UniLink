<template>
  <view class="page refined-page ul-page activity-page">
    <view class="ul-page-header activity-header">
      <text class="ul-section-title">事项与行程</text>
      <button class="ul-secondary refresh-action" :disabled="loading" @click="load">{{ loading ? '刷新中…' : '刷新' }}</button>
    </view>
    <template v-if="ready">
      <view class="activity-tabs rf-tabs" aria-label="安排分类">
        <button v-for="item in visibleTabs" :key="item.key" :aria-pressed="tab === item.key" @click="selectTab(item.key)">
          {{ item.label }}<text v-if="item.key === 'pending' && pending.length">{{ pending.length }}</text>
        </button>
      </view>
      <view v-if="tab !== 'pending'" class="scope-row" aria-label="参与方式">
        <button v-for="item in scopes" :key="item.key" :aria-pressed="scope === item.key" @click="scope = item.key">{{ item.label }}</button>
      </view>
      <view v-if="error" class="activity-error" role="status">部分安排未加载，请刷新重试。</view>
      <template v-if="tab === 'pending'">
        <view v-if="loading && !pending.length" class="timeline-skeleton" role="status" aria-label="正在加载待办">
          <view v-for="row in 3" :key="row" class="timeline-placeholder"><view /><view /></view>
        </view>
        <view v-if="pending.length" class="timeline-list">
          <button v-for="notice in pending" :key="notice.id" class="timeline-item task-item" @click="openNotice(notice)">
            <view class="timeline-marker" aria-hidden="true"><RecruitmentIcon :name="notice.kind === 'report' ? 'calendar' : notice.kind === 'consultation' ? 'chat' : notice.kind === 'invitation' || notice.kind === 'application' ? 'team' : 'clock'" /></view>
            <view class="timeline-content">
              <text class="timeline-kicker">{{ noticeKind(notice.kind) }}</text>
              <text class="timeline-title">{{ notice.title }}</text>
              <text class="timeline-copy">{{ notice.message }}</text>
            </view>
            <RecruitmentIcon name="next" />
          </button>
        </view>
        <view v-else-if="!loading && !error" class="ul-panel ul-state"><text class="ul-state-title">暂时没有待处理事项</text></view>
      </template>
      <template v-else>
        <view v-if="visibleActivities.length || visibleTeams.length" class="timeline-list">
          <view v-for="group in activityGroups" :key="group.date" class="rf-date-group">
            <text class="rf-date-caption">{{ displayDate(group.date) }}</text>
            <button v-for="activity in group.entries" :key="activity.id" class="timeline-item" @click="openActivity(activity)">
              <view class="timeline-date"><strong>{{ activity.startTime.slice(11, 16) }}</strong></view>
              <view class="timeline-content">
                <view class="timeline-top">
                  <text class="timeline-kicker">{{ activity.type === 'reunion' ? '回校局' : '搭子局' }} · {{ activity.organizer ? '我发起' : '我参加' }}</text>
                  <text class="ul-tag" :class="isCurrent(activity) ? 'ul-tag--green' : 'ul-tag--gray'">{{ activity.participation === 'left' ? '已退出' : (phaseLabel[activity.phase] || activity.phase) }}</text>
                </view>
                <text class="timeline-title">{{ activity.title }}</text>
                <text class="timeline-copy">⌖ {{ activity.location }}</text>
              </view>
            </button>
          </view>
          <button v-for="team in visibleTeams" :key="team.id" class="timeline-item" @click="openTeam(team.id)">
            <view class="timeline-marker team-marker" aria-hidden="true">◇</view>
            <view class="timeline-content">
              <view class="timeline-top"><text class="timeline-kicker">{{ team.competitionName }}</text><text class="ul-tag ul-tag--gray">{{ team.status === 'cancelled' ? '已取消' : team.owner ? '队长' : '队员' }}</text></view>
              <text class="timeline-title">{{ team.name }}</text>
              <text v-if="team.status !== 'cancelled'" class="timeline-copy">{{ team.openSlots ? '还有 ' + team.openSlots + ' 个名额' : '岗位已补满' }}</text>
            </view>
          </button>
        </view>
        <view v-else-if="!loading && !error" class="ul-panel ul-state"><text class="ul-state-title">{{ emptyTitle }}</text></view>
        <button v-if="student && (tab === 'teams' || tab === 'history') && teams.length < teamTotal" class="ul-secondary" :disabled="teamLoading" @click="loadTeams(true)">{{ teamLoading ? '加载中…' : '加载更多队伍' }}</button>
        <view v-if="tab === 'teams' && scope !== 'hosted'" class="ul-panel application-panel">
          <text class="ul-section-title">组队申请记录</text>
          <text v-if="!applications.length && !loading && !error" class="ul-muted">暂无申请</text>
          <button v-for="application in applications" :key="application.id" class="application-row" @click="openTeam(application.teamId)">
            <view><text>{{ applicationStatusLabel(application.status) }}</text><text class="ul-muted">{{ beijingTime(application.createdAt) }}<template v-if="application.skillTags.length"> · {{ application.skillTags.join(' / ') }}</template></text></view>
            <text aria-hidden="true">›</text>
          </button>
        </view>
      </template>
      <CoreProductNav active="activity" :student="student" :pending-count="pending.length" />
    </template>
    <view v-else-if="error" class="ul-panel ul-state"><text class="ul-state-title">暂时无法打开安排</text><button class="ul-secondary" @click="load">重试</button></view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import CoreProductNav from '@/components/CoreProductNav.vue'
import { listActivities, listNotices, type ActivityItem, type ActivityNotice } from '@/api/activity'
import { applicationStatusLabel, beijingTime, listMyApplications, listTeams, type Team, type TeamApplication } from '@/api/team'
import { ensureCampus } from '../buddy/guard'
import { pendingActivityTasks } from './notice-routing'

const tabs = [
  { key: 'pending', label: '待处理' }, { key: 'upcoming', label: '行程' },
  { key: 'teams', label: '我的队伍' }, { key: 'history', label: '历史' },
] as const
const scopes = [
  { key: 'all', label: '全部' }, { key: 'hosted', label: '我发起的' }, { key: 'joined', label: '我参加的' },
] as const
type Tab = typeof tabs[number]['key']
type Scope = typeof scopes[number]['key']

const activities = ref<ActivityItem[]>([])
const notices = ref<ActivityNotice[]>([])
const teams = ref<Team[]>([])
const applications = ref<TeamApplication[]>([])
const loading = ref(false)
const teamLoading = ref(false)
const error = ref(false)
const ready = ref(false)
const student = ref(false)
const teamTotal = ref(0)
const tab = ref<Tab>('pending')
const scope = ref<Scope>('all')
let teamPage = 0

const phaseLabel: Record<string, string> = { recruiting: '即将开始', ongoing: '进行中', ended: '已结束', cancelled: '已取消' }
const pending = computed(() => pendingActivityTasks(notices.value, student.value))
const visibleTabs = computed(() => tabs.filter(item => student.value || item.key !== 'teams'))
const visibleTeams = computed(() => teams.value.filter(team => {
  if (tab.value === 'teams') return team.status !== 'cancelled' && inScope(team.owner)
  return tab.value === 'history' && team.status === 'cancelled' && inScope(team.owner)
}))
const visibleActivities = computed(() => {
  if (tab.value !== 'upcoming' && tab.value !== 'history') return []
  const upcoming = tab.value === 'upcoming'
  return activities.value.filter(activity => isCurrent(activity) === upcoming && inScope(activity.organizer))
    .sort((a, b) => upcoming ? a.startTime.localeCompare(b.startTime) : b.startTime.localeCompare(a.startTime))
})
const activityGroups = computed(() => {
  const groups = new Map<string, ActivityItem[]>()
  for (const activity of visibleActivities.value) {
    const date = activity.startTime.slice(0, 10)
    const entries = groups.get(date)
    if (entries) entries.push(activity)
    else groups.set(date, [activity])
  }
  return Array.from(groups, ([date, entries]) => ({ date, entries }))
})

function displayDate(date: string) {
  const [year, month, day] = date.split('-')
  return year && month && day ? month + ' 月 ' + day + ' 日 · ' + year : '日期待定'
}

const emptyTitle = computed(() => ({ pending: '', upcoming: '暂无安排', teams: '暂无队伍', history: '暂无历史记录' })[tab.value])

function isCurrent(activity: ActivityItem) {
  return activity.participation === 'joined' && ['recruiting', 'ongoing'].includes(activity.phase)
}
function inScope(owner: boolean) { return scope.value === 'all' || owner === (scope.value === 'hosted') }
function selectTab(value: Tab) {
  if (tab.value === value) return
  tab.value = value
  scope.value = 'all'
}
function noticeKind(kind: string) {
  const kinds: Record<string, string> = {
    change: '活动变更', transfer: '发起人转让', invitation: '岗位邀请', report: '赴约反馈', consultation: '活动咨询', application: '岗位申请',
  }
  return kinds[kind] || '需要确认'
}

async function loadTeams(more = false) {
  if (teamLoading.value) return
  teamLoading.value = true
  try {
    const next = more ? teamPage + 1 : 1
    const result = await listTeams('joined', '', next)
    teams.value = more ? [...teams.value, ...result.items] : result.items
    teamTotal.value = result.total
    teamPage = next
  } catch (cause) {
    error.value = true
    console.error(cause)
  } finally { teamLoading.value = false }
}

async function load() {
  if (loading.value) return
  loading.value = true
  error.value = false
  try {
    const user = await ensureCampus()
    if (!user) return
    student.value = user.identity === 'student'
    if (!student.value && tab.value === 'teams') selectTab('upcoming')
    const tasks = [
      listActivities().then(items => { activities.value = items }),
      listNotices().then(items => { notices.value = items }),
    ]
    if (student.value) {
      tasks.push(loadTeams(), listMyApplications().then(items => { applications.value = items }))
    } else {
      teams.value = []
      applications.value = []
    }
    ready.value = true
    const results = await Promise.allSettled(tasks)
    for (const result of results) {
      if (result.status === 'rejected') {
        error.value = true
        console.error(result.reason)
      }
    }
  } catch (cause) { error.value = true; console.error(cause) }
  finally { loading.value = false }
}

function openActivity(activity: ActivityItem) {
  const module = activity.type === 'reunion' ? 'reunion' : 'buddy'
  uni.navigateTo({ url: '/pages/' + module + '/detail?id=' + activity.id })
}
function openTeam(id: string) { uni.navigateTo({ url: '/pages/team/detail?id=' + id }) }
function openNotice(notice: ActivityNotice) {
  if (notice.kind === 'application') { openTeam(notice.refId); return }
  const page = notice.kind === 'change' || notice.kind === 'transfer' ? 'activity/change'
    : notice.kind === 'invitation' ? 'team/invitation'
      : notice.kind === 'report' ? 'activity/report' : 'chat/consultation'
  uni.navigateTo({ url: '/pages/' + page + '?id=' + notice.refId })
}

onLoad(options => {
  tab.value = tabs.find(item => item.key === options?.tab)?.key ?? 'pending'
  scope.value = scopes.find(item => item.key === options?.scope)?.key ?? 'all'
  uni.setNavigationBarTitle({ title: '我的安排' })
})
onShow(load)
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.page.ul-page.activity-page { max-width: 780px; min-height: calc(100vh - var(--window-top, 44px)); gap: 14px; }
.page .activity-header { min-height: 40px; padding: 0; border: 0; background: transparent; }
.refresh-action { min-height: 40px; font-size: 12px; }
.activity-tabs, .scope-row { display: flex; gap: 4px; padding: 4px; border-radius: 13px; background: #e9eeea; }
.activity-tabs button, .scope-row button { display: flex; align-items: center; justify-content: center; flex: 1; min-width: 0; min-height: 42px; margin: 0; padding: 0 2px; border-radius: 9px; color: #4e6357; background: transparent; font-size: 12px; line-height: 1.3; }
.activity-tabs button[aria-pressed="true"], .scope-row button[aria-pressed="true"] { color: #205e48; background: #fff; font-weight: 700; }
.activity-tabs button text { display: inline-block; min-width: 15px; margin-left: 2px; padding: 1px 2px; border-radius: 6px; color: #fff; background: #a33b50; font-size: 9px; }
.activity-tabs button::after, .scope-row button::after, .timeline-item::after, .application-row::after { border: 0; }
.scope-row { align-self: flex-start; background: transparent; }
.scope-row button { min-width: 61px; padding: 0 8px; }
.scope-row button[aria-pressed="true"] { background: #ddefe3; }
.timeline-list { display: grid; gap: 10px; }
.timeline-skeleton { display: grid; gap: 8px; }
.timeline-placeholder { display: grid; grid-template-columns: 36px 1fr; align-items: center; gap: 9px; min-height: 63px; padding: 8px 11px; border: 1px solid var(--rf-line); border-radius: 12px; background: var(--rf-surface); }
.timeline-placeholder > view { height: 32px; border-radius: 8px; background: var(--rf-paper); }
.timeline-placeholder > view:last-child { height: 13px; width: 68%; }
.page .timeline-item { display: grid; grid-template-columns: 46px minmax(0, 1fr); align-items: center; gap: 9px; width: 100%; min-height: 68px; padding: 10px; margin: 0; border: 1px solid var(--rf-line); border-radius: 12px; color: var(--rf-ink); background: var(--rf-surface); text-align: left; line-height: 1.4; }
.page .task-item { grid-template-columns: 36px minmax(0, 1fr) auto; background: var(--rf-surface); color: var(--rf-accent); }
.page .task-item .timeline-marker { min-height: 36px; border-radius: 9px; }
.timeline-date, .timeline-marker { min-height: 55px; display: flex; flex-direction: column; align-items: center; justify-content: center; border-radius: 12px; background: #e5f1e8; color: #235d49; font-size: 12px; }
.timeline-marker { color: #8a3850; background: #f9e6eb; font-size: 20px; }
.team-marker { color: #735418; background: #faefd6; }
.timeline-content { min-width: 0; }
.timeline-top { display: flex; justify-content: space-between; align-items: center; gap: 6px; }
.timeline-kicker { color: #396c58; font-size: 11px; }
.timeline-title, .timeline-copy { display: block; margin-top: 5px; overflow-wrap: anywhere; }
.timeline-title { font-size: 15px; font-weight: 700; }
.timeline-copy { color: #52695d; font-size: 12px; }
.activity-error { border-radius: 8px; padding: 8px 10px; background: #fff3dd; color: #785016; font-size: 12px; }
.application-panel { display: grid; gap: 6px; padding: 15px; }
.application-row { display: flex; align-items: center; justify-content: space-between; gap: 8px; width: 100%; min-height: 46px; padding: 6px 0; margin: 0; border-radius: 0; border-bottom: 1px solid #e8eee7; background: transparent; text-align: left; font-size: 13px; line-height: 1.5; }
.application-row:last-child { border: 0; }
.application-row view text { display: block; }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
