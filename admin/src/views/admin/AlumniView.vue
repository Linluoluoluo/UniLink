<template>
  <div class="manage-page">
    <div class="manage-header"><div><p class="manage-eyebrow">CAMPUS OPERATIONS / ALUMNI</p><h1 class="manage-title">校友管理</h1><p class="manage-subtitle">维护在校生与校友身份、毕业年份，支持按年份批量转校友。</p></div><div class="manage-toolbar"><el-button @click="batchGraduate">按年份批量转校友</el-button><SchoolScope v-model="schoolId" @change="reset" /><el-button :loading="loading" @click="load">刷新数据</el-button></div></div>
    <div class="metric-grid"><div class="metric-card"><span class="metric-icon">▦</span><div><p class="metric-label">所选学校 · 用户总数</p><p class="metric-value">{{ total }}</p></div></div><div class="metric-card"><span class="metric-icon green">🎓</span><div><p class="metric-label">当前页 · 校友</p><p class="metric-value">{{ users.filter(user => user.identity === 'alumni').length }}</p></div></div><div class="metric-card"><span class="metric-icon amber">▣</span><div><p class="metric-label">当前页 · 在校生</p><p class="metric-value">{{ users.filter(user => user.identity === 'student').length }}</p></div></div></div>
    <div class="table-panel">
      <div class="table-heading"><h2>用户列表</h2><span>仅展示所选学校 · 每页 20 条</span></div>
      <el-table v-loading="loading" :data="users">
        <template #empty><el-empty :description="schoolId === null ? '选择学校后查看用户' : '这个学校还没有用户'" :image-size="85" /></template>
        <el-table-column label="昵称" min-width="140"><template #default="{ row }"><div class="person"><span class="person-avatar">{{ Array.from(row.nickname)[0] }}</span><span>{{ row.nickname }}</span></div></template></el-table-column>
        <el-table-column label="姓名" min-width="120"><template #default="{ row }">{{ row.realName }}</template></el-table-column>
        <el-table-column label="邮箱" min-width="180"><template #default="{ row }">{{ row.email }}</template></el-table-column>
        <el-table-column label="身份" width="100"><template #default="{ row }"><el-tag :type="row.identity === 'alumni' ? 'warning' : 'primary'">{{ identityLabel(row.identity) }}</el-tag></template></el-table-column>
        <el-table-column label="毕业年份" width="110"><template #default="{ row }"><span v-if="row.graduationYear" class="row-number">{{ row.graduationYear }}</span><span v-else class="row-note">—</span></template></el-table-column>
        <el-table-column label="认证状态" width="100"><template #default="{ row }"><el-tag :type="row.authStatus === 'approved' ? 'success' : row.authStatus === 'banned' ? 'danger' : 'info'">{{ authStatusLabel(row.authStatus) }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="switchIdentity(row)">{{ row.identity === 'alumni' ? '转为在校生' : '转为校友' }}</el-button>
            <el-button v-if="row.identity === 'alumni'" size="small" plain @click="editYear(row)">毕业年份</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="table-footer"><p>身份切换与毕业年份编辑会立即生效，请谨慎操作。</p><el-pagination v-model:current-page="page" :page-size="20" :total="total" layout="prev, pager, next" @current-change="load" /></div>
    </div>
  </div>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import SchoolScope from '@/components/SchoolScope.vue'
import { listAdminUsers, updateUserIdentity, graduateUsers, identityLabel, authStatusLabel, type AlumniUser } from '@/api/alumni'
const schoolId = ref<number | null>(null), users = ref<AlumniUser[]>([]), page = ref(1), total = ref(0), loading = ref(false)
let revision = 0
function reset() { page.value = 1; load() }
async function load() {
  if (schoolId.value === null) return
  const requestRevision = ++revision
  loading.value = true
  try { const result = await listAdminUsers(schoolId.value, page.value); if (requestRevision === revision) { users.value = result.items; total.value = result.total } }
  catch (error) { console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
async function promptYear(message: string): Promise<number | null> {
  try {
    const answer = await ElMessageBox.prompt(message, '毕业年份', { inputPattern: /^\d{4}$/, inputErrorMessage: '请输入 1950–2100 之间的年份' })
    const year = Number(answer.value)
    if (year < 1950 || year > 2100) { ElMessage.warning('请输入 1950–2100 之间的年份'); return null }
    return year
  } catch { return null }
}
async function switchIdentity(user: AlumniUser) {
  if (schoolId.value === null) return
  const selectedSchool = schoolId.value
  let graduationYear = user.graduationYear
  if (user.identity === 'student') {
    graduationYear = await promptYear(`请填写「${user.nickname}」的毕业年份`)
    if (graduationYear === null) return
  }
  const nextIdentity = user.identity === 'alumni' ? 'student' : 'alumni'
  const message = user.identity === 'alumni' ? `确定将「${user.nickname}」转为在校生吗？` : `确定将「${user.nickname}」转为校友（${graduationYear} 届）吗？`
  try {
    await ElMessageBox.confirm(message, '切换身份', { type: 'warning' })
  } catch { return }
  try { await updateUserIdentity(user.userId, selectedSchool, nextIdentity, graduationYear); ElMessage.success('身份已更新'); await load() }
  catch (error) { console.error(error) }
}
async function editYear(user: AlumniUser) {
  if (schoolId.value === null) return
  const year = await promptYear(`请填写「${user.nickname}」的毕业年份（当前：${user.graduationYear ?? '未填写'}）`)
  if (year === null) return
  try { await updateUserIdentity(user.userId, schoolId.value, 'alumni', year); ElMessage.success('毕业年份已更新'); await load() }
  catch (error) { console.error(error) }
}
async function batchGraduate() {
  if (schoolId.value === null) return
  const selectedSchool = schoolId.value
  const year = await promptYear('将把所选学校内毕业年份为该年份的在校生批量转为校友，请输入毕业年份')
  if (year === null) return
  try {
    await ElMessageBox.confirm(`确定将所选学校毕业年份为 ${year} 年的在校生批量转为校友吗？此操作不可撤销。`, '批量转校友', { type: 'warning' })
  } catch { return }
  try {
    const result = await graduateUsers(selectedSchool, year)
    ElMessage.success(`已转换 ${result.updated} 名用户`)
    await load()
  } catch (error) { console.error(error) }
}
</script>
<style scoped>
@import './buddy-ui.css';
</style>
