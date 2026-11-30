<template>
  <view v-if="gate && (standalone || gate.title || gate.state === 'pending' || gate.state === 'rejected')" class="consult-card">
    <view class="consult-heading">
      <view class="consult-mark"><RecruitmentIcon name="chat" /></view>
      <text class="consult-title">{{ gate.title || '陌生人私聊' }}</text>
      <text class="consult-status">{{ labels[gate.state] || '私聊' }}</text>
    </view>
    <text v-if="gate.summary" class="consult-summary">{{ gate.summary }}</text>
    <view v-if="gate.state === 'pending' && gate.initiatorId !== meId" class="consult-actions">
      <button class="consult-secondary" :disabled="busy" @click="respond('exit')">拒绝</button>
      <button class="consult-primary" :disabled="busy" @click="respond('accept')">接受私聊</button>
    </view>
  </view>
  <view v-else-if="standalone" class="consult-card" role="status">
    <text>{{ loading ? '正在加载私聊…' : '暂时无法加载私聊' }}</text>
    <button v-if="!loading" class="consult-secondary" @click="load">重试</button>
  </view>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { request } from '@/utils/request'
import RecruitmentIcon from './RecruitmentIcon.vue'

const props = defineProps<{ conversationId: string; activityId?: string; meId: string; standalone?: boolean }>()
const emit = defineEmits<{ (e: 'updated'): void }>()
interface Gate { state: string; initiatorId: string | null; title: string | null; summary: string | null }
const gate = ref<Gate | null>(null)
const loading = ref(true)
const busy = ref(false)
const labels: Record<string, string> = { new: '待发起', pending: '待确认', accepted: '已接受', rejected: '已拒绝' }

async function load() {
  loading.value = true
  try {
    if (props.activityId) await request({ url: '/chat/consultations/' + props.conversationId + '/context', method: 'POST', data: { postId: props.activityId } })
    gate.value = await request<Gate>({ url: '/chat/consultations/' + props.conversationId })
  } catch (error) { console.error(error) }
  finally { loading.value = false }
}

async function respond(action: 'accept' | 'exit') {
  if (busy.value) return
  busy.value = true
  try {
    await request({ url: '/chat/consultations/' + props.conversationId + '/response', method: 'POST', data: { action } })
    await load()
    emit('updated')
  } catch (error) { console.error(error) }
  finally { busy.value = false }
}

onMounted(load)
</script>

<style scoped>
.consult-card { display: grid; gap: 8px; padding: 11px; border: 1px solid var(--rf-line); border-radius: 12px; background: var(--rf-surface); color: var(--rf-ink); }
.consult-heading { display: flex; align-items: center; gap: 7px; min-width: 0; }
.consult-title { flex: 1; font-size: 14px; font-weight: 720; overflow-wrap: anywhere; }
.consult-mark { display: grid; place-items: center; width: 29px; height: 29px; flex-shrink: 0; }
.consult-mark, .consult-status { border-radius: 7px; background: var(--rf-soft); color: var(--rf-accent); }
.consult-status { flex-shrink: 0; padding: 3px 7px; font-size: 11px; }
.consult-summary { color: var(--rf-muted); font-size: 13px; overflow-wrap: anywhere; }
.consult-actions { display: flex; justify-content: flex-end; gap: 6px; }
.consult-primary, .consult-secondary { display: inline-flex; align-items: center; justify-content: center; margin: 0; padding: 0 10px; min-height: 40px; border-radius: 9px; font-size: 13px; }
.consult-primary { color: #fff; background: var(--rf-action); }
.consult-secondary { color: var(--rf-accent); background: var(--rf-soft); }
.consult-primary[disabled], .consult-secondary[disabled] { opacity: .55; }
</style>
