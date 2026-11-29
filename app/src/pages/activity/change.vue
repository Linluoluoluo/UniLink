<template>
  <view class="page ul-page refined-page">
    <template v-if="item">
      <view class="rf-title-block">
        <view class="rf-heading">
          <text class="rf-title">{{ item.kind === 'leave_request' ? '临期退局申请' : item.kind === 'transfer' ? '接任邀请' : '活动变更确认' }}</text>
          <text class="rf-tag" :class="{ 'is-warm': item.state === 'pending' }">{{ states[item.state] || item.state }}</text>
        </view>
        <text class="rf-muted">{{ item.title }}</text>
      </view>
      <view v-if="item.kind === 'leave_request'" class="ul-panel rf-stack">
        <text class="ul-section-title">申请说明</text>
        <text class="rf-value">申请人：{{ item.applicantNickname || '同局成员' }}</text>
        <text class="rf-muted">活动时间：{{ beijingTime(item.oldTime) }} · {{ item.oldLocation }}</text>
        <text class="reason-box">退出理由：{{ item.reason || '未填写理由' }}</text>
        <button v-if="item.applicantId" class="ul-secondary chat-btn" @click="openChat(item.applicantId)">去私聊沟通</button>
      </view>
      <view v-else-if="item.kind !== 'transfer'" class="ul-panel rf-stack">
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
      <text v-if="item.state === 'pending'" class="rf-muted">{{ item.kind === 'leave_request' ? '确认同意后将释放该成员名额；不同意则保留其参与状态。' : item.kind === 'transfer' ? '接受后你将成为发起人。' : '无法参加可直接退出活动，超时未确认将释放名额。' }}</text>
      <view v-if="item.state === 'pending'" class="rf-dock">
        <button class="ul-secondary" :disabled="busy" @click="respond(item.kind === 'leave_request' ? 'reject' : 'exit')">{{ item.kind === 'leave_request' ? '不同意退出' : item.kind === 'transfer' ? '拒绝接任' : '退出活动' }}</button>
        <button class="ul-primary" :disabled="busy" @click="respond('accept')">{{ item.kind === 'leave_request' ? '同意退出' : item.kind === 'transfer' ? '确认接任' : '接受新安排' }}</button>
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
const states: Record<string, string> = { pending: '待确认', accepted: '已同意', exited: '已退出', expired: '确认已过期', superseded: '已被新变更替代', cancelled: '活动已取消', declined: '已拒绝' }
const item = ref<ActivityChange | null>(null), busy = ref(false); let id = ''
async function load() { try { item.value = await getChange(id) } catch (e) { console.error(e) } }
async function respond(action: 'accept' | 'exit' | 'reject') { if (busy.value) return; busy.value = true; try { await respondChange(id, action); await load() } catch (e) { console.error(e) } finally { busy.value = false } }
function openChat(peerId: string) { uni.navigateTo({ url: `/pages/chat/room?peerId=${peerId}` }) }
onLoad(o => { id = o?.id || ''; load() })
</script>
<style scoped>
@import '../buddy/buddy-ui.css';
.reason-box { display: block; padding: 12px 14px; border-radius: 11px; background: #f5f7f5; color: #33463c; font-size: 13px; line-height: 1.7; overflow-wrap: anywhere; }
.chat-btn { margin-top: 4px; min-height: 38px; font-size: 12px; }
</style>
<style scoped src="../../components/refined-mobile.css"></style>
