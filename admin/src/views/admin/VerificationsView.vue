<template>
  <div class="page">
    <div class="toolbar">
      <el-radio-group v-model="status" @change="load">
        <el-radio-button label="pending">待审核</el-radio-button>
        <el-radio-button label="approved">已通过</el-radio-button>
        <el-radio-button label="rejected">已拒绝</el-radio-button>
      </el-radio-group>
      <el-button @click="load">刷新</el-button>
    </div>
    <el-table v-loading="loading" :data="records" border>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="nickname" label="昵称" width="130" />
      <el-table-column prop="realName" label="真实姓名" width="130" />
      <el-table-column label="类型" width="140">
        <template #default="{ row }">
          {{ row.type === 'manual' ? '学生证人工认证' : row.type }}
        </template>
      </el-table-column>
      <el-table-column label="照片" width="90">
        <template #default="{ row }">
          <el-image
            v-if="row.content"
            :src="row.content"
            :preview-src-list="[row.content]"
            fit="cover"
            preview-teleported
            class="thumb"
          />
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="学校" width="130">
        <template #default="{ row }">{{ row.schoolName ?? '-' }}</template>
      </el-table-column>
      <el-table-column label="提交时间" width="170">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" min-width="170">
        <template #default="{ row }">
          <template v-if="row.status === 'pending'">
            <el-button size="small" type="primary" @click="openApprove(row)">通过</el-button>
            <el-button size="small" type="danger" @click="onReject(row)">拒绝</el-button>
          </template>
          <span v-else>{{ statusLabel(row.status) }}</span>
        </template>
      </el-table-column>
    </el-table>

    <h2 class="mailbox-title">内网测试邮箱分配</h2>
    <el-button class="mailbox-refresh" @click="loadMailboxes">刷新分配</el-button>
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
        <el-button type="primary" :disabled="!approveSchoolId" @click="onApprove">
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

async function load() {
  loading.value = true
  try {
    records.value = await listVerifications(status.value)
  } catch (e) {
    console.error(e)
  } finally {
    loading.value = false
  }
}

function openApprove(row: VerificationRecord) {
  current.value = row
  approveSchoolId.value = null
  approveVisible.value = true
}

async function onApprove() {
  if (!current.value || !approveSchoolId.value) {
    return
  }
  try {
    await reviewVerification(current.value.id, true, approveSchoolId.value)
    ElMessage.success('已通过')
    approveVisible.value = false
    await load()
  } catch (e) {
    console.error(e)
  }
}

async function onReject(row: VerificationRecord) {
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
    await reviewVerification(row.id, false, null)
    ElMessage.success('已拒绝')
    await load()
  } catch (e) {
    console.error(e)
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

<style scoped>
.page {
  padding: 16px;
}

.toolbar {
  display: flex;
  justify-content: space-between;
  margin-bottom: 16px;
}

.thumb {
  width: 56px;
  height: 56px;
  border-radius: 4px;
  cursor: pointer;
}
.mailbox-title {
  margin: 28px 0 8px;
  font-size: 18px;
}
.mailbox-refresh {
  margin-bottom: 12px;
}
</style>
