<template>
  <div class="manage-page review-page">
    <header class="manage-header">
      <h1 class="manage-title">活动与处理历史</h1>
      <div class="manage-toolbar"><SchoolScope v-model="schoolId" @change="load" /><el-button :loading="loading" @click="load">刷新</el-button></div>
    </header>
    <section class="table-panel">
      <div class="table-heading"><h2>处理记录</h2><span>{{ items.length }} 条</span></div>
      <el-table v-loading="loading" :data="items" empty-text="暂无处理记录">
        <el-table-column prop="kind" label="操作类型" min-width="125" />
        <el-table-column prop="actorId" label="操作者" min-width="105" />
        <el-table-column prop="refId" label="对象" min-width="110" />
        <el-table-column prop="reason" label="原因" min-width="150" show-overflow-tooltip />
        <el-table-column label="时间" min-width="150"><template #default="{ row }">{{ formatTime(row.createdAt) }}</template></el-table-column>
        <el-table-column label="操作" width="88"><template #default="{ row }"><el-button size="small" @click="current = row">查看</el-button></template></el-table-column>
      </el-table>
    </section>
    <el-drawer :model-value="!!current" title="处理详情" class="review-drawer" size="min(500px, 100%)" destroy-on-close @close="current = null">
      <template v-if="current">
        <div class="review-detail-head"><h2>{{ current.kind }}</h2><span>{{ formatTime(current.createdAt) }}</span></div>
        <div class="review-comparison">
          <div><h3>原状态</h3><p>{{ current.beforeValue || '—' }}</p></div>
          <div><h3>新状态</h3><p>{{ current.afterValue || '—' }}</p></div>
        </div>
        <dl class="review-detail-list"><div><dt>操作者</dt><dd>{{ current.actorId }}</dd></div><div><dt>对象</dt><dd>{{ current.refId }}</dd></div><div><dt>处理原因</dt><dd>{{ current.reason || '—' }}</dd></div></dl>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import SchoolScope from '@/components/SchoolScope.vue'
import { request } from '@/utils/request'

interface Audit {
  id: string
  actorId: string
  kind: string
  refId: string
  reason: string
  beforeValue: string
  afterValue: string
  createdAt: string
}

const schoolId = ref<number | null>(null)
const items = ref<Audit[]>([])
const current = ref<Audit | null>(null)
const loading = ref(false)
let revision = 0

function formatTime(value: string) {
  return value ? value.replace('T', ' ').slice(0, 19) : '—'
}

async function load() {
  if (!schoolId.value) return
  const selected = schoolId.value
  const requestRevision = ++revision
  current.value = null
  items.value = []
  loading.value = true
  try {
    const result = await request<Audit[]>({ url: '/admin/workflow/audit?schoolId=' + selected })
    if (requestRevision === revision) items.value = result
  } catch (error) {
    console.error(error)
  } finally {
    if (requestRevision === revision) loading.value = false
  }
}
</script>
