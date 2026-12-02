<template>
  <view class="td-page activity-page">
    <template v-if="ready">
      <t-tabs :value="tab" :swipeable="false" :space-evenly="true" @change="onTabChange">
        <t-tab-panel v-for="item in visibleTabs" :key="item.key" :value="item.key" :label="item.label" :badge-props="item.key === 'pending' && pending.length ? { count: pending.length } : {}" />
      </t-tabs>
      <view v-if="tab !== 'pending'" class="scope-row">
        <t-segmented :value="scope" :options="scopeOptions" block @change="onScopeChange" />
      </view>
      <view v-if="error" class="td-block"><t-notice-bar visible theme="warning" content="部分安排未加载，请下拉或点刷新重试。" /></view>

      <template v-if="tab === 'pending'">
        <view v-if="loading && !pending.length" class="td-loading"><t-loading theme="dots" text="正在加载待办" /></view>
        <t-cell-group v-if="pending.length" theme="card" class="group">
          <t-cell v-for="notice in pending" :key="notice.id" :title="notice.title" :description="notice.message" :left-icon="noticeIcon(notice.kind)" arrow hover align="top" @click="openNotice(notice)">
            <template #note><t-tag size="small" variant="light" theme="warning">{{ noticeKind(notice.kind) }}</t-tag></template>
          </t-cell>
        </t-cell-group>
        <t-empty v-else-if="!loading && !error" icon="check-circle" description="暂时没有待处理事项" />
      </template>

      <template v-else>
        <template v-if="visibleActivities.length || visibleTeams.length">
          <t-cell-group v-for="group in activityGroups" :key="group.date" theme="card" :title="displayDate(group.date)" class="group">
            <t-cell v-for="activity in group.entries" :key="activity.id" :title="activity.title" :description="`${activity.startTime.slice(11, 16)} · ${activity.location} · 同伴邀约 · ${activity.organizer ? '我发起' : '我参加'}`" arrow hover @click="openActivity(activity)">
              <template #note><t-tag size="small" variant="light" :theme="isCurrent(activity) ? 'success' : 'default'">{{ activity.participation === 'left' ? '已退出' : (phaseLabel[activity.phase] || activity.phase) }}</t-tag></template>
            </t-cell>
          </t-cell-group>
          <t-cell-group v-if="visibleTeams.length" theme="card" title="我的队伍" class="group">
            <t-cell v-for="team in visibleTeams" :key="team.id" :title="team.name" :description="`${team.competitionName}${team.status !== 'cancelled' ? ' · ' + (team.openSlots ? '还有 ' + team.openSlots + ' 个名额' : '岗位已补满') : ''}`" left-icon="usergroup" arrow hover @click="openTeam(team.id)">
              <template #note><t-tag size="small" variant="light">{{ team.status === 'cancelled' ? '已取消' : team.owner ? '队长' : '队员' }}</t-tag></template>
            </t-cell>
          </t-cell-group>
        </template>
        <t-empty v-else-if="!loading && !error" icon="calendar" :description="emptyTitle" />
        <view v-if="student && tab === 'teams' && teams.length < teamTotal" class="td-actions"><t-button variant="outline" :loading="teamLoading" @click="loadTeams(true)">加载更多队伍</t-button></view>
        <t-cell-group v-if="tab === 'teams' && scope !== 'hosted'" theme="card" title="组队申请记录" class="group">
          <t-cell v-if="!applications.length && !loading && !error" title="暂无申请" />
          <t-cell v-for="application in applications" :key="application.id" :title="applicationStatusLabel(application.status)" :description="`${beijingTime(application.createdAt)}${application.skillTags.length ? ' · ' + application.skillTags.join('、') : ''}`" arrow hover @click="openTeam(application.teamId)" />
        </t-cell-group>
      </template>
      <view v-if="loading && tab !== 'pending'" class="td-loading"><t-loading theme="dots" /></view>
      <CoreProductNav active="activity" :student="student" :pending-count="pending.length" />
    </template>
    <view v-else-if="error" class="td-block">
      <t-empty icon="error-circle" description="暂时无法打开安排" />
      <view class="td-actions"><t-button theme="primary" @click="load">重试</t-button></view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import CoreProductNav from '@/components/CoreProductNav.vue'
