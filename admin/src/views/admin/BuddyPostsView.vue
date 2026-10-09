<template>
  <div class="manage-page">
    <div class="manage-header"><div><p class="manage-eyebrow">CAMPUS OPERATIONS / BUDDY</p><h1 class="manage-title">搭子局管理</h1><p class="manage-subtitle">查看同校活动与成员，让每一场校园相遇都有序发生。</p></div><div class="manage-toolbar"><SchoolScope v-model="schoolId" @change="reset" /><el-button :loading="loading" @click="load">刷新数据</el-button></div></div>
    <div class="metric-grid"><div class="metric-card"><span class="metric-icon">▦</span><div><p class="metric-label">所选学校 · 搭子局总数</p><p class="metric-value">{{ total }}</p></div></div><div class="metric-card"><span class="metric-icon green">↗</span><div><p class="metric-label">当前页 · 正在招募</p><p class="metric-value">{{ posts.filter(post => !post.hidden && post.status === 'recruiting').length }}</p></div></div><div class="metric-card"><span class="metric-icon amber">◇</span><div><p class="metric-label">当前页 · 已下架</p><p class="metric-value">{{ posts.filter(post => post.hidden).length }}</p></div></div></div>
    <div class="table-panel">
      <div class="table-heading"><h2>活动列表</h2><span>仅展示所选学校 · 每页 20 条</span></div>
      <el-table v-loading="loading" :data="posts">
        <template #empty><el-empty :description="schoolId === null ? '选择学校后查看搭子局' : '这个学校还没有搭子局'" :image-size="85" /></template>
        <el-table-column label="活动" min-width="240"><template #default="{ row }"><span class="row-title">{{ row.title }}</span><span class="row-note">{{ categoryLabels[row.category] || row.category }} · {{ row.locationText }}</span></template></el-table-column>
        <el-table-column label="参与门槛" min-width="160"><template #default="{ row }">{{ thresholdLabel(row.threshold) }}</template></el-table-column>
        <el-table-column label="发起人" min-width="140"><template #default="{ row }"><div class="person"><span class="person-avatar">{{ Array.from(row.authorNickname)[0] }}</span><span>{{ row.authorNickname }}</span></div></template></el-table-column>
        <el-table-column label="活动时间 · 北京时间" width="175"><template #default="{ row }">{{ row.activityTime.replace('T', ' ').slice(0, 16) }}</template></el-table-column>
        <el-table-column label="人数" width="85"><template #default="{ row }"><span class="row-number">{{ row.joinedCount }}</span> / {{ row.capacity }}</template></el-table-column>
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.hidden ? 'danger' : row.status === 'ended' ? 'info' : row.status === 'full' ? 'warning' : 'success'">{{ row.hidden ? '已下架' : row.status === 'ended' ? '已结束' : row.status === 'full' ? '已满员' : '招募中' }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="155" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="detail(row)">详情</el-button>
            <el-button size="small" :type="row.hidden ? 'primary' : 'danger'" plain @click="moderate(row)">{{ row.hidden ? '恢复' : '下架' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="table-footer"><p>上下架操作需要填写原因，便于后续追溯。</p><el-pagination v-model:current-page="page" :page-size="20" :total="total" layout="prev, pager, next" @current-change="load" /></div>
    </div>
    <el-dialog v-model="visible" title="搭子局详情" width="min(700px, calc(100vw - 32px))">
      <template v-if="current">
        <div class="dialog-heading"><h3>{{ current.title }}</h3><p>{{ categoryLabels[current.category] || current.category }} · {{ current.locationText }} · {{ current.activityTime.replace('T', ' ').slice(0, 16) }}</p><p>参与门槛：{{ thresholdLabel(current.threshold) }}</p></div><p class="dialog-description">{{ current.content || '暂无活动说明' }}</p>
        <el-alert v-if="current.moderationReason" :title="`管理原因：${current.moderationReason}`" type="info" :closable="false" />
        <h4 class="dialog-section">同行成员 · {{ current.members.length }} 人</h4><el-table :data="current.members">
          <el-table-column prop="nickname" label="成员" />
          <el-table-column label="身份"><template #default="{ row }"><el-tag :type="row.organizer ? 'primary' : 'info'">{{ row.organizer ? '发起人' : '成员' }}</el-tag></template></el-table-column>
          <el-table-column label="赴约结果"><template #default="{ row }">{{ resultLabel(row.result) }}</template></el-table-column>
        </el-table>
      </template>
    </el-dialog>
  </div>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import SchoolScope from '@/components/SchoolScope.vue'
import { listBuddyPosts, getBuddyPost, moderateBuddy, resultLabel, thresholdLabel, type BuddyPost } from '@/api/buddy'
const schoolId = ref<number | null>(null), posts = ref<BuddyPost[]>([]), page = ref(1), total = ref(0), loading = ref(false)
const current = ref<BuddyPost | null>(null), visible = ref(false)
const categoryLabels: Record<string, string> = { meal: '吃饭', sport: '运动', study: '自习', carpool: '拼车', other: '其他', show: '演出（历史）' }
let revision = 0
function reset() { page.value = 1; current.value = null; visible.value = false; load() }
async function load() {
  if (schoolId.value === null) return
  const requestRevision = ++revision
  loading.value = true
  try { const result = await listBuddyPosts(schoolId.value, page.value); if (requestRevision === revision) { posts.value = result.items; total.value = result.total } }
  catch (error) { console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
async function detail(post: BuddyPost) {
  if (schoolId.value === null) return
  const selectedSchool = schoolId.value
  try { const result = await getBuddyPost(selectedSchool, post.id); if (schoolId.value === selectedSchool) { current.value = result; visible.value = true } }
  catch (error) { console.error(error) }
}
async function moderate(post: BuddyPost) {
  if (schoolId.value === null) return
  const selectedSchool = schoolId.value
  let reason: string
  try {
    const answer = await ElMessageBox.prompt(`请输入${post.hidden ? '恢复' : '下架'}原因`, post.title, { inputPattern: /\S/, inputErrorMessage: '请填写原因' })
    reason = answer.value
  } catch { return }
  try { await moderateBuddy(selectedSchool, post.id, !post.hidden, reason); ElMessage.success('已处理'); await load() }
  catch (error) { console.error(error) }
}
</script>
<style scoped>
@import './buddy-ui.css';
</style>
