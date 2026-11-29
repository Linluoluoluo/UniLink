<template>
  <div class="manage-page review-page">
    <div class="manage-header"><div><h1 class="manage-title">树洞管理</h1></div><div class="manage-toolbar"><SchoolScope v-model="schoolId" @change="reset" /><el-button :loading="loading" @click="load">刷新数据</el-button></div></div>
    <div class="metric-grid"><div class="metric-card"><span class="metric-icon amber">⚠</span><div><p class="metric-label">当前页 · 待处理举报</p><p class="metric-value">{{ reports.filter(report => report.status === 'pending').length }}</p></div></div><div class="metric-card"><span class="metric-icon green">✓</span><div><p class="metric-label">当前页 · 已处理举报</p><p class="metric-value">{{ reports.filter(report => report.status === 'handled').length }}</p></div></div><div class="metric-card"><span class="metric-icon">▣</span><div><p class="metric-label">当前页 · 已下架帖子</p><p class="metric-value">{{ posts.filter(post => post.hidden).length }}</p></div></div></div>
    <el-tabs v-model="tab">
      <el-tab-pane label="举报队列" name="reports">
        <div class="table-panel">
          <div class="table-heading"><div class="report-filter"><h2>举报队列</h2><el-radio-group v-model="statusFilter" size="small" @change="reset"><el-radio-button value="">全部</el-radio-button><el-radio-button value="pending">待处理</el-radio-button><el-radio-button value="handled">已处理</el-radio-button></el-radio-group></div><span>仅展示所选学校 · 每页 20 条</span></div>
          <el-table v-loading="loading" :data="reports">
            <template #empty><el-empty :description="schoolId === null ? '选择学校后查看举报' : '暂无举报'" :image-size="85" /></template>
            <el-table-column label="被举报帖子" min-width="150"><template #default="{ row }"><div class="person"><span class="person-avatar">🎭</span><span class="row-title">{{ row.anonymousNickname }}</span></div></template></el-table-column>
            <el-table-column label="举报原因" min-width="110"><template #default="{ row }"><el-tag type="danger">{{ row.reason }}</el-tag></template></el-table-column>
            <el-table-column label="举报人" min-width="140"><template #default="{ row }"><div class="person"><span class="person-avatar">{{ Array.from(row.reporterNickname)[0] }}</span><span>{{ row.reporterNickname }}</span></div></template></el-table-column>
            <el-table-column label="状态" width="95"><template #default="{ row }"><el-tag :type="row.status === 'pending' ? 'warning' : 'success'">{{ statusLabel(row.status) }}</el-tag></template></el-table-column>
            <el-table-column label="处理方式" width="115"><template #default="{ row }"><span class="row-number">{{ actionLabel(row.action) }}</span></template></el-table-column>
            <el-table-column label="处理备注" min-width="130"><template #default="{ row }"><span class="row-note">{{ row.note || '—' }}</span></template></el-table-column>
            <el-table-column label="举报时间" width="165"><template #default="{ row }">{{ formatTime(row.createdAt) }}</template></el-table-column>
            <el-table-column label="操作" width="95" fixed="right"><template #default="{ row }"><el-button v-if="row.status === 'pending'" size="small" type="primary" plain @click="openResolve(row)">处理</el-button><span v-else class="row-note">已处理</span></template></el-table-column>
          </el-table>
          <div class="table-footer"><p>下架后前台立即不可见；封禁会同时封禁真实发帖人的内容权限，请谨慎操作。</p><el-pagination v-model:current-page="reportPage" :page-size="20" :total="reportTotal" layout="prev, pager, next" @current-change="loadReports" /></div>
        </div>
      </el-tab-pane>
      <el-tab-pane label="帖子管理" name="posts">
        <div class="table-panel">
          <div class="table-heading"><h2>树洞帖子</h2><span>真实发帖人仅管理后台可见 · 每页 20 条</span></div>
          <el-table v-loading="loading" :data="posts">
            <template #empty><el-empty :description="schoolId === null ? '选择学校后查看帖子' : '这个学校还没有树洞帖子'" :image-size="85" /></template>
            <el-table-column label="内容" min-width="240"><template #default="{ row }"><div class="post-preview">{{ row.content }}</div></template></el-table-column>
            <el-table-column label="匿名昵称" min-width="150"><template #default="{ row }"><div class="person"><span class="person-avatar">🎭</span><span class="row-title">{{ row.anonymousNickname }}</span></div></template></el-table-column>
            <el-table-column label="抱抱" width="80"><template #default="{ row }"><span class="row-number">🤗 {{ row.hugCount }}</span></template></el-table-column>
            <el-table-column label="状态" width="95"><template #default="{ row }"><el-tag :type="row.hidden ? 'danger' : 'success'">{{ row.hidden ? '已下架' : '正常' }}</el-tag></template></el-table-column>
            <el-table-column label="下架原因" min-width="135"><template #default="{ row }"><span class="row-note">{{ row.moderationReason || '—' }}</span></template></el-table-column>
            <el-table-column label="发布时间" width="165"><template #default="{ row }">{{ formatTime(row.createdAt) }}</template></el-table-column>
            <el-table-column label="操作" width="96"><template #default="{ row }"><el-button size="small" @click="tracePost = row">查看详情</el-button></template></el-table-column>
          </el-table>
          <div class="table-footer"><p>{{ postTotal }} 条帖子</p><el-pagination v-model:current-page="postPage" :page-size="20" :total="postTotal" layout="prev, pager, next" @current-change="loadPosts" /></div>
        </div>
      </el-tab-pane>
    </el-tabs>
    <el-drawer :model-value="!!tracePost" title="帖子详情" class="review-drawer" size="min(510px, 100%)" destroy-on-close @close="tracePost = null">
      <div v-if="tracePost" class="review-detail-stack">
        <div class="review-detail-head"><h2>{{ tracePost.anonymousNickname }}</h2><el-tag :type="tracePost.hidden ? 'danger' : 'success'">{{ tracePost.hidden ? '已下架' : '正常' }}</el-tag></div>
        <p class="review-note">{{ tracePost.content }}</p>
        <dl class="review-detail-list"><div><dt>真实发帖人</dt><dd>{{ tracePost.authorNickname }}</dd></div><div><dt>邮箱</dt><dd>{{ tracePost.authorEmail }}</dd></div><div><dt>发布时间</dt><dd>{{ formatTime(tracePost.createdAt) }}</dd></div></dl>
        <p v-if="tracePost.moderationReason" class="review-note">{{ tracePost.moderationReason }}</p>
      </div>
    </el-drawer>
    <el-drawer v-model="resolveVisible" title="处理举报" class="review-drawer" size="min(610px, 100%)" destroy-on-close>
      <div class="dialog-heading"><h3>{{ resolveTarget?.reason ?? '' }}</h3><p>被举报帖子：{{ resolveTarget?.anonymousNickname ?? '' }} · 举报人：{{ resolveTarget?.reporterNickname ?? '' }}</p></div>
      <div class="dialog-section">处理方式</div>
      <el-radio-group v-model="resolveAction" class="action-list">
        <el-radio value="hide">下架帖子（前台立即不可见）</el-radio>
        <el-radio value="warn">警告（仅记录，不下架）</el-radio>
        <el-radio value="ban">封禁发帖人并下架（取消其内容权限）</el-radio>
        <el-radio value="dismiss">驳回举报</el-radio>
      </el-radio-group>
      <div class="dialog-section">处理备注（可选，200 字内）</div>
      <el-input v-model="resolveNote" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="例如：已下架并警告发帖人" />
      <template #footer><el-button @click="resolveVisible = false">取消</el-button><el-button type="primary" :loading="resolving" @click="submitResolve">确认处理</el-button></template>
    </el-drawer>
  </div>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import SchoolScope from '@/components/SchoolScope.vue'
