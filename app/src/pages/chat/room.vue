<template>
  <view class="page refined-page rf-chat ul-page room">
    <view v-if="detail" class="ul-panel header rf-conversation-head">
      <text class="rf-mark">{{ Array.from(detail.peerNickname)[0] || '聊' }}</text>
      <view class="rf-contact-name">
        <text class="name">{{ detail.peerNickname }}</text>
        <text class="ul-muted">{{ relation }}</text>
      </view>
      <button class="rf-link rf-settings" :aria-expanded="settingsOpen" @click="settingsOpen = !settingsOpen">会话资料</button>
    </view>
    <view v-if="detail && settingsOpen" class="ul-panel actions rf-compact-actions">
      <button v-if="!detail.friend && !detail.blockedByMe" class="ul-secondary" :disabled="busy" @click="addFriend">加好友</button>
      <button v-if="detail.friend" class="ul-secondary" :disabled="busy" @click="removeFriend">删除好友</button>
      <button v-if="detail.blockedByMe" class="ul-secondary" :disabled="busy" @click="unblock">移出黑名单</button>
      <button v-else class="ul-secondary ul-danger" :disabled="busy" @click="block">拉黑</button>
    </view>
    <ConsultationCard v-if="detail" :key="`${detail.id}-${detail.sendLimit.allowed}`" :conversation-id="detail.id" :activity-id="activityId" :me-id="meId" @updated="refresh" />
    <view v-if="detail && detail.topics.length" class="ul-panel ice">
      <text class="ul-section-title">破冰卡</text>
      <button v-for="topic in detail.topics" :key="topic" class="ul-chip" :disabled="(!canSend && !pendingKey) || sending" @click="sendTopic(topic)">{{ topic }}</button>
    </view>
    <scroll-view scroll-y class="thread" :scroll-into-view="anchor">
      <button v-if="hasMore" class="ul-secondary older" :disabled="loading" @click="loadOlder">更早的消息</button>
      <view v-if="!messages.length && !loading" class="empty">还没有消息</view>
      <view v-for="message in messages" :id="'msg-' + message.id" :key="message.id" class="bubble" :class="{ mine: message.senderId === meId }">
        <text class="who">{{ message.senderId === meId ? '我' : message.senderNickname }}</text>
        <text class="content">{{ message.content }}</text>
        <text class="ul-muted">{{ clock(message.createdAt) }}</text>
      </view>
    </scroll-view>
    <view class="composer">
      <text v-if="blockHint" class="limit">{{ blockHint }}</text>
      <text v-else-if="detail && !detail.sendLimit.allowed" class="limit">等待接受或回复，或咨询已拒绝；暂时不能发送</text>
      <view class="composer-row">
        <input v-model="draft" aria-label="消息内容" class="ul-input" :disabled="!canSend && !pendingKey" placeholder="说点什么" confirm-type="send" @confirm="sendDraft">
        <button class="ul-primary" :disabled="(!canSend && !pendingKey) || sending" @click="sendDraft">发送</button>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import ConsultationCard from '@/components/ConsultationCard.vue'
import { computed, nextTick, ref, watch } from 'vue'
import { onHide, onLoad, onShow, onUnload } from '@dcloudio/uni-app'
import {
  blockUser, chatSocketUrl, compareMessageId, deleteFriend, getConversation, listMessages, openConversation,
  requestFriend, sendMessage, unblockUser,
  type ChatMessage, type ConversationDetail, type SendLimit, type SendResult,
} from '@/api/chat'
import { ensureCampus } from '../buddy/guard'

interface ChatSocket {
  onOpen(callback: () => void): void
  onMessage(callback: (result: { data: string | ArrayBuffer }) => void): void
  onError(callback: () => void): void
  onClose(callback: () => void): void
  send(options: { data: string }): void
  close(options: Record<string, never>): void
}

const detail = ref<ConversationDetail | null>(null)
const messages = ref<ChatMessage[]>([])
const settingsOpen = ref(false)
const draft = ref('')
const meId = ref('')
const anchor = ref('')
const loading = ref(false)
const sending = ref(false)
const busy = ref(false)
const hasMore = ref(false)
const blockHint = computed(() => {
  if (!detail.value) return ''
  if (detail.value.blockedByMe) return '对方在你的黑名单中，无法发送消息'
  if (detail.value.blockedByPeer) return '你在对方的黑名单中，无法发送消息'
  return ''
})
const canSend = computed(() => Boolean(detail.value && detail.value.sendLimit.allowed && !blockHint.value))
const relation = computed(() => {
  if (!detail.value) return ''
  if (blockHint.value) return blockHint.value
  if (detail.value.friend) return '好友'
  return '咨询接受或回复后开放正常会话'
})

let peerId = ''
let conversationId = ''
let alive = false
let socketOpen = false
let socket: ChatSocket | null = null
let pendingText = ''
let pendingKey = '', pendingContent = ''
const activityId = ref('')
let pollTimer: ReturnType<typeof setInterval> | undefined
let tickTimer: ReturnType<typeof setInterval> | undefined

