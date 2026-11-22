<template>
  <view class="page ul-page">
    <text class="ul-title">我的活动</text><text class="ul-help">重要变化及时处理，其他消息集中查看。</text>
    <view class="ul-row"><button v-for="t in tabs" :key="t.key" class="ul-secondary" @click="tab = t.key">{{ t.label }}</button></view>
    <template v-if="tab === 'pending'">
      <view v-for="n in pending" :key="n.id" class="ul-panel fields"><text class="ul-section-title">{{ n.title }}</text><text>{{ n.message }}</text><button class="ul-primary" @click="openNotice(n)">查看并处理</button></view>
      <text v-if="!pending.length && !loading">暂无待办</text>
    </template>
    <template v-else>
      <view v-for="a in filtered" :key="a.id" class="ul-panel fields" @click="openActivity(a)"><text class="ul-section-title">{{ a.title }}</text><text>{{ a.startTime.replace('T', ' ') }} 至 {{ a.endTime?.replace('T', ' ') }}</text><text>{{ a.location }} · {{ phaseLabel[a.phase] || a.phase }}{{ a.participation === 'left' ? ' · 已退出' : '' }}</text><text>{{ a.organizer ? '我发起的' : '我加入的' }} → 查看详情</text></view>
      <view v-for="t in visibleTeams" :key="t.id" class="ul-panel fields" @click="openTeam(t.id)"><text class="ul-section-title">{{ t.name }}</text><text>科研组队 · {{ t.owner ? '队长' : '队员' }} → 查看队伍</text></view>
      <text v-if="!filtered.length && !teams.length && !loading">暂无活动记录</text>
    </template>
    <text class="ul-section-title">其他通知</text>
    <view v-for="n in other" :key="n.id" class="ul-panel fields"><text>{{ n.title }}</text><text>{{ n.message }}</text><button v-if="n.state === 'pending'" class="ul-secondary" @click="read(n.id)">标为已读</button></view>
    <button class="ul-secondary" :disabled="loading" @click="load">{{ loading ? '正在刷新…' : '刷新' }}</button>
  </view>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { listActivities, listNotices, readNotice, type ActivityItem, type ActivityNotice } from '@/api/activity'
import { listTeams, type Team } from '@/api/team'
import { ensureCampus } from '../buddy/guard'
const activities = ref<ActivityItem[]>([]), notices = ref<ActivityNotice[]>([]), teams = ref<Team[]>([]), loading = ref(false), tab = ref('pending')
const tabs = [{ key: 'pending', label: '待我处理' }, { key: 'upcoming', label: '即将开始' }, { key: 'history', label: '历史' }]
const phaseLabel: Record<string, string> = { recruiting: '即将开始', ongoing: '进行中', ended: '已结束', cancelled: '已取消' }
const taskKinds = ['change', 'transfer', 'invitation', 'report', 'consultation', 'application']
const pending = computed(() => notices.value.filter(n => n.state === 'pending' && taskKinds.includes(n.kind)))
const other = computed(() => notices.value.filter(n => !taskKinds.includes(n.kind)))
const visibleTeams = computed(() => teams.value.filter(t => tab.value === 'history' ? t.status === 'cancelled' : t.status !== 'cancelled'))
const filtered = computed(() => activities.value.filter(a => tab.value === 'upcoming' ? a.participation === 'joined' && ['recruiting', 'ongoing'].includes(a.phase) : a.participation !== 'joined' || ['ended', 'cancelled'].includes(a.phase)))
async function load() { if (loading.value) return; loading.value = true; try { const user = await ensureCampus(); if (!user) return; [activities.value, notices.value] = await Promise.all([listActivities(), listNotices()]); teams.value = (await listTeams('joined', '', 1)).items } catch (e) { console.error(e) } finally { loading.value = false } }
function openActivity(a: ActivityItem) { uni.navigateTo({ url: `/pages/${a.type === 'reunion' ? 'reunion' : 'buddy'}/detail?id=${a.id}` }) }
function openTeam(id: string) { uni.navigateTo({ url: `/pages/team/detail?id=${id}` }) }
function openNotice(n: ActivityNotice) { if (n.kind === 'application') { openTeam(n.refId); return } const page = n.kind === 'change' || n.kind === 'transfer' ? 'activity/change' : n.kind === 'invitation' ? 'team/invitation' : n.kind === 'report' ? 'activity/report' : 'chat/consultation'; uni.navigateTo({ url: `/pages/${page}?id=${n.refId}` }) }
async function read(id: string) { try { await readNotice(id); await load() } catch (e) { console.error(e) } }
onShow(load)
</script><style scoped>@import '../buddy/buddy-ui.css';.fields{display:flex;flex-direction:column;gap:12px}</style>