import { listActivities, listNotices, type ActivityItem, type ActivityNotice } from '@/api/activity'
import { applicationStatusLabel, beijingTime, listMyApplications, listTeams, type Team, type TeamApplication } from '@/api/team'
import { ensureCampus } from '../buddy/guard'
import { pendingActivityTasks } from './notice-routing'

const tabs = [
  { key: 'pending', label: '待处理' }, { key: 'upcoming', label: '行程' },
  { key: 'teams', label: '我的队伍' },
] as const
const scopes = [
  { key: 'all', label: '全部' }, { key: 'hosted', label: '我发起的' }, { key: 'joined', label: '我参加的' },
] as const
type Tab = typeof tabs[number]['key']
type Scope = typeof scopes[number]['key']
const scopeOptions = scopes.map(item => ({ value: item.key, label: item.label }))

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
const visibleTeams = computed(() => tab.value === 'teams'
  ? teams.value.filter(team => team.status !== 'cancelled' && inScope(team.owner))
  : [])
const visibleActivities = computed(() => tab.value === 'upcoming'
  ? activities.value.filter(activity => isCurrent(activity) && inScope(activity.organizer))
    .sort((a, b) => a.startTime.localeCompare(b.startTime))
  : [])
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

const emptyTitle = computed(() => ({ pending: '', upcoming: '暂无安排', teams: '暂无队伍' })[tab.value])

function isCurrent(activity: ActivityItem) {
  return activity.participation === 'joined' && ['recruiting', 'ongoing'].includes(activity.phase)
}
function inScope(owner: boolean) { return scope.value === 'all' || owner === (scope.value === 'hosted') }
function onTabChange(context: { value: string | number }) {
  const next = tabs.find(item => item.key === context.value)?.key
  if (next) selectTab(next)
}
function onScopeChange(context: { value: string | number }) {
  const next = scopes.find(item => item.key === context.value)?.key
  if (next) scope.value = next
}
function noticeIcon(kind: string) {
  if (kind === 'consultation' || kind === 'leave_request') return 'chat'
  if (kind === 'invitation' || kind === 'application') return 'usergroup'
  return 'time'
}
function selectTab(value: Tab) {
  if (tab.value === value) return
  tab.value = value
  scope.value = 'all'
}
function noticeKind(kind: string) {
  const kinds: Record<string, string> = {
    change: '活动变更', transfer: '发起人转让', leave_request: '退局申请', invitation: '岗位邀请', consultation: '活动咨询', application: '岗位申请',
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
  uni.navigateTo({ url: '/pages/buddy/detail?id=' + activity.id })
}
function openTeam(id: string) { uni.navigateTo({ url: '/pages/team/detail?id=' + id }) }
function openNotice(notice: ActivityNotice) {
  if (notice.kind === 'application') { openTeam(notice.refId); return }
  const page = ['change', 'transfer', 'leave_request'].includes(notice.kind) ? 'activity/change'
    : notice.kind === 'invitation' ? 'team/invitation' : 'chat/consultation'
  uni.navigateTo({ url: '/pages/' + page + '?id=' + notice.refId })
}

onLoad(options => {
  tab.value = tabs.find(item => item.key === options?.tab)?.key ?? 'pending'
  scope.value = scopes.find(item => item.key === options?.scope)?.key ?? 'all'
  uni.setNavigationBarTitle({ title: '我的安排' })
})
onShow(load)
</script>

<style scoped>
.activity-page { padding-bottom: 0; }
.scope-row { padding: 12px 16px 0; }
.group { display: block; margin-top: 12px; }
</style>
