<template><view class="page ul-page"><view v-if="item" class="ul-panel fields"><text class="ul-title">赴约情况核实</text><text>{{ item.title }} · {{ item.targetNickname }}</text><text>说明：{{ item.explanation }}</text><text v-if="item.evidenceUrl">证据链接：{{ item.evidenceUrl }}</text><text>补充说明：{{ item.reply || '暂无' }}</text><text>状态：{{ states[item.state] || item.state }}</text><text>核实结果：{{ item.resolution ? results[item.resolution] || item.resolution : '待核实' }}</text><text>处理理由：{{ item.reason || '待处理' }}</text><template v-if="item.state !== 'resolved'"><textarea v-model="reply" class="ul-input" maxlength="500" placeholder="补充说明或提出异议" /><button class="ul-primary" :disabled="busy" @click="submit">提交补充说明</button></template><button v-else class="ul-secondary" @click="appeal">对结果有异议，前往活动提交申诉</button></view></view></template>
<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { request } from '@/utils/request'
interface Report { id: string; postId: string; title: string; targetNickname: string; explanation: string; evidenceUrl: string | null; reply: string | null; state: string; resolution: string | null; reason: string | null }
const states: Record<string, string> = { pending: '待核实', disputed: '争议中', resolved: '已处理' }, results: Record<string, string> = { attended: '已赴约', no_show: '缺席', unconfirmed: '证据不足，不计缺席' }
const item = ref<Report | null>(null), reply = ref(''), busy = ref(false); let id = ''
async function load() { try { item.value = await request<Report>({ url: `/attendance/reports/${id}` }) } catch (e) { console.error(e) } }
async function submit() { if (busy.value || !reply.value.trim()) return; busy.value = true; try { await request({ url: `/attendance/reports/${id}/reply`, method: 'POST', data: { explanation: reply.value.trim() } }); await load() } catch (e) { console.error(e) } finally { busy.value = false } }
function appeal() { if (item.value) uni.navigateTo({ url: `/pages/buddy/detail?id=${item.value.postId}` }) }
onLoad(o => { id = o?.id || ''; load() })
</script><style scoped>@import '../buddy/buddy-ui.css';.fields{display:flex;flex-direction:column;gap:16px}</style>
