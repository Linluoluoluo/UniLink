<template><view v-if="gate" class="ul-panel fields"><text>{{ gate.title || '校园咨询' }}</text><text v-if="gate.summary">{{ gate.summary }}</text><text>{{ labels[gate.state] }}</text><view v-if="gate.state === 'pending' && gate.initiatorId !== meId"><button class="ul-primary" @click="respond('accept')">接受咨询</button><button class="ul-secondary" @click="respond('exit')">拒绝咨询</button></view></view></template>
<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { request } from '@/utils/request'
const props = defineProps<{ conversationId: string; activityId?: string; meId: string }>()
const emit = defineEmits<{ (e: 'updated'): void }>()
interface Gate { state: string; initiatorId: string | null; title: string | null; summary: string | null }
const gate = ref<Gate | null>(null), labels: Record<string, string> = { new: '选择一句问题，编辑后发起咨询', pending: '等待接受或回复，期间不能重复请求', accepted: '已建立正常会话', rejected: '咨询已拒绝，停止触达' }
async function load() { try { if (props.activityId) await request({ url: `/chat/consultations/${props.conversationId}/context`, method: 'POST', data: { postId: props.activityId } }); gate.value = await request<Gate>({ url: `/chat/consultations/${props.conversationId}` }) } catch (e) { console.error(e) } }
async function respond(action: 'accept' | 'exit') { try { await request({ url: `/chat/consultations/${props.conversationId}/response`, method: 'POST', data: { action } }); await load(); emit('updated') } catch (e) { console.error(e) } }
onMounted(load)
</script><style scoped>@import '../pages/buddy/buddy-ui.css';.fields{display:flex;flex-direction:column;gap:10px}</style>
