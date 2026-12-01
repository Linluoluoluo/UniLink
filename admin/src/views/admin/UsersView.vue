<template>
  <div class="manage-page review-page">
    <div class="manage-header">
      <div><h1 class="manage-title">成员管理</h1></div>
      <div class="manage-toolbar">
        <el-select v-model="scope" class="scope-select" placeholder="选择范围" @change="reset">
          <el-option v-for="school in schools" :key="school.id" :label="school.name" :value="school.id" />
          <el-option label="未绑定学校（未完成认证）" :value="UNASSIGNED_SCOPE" />
        </el-select>
        <el-button :loading="loading" @click="load">刷新数据</el-button>
      </div>
    </div>

    <div class="metric-grid member-metrics">
      <div class="metric-card"><span class="metric-icon">◎</span><div><p class="metric-label">成员总数</p><p class="metric-value">{{ stats.total }}</p></div></div>
      <div class="metric-card"><span class="metric-icon green">✓</span><div><p class="metric-label">已认证</p><p class="metric-value">{{ stats.approved }}</p></div></div>
      <div class="metric-card"><span class="metric-icon amber">◷</span><div><p class="metric-label">待审核</p><p class="metric-value">{{ stats.pending }}</p></div></div>
      <div class="metric-card"><span class="metric-icon">↗</span><div><p class="metric-label">近 7 天新增</p><p class="metric-value">{{ stats.newThisWeek }}</p></div></div>
      <div class="metric-card"><span class="metric-icon amber">⊘</span><div><p class="metric-label">禁言中</p><p class="metric-value">{{ stats.muted }}</p></div></div>
      <div class="metric-card"><span class="metric-icon red">✕</span><div><p class="metric-label">封禁中</p><p class="metric-value">{{ stats.banned }}</p></div></div>
    </div>

    <div class="table-panel">
      <div class="table-heading member-heading">
        <div class="member-filters">
          <el-input v-model="keyword" class="member-search" clearable placeholder="搜索昵称、姓名或邮箱" @keyup.enter="search" @clear="search" />
          <el-radio-group v-model="statusFilter" size="small" @change="search">
            <el-radio-button value="">全部</el-radio-button>
            <el-radio-button value="normal">正常</el-radio-button>
            <el-radio-button value="muted">禁言中</el-radio-button>
            <el-radio-button value="banned">封禁中</el-radio-button>
          </el-radio-group>
        </div>
        <span>共 {{ total }} 人 · 每页 20 条</span>
      </div>
      <el-table v-loading="loading" :data="users">
        <template #empty><el-empty description="没有符合条件的成员" :image-size="85" /></template>
        <el-table-column label="成员" min-width="230">
          <template #default="{ row }">
            <div class="person">
              <span class="person-avatar">{{ Array.from(row.nickname)[0] }}</span>
              <div class="member-name"><span class="row-title">{{ row.nickname }}<el-tag v-if="row.role === 'admin'" size="small" type="primary" effect="plain">管理员</el-tag></span><span class="row-note">{{ row.email }}</span></div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="身份 · 认证" width="140">
          <template #default="{ row }"><span class="row-note">{{ identityLabel(row.identity) }}</span><el-tag size="small" :type="row.authStatus === 'approved' ? 'success' : row.authStatus === 'pending' ? 'warning' : 'info'">{{ authLabel(row.authStatus) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="学院 · 专业" min-width="150">
          <template #default="{ row }"><span class="row-note">{{ [row.college, row.major, row.grade].filter(Boolean).join(' · ') || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="私聊消息" width="90"><template #default="{ row }"><span class="row-number">{{ row.messageCount }}</span></template></el-table-column>
        <el-table-column label="发布内容" width="90"><template #default="{ row }"><span class="row-number">{{ row.postCount }}</span></template></el-table-column>
        <el-table-column label="状态" min-width="150">
          <template #default="{ row }">
            <div class="status-tags">
              <el-tag v-if="row.banned" type="danger" size="small">封禁 {{ untilLabel(row.bannedUntil) }}</el-tag>
              <el-tag v-if="row.muted" type="warning" size="small">禁言 {{ untilLabel(row.mutedUntil) }}</el-tag>
              <el-tag v-if="row.treeholeBanned" type="info" size="small">树洞禁言</el-tag>
              <el-tag v-if="!row.banned && !row.muted && !row.treeholeBanned" type="success" size="small">正常</el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="注册时间" width="150"><template #default="{ row }">{{ clock(row.createdAt) }}</template></el-table-column>
        <el-table-column label="操作" width="275" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openDetail(row)">详情</el-button>
            <template v-if="row.role !== 'admin'">
              <el-button size="small" :type="row.muted ? 'primary' : 'warning'" plain @click="row.muted ? lift('mute', row) : openModerate('mute', row)">{{ row.muted ? '解除禁言' : '禁言' }}</el-button>
              <el-button size="small" :type="row.banned ? 'primary' : 'danger'" plain @click="row.banned ? lift('ban', row) : openModerate('ban', row)">{{ row.banned ? '解封' : '封号' }}</el-button>
              <el-button size="small" type="danger" @click="removeUser(row)">删除</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
      <div class="table-footer">
        <p>禁言：仍可浏览，但不能发私聊、树洞、同伴邀约和组队帖；封号：立即退出登录且无法再登录。</p>
        <el-pagination v-model:current-page="page" :page-size="20" :total="total" layout="prev, pager, next" @current-change="loadUsers" />
      </div>
    </div>

    <el-drawer :model-value="detail !== null" :title="detail ? detail.user.nickname : '成员详情'" class="review-drawer" size="min(680px, 100%)" destroy-on-close @close="closeDetail">
      <div v-if="detail" class="review-detail-stack">
        <div class="review-detail-head">
          <h2>{{ detail.user.nickname }}<span v-if="detail.user.realName" class="row-note"> · {{ detail.user.realName }}</span></h2>
          <div class="status-tags">
            <el-tag v-if="detail.user.banned" type="danger">封禁 {{ untilLabel(detail.user.bannedUntil) }}</el-tag>
            <el-tag v-if="detail.user.muted" type="warning">禁言 {{ untilLabel(detail.user.mutedUntil) }}</el-tag>
            <el-tag v-if="!detail.user.banned && !detail.user.muted" type="success">正常</el-tag>
          </div>
        </div>
        <dl class="review-detail-list">
          <div><dt>邮箱</dt><dd>{{ detail.user.email }}</dd></div>
          <div><dt>身份 · 认证</dt><dd>{{ identityLabel(detail.user.identity) }} · {{ authLabel(detail.user.authStatus) }}</dd></div>
          <div><dt>学院 · 专业</dt><dd>{{ [detail.user.college, detail.user.major, detail.user.grade].filter(Boolean).join(' · ') || '—' }}</dd></div>
          <div><dt>注册时间</dt><dd>{{ clock(detail.user.createdAt) }}</dd></div>
        </dl>
        <p v-if="detail.user.moderationNote && (detail.user.banned || detail.user.muted)" class="review-note">处罚原因：{{ detail.user.moderationNote }}</p>
        <div v-if="detail.user.role !== 'admin'" class="detail-actions">
          <el-button :type="detail.user.muted ? 'primary' : 'warning'" plain @click="detail.user.muted ? lift('mute', detail.user) : openModerate('mute', detail.user)">{{ detail.user.muted ? '解除禁言' : '禁言' }}</el-button>
          <el-button :type="detail.user.banned ? 'primary' : 'danger'" plain @click="detail.user.banned ? lift('ban', detail.user) : openModerate('ban', detail.user)">{{ detail.user.banned ? '解封' : '封号' }}</el-button>
          <el-button type="danger" @click="removeUser(detail.user)">删除成员</el-button>
        </div>

        <el-tabs v-model="detailTab">
          <el-tab-pane :label="`私聊会话 · ${detail.conversations.length}`" name="conversations">
            <p v-if="!detail.conversations.length" class="row-note">还没有私聊会话</p>
            <div v-for="conversation in detail.conversations" :key="conversation.id" class="conversation-item" :class="{ 'is-open': openConversationId === conversation.id }">
              <button type="button" class="conversation-head" @click="toggleConversation(conversation.id)">
                <span class="row-title">{{ conversation.userLowNickname }} · {{ conversation.userHighNickname }}</span>
                <span class="row-note">{{ conversation.messageCount }} 条 · {{ clock(conversation.lastAt) }}</span>
              </button>
              <div v-if="openConversationId === conversation.id" v-loading="messagesLoading" class="conversation-messages">
                <p v-if="!messagesLoading && !messages.length" class="row-note">没有消息</p>
                <div v-for="message in messages" :key="message.id" class="message-row" :class="{ 'is-self': message.senderId === detail.user.id }">
                  <span class="message-sender">{{ message.senderNickname }}</span>
                  <el-image v-if="message.imageUrl" :src="chatImageUrl(message.imageUrl)" :preview-src-list="[chatImageUrl(message.imageUrl)]" fit="cover" class="message-image" preview-teleported />
                  <p v-else class="message-bubble">{{ message.content }}</p>
                  <span class="row-note">{{ clock(message.createdAt) }}</span>
                </div>
                <p v-if="messages.length >= 50" class="row-note">仅显示最近 50 条</p>
              </div>
            </div>
          </el-tab-pane>
          <el-tab-pane :label="`发布内容 · ${detail.posts.length}`" name="posts">
            <p v-if="!detail.posts.length" class="row-note">还没有发布内容</p>
            <div v-for="post in detail.posts" :key="post.id" class="post-item">
              <div class="post-item-head"><el-tag size="small" effect="plain">{{ postTypeLabel(post.type) }}</el-tag><span class="row-title">{{ post.title || (post.content ?? '').slice(0, 24) || '（无标题）' }}</span><el-tag v-if="post.hidden" size="small" type="info">已下架</el-tag></div>
              <p v-if="post.content" class="post-item-body">{{ post.content }}</p>
              <span class="row-note">发布于 {{ clock(post.createdAt) }}<template v-if="post.moderationReason"> · 下架原因：{{ post.moderationReason }}</template></span>
            </div>
          </el-tab-pane>
        </el-tabs>
      </div>
    </el-drawer>

    <el-dialog v-model="moderateVisible" :title="moderateKind === 'ban' ? '封号' : '禁言'" width="min(480px, 92vw)" destroy-on-close>
      <div v-if="moderateTarget" class="dialog-heading"><h3>{{ moderateTarget.nickname }}</h3><p>{{ moderateKind === 'ban' ? '封号后对方立即退出登录，期间无法登录和使用任何功能。' : '禁言期间对方仍可浏览，但不能发私聊消息、树洞、同伴邀约和组队帖。' }}</p></div>
      <div class="dialog-section">时长</div>
      <el-radio-group v-model="moderateDays" class="duration-group">
        <el-radio-button v-for="option in durations" :key="option.value" :value="option.value">{{ option.label }}</el-radio-button>
      </el-radio-group>
      <div class="dialog-section">原因（必填，对方会看到）</div>
      <el-input v-model="moderateReason" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="例如：多次在私聊中发送骚扰信息" />
      <template #footer>
        <el-button @click="moderateVisible = false">取消</el-button>
        <el-button :type="moderateKind === 'ban' ? 'danger' : 'warning'" :loading="moderating" :disabled="!moderateReason.trim()" @click="submitModerate">确认{{ moderateKind === 'ban' ? '封号' : '禁言' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listSchools, type SchoolItem } from '@/api/school'
import { chatImageUrl, clock, listChatMessages, type AdminMessage } from '@/api/chat'
import {
  UNASSIGNED_SCOPE, authLabel, deleteUser, getUserDetail, getUserStats, identityLabel, listUsers, moderateUser,
  postTypeLabel, untilLabel, type AdminUser, type AdminUserDetail, type AdminUserStats, type ModerationKind,
  type UserStatusFilter,
} from '@/api/users'

const durations = [
  { value: 1, label: '1 天' }, { value: 3, label: '3 天' }, { value: 7, label: '7 天' },
  { value: 30, label: '30 天' }, { value: -1, label: '永久' },
]
const emptyStats: AdminUserStats = { total: 0, approved: 0, pending: 0, banned: 0, muted: 0, newThisWeek: 0 }

const schools = ref<SchoolItem[]>([])
const scope = ref<number | null>(null)
const keyword = ref('')
const statusFilter = ref<UserStatusFilter>('')
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const users = ref<AdminUser[]>([])
const stats = ref<AdminUserStats>({ ...emptyStats })
const detail = ref<AdminUserDetail | null>(null)
const detailTab = ref('conversations')
const openConversationId = ref('')
const messages = ref<AdminMessage[]>([])
const messagesLoading = ref(false)
const moderateVisible = ref(false)
const moderateKind = ref<ModerationKind>('mute')
const moderateTarget = ref<AdminUser | null>(null)
const moderateDays = ref(7)
const moderateReason = ref('')
const moderating = ref(false)
let revision = 0

onMounted(async () => {
  try {
    schools.value = await listSchools()
    scope.value = schools.value[0]?.id ?? UNASSIGNED_SCOPE
    await load()
  } catch (error) { console.error(error) }
})

function reset() { page.value = 1; closeDetail(); void load() }
function search() { page.value = 1; void loadUsers() }

async function load() {
  await Promise.all([loadUsers(), loadStats()])
}
async function loadUsers() {
  if (scope.value === null) return
  const requestRevision = ++revision
  loading.value = true
  try {
    const result = await listUsers(scope.value, keyword.value.trim(), statusFilter.value, page.value)
    if (requestRevision !== revision) return
    users.value = result.items
    total.value = result.total
  } catch (error) { console.error(error) }
  finally { if (requestRevision === revision) loading.value = false }
}
async function loadStats() {
  if (scope.value === null) return
  const selected = scope.value
  try {
    const result = await getUserStats(selected)
    if (scope.value === selected) stats.value = result
  } catch (error) { console.error(error) }
}

async function openDetail(user: AdminUser) {
  if (scope.value === null) return
  const selected = scope.value
  try {
    const result = await getUserDetail(selected, user.id)
    if (scope.value !== selected) return
    detail.value = result
    detailTab.value = 'conversations'
    openConversationId.value = ''
    messages.value = []
  } catch (error) { console.error(error) }
}
function closeDetail() { detail.value = null; openConversationId.value = ''; messages.value = [] }
async function toggleConversation(id: string) {
  if (openConversationId.value === id) { openConversationId.value = ''; return }
  if (scope.value === null || scope.value === UNASSIGNED_SCOPE) return
  openConversationId.value = id
  messages.value = []
  messagesLoading.value = true
  try {
    const result = await listChatMessages(scope.value, id)
    if (openConversationId.value === id) messages.value = result.items
  } catch (error) { console.error(error) }
  finally { messagesLoading.value = false }
}

function openModerate(kind: ModerationKind, user: AdminUser) {
  moderateKind.value = kind
  moderateTarget.value = user
  moderateDays.value = kind === 'ban' ? 7 : 3
  moderateReason.value = ''
  moderateVisible.value = true
}
async function submitModerate() {
  if (scope.value === null || moderateTarget.value === null) return
  moderating.value = true
  try {
    const updated = await moderateUser(moderateKind.value, moderateTarget.value.id, scope.value, moderateDays.value, moderateReason.value.trim())
    ElMessage.success(moderateKind.value === 'ban' ? '已封号，对方会立即退出登录' : '已禁言')
    moderateVisible.value = false
    applyUpdate(updated)
  } catch (error) { console.error(error) }
  finally { moderating.value = false }
}
async function lift(kind: ModerationKind, user: AdminUser) {
  if (scope.value === null) return
  const label = kind === 'ban' ? '解封' : '解除禁言'
  try {
    await ElMessageBox.confirm(`确定为「${user.nickname}」${label}吗？`, label, { confirmButtonText: label, cancelButtonText: '取消', type: 'warning' })
  } catch { return }
  try {
    const updated = await moderateUser(kind, user.id, scope.value, 0, '')
    ElMessage.success(`已${label}`)
    applyUpdate(updated)
  } catch (error) { console.error(error) }
}
function applyUpdate(updated: AdminUser) {
  users.value = users.value.map(user => user.id === updated.id ? updated : user)
  if (detail.value && detail.value.user.id === updated.id) detail.value = { ...detail.value, user: updated }
  void loadStats()
}
async function removeUser(user: AdminUser) {
  if (scope.value === null) return
  try {
    await ElMessageBox.confirm(
      `确定永久删除成员「${user.nickname}」（${user.email}）吗？删除后该账号及其认证记录、会话消息与发布内容将被清空，原邮箱可立即重新注册。`,
      '删除成员',
      { confirmButtonText: '确认删除', cancelButtonText: '取消', confirmButtonClass: 'el-button--danger', type: 'warning' },
    )
  } catch { return }
  try {
    await deleteUser(user.id, scope.value)
    ElMessage.success('成员已删除，原邮箱可重新注册')
    if (detail.value?.user.id === user.id) closeDetail()
    if (users.value.length <= 1 && page.value > 1) page.value -= 1
    await load()
  } catch (error) { console.error(error) }
}
</script>

<style scoped>
@import './buddy-ui.css';
.scope-select { width: 220px; }
.member-metrics { grid-template-columns: repeat(6, minmax(0, 1fr)); }
.metric-icon.red { background: #fbe9e9; color: #b4483f; }
.member-heading { flex-wrap: wrap; gap: 12px; }
.member-filters { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; }
.member-search { width: 240px; }
.member-name { display: flex; flex-direction: column; min-width: 0; }
.member-name .row-title { display: inline-flex; align-items: center; gap: 6px; }
.status-tags { display: flex; flex-wrap: wrap; gap: 5px; }
.detail-actions { display: flex; gap: 9px; margin: 6px 0 14px; }
.conversation-item { margin-bottom: 8px; border: 1px solid #e3e9e1; border-radius: 10px; background: #fbfcf8; overflow: hidden; }
.conversation-item.is-open { border-color: #b9cbb9; }
.conversation-head { display: flex; width: 100%; align-items: center; justify-content: space-between; gap: 10px; padding: 10px 12px; border: 0; background: transparent; cursor: pointer; text-align: left; }
.conversation-messages { display: flex; flex-direction: column; gap: 10px; min-height: 48px; max-height: 420px; padding: 10px 12px 12px; overflow-y: auto; border-top: 1px solid #e3e9e1; background: #fff; }
.message-row { display: flex; flex-direction: column; align-items: flex-start; gap: 3px; }
.message-row.is-self { align-items: flex-end; }
.message-sender { color: #4b6054; font-size: 11px; font-weight: 600; }
.message-bubble { max-width: 85%; margin: 0; padding: 7px 10px; border-radius: 10px; background: #eef3eb; color: #26352c; font-size: 13px; line-height: 1.6; white-space: pre-wrap; overflow-wrap: anywhere; }
.message-row.is-self .message-bubble { background: #dfeadf; }
.message-image { width: 96px; height: 96px; border-radius: 8px; }
.post-item { display: flex; flex-direction: column; gap: 6px; margin-bottom: 8px; padding: 10px 12px; border: 1px solid #e3e9e1; border-radius: 10px; background: #fbfcf8; }
.post-item-head { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; }
.post-item-body { display: -webkit-box; margin: 0; overflow: hidden; color: #44526b; font-size: 13px; line-height: 1.7; -webkit-box-orient: vertical; -webkit-line-clamp: 3; overflow-wrap: anywhere; }
.duration-group { margin-bottom: 4px; }
@media (max-width: 1200px) { .member-metrics { grid-template-columns: repeat(3, minmax(0, 1fr)); } }
@media (max-width: 640px) { .member-metrics { grid-template-columns: repeat(2, minmax(0, 1fr)); } .member-search, .scope-select { width: 100%; } }
</style>
