<template><div><h2>赴约核实与申诉</h2><el-button @click="load">刷新核实队列</el-button><el-table :data="items"><el-table-column prop="title" label="活动" /><el-table-column prop="targetNickname" label="当事人" /><el-table-column prop="explanation" label="报告说明" /><el-table-column prop="evidenceUrl" label="证据链接" /><el-table-column prop="reply" label="补充说明" /><el-table-column prop="state" label="状态" /><el-table-column prop="reason" label="处理理由" /><el-table-column label="核实处理" min-width="220"><template #default="{ row }"><template v-if="row.state !== 'resolved'"><el-button @click="resolve(row, 'attended')">确认赴约</el-button><el-button @click="resolve(row, 'absent')">确认缺席</el-button><el-button @click="resolve(row, 'unknown')">证据不足</el-button></template></template></el-table-column></el-table></div></template>
<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessageBox } from 'element-plus'
import { request } from '@/utils/request'
const props = defineProps<{ schoolId: number | null }>()
interface Report { id: string; title: string; targetNickname: string; explanation: string; evidenceUrl: string; reply: string; state: string; reason: string }
const items = ref<Report[]>([])
async function load() { if (!props.schoolId) return; try { items.value = await request<Report[]>({ url: '/admin/attendance/reports', data: { schoolId: props.schoolId } }) } catch (e) { console.error(e) } }
async function resolve(row: Report, result: string) { if (!props.schoolId) return; try { const { value } = await ElMessageBox.prompt('填写核实依据与处理理由，未回应本身不证明缺席。', '核实赴约记录', { inputValidator: v => !!v?.trim() || '必须填写理由' }); await request({ url: `/admin/attendance/reports/${row.id}/resolve`, method: 'POST', data: { schoolId: props.schoolId, result, reason: value } }); await load() } catch (e) { if (e !== 'cancel' && e !== 'close') console.error(e) } }
watch(() => props.schoolId, load, { immediate: true })
</script>
