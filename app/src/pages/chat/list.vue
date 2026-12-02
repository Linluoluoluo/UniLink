<template>
  <view class="td-page messages-page">
    <template v-if="ready">
      <t-tabs :value="tab" :swipeable="false" :space-evenly="true" @change="onTabChange">
        <t-tab-panel value="direct" label="私聊" :badge-props="chat.unread ? { count: chat.unread, maxCount: 99 } : {}" />
        <t-tab-panel value="treehole" label="树洞" />
        <t-tab-panel value="notices" label="通知" />
      </t-tabs>

      <view v-if="loadError" class="td-block">
        <t-empty icon="error-circle" description="消息暂时没有加载出来" />
        <view class="td-actions"><t-button theme="primary" variant="outline" @click="load">重试</t-button></view>
      </view>

      <template v-if="tab === 'direct'">
        <t-empty v-if="!conversations.length && !loading && !loadError" icon="chat" description="还没有私聊。在同伴邀约、队伍里点同学头像，就能查看名片并发起私聊。" />
        <t-cell-group v-if="conversations.length" theme="card" class="conversation-group">
          <t-cell
            v-for="item in conversations"
            :key="item.id"
            :title="item.peerNickname"
            :description="item.lastContent || '还没有消息'"
            hover
            @click="open('/pages/chat/room?conversationId=' + item.id)"
          >
            <template #left-icon>
              <t-badge :count="item.unreadCount" :max-count="99" :offset="[4, 4]">
                <UserAvatar :user-id="item.peerUserId" :nickname="item.peerNickname" :avatar="item.peerAvatar" :size="44" />
              </t-badge>
            </template>
            <template #note>
              <view class="conversation-meta">
                <text v-if="item.lastAt">{{ displayTime(item.lastAt) }}</text>
                <text v-if="statusLabel(item)" :class="{ 'is-attention': item.awaitingMyReply }">{{ statusLabel(item) }}</text>
              </view>
            </template>
          </t-cell>
        </t-cell-group>
        <view v-if="conversations.length < conversationTotal && !loadError" class="td-actions">
          <t-button variant="outline" :loading="loading" @click="loadDirect(true)">加载更多私聊</t-button>
        </view>
        <t-cell-group theme="card" class="conversation-group">
          <t-cell title="黑名单" left-icon="user-blocked" arrow hover @click="open('/pages/chat/blocks')" />
        </t-cell-group>
      </template>

      <TreeholeFeed v-if="tab === 'treehole'" ref="treehole" />

      <template v-if="tab === 'notices'">
        <t-empty v-if="!notices.length && !loading && !loadError" icon="notification" description="暂无通知" />
        <t-cell-group v-if="notices.length" theme="card" class="conversation-group">
          <t-cell v-for="notice in notices" :key="notice.id" :title="notice.title" :description="notice.message" left-icon="notification" align="top">
            <template #note>
              <t-button v-if="notice.state === 'pending'" size="extra-small" variant="outline" :disabled="reading" @click="markRead(notice.id)">标为已读</t-button>
            </template>
          </t-cell>
        </t-cell-group>
      </template>

      <view v-if="loading && tab !== 'treehole'" class="td-loading"><t-loading theme="dots" text="正在加载" /></view>
      <CoreProductNav active="messages" :student="student" />
    </template>
    <view v-else-if="loadError" class="td-block">
      <t-empty icon="error-circle" description="暂时无法打开消息" />
      <view class="td-actions"><t-button theme="primary" @click="show">重试</t-button></view>
    </view>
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
function onTabChange(context: { value: string | number }) {
  const next = tabs.find(item => item.key === context.value)?.key
  if (next) selectTab(next)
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

<style scoped>
.messages-page { padding-bottom: 0; }
.conversation-group { display: block; margin-top: 12px; }
.conversation-meta { display: flex; flex-direction: column; align-items: flex-end; gap: 4px; color: var(--td-text-color-placeholder); font: var(--td-font-body-small); white-space: nowrap; }
.conversation-group :deep(.t-cell__description) { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.conversation-group :deep(.t-cell__title) { min-width: 0; }
.conversation-meta .is-attention { color: var(--td-error-color-6); font-weight: 600; }
</style>
