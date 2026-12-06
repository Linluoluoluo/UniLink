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
            <el-table-column label="被举报内容" min-width="280"><template #default="{ row }"><div class="report-content"><div class="report-content-head"><el-tag size="small" :type="row.targetType === 'comment' ? 'warning' : 'primary'" effect="plain">{{ row.targetType === 'comment' ? '回复' : '帖子' }}</el-tag><span class="row-title">{{ row.targetType === 'comment' ? row.commentAnonymousName : row.anonymousNickname }}</span><el-tag v-if="row.targetType === 'comment' ? row.commentHidden : row.postHidden" type="info" size="small">已下架</el-tag><el-tag v-if="row.reportCount > 1" type="danger" size="small" effect="plain">被举报 {{ row.reportCount }} 次</el-tag></div><div class="post-preview">{{ row.targetType === 'comment' ? (row.commentContent ?? '回复已删除') : (row.postContent || (row.postImages?.length ? '（仅配图）' : '帖子已删除')) }}</div><div v-if="row.targetType !== 'comment' && row.postImages?.length" class="hole-thumbs"><el-image v-for="img in row.postImages" :key="img" class="hole-thumb" :src="imageSrc(img)" :preview-src-list="row.postImages.map(imageSrc)" fit="cover" preview-teleported /></div><div v-if="row.targetType === 'comment'" class="row-note">所在帖子：{{ row.postContent ?? '帖子已删除' }}</div></div></template></el-table-column>
            <el-table-column label="举报原因" min-width="110"><template #default="{ row }"><el-tag type="danger">{{ row.reason }}</el-tag></template></el-table-column>
            <el-table-column label="举报人" min-width="140"><template #default="{ row }"><div class="person"><span class="person-avatar">{{ Array.from(row.reporterNickname)[0] }}</span><span>{{ row.reporterNickname }}</span></div></template></el-table-column>
            <el-table-column label="状态" width="95"><template #default="{ row }"><el-tag :type="row.status === 'pending' ? 'warning' : 'success'">{{ statusLabel(row.status) }}</el-tag></template></el-table-column>
            <el-table-column label="处理方式" width="115"><template #default="{ row }"><span class="row-number">{{ actionLabel(row.action) }}</span></template></el-table-column>
            <el-table-column label="处理备注" min-width="130"><template #default="{ row }"><span class="row-note">{{ row.note || '—' }}</span></template></el-table-column>
            <el-table-column label="举报时间" width="165"><template #default="{ row }">{{ formatTime(row.createdAt) }}</template></el-table-column>
            <el-table-column label="操作" width="95" fixed="right"><template #default="{ row }"><el-button v-if="row.status === 'pending'" size="small" type="primary" plain @click="openResolve(row)">查看并处理</el-button><el-button v-else size="small" @click="openResolve(row)">查看</el-button></template></el-table-column>
          </el-table>
          <div class="table-footer"><p>下架后前台立即不可见；封禁会同时封禁真实发帖人的内容权限，请谨慎操作。</p><el-pagination v-model:current-page="reportPage" :page-size="20" :total="reportTotal" layout="prev, pager, next" @current-change="loadReports" /></div>
        </div>
      </el-tab-pane>
      <el-tab-pane label="帖子管理" name="posts">
        <div class="table-panel">
          <div class="table-heading"><h2>树洞帖子</h2><span>真实发帖人仅管理后台可见 · 每页 20 条</span></div>
          <el-table v-loading="loading" :data="posts">
            <template #empty><el-empty :description="schoolId === null ? '选择学校后查看帖子' : '这个学校还没有树洞帖子'" :image-size="85" /></template>
            <el-table-column label="内容" min-width="240"><template #default="{ row }"><div class="post-preview">{{ row.content || (row.images?.length ? '（仅配图）' : '') }}</div><div v-if="row.images?.length" class="hole-thumbs"><el-image v-for="img in row.images" :key="img" class="hole-thumb" :src="imageSrc(img)" :preview-src-list="row.images.map(imageSrc)" fit="cover" preview-teleported /></div></template></el-table-column>
            <el-table-column label="匿名昵称" min-width="150"><template #default="{ row }"><div class="person"><span class="person-avatar">🎭</span><span class="row-title">{{ row.anonymousNickname }}</span></div></template></el-table-column>
            <el-table-column label="话题" width="90"><template #default="{ row }"><span class="row-note">{{ row.topic ? '#' + row.topic : '—' }}</span></template></el-table-column>
            <el-table-column label="互动" width="110"><template #default="{ row }"><span class="row-number">🤗 {{ row.hugCount }} · 💬 {{ row.commentCount }}</span></template></el-table-column>
            <el-table-column label="状态" width="95"><template #default="{ row }"><el-tag :type="row.hidden ? 'danger' : 'success'">{{ row.hidden ? '已下架' : '正常' }}</el-tag></template></el-table-column>
            <el-table-column label="下架原因" min-width="135"><template #default="{ row }"><span class="row-note">{{ row.moderationReason || '—' }}</span></template></el-table-column>
            <el-table-column label="发布时间" width="165"><template #default="{ row }">{{ formatTime(row.createdAt) }}</template></el-table-column>
            <el-table-column label="操作" width="96"><template #default="{ row }"><el-button size="small" @click="openTrace(row)">查看详情</el-button></template></el-table-column>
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
        <h3 class="trace-title">匿名评论溯源 · {{ traceComments.length }}</h3>
        <p v-if="!traceComments.length" class="row-note">暂无评论</p>
        <div v-for="comment in traceComments" :key="comment.id" class="trace-comment" :class="{ 'is-hidden': comment.hidden }">
          <div class="trace-comment-head"><strong>{{ comment.anonymousName }}</strong><span class="row-note">真实身份：{{ comment.authorNickname }} · {{ comment.authorEmail }}</span></div>
          <p>{{ comment.content }}</p>
          <div class="trace-comment-foot"><span class="row-note">{{ formatTime(comment.createdAt) }}</span><el-tag v-if="comment.hidden" type="info" size="small">已下架</el-tag><el-button v-else size="small" type="danger" plain @click="hideComment(comment.id)">下架评论</el-button></div>
        </div>
      </div>
    </el-drawer>
    <el-drawer v-model="resolveVisible" title="处理举报" class="review-drawer" size="min(610px, 100%)" destroy-on-close>
      <div class="dialog-heading"><h3>举报原因：{{ resolveTarget?.reason ?? '' }}</h3><p>举报人：{{ resolveTarget?.reporterNickname ?? '' }} · {{ formatTime(resolveTarget?.createdAt ?? '') }}<template v-if="(resolveTarget?.reportCount ?? 0) > 1"> · {{ resolveTarget?.targetType === 'comment' ? '这条回复' : '这条帖子' }}共被举报 {{ resolveTarget?.reportCount }} 次</template></p></div>
      <template v-if="resolveTarget?.targetType === 'comment'">
        <div class="dialog-section">被举报的回复</div>
        <div class="reported-post reported-comment">
          <div class="reported-post-head"><strong>{{ resolveTarget.commentAnonymousName }}</strong><el-tag :type="resolveTarget.commentHidden ? 'info' : 'success'" size="small">{{ resolveTarget.commentHidden ? '已下架' : '前台可见' }}</el-tag></div>
          <p class="reported-post-body">{{ resolveTarget.commentContent ?? '回复已删除，无法查看原文' }}</p>
          <dl class="review-detail-list"><div><dt>真实回复人</dt><dd>{{ resolveTarget.commentAuthorNickname ?? '—' }}</dd></div><div><dt>邮箱</dt><dd>{{ resolveTarget.commentAuthorEmail ?? '—' }}</dd></div><div><dt>回复时间</dt><dd>{{ formatTime(resolveTarget.commentCreatedAt ?? '') }}</dd></div></dl>
        </div>
      </template>
      <div class="dialog-section">{{ resolveTarget?.targetType === 'comment' ? '所在帖子原文' : '被举报的帖子原文' }}</div>
      <div v-if="resolveTarget" class="reported-post">
        <div class="reported-post-head"><strong>{{ resolveTarget.anonymousNickname }}</strong><span v-if="resolveTarget.postTopic" class="row-note">#{{ resolveTarget.postTopic }}</span><el-tag :type="resolveTarget.postHidden ? 'info' : 'success'" size="small">{{ resolveTarget.postHidden ? '已下架' : '前台可见' }}</el-tag></div>
        <p class="reported-post-body">{{ resolveTarget.postContent || (resolveTarget.postImages?.length ? '（该帖只有配图）' : '帖子已删除，无法查看原文') }}</p>
        <div v-if="resolveTarget.postImages?.length" class="hole-thumbs is-large"><el-image v-for="img in resolveTarget.postImages" :key="img" class="hole-thumb" :src="imageSrc(img)" :preview-src-list="resolveTarget.postImages.map(imageSrc)" fit="cover" preview-teleported /></div>
        <dl class="review-detail-list"><div><dt>真实发帖人</dt><dd>{{ resolveTarget.postAuthorNickname ?? '—' }}</dd></div><div><dt>邮箱</dt><dd>{{ resolveTarget.postAuthorEmail ?? '—' }}</dd></div><div><dt>发布时间</dt><dd>{{ formatTime(resolveTarget.postCreatedAt ?? '') }}</dd></div></dl>
        <p v-if="resolveTarget.postModerationReason" class="row-note">下架原因：{{ resolveTarget.postModerationReason }}</p>
        <h3 class="trace-title">评论 · {{ resolveComments.length }}</h3>
        <p v-if="!resolveComments.length" class="row-note">暂无评论</p>
        <div v-for="comment in resolveComments" :key="comment.id" class="trace-comment" :class="{ 'is-hidden': comment.hidden, 'is-reported': comment.id === resolveTarget.commentId }">
          <div class="trace-comment-head"><strong>{{ comment.anonymousName }}</strong><span class="row-note">真实身份：{{ comment.authorNickname }}</span></div>
          <p>{{ comment.content }}</p>
        </div>
      </div>
      <template v-if="resolveTarget?.status === 'pending'">
        <div class="dialog-section">处理方式</div>
        <el-radio-group v-model="resolveAction" class="action-list">
          <el-radio value="hide">{{ resolveTarget?.targetType === 'comment' ? '下架这条回复（帖子保留）' : '下架帖子（前台立即不可见）' }}</el-radio>
          <el-radio value="warn">警告（仅记录，不下架）</el-radio>
          <el-radio value="ban">{{ resolveTarget?.targetType === 'comment' ? '封禁回复人树洞权限并下架这条回复' : '封禁发帖人树洞权限并下架' }}</el-radio>
          <el-radio value="dismiss">驳回举报（内容不违规）</el-radio>
        </el-radio-group>
        <div class="dialog-section">处理备注（可选，200 字内）</div>
        <el-input v-model="resolveNote" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="例如：已下架并警告发帖人" />
      </template>
      <template v-else>
        <div class="dialog-section">处理结果</div>
        <p class="review-note">{{ actionLabel(resolveTarget?.action ?? null) }}<template v-if="resolveTarget?.note"> · {{ resolveTarget.note }}</template></p>
      </template>
      <template #footer><el-button @click="resolveVisible = false">{{ resolveTarget?.status === 'pending' ? '取消' : '关闭' }}</el-button><el-button v-if="resolveTarget?.status === 'pending'" type="primary" :loading="resolving" @click="submitResolve">确认处理</el-button></template>
    </el-drawer>
  </div>
