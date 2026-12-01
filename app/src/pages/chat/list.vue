<template>
  <view class="page refined-page rf-chat ul-page messages-page">
    <view class="ul-page-header messages-heading">
      <text class="ul-title">消息</text>
      <view v-if="ready && tab === 'direct'" class="message-actions">
        <button class="ul-secondary" @click="open('/pages/chat/blocks')">黑名单</button>
      </view>
    </view>
    <template v-if="ready">
      <view class="message-tabs rf-tabs" aria-label="消息分类">
        <button v-for="item in tabs" :key="item.key" :aria-pressed="tab === item.key" @click="selectTab(item.key)">
          {{ item.label }}<text v-if="item.key === 'direct' && chat.unread" class="tab-dot">{{ chat.unread > 99 ? '99+' : chat.unread }}</text>
        </button>
      </view>
      <view v-if="loadError" class="ul-panel ul-state"><text class="ul-state-title">消息暂时没有加载出来</text><button class="ul-secondary" @click="load">重试</button></view>
      <template v-if="tab === 'direct'">
        <view v-if="!conversations.length && !loading && !loadError" class="ul-panel ul-state">
          <text class="ul-state-title">还没有私聊</text>
          <text class="ul-muted">在同伴邀约、队伍里点同学头像，就能查看名片并发起私聊。</text>
        </view>
        <button v-for="item in conversations" :key="item.id" class="message-card" @click="open('/pages/chat/room?conversationId=' + item.id)">
          <view class="avatar-wrap">
            <UserAvatar :user-id="item.peerUserId" :nickname="item.peerNickname" :avatar="item.peerAvatar" :size="44" />
            <text v-if="item.unreadCount" class="unread-badge">{{ item.unreadCount > 99 ? '99+' : item.unreadCount }}</text>
          </view>
          <view class="message-copy"><text class="message-name">{{ item.peerNickname }}</text><text class="message-preview" :class="{ 'is-unread': item.unreadCount }">{{ item.lastContent || '还没有消息' }}</text></view>
          <view class="message-meta"><text v-if="item.lastAt">{{ displayTime(item.lastAt) }}</text><text :class="{ 'status-attention': item.awaitingMyReply }">{{ statusLabel(item) }}</text></view>
        </button>
        <button v-if="conversations.length < conversationTotal && !loadError" class="ul-secondary" :disabled="loading" @click="loadDirect(true)">加载更多私聊</button>
      </template>
      <TreeholeFeed v-if="tab === 'treehole'" ref="treehole" />
      <template v-if="tab === 'notices'">
        <view v-if="!notices.length && !loading && !loadError" class="ul-panel ul-state"><text class="ul-state-title">暂无通知</text></view>
        <view v-for="notice in notices" :key="notice.id" class="message-card notice-card">
          <text class="ul-avatar" aria-hidden="true">!</text>
          <view class="message-copy"><text class="message-name">{{ notice.title }}</text><text class="message-preview">{{ notice.message }}</text></view>
          <button v-if="notice.state === 'pending'" class="ul-secondary" :disabled="reading" @click="markRead(notice.id)">标为已读</button>
        </view>
      </template>
      <text v-if="loading && tab !== 'treehole'" class="messages-loading" role="status">正在加载消息…</text>
      <CoreProductNav active="messages" :student="student" />
    </template>
    <view v-else-if="loadError" class="ul-panel ul-state"><text class="ul-state-title">暂时无法打开消息</text><button class="ul-secondary" @click="show">重试</button></view>
  </view>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { onHide, onLoad, onShow } from '@dcloudio/uni-app'
import CoreProductNav from '@/components/CoreProductNav.vue'
import TreeholeFeed from '@/components/TreeholeFeed.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import { listConversations, type ConversationItem } from '@/api/chat'
import { listNotices, readNotice, type ActivityNotice } from '@/api/activity'
import { useChatStore } from '@/stores/chat'
import { isActivityTask, isRelevantNotice } from '../activity/notice-routing'
import { ensureCampus } from '../buddy/guard'

const tabs = [{ key: 'direct', label: '私聊' }, { key: 'treehole', label: '树洞' }, { key: 'notices', label: '通知' }] as const
type Tab = typeof tabs[number]['key']
const chat = useChatStore()
const tab = ref<Tab>('direct')
const ready = ref(false)
const student = ref(false)
const loading = ref(false)
const loadError = ref(false)
const reading = ref(false)
const conversations = ref<ConversationItem[]>([])
const conversationTotal = ref(0)
const notices = ref<ActivityNotice[]>([])
const treehole = ref<InstanceType<typeof TreeholeFeed> | null>(null)
let conversationPage = 0
let revision = 0
let visible = false