import { actionLabel, listTreeholePosts, listTreeholeReports, resolveTreeholeReport, statusLabel, type TreeholeAdminPost, type TreeholeReport } from '@/api/treehole'
const schoolId = ref<number | null>(null)
const tab = ref('reports')
const statusFilter = ref('')
const reports = ref<TreeholeReport[]>([]), reportPage = ref(1), reportTotal = ref(0)
const posts = ref<TreeholeAdminPost[]>([]), postPage = ref(1), postTotal = ref(0)
const loading = ref(false)
const resolveVisible = ref(false), resolving = ref(false)
const tracePost = ref<TreeholeAdminPost | null>(null)
const resolveTarget = ref<TreeholeReport | null>(null)
const resolveAction = ref('hide'), resolveNote = ref('')
let revision = 0
function reset() { tracePost.value = null; resolveVisible.value = false; resolveTarget.value = null; posts.value = []; reports.value = []; reportPage.value = 1; postPage.value = 1; load() }
async function load() {
  if (schoolId.value === null) return
  await Promise.all([loadReports(), loadPosts()])
}
async function loadReports() {
  if (schoolId.value === null) return
  const requestRevision = ++revision
  loading.value = true
  try { const result = await listTreeholeReports(schoolId.value, statusFilter.value, reportPage.value); if (requestRevision === revision) { reports.value = result.items; reportTotal.value = result.total } }
  catch (error) { console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
async function loadPosts() {
  if (schoolId.value === null) return
  const selectedSchool = schoolId.value
  const selectedPage = postPage.value
  try { const result = await listTreeholePosts(selectedSchool, selectedPage); if (schoolId.value !== selectedSchool || postPage.value !== selectedPage) return; posts.value = result.items; postTotal.value = result.total }
  catch (error) { console.error(error) }
}
function openResolve(report: TreeholeReport) {
  resolveTarget.value = report
  resolveAction.value = 'hide'
  resolveNote.value = ''
  resolveVisible.value = true
}
async function submitResolve() {
  if (schoolId.value === null || resolveTarget.value === null) return
  const target = resolveTarget.value
  const selectedSchool = schoolId.value
  resolving.value = true
  try {
    await resolveTreeholeReport(target.id, selectedSchool, resolveAction.value, resolveNote.value.trim())
    ElMessage.success('举报已处理')
    resolveVisible.value = false
    await loadReports()
  } catch (error) { console.error(error) }
  finally { resolving.value = false }
}
function formatTime(s: string): string { return s ? s.replace('T', ' ').slice(0, 19) : '-' }
</script>
<style scoped>
@import './buddy-ui.css';
.report-filter { display: flex; align-items: center; gap: 18px; }.report-filter h2 { margin: 0; }
.post-preview { display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 2; overflow: hidden; color: #65758f; font-size: 12px; line-height: 1.8; overflow-wrap: anywhere; }
.action-list { display: flex; flex-direction: column; align-items: flex-start; gap: 13px; }.action-list .el-radio { height: auto; margin-right: 0; white-space: normal; }
</style>