</template>
<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import SchoolScope from '@/components/SchoolScope.vue'
import { API_BASE_URL } from '@/config'
import { actionLabel, hideTreeholeComment, listTreeholeComments, listTreeholePosts, listTreeholeReports, resolveTreeholeReport, statusLabel, type TreeholeAdminComment, type TreeholeAdminPost, type TreeholeReport } from '@/api/treehole'

function imageSrc(path: string): string { return /^https?:\/\//.test(path) ? path : `${API_BASE_URL}${path}` }
const schoolId = ref<number | null>(null)
const tab = ref('reports')
const statusFilter = ref('')
const reports = ref<TreeholeReport[]>([]), reportPage = ref(1), reportTotal = ref(0)
const posts = ref<TreeholeAdminPost[]>([]), postPage = ref(1), postTotal = ref(0)
const loading = ref(false)
const resolveVisible = ref(false), resolving = ref(false)
const tracePost = ref<TreeholeAdminPost | null>(null)
const traceComments = ref<TreeholeAdminComment[]>([])
const resolveComments = ref<TreeholeAdminComment[]>([])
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
async function openTrace(post: TreeholeAdminPost) {
  tracePost.value = post
  traceComments.value = []
  if (schoolId.value === null) return
  try { traceComments.value = await listTreeholeComments(schoolId.value, post.id) }
  catch (error) { console.error(error) }
}
async function hideComment(id: string) {
  if (schoolId.value === null || tracePost.value === null) return
  try {
    await hideTreeholeComment(schoolId.value, id)
    ElMessage.success('评论已下架，前台立即不可见')
    traceComments.value = await listTreeholeComments(schoolId.value, tracePost.value.id)
    await loadPosts()
  } catch (error) { console.error(error) }
}
async function openResolve(report: TreeholeReport) {
  resolveTarget.value = report
  resolveAction.value = 'hide'
  resolveNote.value = ''
  resolveComments.value = []
  resolveVisible.value = true
  if (schoolId.value === null || report.postContent === null) return
  try { resolveComments.value = await listTreeholeComments(schoolId.value, report.postId) }
  catch (error) { console.error(error) }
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
.hole-thumbs { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 6px; }
.hole-thumb { width: 56px; height: 56px; border-radius: 6px; background: #f2f3f5; }
.hole-thumbs.is-large .hole-thumb { width: 96px; height: 96px; }
@import './buddy-ui.css';
.report-filter { display: flex; align-items: center; gap: 18px; }.report-filter h2 { margin: 0; }
.post-preview { display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 2; overflow: hidden; color: #65758f; font-size: 12px; line-height: 1.8; overflow-wrap: anywhere; }
.trace-title { margin: 18px 0 4px; font-size: 15px; }
.report-content { display: flex; flex-direction: column; gap: 6px; }
.report-content-head { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; }
.reported-post { display: flex; flex-direction: column; gap: 10px; margin-bottom: 8px; padding: 14px 16px; border: 1px solid #e6ebf2; border-radius: 12px; background: #fbfcfe; }
.reported-post-head { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.reported-comment { border-color: #f0d9b5; background: #fffaf1; }
.trace-comment.is-reported { border-color: #e6a23c; background: #fffaf1; }
.reported-post-body { margin: 0; color: #2f3b52; font-size: 14px; line-height: 1.8; white-space: pre-wrap; overflow-wrap: anywhere; }
.trace-comment { padding: 12px; border: 1px solid #e6ebf2; border-radius: 10px; background: #fbfcfe; }
.trace-comment.is-hidden { opacity: .6; }
.trace-comment p { margin: 8px 0; color: #44526b; font-size: 13px; line-height: 1.7; }
.trace-comment-head, .trace-comment-foot { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 6px; }
.action-list { display: flex; flex-direction: column; align-items: flex-start; gap: 13px; }.action-list .el-radio { height: auto; margin-right: 0; white-space: normal; }
</style>
