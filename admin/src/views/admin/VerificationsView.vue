<template>
  <div class="manage-page review-page">
    <header class="manage-header">
      <h1 class="manage-title">认证审核</h1><el-button :loading="loading" @click="load">刷新</el-button>
    </header>
    <div class="review-split">
      <section class="table-panel review-table">
        <div class="table-heading"><h2>认证申请</h2><span>{{ records.length }} 条</span></div>
        <el-radio-group v-model="status" class="review-filter" @change="changeStatus">
          <el-radio-button value="pending">待审核</el-radio-button>
          <el-radio-button value="approved">已通过</el-radio-button>
          <el-radio-button value="rejected">已拒绝</el-radio-button>
        </el-radio-group>
        <el-table v-loading="loading" :data="records" empty-text="暂无认证申请">
          <el-table-column prop="nickname" label="昵称" min-width="104" />
          <el-table-column label="类型" min-width="110"><template #default="{ row }">{{ row.type === 'manual' ? '学生证人工认证' : row.type }}</template></el-table-column>
          <el-table-column label="学校" min-width="100"><template #default="{ row }">{{ row.schoolName || '待确认' }}</template></el-table-column>
          <el-table-column label="提交时间" min-width="148"><template #default="{ row }">{{ formatTime(row.createdAt) }}</template></el-table-column>
          <el-table-column label="操作" width="88"><template #default="{ row }"><el-button size="small" :type="current?.id === row.id ? 'primary' : 'default'" plain @click="current = row">查看</el-button></template></el-table-column>
        </el-table>
      </section>
      <aside class="table-panel review-side" aria-label="申请详情">
        <div class="table-heading"><h2>申请详情</h2><el-tag v-if="current" :type="current.status === 'pending' ? 'warning' : current.status === 'approved' ? 'success' : 'info'">{{ statusLabel(current.status) }}</el-tag></div>
        <template v-if="current">
          <dl class="review-detail-list">
            <div><dt>昵称</dt><dd>{{ current.nickname }}</dd></div>
            <div><dt>真实姓名</dt><dd>{{ current.realName }}</dd></div>
            <div><dt>学校</dt><dd>{{ current.schoolName || '待确认' }}</dd></div>
            <div><dt>提交时间</dt><dd>{{ formatTime(current.createdAt) }}</dd></div>
          </dl>
          <div v-if="current.content" class="review-evidence">
            <h3>学生证照片</h3>
            <el-image class="review-proof" :src="current.content" :preview-src-list="[current.content]" fit="contain" preview-teleported alt="申请人上传的学生证照片" />
          </div>
          <div v-if="current.status === 'pending'" class="review-detail-actions">
            <el-button type="danger" plain :disabled="reviewing" @click="onReject(current)">拒绝认证</el-button>
            <el-button type="primary" :disabled="reviewing" @click="openApprove(current)">通过认证</el-button>
          </div>
        </template>
        <p v-else class="review-empty">选择一条申请查看详情</p>
      </aside>
    </div>
    <details class="table-panel review-disclosure">
      <summary>内网测试邮箱分配</summary>
      <div class="review-toolbar"><el-button :loading="mailboxesLoading" @click="loadMailboxes">刷新分配</el-button></div>
      <el-table v-loading="mailboxesLoading" :data="mailboxes" border>
        <el-table-column prop="slot" label="收件箱编号" width="130" />
        <el-table-column label="测试邮箱" min-width="220">
          <template #default="{ row }">{{ row.email ?? '未分配' }}</template>
        </el-table-column>
        <el-table-column label="状态" min-width="160">
          <template #default="{ row }">
            {{ row.nickname ? `已注册（${row.nickname}）` : row.email ? '已领取，待注册' : '可领取' }}
          </template>
        </el-table-column>
      </el-table>
    </details>
    <el-dialog v-model="approveVisible" title="通过认证" width="440px">
      <el-form label-width="90px">
        <el-form-item label="昵称">{{ current?.nickname }}</el-form-item>
        <el-form-item label="真实姓名">{{ current?.realName }}</el-form-item>
        <el-form-item label="绑定学校">
          <el-select v-model="approveSchoolId" placeholder="选择学校" style="width: 100%">
            <el-option v-for="s in schools" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="approveVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!approveSchoolId" :loading="reviewing" @click="onApprove">
          确认通过
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listDemoMailboxes, listVerifications, reviewVerification, type DemoMailboxAssignment, type VerificationRecord } from '@/api/admin'
import { listSchools, type SchoolItem } from '@/api/school'

const status = ref('pending')
const records = ref<VerificationRecord[]>([])
const schools = ref<SchoolItem[]>([])
const loading = ref(false)
const reviewing = ref(false)
const approveVisible = ref(false)
const approveSchoolId = ref<number | null>(null)
const current = ref<VerificationRecord | null>(null)
const mailboxes = ref<DemoMailboxAssignment[]>([])
const mailboxesLoading = ref(false)

async function loadMailboxes() {
  mailboxesLoading.value = true
  try {
    mailboxes.value = await listDemoMailboxes()
  } catch (e) {
    console.error(e)
  } finally {
    mailboxesLoading.value = false
  }
}

let requestVersion = 0
function changeStatus() { current.value = null; load() }

async function load() {
  const version = ++requestVersion
  loading.value = true
  try {
    const next = await listVerifications(status.value)
    if (version !== requestVersion) return
    records.value = next
    if (current.value) current.value = next.find(record => record.id === current.value?.id) ?? null
  } catch (e) {
    console.error(e)
  } finally {
    if (version === requestVersion) loading.value = false
  }
}

function openApprove(row: VerificationRecord) {
  current.value = row
  approveSchoolId.value = null
  approveVisible.value = true
}

async function onApprove() {
  if (reviewing.value || !current.value || !approveSchoolId.value) {
    return
  }
  try {
    reviewing.value = true
    await reviewVerification(current.value.id, true, approveSchoolId.value)
    ElMessage.success('已通过')
    approveVisible.value = false
    await load()
  } catch (e) {
    console.error(e)
  } finally {
    reviewing.value = false
  }
}

async function onReject(row: VerificationRecord) {
  if (reviewing.value) return
  try {
    await ElMessageBox.confirm(
      `确认拒绝「${row.nickname}（${row.realName}）」的认证申请？`,
      '拒绝认证',
      { type: 'warning' }
    )
  } catch {
    return
  }
  try {
    reviewing.value = true
    await reviewVerification(row.id, false, null)
    ElMessage.success('已拒绝')
    await load()
  } catch (e) {
    console.error(e)
  } finally {
    reviewing.value = false
  }
}

function statusLabel(s: string): string {
  if (s === 'approved') {
    return '已通过'
  }
  if (s === 'rejected') {
    return '已拒绝'
  }
  return '待审核'
}

function formatTime(s: string): string {
  return s ? s.replace('T', ' ').slice(0, 19) : '-'
}

onMounted(async () => {
  await load()
  await loadMailboxes()
  try {
    schools.value = await listSchools()
  } catch (e) {
    console.error(e)
  }
})
</script>
