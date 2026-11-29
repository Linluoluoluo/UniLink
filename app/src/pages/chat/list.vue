<template>
  <view class="page refined-page rf-chat ul-page messages-page">
    <view class="ul-page-header messages-heading">
      <text class="ul-title">消息</text>
      <view v-if="ready" class="message-actions">
        <button class="ul-secondary" @click="open('/pages/chat/friends')">好友与申请</button>
        <button v-if="tab === 'direct'" class="ul-primary" @click="open('/pages/chat/search')">找同学</button>
        <button v-if="tab === 'groups'" class="ul-primary" @click="open('/pages/group/create')">建群</button>
      </view>
    </view>
    <template v-if="ready">
      <view class="message-tabs rf-tabs" aria-label="消息分类">
        <button v-for="item in tabs" :key="item.key" :aria-pressed="tab === item.key" @click="selectTab(item.key)">{{ item.label }}</button>
      </view>
      <view v-if="loadError" class="ul-panel ul-state"><text class="ul-state-title">消息暂时没有加载出来</text><button class="ul-secondary" @click="load">重试</button></view>
      <template v-if="tab === 'direct'">
        <view v-if="!conversations.length && !loading && !loadError" class="ul-panel ul-state"><text class="ul-state-title">还没有私聊</text></view>
        <button v-for="item in conversations" :key="item.id" class="message-card" @click="open('/pages/chat/room?conversationId=' + item.id)">
          <text class="ul-avatar">{{ nameInitial(item.peerNickname) }}</text>
          <view class="message-copy"><text class="message-name">{{ item.peerNickname }}</text><text class="message-preview">{{ item.lastContent || '还没有消息' }}</text></view>
          <view class="message-meta"><text v-if="item.lastAt">{{ displayTime(item.lastAt) }}</text><text>{{ statusLabel(item) }}</text></view>
        </button>
        <button v-if="conversations.length < conversationTotal && !loadError" class="ul-secondary" :disabled="loading" @click="loadDirect(true)">加载更多私聊</button>
      </template>
      <template v-if="tab === 'groups'">
        <view v-if="!groups.length && !dormant.length && !loading && !loadError" class="ul-panel ul-state"><text class="ul-state-title">还没有群聊</text></view>
        <button v-for="item in groups" :key="item.id" class="message-card" @click="open('/pages/group/room?id=' + item.id)">
          <text class="ul-avatar group-avatar">{{ nameInitial(item.name) }}</text>
          <view class="message-copy"><text class="message-name">{{ item.name }}</text><text class="message-preview">{{ item.lastContent || '还没有消息' }}</text></view>
          <view class="message-meta"><text>{{ displayTime(item.lastActiveAt) }}</text><text>{{ item.memberCount }} 人</text></view>
        </button>
        <button v-if="groups.length < groupTotal && !loadError" class="ul-secondary" :disabled="loading" @click="loadGroups('active')">加载更多群聊</button>
        <button v-if="dormant.length" class="ul-secondary" :aria-expanded="!folded" @click="folded = !folded">{{ folded ? '展开' : '收起' }}休眠的群 · {{ dormantTotal }}</button>
        <template v-if="!folded">
          <button v-for="item in dormant" :key="item.id" class="message-card" @click="open('/pages/group/room?id=' + item.id)">
            <text class="ul-avatar group-avatar">{{ nameInitial(item.name) }}</text>
            <view class="message-copy"><text class="message-name">{{ item.name }}</text><text class="message-preview">休眠中</text></view>
          </button>
          <button v-if="dormant.length < dormantTotal && !loadError" class="ul-secondary" :disabled="loading" @click="loadGroups('dormant')">加载更多休眠群</button>
        </template>
      </template>
      <template v-if="tab === 'notices'">
        <view v-if="!notices.length && !loading && !loadError" class="ul-panel ul-state"><text class="ul-state-title">暂无通知</text></view>
        <view v-for="notice in notices" :key="notice.id" class="message-card notice-card">
          <text class="ul-avatar" aria-hidden="true">!</text>
          <view class="message-copy"><text class="message-name">{{ notice.title }}</text><text class="message-preview">{{ notice.message }}</text></view>
          <button v-if="notice.state === 'pending'" class="ul-secondary" :disabled="reading" @click="markRead(notice.id)">标为已读</button>
        </view>
      </template>
      <text v-if="loading" class="messages-loading" role="status">正在加载消息…</text>
      <CoreProductNav active="messages" :student="student" />
    </template>
    <view v-else-if="loadError" class="ul-panel ul-state"><text class="ul-state-title">暂时无法打开消息</text><button class="ul-secondary" @click="show">重试</button></view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import CoreProductNav from '@/components/CoreProductNav.vue'
