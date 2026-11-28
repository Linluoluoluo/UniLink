<template><view class="page ul-page"><view v-if="item" class="ul-panel fields"><text class="ul-title">{{ item.kind === 'transfer' ? '接任邀请' : '活动变更确认' }}</text><text>{{ item.title }}</text><text>原安排：{{ beijingTime(item.oldTime) }} 至 {{ beijingTime(item.oldEndTime) }} · {{ item.oldLocation }}</text><text>新安排：{{ beijingTime(item.newTime) }} 至 {{ beijingTime(item.newEndTime) }} · {{ item.newLocation }}</text><text>确认截至 {{ beijingTime(item.deadline) }}</text><text>当前状态：{{ states[item.state] || item.state }}</text><template v-if="item.state === 'pending'"><text>{{ item.kind === 'transfer' ? '接受后你将成为发起人；拒绝或超时保持原发起人。' : '无法参加可退出，不记缺席。超时未确认将释放名额。' }}</text><button class="ul-primary" :disabled="busy" @click="respond('accept')">{{ item.kind === 'transfer' ? '确认接任' : '确认新安排' }}</button><button class="ul-secondary" :disabled="busy" @click="respond('exit')">{{ item.kind === 'transfer' ? '拒绝接任' : '退出本次活动' }}</button></template></view><button class="ul-secondary" @click="load">刷新状态</button></view></template>
<script setup lang="ts">
import { beijingTime } from '@/api/buddy'
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { getChange, respondChange, type ActivityChange } from '@/api/activity'
const states: Record<string, string> = { pending: '待确认', accepted: '已接受', exited: '已退出', expired: '确认已过期', superseded: '已被新变更替代', cancelled: '活动已取消', declined: '已拒绝' }
const item = ref<ActivityChange | null>(null), busy = ref(false); let id = ''
async function load() { try { item.value = await getChange(id) } catch (e) { console.error(e) } }
async function respond(action: 'accept' | 'exit') { if (busy.value) return; busy.value = true; try { await respondChange(id, action); await load() } catch (e) { console.error(e) } finally { busy.value = false } }
onLoad(o => { id = o?.id || ''; load() })
</script><style scoped>@import '../buddy/buddy-ui.css';.fields{display:flex;flex-direction:column;gap:18px}</style>
