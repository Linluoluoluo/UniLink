<template>
  <div class="manage-page review-page">
    <div class="manage-header"><div><h1 class="manage-title">同伴邀约管理</h1></div><div class="manage-toolbar"><SchoolScope v-model="schoolId" @change="reset" /><el-button :loading="loading" @click="load">刷新数据</el-button></div></div>
    <div class="metric-grid"><div class="metric-card"><span class="metric-icon">▦</span><div><p class="metric-label">所选学校 · 同伴邀约总数</p><p class="metric-value">{{ total }}</p></div></div><div class="metric-card"><span class="metric-icon green">↗</span><div><p class="metric-label">当前页 · 正在招募</p><p class="metric-value">{{ posts.filter(post => !post.hidden && post.status === 'recruiting').length }}</p></div></div><div class="metric-card"><span class="metric-icon amber">◇</span><div><p class="metric-label">智能候选组总数</p><p class="metric-value">{{ candidateTotal }}</p></div></div></div>
    <div class="table-panel">
      <div class="table-heading"><h2>活动列表</h2><span>仅展示所选学校 · 每页 20 条</span></div>
      <el-table v-loading="loading" :data="posts">
        <template #empty><el-empty :description="schoolId === null ? '选择学校后查看同伴邀约' : '这个学校还没有同伴邀约'" :image-size="85" /></template>
        <el-table-column label="活动" min-width="240"><template #default="{ row }"><span class="row-title">{{ row.title }}</span><span class="row-note">{{ categoryLabels[row.category] || row.category }}<template v-if="row.activityProject"> · {{ row.activityProject }}</template> · {{ row.locationText }}</span><el-tag v-if="row.smartRecruitment" size="small" type="primary" effect="plain">智能招募</el-tag></template></el-table-column>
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
    <div class="table-panel candidate-panel">
      <div class="table-heading"><h2>候选组策略审计</h2><span>展示策略版本、成员确认和失效状态；正式选择仍由业务事务执行</span><el-tag v-if="policyStatus" :type="policyStatus.modelReady ? 'success' : 'warning'">{{ policyStatus.modelReady ? `模型在线 · ${policyStatus.activePolicy}` : `规则降级 · ${policyStatus.detail}` }}</el-tag></div>
      <el-table v-loading="loading" :data="candidateGroups">
        <template #empty><el-empty :description="schoolId === null ? '选择学校后查看候选组' : '这个学校还没有候选组'" :image-size="85" /></template>
        <el-table-column prop="activityProject" label="活动项目" min-width="150" />
        <el-table-column label="策略" min-width="150"><template #default="{ row }"><span class="row-title">{{ row.policyName }}</span><span class="row-note">匹配度 {{ Math.round(row.score * 100) }}% · v{{ row.version }}</span></template></el-table-column>
        <el-table-column label="确认" width="110"><template #default="{ row }"><span class="row-number">{{ row.acceptedCount }}</span> / {{ row.memberCount }}</template></el-table-column>
        <el-table-column label="状态" width="110"><template #default="{ row }"><el-tag :type="row.status === 'selected' ? 'success' : row.status === 'active' ? 'primary' : 'info'">{{ candidateStatus[row.status] || row.status }}</el-tag></template></el-table-column>
        <el-table-column label="失效时间 · 北京时间" width="175"><template #default="{ row }">{{ row.expiresAt.replace('T', ' ').slice(0, 16) }}</template></el-table-column>
        <el-table-column label="创建时间 · 北京时间" width="175"><template #default="{ row }">{{ row.createdAt.replace('T', ' ').slice(0, 16) }}</template></el-table-column>
      </el-table>
      <div class="table-footer"><p>同一用户可出现在多个候选组；首次正式选择后从其他候选组移除。</p><el-pagination v-model:current-page="candidatePage" :page-size="20" :total="candidateTotal" layout="prev, pager, next" @current-change="loadCandidates" /></div>
    </div>
    <el-drawer v-model="visible" title="同伴邀约详情" class="review-drawer" size="min(610px, 100%)" destroy-on-close>
      <template v-if="current">
        <div class="dialog-heading"><h3>{{ current.title }}</h3><p>{{ categoryLabels[current.category] || current.category }}<template v-if="current.activityProject"> · {{ current.activityProject }}</template> · {{ current.locationText }} · {{ current.activityTime.replace('T', ' ').slice(0, 16) }}</p><p>参与门槛：{{ thresholdLabel(current.threshold) }} · 成局人数 {{ current.minimumPeople }}–{{ current.capacity }} 人</p><p v-if="current.smartRecruitment">智能招募截止：{{ current.matchingDeadline?.replace('T', ' ').slice(0, 16) }} · 关键词：{{ current.keywords.join('、') }}</p></div><p class="dialog-description">{{ current.content || '暂无活动说明' }}</p>
        <el-alert v-if="current.moderationReason" :title="`管理原因：${current.moderationReason}`" type="info" :closable="false" />
        <h4 class="dialog-section">同行成员 · {{ current.members.length }} 人</h4><el-table :data="current.members">
          <el-table-column prop="nickname" label="成员" />
          <el-table-column label="身份"><template #default="{ row }"><el-tag :type="row.organizer ? 'primary' : 'info'">{{ row.organizer ? '发起人' : '成员' }}</el-tag></template></el-table-column>
        </el-table>
        <template v-if="current.leaveRequests?.length">
          <h4 class="dialog-section">待确认临期退局申请 · {{ current.leaveRequests.length }} 条</h4>
          <el-table :data="current.leaveRequests">
            <el-table-column prop="nickname" label="申请人" width="130" />
            <el-table-column prop="reason" label="退出理由" />
          </el-table>
        </template>
      </template>
    </el-drawer>
  </div>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import SchoolScope from '@/components/SchoolScope.vue'
