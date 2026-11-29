<template>
  <view class="page refined-page rf-chat ul-page">
    <view class="ul-page-header">
      <view>
        <text class="ul-title">好友</text>
      </view>
      <view class="rf-compact-actions"><button class="ul-secondary" @click="openSearch">找同学</button><button class="rf-link" @click="openBlocks">黑名单</button></view>
    </view>
    <view class="tabs rf-tabs">
      <button v-for="tab in tabs" :key="tab.value" class="ul-chip" :class="{ 'is-active': box === tab.value }" @click="switchBox(tab.value)">{{ tab.label }}</button>
    </view>
    <view v-if="box === 'friends'">
      <view v-if="!friends.length && !loading" class="ul-panel ul-state">
        <text class="ul-state-title">还没有好友</text>
        <button class="ul-primary" @click="openSearch">去找同学</button>
      </view>
      <view v-for="item in friends" :key="item.userId" class="ul-panel row">
        <view class="person"><text class="ul-avatar">{{ initial(item.nickname) }}</text><text class="name">{{ item.nickname }}</text></view>
        <view class="actions">
          <button class="ul-secondary" @click="openRoom(item.userId)">发消息</button>
          <button class="ul-secondary ul-danger" :disabled="busy" @click="remove(item)">删除好友</button>
        </view>
      </view>
    </view>
    <view v-else>
      <view v-if="!requests.length && !loading" class="ul-panel ul-state"><text class="ul-state-title">没有申请</text></view>
      <view v-for="item in requests" :key="item.id" class="ul-panel row">
        <view class="person">
          <text class="ul-avatar">{{ initial(item.nickname) }}</text>
          <view><text class="name">{{ item.nickname }}</text><text class="ul-muted">{{ requestStatus(item.status) }}</text></view>
        </view>
        <view v-if="box === 'incoming' && item.status === 'pending'" class="actions">
          <button class="ul-primary" :disabled="busy" @click="accept(item.id)">同意</button>
          <button class="ul-secondary" :disabled="busy" @click="reject(item.id)">拒绝</button>
        </view>
      </view>
    </view>
    <button v-if="hasMore" class="ul-secondary" :disabled="loading" @click="load(true)">加载更多</button>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { acceptRequest, deleteFriend, listFriends, listRequests, rejectRequest, requestStatus, type FriendItem, type FriendRequest } from '@/api/chat'
import { ensureCampus } from '../buddy/guard'

const tabs = [
  { value: 'friends', label: '好友' },
  { value: 'incoming', label: '收到的申请' },
  { value: 'outgoing', label: '发出的申请' },
] as const
type Box = (typeof tabs)[number]['value']
const box = ref<Box>('friends')
const friends = ref<FriendItem[]>([])
const requests = ref<FriendRequest[]>([])
const loading = ref(false)
const busy = ref(false)
const hasMore = ref(false)
let page = 0
let revision = 0

function initial(name: string) { return Array.from(name)[0] || '同' }
function openBlocks() { uni.navigateTo({ url: '/pages/chat/blocks' }) }
function openSearch() { uni.navigateTo({ url: '/pages/chat/search' }) }
function openRoom(peerId: string) { uni.navigateTo({ url: `/pages/chat/room?peerId=${peerId}` }) }
function switchBox(value: Box) { box.value = value; load(false) }

async function load(more = false) {
  const requestRevision = ++revision
  const currentBox = box.value
  const nextPage = more ? page + 1 : 1
  loading.value = true
  try {
    if (currentBox === 'friends') {
      const result = await listFriends(nextPage)
      if (requestRevision !== revision) return
      friends.value = more ? [...friends.value, ...result.items] : result.items
      hasMore.value = friends.value.length < result.total
    } else {
      const result = await listRequests(currentBox, nextPage)
      if (requestRevision !== revision) return
      requests.value = more ? [...requests.value, ...result.items] : result.items
      hasMore.value = requests.value.length < result.total
    }
    page = nextPage
  } catch (error) {
    console.error(error)
  } finally {
    if (requestRevision === revision) loading.value = false
  }
}

async function accept(id: string) {
  busy.value = true
  try { await acceptRequest(id); await load(false) } catch (error) { console.error(error) } finally { busy.value = false }
}
async function reject(id: string) {
  busy.value = true
  try { await rejectRequest(id); await load(false) } catch (error) { console.error(error) } finally { busy.value = false }
}
function remove(item: FriendItem) {
  uni.showModal({
    title: '删除好友',
    content: `删除后，你和${item.nickname}都不再是好友，需要重新申请。`,
    success: async (result) => {
      if (!result.confirm) return
      busy.value = true
      try { await deleteFriend(item.userId); await load(false) } catch (error) { console.error(error) } finally { busy.value = false }
    },
  })
}

onShow(async () => {
  const user = await ensureCampus()
  if (!user) return
  await load(false)
})
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.tabs { display: flex; flex-wrap: wrap; gap: 8px; }
.row { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.person { display: flex; align-items: center; gap: 10px; min-width: 0; }
.name { display: block; font-weight: 700; }
.actions { display: flex; gap: 8px; flex-shrink: 0; }
.actions button { min-height: 36px; padding: 0 12px; font-size: 12px; }
@media (max-width: 600px) { .row { flex-direction: column; align-items: stretch; } }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
