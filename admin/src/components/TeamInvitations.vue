<template><div><h2>岗位申请与邀请</h2><el-button @click="load">刷新邀请</el-button><el-table :data="items"><el-table-column prop="nickname" label="申请者" /><el-table-column prop="gapId" label="岗位" /><el-table-column prop="availability" label="空闲时间" /><el-table-column prop="status" label="状态" /><el-table-column prop="confirmDeadline" label="确认期限" /><el-table-column prop="closeReason" label="关闭原因" /></el-table></div></template>
<script setup lang="ts">
import { ref, watch } from 'vue'
import { request } from '@/utils/request'
const props = defineProps<{ schoolId: number | null }>()
interface Row { id: string; nickname: string; gapId: string; availability: string; status: string; confirmDeadline: string; closeReason: string }
const items = ref<Row[]>([])
async function load() { if (!props.schoolId) return; try { items.value = await request<Row[]>({ url: '/admin/team/invitations', data: { schoolId: props.schoolId } }) } catch (e) { console.error(e) } }
watch(() => props.schoolId, load, { immediate: true })
</script>
