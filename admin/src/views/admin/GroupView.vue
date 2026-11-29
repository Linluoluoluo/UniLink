<template>
  <div class="manage-page review-page">
    <div class="manage-header">
      <div>
        <h1 class="manage-title">建群管理</h1>
      </div>
      <div class="manage-toolbar">
        <SchoolScope v-model="schoolId" @change="reset" />
        <el-button :loading="loading" @click="load">刷新数据</el-button>
      </div>
    </div>
    <div class="table-panel">
      <div class="table-heading"><h2>群列表</h2><span>仅展示所选学校 · 每页 20 条</span></div>
      <el-table v-loading="loading" :data="groups">
        <template #empty>
          <el-empty :description="schoolId === null ? '选择学校后查看群' : '这个学校还没有群'" :image-size="85" />
        </template>
        <el-table-column label="群名称" min-width="180" prop="name" />
        <el-table-column label="群主" min-width="120" prop="ownerNickname" />
        <el-table-column label="人数" width="90" prop="memberCount" />
        <el-table-column label="来源" min-width="180">
          <template #default="{ row }">{{ row.sourceTitle ? `搭子局：${row.sourceTitle}` : '手动创建' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 'active' ? 'success' : row.status === 'dormant' ? 'warning' : 'info'">
              {{ groupStatus(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最近活动" width="170">
          <template #default="{ row }">{{ clock(row.lastActiveAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="180">
          <template #default="{ row }">
            <el-button size="small" @click="openMembers(row)">成员</el-button>
            <el-button size="small" @click="openMessages(row)">消息</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="table-footer">
        <p>第 51 人无法加入。群主解散后，成员不能再发言。</p>
        <el-pagination v-model:current-page="page" :page-size="20" :total="total" layout="prev, pager, next" @current-change="load" />
      </div>
    </div>
    <el-drawer v-model="memberVisible" :title="groupTitle + ' · 成员'" class="review-drawer" size="min(610px, 100%)" destroy-on-close>
      <el-table :data="members">
        <el-table-column prop="nickname" label="成员" />
        <el-table-column label="身份">
          <template #default="{ row }">{{ row.owner ? '群主' : '成员' }}</template>
        </el-table-column>
      </el-table>
    </el-drawer>
    <el-drawer v-model="messageVisible" :title="groupTitle + ' · 消息'" class="review-drawer" size="min(610px, 100%)" destroy-on-close>
      <el-table :data="messages">
        <el-table-column prop="senderNickname" label="发送人" width="140" />
        <el-table-column prop="content" label="内容" min-width="240" />
        <el-table-column label="时间" width="170">
          <template #default="{ row }">{{ clock(row.createdAt) }}</template>
        </el-table-column>
      </el-table>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import SchoolScope from '@/components/SchoolScope.vue'
import {
  clock, groupStatus, listAdminGroupMembers, listAdminGroupMessages, listAdminGroups,
  type AdminGroup, type AdminMember, type AdminMessage,
} from '@/api/group'

const schoolId = ref<number | null>(null)
const page = ref(1)
const total = ref(0)
const loading = ref(false)
const groups = ref<AdminGroup[]>([])
const members = ref<AdminMember[]>([])
const messages = ref<AdminMessage[]>([])
const groupTitle = ref('群聊')
const memberVisible = ref(false)
const messageVisible = ref(false)
let revision = 0

function reset() { page.value = 1; memberVisible.value = false; messageVisible.value = false; load() }

async function load() {
  if (schoolId.value === null) return
  const requestRevision = ++revision
  const selected = schoolId.value
  loading.value = true
  try {
    const result = await listAdminGroups(selected, page.value)
    if (requestRevision !== revision) return
    groups.value = result.items
    total.value = result.total
  } catch (error) {
    console.error(error)
  } finally {
    if (requestRevision === revision) loading.value = false
  }
}

async function openMembers(row: AdminGroup) {
  if (schoolId.value === null) return
  const selected = schoolId.value
  try {
    const result = await listAdminGroupMembers(selected, row.id)
    if (schoolId.value !== selected) return
    groupTitle.value = row.name
    members.value = result
    memberVisible.value = true
  } catch (error) { console.error(error) }
}

async function openMessages(row: AdminGroup) {
  if (schoolId.value === null) return
  const selected = schoolId.value
  try {
    const result = await listAdminGroupMessages(selected, row.id)
    if (schoolId.value !== selected) return
    groupTitle.value = row.name
    messages.value = result.items
    messageVisible.value = true
  } catch (error) { console.error(error) }
}
</script>

<style scoped>
@import './buddy-ui.css';
</style>
