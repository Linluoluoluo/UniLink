<template>
  <view class="page refined-page rf-chat ul-page">
    <view class="search-row">
      <input v-model="keyword" class="ul-input" aria-label="搜索同校同学" placeholder="输入昵称" confirm-type="search" @confirm="search">
      <button class="ul-primary" :disabled="loading || !keyword.trim()" @click="search">搜索</button>
    </view>
    <view v-if="!searched" class="ul-panel ul-state">
      <view class="ul-state-symbol"><RecruitmentIcon name="search" /></view>
      <text class="ul-state-title">按昵称查找同校同学</text>
    </view>
    <view v-if="searched && !users.length && !loading" class="ul-panel ul-state">
      <text class="ul-state-title">没有找到这位同学</text>
    </view>
    <view v-for="user in users" :key="user.userId" class="ul-panel row">
      <view class="person">
        <text class="ul-avatar">{{ initial(user.nickname) }}</text>
        <view>
          <text class="name">{{ user.nickname }}</text>
          <text class="ul-muted">{{ profile(user) }}</text>
        </view>
      </view>
      <view class="actions">
        <button class="ul-secondary" :disabled="busy" @click="add(user.userId)">加好友</button>
        <button class="ul-primary" @click="openRoom(user.userId)">发消息</button>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import RecruitmentIcon from '@/components/RecruitmentIcon.vue'
import { onShow } from '@dcloudio/uni-app'
import { requestFriend, searchUsers, type ChatUser } from '@/api/chat'
import { ensureCampus } from '../buddy/guard'

const keyword = ref('')
const users = ref<ChatUser[]>([])
const loading = ref(false)
const busy = ref(false)
const searched = ref(false)

function initial(name: string) { return Array.from(name)[0] || '同' }
function profile(user: ChatUser) {
  return [user.college, user.academy, user.major].filter(Boolean).join(' · ') || '未填写院系'
}
function openRoom(peerId: string) { uni.navigateTo({ url: `/pages/chat/room?peerId=${peerId}` }) }

async function search() {
  const text = keyword.value.trim()
  if (!text) {
    uni.showToast({ title: '请输入昵称', icon: 'none' })
    return
  }
  loading.value = true
  searched.value = true
  try { users.value = await searchUsers(text) } catch (error) { console.error(error) } finally { loading.value = false }
}

async function add(peerUserId: string) {
  busy.value = true
  try {
    await requestFriend(peerUserId)
    uni.showToast({ title: '已发送好友申请', icon: 'none' })
  } catch (error) { console.error(error) } finally { busy.value = false }
}

onShow(async () => { await ensureCampus() })
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.search-row { display: flex; gap: 10px; }
.search-row .ul-input { flex: 1; }
.search-row .ul-primary { flex-shrink: 0; }
.row { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.person { display: flex; align-items: center; gap: 10px; min-width: 0; }
.name { display: block; font-weight: 700; }
.actions { display: flex; gap: 8px; }
.actions button { min-height: 36px; padding: 0 12px; font-size: 12px; }
@media (max-width: 360px) { .row { flex-wrap: wrap; } }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