function clock(value: string) { return value.replace('T', ' ').slice(0, 16) }
function isSocket(value: unknown): value is ChatSocket {
  return typeof value === 'object' && value !== null && 'onOpen' in value && 'onMessage' in value
}
function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}

onLoad((options) => {
  peerId = String(options?.peerId ?? '')
  activityId.value = String(options?.activityId ?? '')
  conversationId = String(options?.conversationId ?? '')
})

function upsert(message: ChatMessage) {
  if (messages.value.some(item => item.id === message.id)) return
  messages.value = [...messages.value, message].sort((left, right) => compareMessageId(left.id, right.id))
  stick(message.id)
}
function apply(result: SendResult) {
  if (!detail.value) return
  upsert(result.message)
  detail.value = { ...detail.value, sendLimit: result.sendLimit, topics: result.topics }
}
function stick(id = messages.value[messages.value.length - 1]?.id) {
  if (!id) return
  anchor.value = ''
  nextTick(() => { anchor.value = `msg-${id}` })
}

async function refresh() {
  loading.value = true
  try {
    if (!conversationId && peerId) {
      detail.value = await openConversation(peerId)
      conversationId = detail.value.id
    } else if (conversationId) {
      detail.value = await getConversation(conversationId)
    }
    if (!detail.value) return
    if (!draft.value) {
      const saved: unknown = uni.getStorageSync(`unilink_draft_${meId.value}_${detail.value.id}`)
      if (isRecord(saved) && typeof saved.content === 'string') { draft.value = saved.content; pendingContent = saved.content; pendingKey = typeof saved.key === 'string' ? saved.key : '' }
    }
    const page = await listMessages(detail.value.id, {})
    messages.value = page.items
    hasMore.value = page.hasMore
    stick()
  } catch (error) {
    console.error(error)
  } finally {
    loading.value = false
  }
}

async function loadOlder() {
  const first = messages.value[0]
  if (!first || !detail.value) return
  loading.value = true
  try {
    const page = await listMessages(detail.value.id, { beforeId: first.id })
    page.items.forEach(item => {
      if (!messages.value.some(message => message.id === item.id)) messages.value.push(item)
    })
    messages.value.sort((left, right) => compareMessageId(left.id, right.id))
    hasMore.value = page.hasMore
  } catch (error) {
    console.error(error)
  } finally {
    loading.value = false
  }
}

async function sendDraft() {
  const content = draft.value.trim()
  if (!content || !detail.value || (!canSend.value && !pendingKey) || sending.value) return
  sending.value = true
  const current = detail.value.id
  try {
    if (!pendingKey || pendingContent !== content) { pendingKey = `ul_${Date.now()}_${Math.random().toString(36).slice(2)}`; pendingContent = content }
    uni.setStorageSync(`unilink_draft_${meId.value}_${current}`, { content, key: pendingKey })
    apply(await sendMessage(current, content, pendingKey))
    draft.value = ''; pendingKey = ''; pendingContent = ''
    uni.removeStorageSync(`unilink_draft_${meId.value}_${current}`)

  } catch (error) {
    console.error(error)
    detail.value = await getConversation(current)
  } finally {
    sending.value = false
  }
}

function sendTopic(topic: string) { draft.value = topic }
watch(draft, value => { if (conversationId) uni.setStorageSync(`unilink_draft_${meId.value}_${conversationId}`, { content: value, key: pendingKey }) })

async function addFriend() {
  if (!detail.value) return
  busy.value = true
  try {
    await requestFriend(detail.value.peerUserId)
    uni.showToast({ title: '已发送好友申请', icon: 'none' })
  } catch (error) { console.error(error) } finally { busy.value = false }
}
function removeFriend() {
  if (!detail.value) return
  const peer = detail.value.peerUserId
  uni.showModal({
    title: '删除好友',
    content: '删除后双方都不再是好友。',
    success: async (result) => {
      if (!result.confirm) return
      busy.value = true
      try { await deleteFriend(peer); await refresh() } catch (error) { console.error(error) } finally { busy.value = false }
    },
  })
}
function block() {
  if (!detail.value) return
  const peer = detail.value.peerUserId
  uni.showModal({
    title: '拉黑',
    content: '拉黑后双方都不能发消息，好友关系会自动解除。',
    success: async (result) => {
      if (!result.confirm) return
      busy.value = true
      try { await blockUser(peer); await refresh() } catch (error) { console.error(error) } finally { busy.value = false }
    },
  })
}
function unblock() {
  if (!detail.value) return
  const peer = detail.value.peerUserId
  const name = detail.value.peerNickname
  uni.showModal({
    title: '移出黑名单',
    content: `确定把${name}移出黑名单吗？移出后可以重新发消息，好友关系不会自动恢复。`,
    success: async (result) => {
      if (!result.confirm) return
      busy.value = true
      try {
        await unblockUser(peer)
        uni.showToast({ title: '已移出，好友关系不会自动恢复', icon: 'none' })
        await refresh()
      } catch (error) { console.error(error) } finally { busy.value = false }
    },
  })
}

