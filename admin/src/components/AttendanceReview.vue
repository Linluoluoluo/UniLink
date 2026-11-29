<template>
  <section class="table-panel">
    <div class="table-heading"><h2>赴约核实与申诉</h2><el-button size="small" :loading="loading" @click="load">刷新队列</el-button></div>
    <el-radio-group v-model="filter" class="review-filter">
      <el-radio-button value="all">全部</el-radio-button>
      <el-radio-button value="open">待核实 · {{ openCount }}</el-radio-button>
      <el-radio-button value="resolved">已处理</el-radio-button>
    </el-radio-group>
    <el-table v-loading="loading" :data="visibleItems" empty-text="暂无核实记录">
      <el-table-column prop="title" label="活动" min-width="160" />
      <el-table-column prop="targetNickname" label="当事人" min-width="100" />
      <el-table-column label="状态" min-width="100">
        <template #default="{ row }"><el-tag :type="row.state === 'resolved' ? 'success' : 'warning'">{{ statusNames[row.state] || row.state }}</el-tag></template>
      </el-table-column>
      <el-table-column label="发起时间" min-width="150"><template #default="{ row }">{{ row.createdAt?.replace('T', ' ').slice(0, 16) }}</template></el-table-column>
      <el-table-column label="操作" width="90"><template #default="{ row }"><el-button size="small" @click="select(row)">{{ row.state === 'resolved' ? '详情' : '核实' }}</el-button></template></el-table-column>
    </el-table>
    <el-drawer :model-value="!!current" title="赴约核实详情" class="review-drawer" size="min(530px, 100%)" destroy-on-close @close="current = null">
      <template v-if="current">
        <div class="review-detail-head"><h2>{{ current.title }}</h2><el-tag>{{ statusNames[current.state] || current.state }}</el-tag></div>
        <dl class="review-detail-list">
          <div><dt>当事人</dt><dd>{{ current.targetNickname }}</dd></div>
          <div><dt>核实结果</dt><dd>{{ resultNames[current.resolution || ''] || '待核实' }}</dd></div>
        </dl>
        <h3 class="review-detail-label">报告说明</h3><p class="review-note">{{ current.explanation }}</p>
        <template v-if="current.reply"><h3 class="review-detail-label">补充说明</h3><p class="review-note">{{ current.reply }}</p></template>
        <details v-if="current.evidenceUrl" class="review-disclosure"><summary>相关证据</summary><p class="review-note">{{ current.evidenceUrl }}</p></details>
        <template v-if="current.reason"><h3 class="review-detail-label">处理理由</h3><p class="review-note">{{ current.reason }}</p></template>
        <el-form v-if="current.state !== 'resolved'" label-position="top" @submit.prevent="resolve">
          <el-form-item label="核实结果">
            <el-radio-group v-model="result">
              <el-radio value="attended">已赴约</el-radio>
              <el-radio value="absent">缺席</el-radio>
              <el-radio value="unknown">证据不足</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="处理理由" required>
            <el-input v-model="reason" type="textarea" :rows="3" maxlength="500" show-word-limit />
          </el-form-item>
          <el-button type="primary" native-type="submit" :disabled="!result || !reason.trim()" :loading="saving">提交核实结果</el-button>
        </el-form>
      </template>
    </el-drawer>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { request } from '@/utils/request'

const props = defineProps<{ schoolId: number | null }>()
interface Report {
  id: string
  title: string
  targetNickname: string
  explanation: string
  evidenceUrl: string | null
  reply: string | null
  state: string
  resolution: string | null
  reason: string | null
  createdAt: string
}
const statusNames: Record<string, string> = { pending: '待核实', disputed: '争议中', resolved: '已处理' }
const resultNames: Record<string, string> = { attended: '已赴约', no_show: '缺席', absent: '缺席', unconfirmed: '证据不足', unknown: '证据不足' }
const items = ref<Report[]>([])
const filter = ref('all')
const current = ref<Report | null>(null)
const result = ref('')
const reason = ref('')
const loading = ref(false)
const saving = ref(false)
const openCount = computed(() => items.value.filter(item => item.state !== 'resolved').length)
const visibleItems = computed(() => items.value.filter(item => filter.value === 'all' || (item.state === 'resolved') === (filter.value === 'resolved')))
let revision = 0

function select(report: Report) {
  current.value = report
  result.value = ''
  reason.value = ''
}

async function load() {
  const school = props.schoolId
  if (!school) return
  const requestRevision = ++revision
  loading.value = true
  try {
    const next = await request<Report[]>({ url: '/admin/attendance/reports?schoolId=' + school })
    if (revision !== requestRevision) return
    items.value = next
    if (current.value) current.value = next.find(item => item.id === current.value?.id) ?? null
  } catch (error) {
    console.error(error)
  } finally {
    if (revision === requestRevision) loading.value = false
  }
}

async function resolve() {
  const school = props.schoolId
  const report = current.value
  const explanation = reason.value.trim()
  if (!school || !report || !result.value || !explanation || saving.value || report.state === 'resolved') return
  saving.value = true
  try {
    await request({
      url: '/admin/attendance/reports/' + encodeURIComponent(report.id) + '/resolve',
      method: 'POST',
      data: { schoolId: school, result: result.value, reason: explanation },
    })
    ElMessage.success('赴约记录已核实')
    if (school === props.schoolId) await load()
  } catch (error) {
    console.error(error)
  } finally {
    saving.value = false
  }
}

watch(() => props.schoolId, () => {
  revision++
  current.value = null
  items.value = []
  loading.value = false
  void load()
}, { immediate: true })
</script>