import { listBuddyPosts, listCandidateGroups, getMatchingPolicyStatus, getBuddyPost, moderateBuddy, thresholdLabel, type BuddyPost, type CandidateGroupAudit, type MatchingPolicyStatus } from '@/api/buddy'
const schoolId = ref<number | null>(null), posts = ref<BuddyPost[]>([]), page = ref(1), total = ref(0), loading = ref(false)
const candidateGroups = ref<CandidateGroupAudit[]>([]), candidatePage = ref(1), candidateTotal = ref(0)
const policyStatus = ref<MatchingPolicyStatus | null>(null)
const current = ref<BuddyPost | null>(null), visible = ref(false)
const categoryLabels: Record<string, string> = { meal: '吃饭', sport: '运动', study: '学习自习', carpool: '出行拼车', leisure: '休闲娱乐', campus: '校园活动', other: '其他（历史）', show: '演出（历史）' }
const candidateStatus: Record<string, string> = { active: '候选中', selected: '已成局', invalidated: '已失效' }
let revision = 0
function reset() { page.value = 1; candidatePage.value = 1; current.value = null; visible.value = false; load() }
async function load() {
  if (schoolId.value === null) return
  const requestRevision = ++revision
  loading.value = true
  try { const [postResult, candidateResult, statusResult] = await Promise.all([listBuddyPosts(schoolId.value, page.value), listCandidateGroups(schoolId.value, candidatePage.value), getMatchingPolicyStatus(schoolId.value)]); if (requestRevision === revision) { posts.value = postResult.items; total.value = postResult.total; candidateGroups.value = candidateResult.items; candidateTotal.value = candidateResult.total; policyStatus.value = statusResult } }
  catch (error) { console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
async function loadCandidates() {
  if (schoolId.value === null) return
  try { const result = await listCandidateGroups(schoolId.value, candidatePage.value); candidateGroups.value = result.items; candidateTotal.value = result.total }
  catch (error) { console.error(error) }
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
.candidate-panel { margin-top: 22px; }
</style>
