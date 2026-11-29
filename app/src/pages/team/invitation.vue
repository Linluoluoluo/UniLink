<template>
  <view class="page ul-page refined-page rf-plum">
    <template v-if="item">
      <view class="rf-title-block">
        <view class="rf-heading"><text class="rf-title">岗位邀请</text><text class="rf-tag">{{ applicationStatusLabel(item.status) }}</text></view>
        <text v-if="teamName" class="rf-muted">{{ teamName }}</text>
      </view>
      <view class="ul-panel rf-stack">
        <text class="ul-section-title">{{ roleName || '邀请岗位' }}</text>
        <text v-if="responsibility">{{ responsibility }}</text>
        <text v-if="expectations" class="rf-muted">{{ expectations }}</text>
        <button class="rf-disclosure" @click="openTeam">查看队伍与岗位 <text>›</text></button>
      </view>
      <view class="ul-panel rf-stack">
        <template v-if="item.statement"><text class="rf-label">申请说明</text><text>{{ item.statement }}</text></template>
        <template v-if="item.availability"><text class="rf-label">空闲时间</text><text>{{ item.availability }}</text></template>
        <text v-if="item.confirmDeadline" class="rf-notice">确认截止 {{ beijingTime(item.confirmDeadline) }}</text>
        <text v-if="item.closeReason" class="rf-muted">{{ closeReasons[item.closeReason] || item.closeReason }}</text>
      </view>
      <view v-if="item.status === 'invited' && contextLoaded" class="rf-dock">
        <template v-if="!owner">
          <button class="ul-secondary" :disabled="busy" @click="respond('exit')">拒绝邀请</button>
          <button class="ul-primary" :disabled="busy" @click="respond('accept')">确认岗位并入队</button>
        </template>
        <button v-else class="ul-secondary ul-danger" :disabled="busy" @click="withdraw">撤回邀请</button>
      </view>
      <button v-if="!contextLoaded" class="ul-secondary" @click="load">刷新队伍信息</button>
    </template>
    <view v-else class="ul-panel ul-state"><text class="ul-state-title">暂无邀请详情</text><button class="ul-secondary" @click="load">重新加载</button></view>
  </view>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { request } from '@/utils/request'
import { beijingTime, getTeam, applicationStatusLabel, type TeamApplication } from '@/api/team'
const closeReasons: Record<string, string> = { expired: '已到确认期限', declined: '申请者拒绝', withdrawn: '队长撤回', team_cancelled: '队伍取消', requires_role: '请选择具体岗位后重新申请' }
const teamName = ref(''), contextLoaded = ref(false)
const roleName = ref(''), responsibility = ref(''), expectations = ref('')
const item = ref<TeamApplication | null>(null), owner = ref(false), busy = ref(false); let id = ''
async function load() { try { item.value = await request<TeamApplication>({ url: `/team/invitations/${id}` }); const team = await getTeam(item.value.teamId); owner.value = team.owner; teamName.value = team.name; contextLoaded.value = true; const role = team.gaps.find(g => g.id === item.value?.gapId); roleName.value = role?.tagName || '该岗位已调整'; responsibility.value = role?.note || '职责待双方沟通'; expectations.value = `每周 ${team.weeklyHours || '待商议'} 小时，持续 ${team.durationWeeks || '待商议'} 周` } catch (e) { console.error(e) } }
async function respond(action: 'accept' | 'exit') { if (busy.value) return; busy.value = true; try { await request({ url: `/team/invitations/${id}/response`, method: 'POST', data: { action } }); await load() } catch (e) { console.error(e) } finally { busy.value = false } }
async function withdraw() { if (busy.value) return; busy.value = true; try { await request({ url: `/team/invitations/${id}`, method: 'DELETE' }); await load() } catch (e) { console.error(e) } finally { busy.value = false } }
function openTeam() { if (item.value) uni.navigateTo({ url: `/pages/team/detail?id=${item.value.teamId}` }) }
onLoad(o => { id = o?.id || ''; load() })
</script><style scoped>@import '../buddy/buddy-ui.css';.fields{display:flex;flex-direction:column;gap:16px}</style>

<style scoped src="../../components/refined-mobile.css"></style>