function handlePacket(raw: string) {
  let packet: unknown
  try { packet = JSON.parse(raw) } catch (error) { console.error(error); return }
  if (!isRecord(packet)) return
  if (packet.type === 'message' && isRecord(packet.data) && typeof packet.data.id === 'string') {
    upsert(packet.data as unknown as ChatMessage)
    return
  }
  if (packet.type === 'ack' && isRecord(packet.data) && isRecord(packet.data.message)) {
    pendingText = ''
    apply(packet.data as unknown as SendResult)
    return
  }
  if (packet.type === 'error') {
    if (pendingText && !draft.value) draft.value = pendingText
    pendingText = ''
    if (isRecord(packet.data) && typeof packet.data.retryAfterSeconds === 'number' && detail.value) {
      detail.value = { ...detail.value, sendLimit: packet.data as unknown as SendLimit }
    }
    uni.showToast({ title: typeof packet.msg === 'string' ? packet.msg : '发送失败', icon: 'none' })
  }
}

function startPoll() {
  if (pollTimer || !alive) return
  pollTimer = setInterval(async () => {
    if (!alive || socketOpen || !detail.value) return
    const last = messages.value[messages.value.length - 1]
    try {
      const page = await listMessages(detail.value.id, last ? { afterId: last.id } : {})
      page.items.forEach(upsert)
    } catch (error) { console.error(error) }
  }, 3000)
}
function stopPoll() { if (pollTimer) clearInterval(pollTimer); pollTimer = undefined }
function connect() {
  const url = chatSocketUrl()
  if (!url) { startPoll(); return }
  try {
    const task = uni.connectSocket({ url, complete: () => undefined })
    if (!isSocket(task)) { startPoll(); return }
    socket = task
    task.onOpen(() => { socketOpen = true; stopPoll() })
    task.onMessage((event) => { if (typeof event.data === 'string') handlePacket(event.data) })
    task.onError(() => { socketOpen = false; startPoll() })
    task.onClose(() => { socketOpen = false; if (alive) startPoll() })
  } catch (error) {
    console.error(error)
    startPoll()
  }
}
function startTick() {
  stopTick()
  tickTimer = setInterval(async () => {
    const current = detail.value
    if (!current || current.sendLimit.allowed || blockHint.value) return
    try { detail.value = await getConversation(current.id) } catch (error) { console.error(error) }
  }, 5000)
}

function stopTick() { if (tickTimer) clearInterval(tickTimer); tickTimer = undefined }
function teardown() {
  alive = false
  socketOpen = false
  stopPoll()
  stopTick()
  socket?.close({})
  socket = null
}

onShow(async () => {
  const user = await ensureCampus()
  if (!user) return
  meId.value = String(user.id)
  alive = true
  await refresh()
  connect()
  startTick()
})
onHide(teardown)
onUnload(teardown)
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.header, .composer-row, .actions { display: flex; align-items: center; gap: 10px; }
.header { justify-content: space-between; }
.name { display: block; font-size: 20px; font-weight: 750; }
.actions { flex-wrap: wrap; justify-content: flex-end; }
.actions button, .composer-row .ul-primary { min-height: 38px; padding: 0 14px; font-size: 12px; }
.ice { display: flex; flex-direction: column; align-items: flex-start; gap: 8px; }
.ice .ul-chip { height: auto; min-height: 38px; white-space: normal; text-align: left; }
.thread { height: 480px; padding: 16px; box-sizing: border-box; background: #fff; border: 1px solid var(--ul-border, #e1e7e2); border-radius: 22px; box-shadow: 0 10px 32px rgba(35, 68, 54, .05); }
.older { margin: 0 auto 12px; min-height: 36px; }
.empty { padding: 28px 0; text-align: center; color: var(--ul-text-soft, #627168); }
.bubble { display: flex; flex-direction: column; width: fit-content; max-width: 78%; margin: 10px 0; padding: 12px 14px; border-radius: 16px 16px 16px 5px; color: #34463d; background: var(--ul-surface-soft, #f0f4f0); }
.bubble.mine { margin-left: auto; border-radius: 16px 16px 5px; color: #1e5140; background: var(--ul-primary-soft, #dcefe4); }
.who { font-size: 11px; color: #6e7f76; }
.content { white-space: pre-wrap; overflow-wrap: anywhere; }
.limit { display: block; margin-bottom: 8px; color: #9b6d16; font-size: 12px; }
.composer-row .ul-input { flex: 1; }
.composer { position: sticky; bottom: 0; padding: 10px 0 8px; background: var(--ul-bg, #f7f8f3); }
@media (max-width: 600px) { .header { flex-direction: column; align-items: stretch; } .thread { height: 420px; } }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