function open(url: string) { uni.navigateTo({ url }) }
function statusLabel(item: ConversationItem) {
  if (item.blockedByMe) return '已拉黑对方'
  if (item.blockedByPeer) return '被对方拉黑'
  if (item.awaitingMyReply) return '待你确认'
  if (item.state === 'pending') return '等待对方确认'
  if (item.state === 'rejected') return '对方已拒绝'
  return ''
}
function displayTime(value: string) { return value.replace('T', ' ').slice(5, 16) }

async function loadRequest(task: (current: () => boolean) => Promise<void>) {
  const requestRevision = ++revision
  const current = () => requestRevision === revision
  loading.value = true
  loadError.value = false
  try { await task(current) }
  catch (error) { if (current()) loadError.value = true; console.error(error) }
  finally { if (current()) loading.value = false }
}

function loadDirect(more = false) {
  return loadRequest(async current => {
    const next = more ? conversationPage + 1 : 1
    const result = await listConversations(next)
    if (!current()) return
    conversations.value = more ? [...conversations.value, ...result.items] : result.items
    conversationTotal.value = result.total
    conversationPage = next
  })
}

function loadNoticeList() {
  return loadRequest(async current => {
    const items = await listNotices()
    if (current()) notices.value = items.filter(item => !isActivityTask(item) && isRelevantNotice(item, student.value))
  })
}
function load() {
  if (tab.value === 'direct') return loadDirect()
  if (tab.value === 'treehole') return treehole.value?.reload()
  return loadNoticeList()
}
function selectTab(value: Tab) {
  if (tab.value === value) return
  tab.value = value
  loadError.value = false
  if (value !== 'treehole') void load()
}
async function markRead(id: string) {
  reading.value = true
  try {
    await readNotice(id)
    if (tab.value === 'notices') await loadNoticeList()
  } catch (error) { console.error(error) }
  finally { reading.value = false }
}
async function show() {
  try {
    const user = await ensureCampus()
    if (!user) return
    student.value = user.identity === 'student'
    ready.value = true
    visible = true
    await load()
  } catch (error) { loadError.value = true; console.error(error) }
}

// 收到新私聊或在聊天页读完返回时未读数会变化，据此刷新会话列表上的小红点。
watch(() => chat.unread, () => { if (visible && tab.value === 'direct' && !loading.value) void loadDirect() })

onLoad(options => {
  tab.value = tabs.find(item => item.key === options?.tab)?.key ?? 'direct'
  uni.setNavigationBarTitle({ title: '消息' })
})
onShow(show)
onHide(() => { visible = false })
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.page.ul-page.messages-page { max-width: 760px; min-height: calc(100vh - var(--window-top, 44px)); gap: 10px; }
.messages-heading { align-items: center; }
.message-actions { display: flex; gap: 6px; }
.message-actions button { min-height: 40px; padding: 0 12px; font-size: 12px; }
.message-tabs { display: flex; gap: 4px; margin: 4px 0; padding: 4px; border-radius: 13px; background: #e9eeea; }
.message-tabs button { display: flex; align-items: center; justify-content: center; gap: 4px; flex: 1; min-height: 42px; margin: 0; padding: 0 2px; border-radius: 9px; color: #4e6357; background: transparent; font-size: 13px; line-height: 1.3; }
.message-tabs button[aria-pressed="true"] { color: #205e48; background: #fff; font-weight: 700; }
.message-tabs button::after { border: 0; }
.message-card::after { display: none; }
.tab-dot { min-width: 16px; padding: 0 4px; border-radius: 9px; color: #fff; background: #a62d48; font-size: 10px; line-height: 16px; text-align: center; }
.message-card { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 10px; width: 100%; box-sizing: border-box; min-height: 66px; margin: 0; padding: 10px 13px; border: 1px solid #e2eae2; border-radius: 13px; background: #fff; color: #253c30; text-align: left; line-height: 1.45; }
.avatar-wrap { position: relative; display: flex; }
.unread-badge { position: absolute; z-index: 2; top: -4px; right: -6px; min-width: 16px; padding: 0 4px; border: 2px solid #fff; border-radius: 10px; color: #fff; background: #a62d48; font-size: 10px; line-height: 16px; text-align: center; }
.message-copy { min-width: 0; }
.message-name, .message-preview, .message-meta text { display: block; }
.message-name { font-size: 14px; font-weight: 700; overflow-wrap: anywhere; }
.message-preview { overflow: hidden; margin-top: 3px; color: #587064; font-size: 12px; text-overflow: ellipsis; white-space: nowrap; }
.message-preview.is-unread { color: #253c30; font-weight: 600; }
.notice-card .message-preview { white-space: normal; overflow-wrap: anywhere; }
.notice-card button { min-height: 38px; padding: 0 7px; font-size: 11px; }
.message-meta { color: #587064; font-size: 10px; text-align: right; }
.status-attention { color: #a62d48; font-weight: 700; }
.messages-loading { color: #587064; font-size: 12px; text-align: center; }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
