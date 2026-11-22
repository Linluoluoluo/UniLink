<template><view class="page ul-page"><view v-if="item" class="ul-panel fields"><text class="ul-title">岗位邀请</text><text>岗位：{{ roleName }} · 状态：{{ applicationStatusLabel(item.status) }}</text><text>{{ responsibility }}</text><text>{{ expectations }}</text><text>确认期限：{{ item.confirmDeadline ? beijingTime(item.confirmDeadline) : '未设置' }}</text><text>申请说明：{{ item.statement }}</text><text>空闲时间：{{ item.availability }}</text><text v-if="item.closeReason">关闭原因：{{ closeReasons[item.closeReason] || item.closeReason }}</text><button class="ul-secondary" @click="openTeam">查看队伍和岗位职责</button><template v-if="item.status === 'invited' && !owner"><button class="ul-primary" :disabled="busy" @click="respond('accept')">确认岗位并入队</button><button class="ul-secondary" :disabled="busy" @click="respond('exit')">拒绝邀请</button></template><template v-if="item.status === 'invited' && owner"><button v-if="owner" class="ul-danger" :disabled="busy" @click="withdraw">撤回邀请</button></template></view><button class="ul-secondary" @click="load">刷新</button></view></template>
<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { request } from '@/utils/request'
import { beijingTime, getTeam, applicationStatusLabel, type TeamApplication } from '@/api/team'
const closeReasons: Record<string, string> = { expired: '已到确认期限', declined: '申请者拒绝', withdrawn: '队长撤回', team_cancelled: '队伍取消', requires_role: '请选择具体岗位后重新申请' }
const roleName = ref(''), responsibility = ref(''), expectations = ref('')
const item = ref<TeamApplication | null>(null), owner = ref(false), busy = ref(false); let id = ''
async function load() { try { item.value = await request<TeamApplication>({ url: `/team/invitations/${id}` }); const team = await getTeam(item.value.teamId); owner.value = team.owner; const role = team.gaps.find(g => g.id === item.value?.gapId); roleName.value = role?.tagName || '该岗位已调整'; responsibility.value = role?.note || '职责待双方沟通'; expectations.value = `每周 ${team.weeklyHours || '待商议'} 小时，持续 ${team.durationWeeks || '待商议'} 周` } catch (e) { console.error(e) } }
async function respond(action: 'accept' | 'exit') { if (busy.value) return; busy.value = true; try { await request({ url: `/team/invitations/${id}/response`, method: 'POST', data: { action } }); await load() } catch (e) { console.error(e) } finally { busy.value = false } }
async function withdraw() { try { await request({ url: `/team/invitations/${id}`, method: 'DELETE' }); await load() } catch (e) { console.error(e) } }
function openTeam() { if (item.value) uni.navigateTo({ url: `/pages/team/detail?id=${item.value.teamId}` }) }
onLoad(o => { id = o?.id || ''; load() })
</script><style scoped>@import '../buddy/buddy-ui.css';.fields{display:flex;flex-direction:column;gap:16px}</style>
