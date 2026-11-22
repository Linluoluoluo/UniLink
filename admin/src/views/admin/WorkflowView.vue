<template><div class="manage-page"><h1>活动与处理历史</h1><SchoolScope v-model="schoolId" @change="load" /><el-button @click="load">刷新</el-button><el-table :data="items"><el-table-column prop="actorId" label="操作者" /><el-table-column prop="kind" label="操作类型" /><el-table-column prop="refId" label="对象" /><el-table-column prop="reason" label="原因" /><el-table-column prop="beforeValue" label="原状态" /><el-table-column prop="afterValue" label="新状态" /><el-table-column prop="createdAt" label="时间" /></el-table></div></template>
<script setup lang="ts">
import { ref } from 'vue'
import SchoolScope from '@/components/SchoolScope.vue'
import { request } from '@/utils/request'
interface Audit { id: string; actorId: string; kind: string; refId: string; reason: string; beforeValue: string; afterValue: string; createdAt: string }
const schoolId = ref<number | null>(null), items = ref<Audit[]>([])
async function load() { if (!schoolId.value) return; try { items.value = await request<Audit[]>({ url: '/admin/workflow/audit', data: { schoolId: schoolId.value } }) } catch (e) { console.error(e) } }
</script>
