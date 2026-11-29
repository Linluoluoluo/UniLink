<template>
  <view class="page ul-page refined-page">
    <template v-if="item">
      <view class="rf-title-block">
        <view class="rf-heading"><text class="rf-title">赴约情况核实</text><text class="rf-tag is-warm">{{ states[item.state] || item.state }}</text></view>
        <text class="rf-muted">{{ item.title }} · {{ item.targetNickname }}</text>
      </view>
      <view class="ul-panel rf-stack">
        <text class="ul-section-title">情况说明</text><text>{{ item.explanation }}</text>
        <template v-if="item.evidenceUrl">
          <button class="rf-disclosure" :aria-expanded="evidenceOpen" @click="evidenceOpen = !evidenceOpen">相关证据 <text>{{ evidenceOpen ? '−' : '+' }}</text></button>
          <text v-if="evidenceOpen" class="rf-evidence" selectable>{{ item.evidenceUrl }}</text>
        </template>
        <template v-if="item.reply"><text class="ul-section-title">补充说明</text><text>{{ item.reply }}</text></template>
      </view>
      <view v-if="item.state === 'resolved'" class="ul-panel rf-stack">
        <text class="ul-section-title">核实结果</text><text>{{ item.resolution ? results[item.resolution] || item.resolution : '待核实' }}</text>
        <text v-if="item.reason" class="rf-muted">{{ item.reason }}</text>
      </view>
      <view v-else class="ul-panel rf-field">
        <text class="ul-section-title">补充说明或提出异议</text>
        <textarea v-model="reply" class="ul-input rf-textarea" maxlength="500" aria-label="补充说明" placeholder="描述实际赴约情况" />
      </view>
      <view class="rf-dock">
        <button v-if="item.state !== 'resolved'" class="ul-primary" :disabled="busy || !reply.trim()" @click="submit">提交补充说明</button>
        <button v-else class="ul-primary" @click="appeal">前往活动申诉</button>
      </view>
    </template>
    <view v-else class="ul-panel ul-state"><text class="ul-state-title">暂无核实详情</text><button class="ul-secondary" @click="load">重新加载</button></view>
  </view>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { request } from '@/utils/request'
interface Report { id: string; postId: string; title: string; targetNickname: string; explanation: string; evidenceUrl: string | null; reply: string | null; state: string; resolution: string | null; reason: string | null }
const evidenceOpen = ref(false)
const states: Record<string, string> = { pending: '待核实', disputed: '争议中', resolved: '已处理' }, results: Record<string, string> = { attended: '已赴约', no_show: '缺席', unconfirmed: '证据不足，不计缺席' }
const item = ref<Report | null>(null), reply = ref(''), busy = ref(false); let id = ''
async function load() { try { item.value = await request<Report>({ url: `/attendance/reports/${id}` }) } catch (e) { console.error(e) } }
async function submit() { if (busy.value || !reply.value.trim()) return; busy.value = true; try { await request({ url: `/attendance/reports/${id}/reply`, method: 'POST', data: { explanation: reply.value.trim() } }); await load() } catch (e) { console.error(e) } finally { busy.value = false } }
function appeal() { if (item.value) uni.navigateTo({ url: `/pages/buddy/detail?id=${item.value.postId}` }) }
onLoad(o => { id = o?.id || ''; load() })
</script><style scoped>@import '../buddy/buddy-ui.css';.fields{display:flex;flex-direction:column;gap:16px}</style>

<style scoped src="../../components/refined-mobile.css"></style>
