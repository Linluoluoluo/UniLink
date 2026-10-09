<template>
  <div class="manage-page">
    <div class="manage-header">
      <div>
        <p class="manage-eyebrow">CAMPUS OPERATIONS / CHAT</p>
        <h1 class="manage-title">私聊与好友</h1>
        <p class="manage-subtitle">按学校查看会话、好友关系和黑名单。前台接口不会跨校返回这些记录。</p>
      </div>
      <div class="manage-toolbar">
        <SchoolScope v-model="schoolId" @change="reset" />
        <el-button :loading="loading" @click="load">刷新数据</el-button>
      </div>
    </div>
    <el-tabs v-model="tab" @tab-change="reset">
      <el-tab-pane label="会话" name="conversations" />
      <el-tab-pane label="好友" name="friends" />
      <el-tab-pane label="黑名单" name="blocks" />
    </el-tabs>
    <div class="table-panel">
      <div class="table-heading"><h2>{{ heading }}</h2><span>仅展示所选学校 · 每页 20 条</span></div>
      <el-table v-if="tab === 'conversations'" v-loading="loading" :data="conversations">
        <template #empty><el-empty :description="schoolId === null ? '选择学校后查看会话' : '这个学校还没有会话'" :image-size="85" /></template>
        <el-table-column label="双方" min-width="220">
          <template #default="{ row }">{{ row.userLowNickname }} · {{ row.userHighNickname }}</template>
        </el-table-column>
        <el-table-column label="最近一条" min-width="240">
          <template #default="{ row }">{{ row.lastContent || '还没有消息' }}</template>
        </el-table-column>
        <el-table-column label="时间" width="170">
          <template #default="{ row }">{{ clock(row.lastAt) }}</template>
        </el-table-column>
        <el-table-column label="消息数" width="90" prop="messageCount" />
        <el-table-column label="操作" width="120">
          <template #default="{ row }"><el-button size="small" @click="openMessages(row)">查看消息</el-button></template>
        </el-table-column>
      </el-table>
      <el-table v-else-if="tab === 'friends'" v-loading="loading" :data="friends">
        <template #empty><el-empty :description="schoolId === null ? '选择学校后查看好友' : '这个学校还没有好友记录'" :image-size="85" /></template>
        <el-table-column label="用户 A" min-width="160" prop="userLowNickname" />
        <el-table-column label="用户 B" min-width="160" prop="userHighNickname" />
        <el-table-column label="状态" width="120">
          <template #default="{ row }"><el-tag :type="row.status === 'active' ? 'success' : 'info'">{{ friendStatus(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="更新时间" width="170">
          <template #default="{ row }">{{ clock(row.updatedAt) }}</template>
        </el-table-column>
      </el-table>
      <el-table v-else v-loading="loading" :data="blocks">
        <template #empty><el-empty :description="schoolId === null ? '选择学校后查看黑名单' : '这个学校还没有拉黑记录'" :image-size="85" /></template>
        <el-table-column label="拉黑人" min-width="160" prop="blockerNickname" />
        <el-table-column label="被拉黑人" min-width="160" prop="blockedNickname" />
        <el-table-column label="时间" width="170">
          <template #default="{ row }">{{ clock(row.createdAt) }}</template>
        </el-table-column>
      </el-table>
      <div class="table-footer">
        <p>移出黑名单不会自动恢复好友，这一步只在前台由用户自己操作。</p>
        <el-pagination v-model:current-page="page" :page-size="20" :total="total" layout="prev, pager, next" @current-change="load" />
      </div>
    </div>
    <el-dialog v-model="visible" title="会话消息" width="min(720px, calc(100vw - 32px))">
      <el-table :data="messages">
        <el-table-column label="发送人" width="140" prop="senderNickname" />
        <el-table-column label="内容" min-width="240" prop="content" />
        <el-table-column label="时间" width="170">
          <template #default="{ row }">{{ clock(row.createdAt) }}</template>
        </el-table-column>
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import SchoolScope from '@/components/SchoolScope.vue'
import {
  clock, friendStatus, listChatBlocks, listChatConversations, listChatFriends, listChatMessages,
  type AdminBlock, type AdminConversation, type AdminFriend, type AdminMessage,
} from '@/api/chat'

const schoolId = ref<number | null>(null)
const tab = ref('conversations')
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const conversations = ref<AdminConversation[]>([])
const friends = ref<AdminFriend[]>([])
const blocks = ref<AdminBlock[]>([])
const messages = ref<AdminMessage[]>([])
const visible = ref(false)
const heading = computed(() => tab.value === 'friends' ? '好友关系' : tab.value === 'blocks' ? '黑名单' : '会话列表')
let revision = 0

function reset() { page.value = 1; visible.value = false; load() }

async function load() {
  if (schoolId.value === null) return
  const requestRevision = ++revision
  const selected = schoolId.value
  loading.value = true
  try {
    if (tab.value === 'friends') {
      const result = await listChatFriends(selected, page.value)
      if (requestRevision !== revision) return
      friends.value = result.items
      total.value = result.total
    } else if (tab.value === 'blocks') {
      const result = await listChatBlocks(selected, page.value)
      if (requestRevision !== revision) return
      blocks.value = result.items
      total.value = result.total
    } else {
      const result = await listChatConversations(selected, page.value)
      if (requestRevision !== revision) return
      conversations.value = result.items
      total.value = result.total
    }
  } catch (error) {
    console.error(error)
  } finally {
    if (requestRevision === revision) loading.value = false
  }
}

async function openMessages(row: AdminConversation) {
  if (schoolId.value === null) return
  const selected = schoolId.value
  try {
    const result = await listChatMessages(selected, row.id)
    if (schoolId.value !== selected) return
    messages.value = result.items
    visible.value = true
  } catch (error) {
    console.error(error)
  }
}
</script>

<style scoped>
@import './buddy-ui.css';
</style>
