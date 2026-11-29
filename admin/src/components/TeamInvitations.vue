<template>
  <section class="table-panel">
    <div class="table-heading"><h2>岗位申请与邀请</h2><el-button size="small" :loading="loading" @click="load">刷新邀请</el-button></div>
    <el-table v-loading="loading" :data="items" empty-text="暂无岗位邀请">
      <el-table-column prop="nickname" label="申请者" min-width="110" />
      <el-table-column prop="gapId" label="岗位编号" min-width="110" />
      <el-table-column label="状态" min-width="115"><template #default="{ row }"><el-tag :type="row.status === 'invited' ? 'warning' : row.status === 'accepted' ? 'success' : 'info'">{{ statusNames[row.status] || row.status }}</el-tag></template></el-table-column>
      <el-table-column label="确认期限" min-width="145"><template #default="{ row }">{{ row.confirmDeadline?.replace('T', ' ').slice(0, 16) || '—' }}</template></el-table-column>
      <el-table-column prop="availability" label="空闲时间" min-width="135" />
      <el-table-column prop="closeReason" label="关闭原因" min-width="135" show-overflow-tooltip />
    </el-table>
  </section>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { request } from '@/utils/request'

const props = defineProps<{ schoolId: number | null }>()
interface Invitation {
  id: string
  nickname: string
  gapId: string | null
  availability: string
  status: string
  confirmDeadline: string | null
  closeReason: string | null
}
const items = ref<Invitation[]>([])
const loading = ref(false)
const statusNames: Record<string, string> = { pending: '待审批', invited: '待确认', accepted: '已加入', rejected: '未通过', closed: '已关闭' }
let revision = 0

async function load() {
  const school = props.schoolId
  if (!school) return
  const requestRevision = ++revision
  loading.value = true
  try {
    const next = await request<Invitation[]>({ url: '/admin/team/invitations?schoolId=' + school })
    if (revision === requestRevision) items.value = next
  } catch (error) {
    console.error(error)
  } finally {
    if (revision === requestRevision) loading.value = false
  }
}

watch(() => props.schoolId, () => {
  revision++
  items.value = []
  loading.value = false
  void load()
}, { immediate: true })
</script>
