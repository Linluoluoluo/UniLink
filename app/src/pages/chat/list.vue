<template>
  <view class="page ul-page">
    <view class="ul-page-header">
      <view>
        <text class="ul-eyebrow">UNILINK · 私聊</text>
        <text class="ul-title">和同学说一句</text>
        <text class="ul-subtitle">好友可以畅聊。还不是好友时，对方回复前 24 小时内只能发一条。</text>
      </view>
      <button class="ul-primary" @click="openSearch">找同学</button>
    </view>
    <view class="shortcut-row">
      <button class="ul-secondary" @click="openFriends">好友与申请</button>
      <button class="ul-secondary" @click="openBlocks">黑名单</button>
      <button class="ul-secondary" :disabled="loading" @click="load(false)">刷新</button>
    </view>
    <view v-if="loadError" class="ul-panel ul-state">
      <text class="ul-state-title">会话暂时没有加载出来</text>
      <button class="ul-secondary" @click="load(false)">重新加载</button>
    </view>
    <view v-else-if="!items.length && !loading" class="ul-panel ul-state">
      <text class="ul-state-symbol">✉</text>
      <text class="ul-state-title">还没有会话</text>
      <text class="ul-muted">从搭子局或找同学开始，和同校伙伴打个招呼。</text>
      <button class="ul-primary" @click="openSearch">找同学</button>
    </view>
    <view v-for="item in items" :key="item.id" class="ul-panel conversation" @click="openRoom(item.id)">
      <view class="ul-row">
        <view class="person">
          <text class="ul-avatar">{{ initial(item.peerNickname) }}</text>
          <view>
            <text class="name">{{ item.peerNickname }}</text>
            <text class="ul-muted preview">{{ item.lastContent || '还没有消息，打个招呼吧' }}</text>
          </view>
        </view>
        <text class="ul-tag" :class="statusClass(item)">{{ statusLabel(item) }}</text>
      </view>
      <text v-if="item.lastAt" class="ul-muted time">{{ clock(item.lastAt) }}</text>
    </view>
    <button v-if="items.length < total" class="ul-secondary" :disabled="loading" @click="load(true)">加载更多会话</button>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { listConversations, type ConversationItem } from '@/api/chat'
import { ensureCampus } from '../buddy/guard'

const items = ref<ConversationItem[]>([])
const loading = ref(false)
const loadError = ref(false)
const total = ref(0)
let page = 0
let revision = 0

function initial(name: string) { return Array.from(name)[0] || '同' }
function statusLabel(item: ConversationItem) {
  if (item.blockedByMe) return '已拉黑对方'
  if (item.blockedByPeer) return '被对方拉黑'
  return item.friend ? '好友' : '非好友'
}
function statusClass(item: ConversationItem) {
  if (item.blockedByMe || item.blockedByPeer) return 'ul-tag--gray'
  return item.friend ? 'ul-tag--green' : 'ul-tag--amber'
}
function clock(value: string) { return value.replace('T', ' ').slice(0, 16) }
function openSearch() { uni.navigateTo({ url: '/pages/chat/search' }) }
function openFriends() { uni.navigateTo({ url: '/pages/chat/friends' }) }
function openBlocks() { uni.navigateTo({ url: '/pages/chat/blocks' }) }
function openRoom(id: string) { uni.navigateTo({ url: `/pages/chat/room?conversationId=${id}` }) }

async function load(more = false) {
  const requestRevision = ++revision
  const nextPage = more ? page + 1 : 1
  loading.value = true
  loadError.value = false
  try {
    const result = await listConversations(nextPage)
    if (requestRevision !== revision) return
    items.value = more ? [...items.value, ...result.items] : result.items
    total.value = result.total
    page = nextPage
  } catch (error) {
    if (requestRevision === revision) loadError.value = true
    console.error(error)
  } finally {
    if (requestRevision === revision) loading.value = false
  }
}

onShow(async () => {
  const user = await ensureCampus()
  if (!user) return
  await load(false)
})
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.shortcut-row { display: flex; flex-wrap: wrap; gap: 10px; }
.shortcut-row .ul-secondary { min-height: 40px; padding: 0 16px; }
.conversation { display: flex; flex-direction: column; gap: 8px; }
.person { display: flex; align-items: center; gap: 12px; min-width: 0; }
.name { display: block; font-weight: 700; }
.preview { display: block; margin-top: 4px; max-width: 520px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.time { align-self: flex-end; }
</style>