import { listConversations, type ConversationItem } from '@/api/chat'
import { listGroups, type GroupItem } from '@/api/group'
import { listNotices, readNotice, type ActivityNotice } from '@/api/activity'
import { nameInitial } from '@/api/buddy'
import { isActivityTask, isRelevantNotice } from '../activity/notice-routing'
import { ensureCampus } from '../buddy/guard'

const tabs = [{ key: 'direct', label: '私聊' }, { key: 'groups', label: '群聊' }, { key: 'notices', label: '通知' }] as const
type Tab = typeof tabs[number]['key']
type GroupStatus = 'active' | 'dormant'
const tab = ref<Tab>('direct')
const ready = ref(false)
const student = ref(false)
const loading = ref(false)
const loadError = ref(false)
const reading = ref(false)
const folded = ref(true)
const conversations = ref<ConversationItem[]>([])
const conversationTotal = ref(0)
const groups = ref<GroupItem[]>([])
const groupTotal = ref(0)
const dormant = ref<GroupItem[]>([])
const dormantTotal = ref(0)
const notices = ref<ActivityNotice[]>([])
let conversationPage = 0
let groupPage = 0
let dormantPage = 0
let revision = 0

function open(url: string) { uni.navigateTo({ url }) }
function statusLabel(item: ConversationItem) {
  if (item.blockedByMe) return '已拉黑对方'
  if (item.blockedByPeer) return '被对方拉黑'
  return item.friend ? '好友' : '非好友'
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

function loadGroups(more?: GroupStatus) {
  return loadRequest(async current => {
    if (more === 'active') {
      const result = await listGroups('active', groupPage + 1)
      if (!current()) return
      groups.value = [...groups.value, ...result.items]
      groupTotal.value = result.total
      groupPage++
      return
    }
    if (more === 'dormant') {
      const result = await listGroups('dormant', dormantPage + 1)
      if (!current()) return
      dormant.value = [...dormant.value, ...result.items]
      dormantTotal.value = result.total
      dormantPage++
      return
    }
    const [active, sleeping] = await Promise.all([listGroups('active', 1), listGroups('dormant', 1)])
    if (!current()) return
    groups.value = active.items
    groupTotal.value = active.total
    dormant.value = sleeping.items
    dormantTotal.value = sleeping.total
    groupPage = dormantPage = 1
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
  if (tab.value === 'groups') return loadGroups()
  return loadNoticeList()
}
function selectTab(value: Tab) {
  if (tab.value === value) return
  tab.value = value
  void load()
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
    await load()
  } catch (error) { loadError.value = true; console.error(error) }
}

onLoad(options => {
  tab.value = tabs.find(item => item.key === options?.tab)?.key ?? 'direct'
  uni.setNavigationBarTitle({ title: '消息' })
})
onShow(show)
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.page.ul-page.messages-page { max-width: 760px; min-height: calc(100vh - var(--window-top, 44px)); gap: 10px; }
.messages-heading { align-items: center; }
.message-actions { display: flex; gap: 6px; }
.message-actions button { min-height: 40px; padding: 0 10px; font-size: 12px; }
.message-tabs { display: flex; gap: 4px; margin: 4px 0; padding: 4px; border-radius: 13px; background: #e9eeea; }
.message-tabs button { display: flex; align-items: center; justify-content: center; flex: 1; min-height: 42px; margin: 0; padding: 0 2px; border-radius: 9px; color: #4e6357; background: transparent; font-size: 13px; line-height: 1.3; }
.message-tabs button[aria-pressed="true"] { color: #205e48; background: #fff; font-weight: 700; }
.message-tabs button::after, .message-card::after { border: 0; }
.message-card { display: grid; grid-template-columns: auto minmax(0, 1fr) auto; align-items: center; gap: 10px; width: 100%; min-height: 66px; margin: 0; padding: 10px 13px; border: 1px solid #e2eae2; border-radius: 13px; background: #fff; color: #253c30; text-align: left; line-height: 1.45; }
.message-copy { min-width: 0; }
.message-name, .message-preview, .message-meta text { display: block; }
.message-name { font-size: 14px; font-weight: 700; overflow-wrap: anywhere; }
.message-preview { overflow: hidden; margin-top: 3px; color: #587064; font-size: 12px; text-overflow: ellipsis; white-space: nowrap; }
.notice-card .message-preview { white-space: normal; overflow-wrap: anywhere; }
.notice-card button { min-height: 38px; padding: 0 7px; font-size: 11px; }
.message-meta { color: #587064; font-size: 10px; text-align: right; }
.group-avatar { background: #fff0d6; color: #775420; }
.messages-loading { color: #587064; font-size: 12px; text-align: center; }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
