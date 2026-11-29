<template>
  <view class="page refined-page rf-chat ul-page">
    <view class="ul-page-header">
      <view>
        <text class="ul-title">手动建群</text>
        <text class="ul-subtitle">算上你自己，最多 50 人。只能拉本校已认证的同学。</text>
      </view>
    </view>
    <view class="ul-field">
      <text class="ul-label">群名称</text>
      <input v-model="name" class="ul-input" maxlength="40" aria-label="群名称" placeholder="例如：周五夜跑">
    </view>
    <view class="ul-panel">
      <text class="ul-section-title">已选成员 · {{ selected.length }} / 49</text>
      <view v-if="selected.length" class="chips rf-pills">
        <button v-for="user in selected" :key="user.userId" class="ul-chip" @click="drop(user.userId)">{{ user.nickname }} ×</button>
      </view>
    </view>
    <view v-if="friends.length" class="ul-panel">
      <text class="ul-section-title">好友</text>
      <view v-for="friend in friends" :key="friend.userId" class="row friend-row">
        <text class="name">{{ friend.nickname }}</text>
        <button class="ul-secondary" :disabled="chosen(friend.userId) || selected.length >= 49" @click="pick(friend)">{{ chosen(friend.userId) ? '已加入' : '加入' }}</button>
      </view>
    </view>
    <view class="search-row">
      <input v-model="keyword" class="ul-input" aria-label="搜索同学昵称" placeholder="搜索同学昵称" confirm-type="search" @confirm="search">
      <button class="ul-secondary" :disabled="searching" @click="search">搜索</button>
    </view>
    <view v-for="user in users" :key="user.userId" class="ul-panel row">
      <text class="name">{{ user.nickname }}</text>
      <button class="ul-secondary" :disabled="chosen(user.userId) || selected.length >= 49" @click="pick(user)">{{ chosen(user.userId) ? '已加入' : '加入' }}</button>
    </view>
    <view class="rf-dock"><button class="ul-primary" :disabled="saving" @click="submit">{{ saving ? '创建中…' : '创建群' }}</button></view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { listFriends, searchUsers, type ChatUser, type FriendItem } from '@/api/chat'
import { createGroup } from '@/api/group'
import { ensureCampus } from '../buddy/guard'

const name = ref('')
const keyword = ref('')
const users = ref<ChatUser[]>([])
const friends = ref<FriendItem[]>([])
const selected = ref<Array<{ userId: string; nickname: string }>>([])
const searching = ref(false)
const saving = ref(false)

function chosen(userId: string) { return selected.value.some(item => item.userId === userId) }
function pick(user: { userId: string; nickname: string }) {
  if (selected.value.length >= 49 || chosen(user.userId)) return
  selected.value = [...selected.value, { userId: user.userId, nickname: user.nickname }]
}
function drop(userId: string) { selected.value = selected.value.filter(item => item.userId !== userId) }

async function search() {
  const text = keyword.value.trim()
  if (!text) {
    uni.showToast({ title: '请输入昵称', icon: 'none' })
    return
  }
  searching.value = true
  try { users.value = await searchUsers(text) } catch (error) { console.error(error) } finally { searching.value = false }
}

async function submit() {
  const title = name.value.trim()
  if (!title) {
    uni.showToast({ title: '请填写群名称', icon: 'none' })
    return
  }
  saving.value = true
  try {
    const group = await createGroup(title, selected.value.map(item => item.userId))
    uni.redirectTo({ url: `/pages/group/room?id=${group.id}` })
  } catch (error) { console.error(error) } finally { saving.value = false }
}

async function loadFriends() {
  const first = await listFriends(1)
  let rows = first.items
  const pages = Math.min(Math.ceil(first.total / 20), 3)
  for (let page = 2; page <= pages; page += 1) {
    const next = await listFriends(page)
    rows = [...rows, ...next.items]
  }
  friends.value = rows
}
onShow(async () => {
  const user = await ensureCampus()
  if (!user) return
  try { await loadFriends() } catch (error) { console.error(error) }
})
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.search-row, .row, .chips { display: flex; gap: 10px; align-items: center; }
.search-row .ul-input { flex: 1; }
.row { justify-content: space-between; }
.name { font-weight: 700; }
.chips { flex-wrap: wrap; margin-top: 12px; }
.row .ul-secondary, .search-row .ul-secondary { min-height: 40px; }
.friend-row { margin-top: 12px; }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
