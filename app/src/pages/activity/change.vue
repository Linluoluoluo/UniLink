<template>
  <view class="page ul-page refined-page">
    <template v-if="item">
      <view class="rf-title-block">
        <view class="rf-heading"><text class="rf-title">{{ item.kind === 'transfer' ? '接任邀请' : '活动变更确认' }}</text><text class="rf-tag" :class="{ 'is-warm': item.state === 'pending' }">{{ states[item.state] || item.state }}</text></view>
        <text class="rf-muted">{{ item.title }}</text>
      </view>
      <view v-if="item.kind !== 'transfer'" class="ul-panel rf-stack">
        <text class="ul-section-title">安排对比</text>
        <view class="rf-comparison">
          <view class="rf-value-cell">
            <text class="rf-value-label">原安排</text><text class="rf-value">{{ beijingTime(item.oldTime) }}</text>
            <text v-if="item.oldEndTime" class="rf-muted">至 {{ beijingTime(item.oldEndTime) }}</text><text>{{ item.oldLocation }}</text>
          </view>
          <view class="rf-value-cell">
            <text class="rf-value-label">新安排</text><text class="rf-value">{{ beijingTime(item.newTime) }}</text>
            <text v-if="item.newEndTime" class="rf-muted">至 {{ beijingTime(item.newEndTime) }}</text><text>{{ item.newLocation }}</text>
          </view>
        </view>
      </view>
      <view class="rf-notice"><text>确认截止 {{ beijingTime(item.deadline) }}</text></view>
      <text v-if="item.state === 'pending'" class="rf-muted">{{ item.kind === 'transfer' ? '接受后你将成为发起人。' : '退出本次活动不记缺席，超时未确认将释放名额。' }}</text>
      <view v-if="item.state === 'pending'" class="rf-dock">
        <button class="ul-secondary" :disabled="busy" @click="respond('exit')">{{ item.kind === 'transfer' ? '拒绝接任' : '退出活动' }}</button>
        <button class="ul-primary" :disabled="busy" @click="respond('accept')">{{ item.kind === 'transfer' ? '确认接任' : '接受新安排' }}</button>
      </view>
    </template>
    <view v-else class="ul-panel ul-state"><text class="ul-state-title">暂无确认详情</text><button class="ul-secondary" @click="load">重新加载</button></view>
  </view>
</template>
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

<style scoped src="../../components/refined-mobile.css"></style>
