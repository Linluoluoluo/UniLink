<template>
  <view class="page refined-page rf-chat ul-page room">
    <view v-if="detail" class="ul-panel header rf-conversation-head">
      <UserAvatar :user-id="detail.peerUserId" :nickname="detail.peerNickname" :avatar="detail.peerAvatar" :size="44" />
      <view class="rf-contact-name">
        <text class="name">{{ detail.peerNickname }}</text>
        <text class="ul-muted">{{ relation }}</text>
      </view>
      <t-button class="rf-settings" size="small" variant="text" :theme="detail.blockedByMe ? 'primary' : 'danger'" :disabled="busy" @click="toggleBlock">{{ detail.blockedByMe ? '取消拉黑' : '拉黑' }}</t-button>
    </view>
    <ConsultationCard v-if="detail" :key="`${detail.id}-${detail.sendLimit.state}`" :conversation-id="detail.id" :activity-id="activityId" :me-id="meId" @updated="refresh" />
    <scroll-view scroll-y class="thread" :scroll-into-view="anchor">
      <view v-if="hasMore" class="older"><t-button size="small" variant="text" :loading="loading" @click="loadOlder">更早的消息</t-button></view>
      <t-empty v-if="!messages.length && !loading" icon="chat" description="还没有消息，先打个招呼吧" />
      <view v-for="message in messages" :id="'msg-' + message.id" :key="message.id" class="bubble-row" :class="{ mine: message.senderId === meId }">
        <UserAvatar v-if="message.senderId !== meId && detail" :user-id="detail.peerUserId" :nickname="detail.peerNickname" :avatar="detail.peerAvatar" :size="32" />
        <view class="bubble" :class="{ mine: message.senderId === meId, 'is-image': message.imageUrl }">
          <image v-if="message.imageUrl" class="bubble-image" :src="imageSrc(message.imageUrl)" mode="widthFix" @click="preview(message.imageUrl)" />
          <text v-else class="content">{{ message.content }}</text>
          <text class="ul-muted stamp">{{ clock(message.createdAt) }}</text>
        </view>
      </view>
    </scroll-view>
    <view class="composer">
      <text v-if="hint" class="limit">{{ hint }}</text>
      <view class="composer-row">
        <t-button class="image-btn" shape="circle" variant="outline" icon="image" aria-label="发送图片" :disabled="!canSendImage || sending" @click="sendImage" />
        <input v-model="draft" aria-label="消息内容" class="ul-input" :disabled="!canSend" :placeholder="canSend ? '说点什么' : '暂时不能发送'" confirm-type="send" @confirm="sendDraft">
        <t-button theme="primary" size="small" :disabled="!canSend || sending || !draft.trim()" :loading="sending" @click="sendDraft">发送</t-button>
      </view>
    </view>
    <MessageBanner />
    <UserCardPopup />
  </view>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { onHide, onLoad, onShow, onUnload } from '@dcloudio/uni-app'
import ConsultationCard from '@/components/ConsultationCard.vue'
import MessageBanner from '@/components/MessageBanner.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import UserCardPopup from '@/components/UserCardPopup.vue'
import {
  blockUser, compareMessageId, getConversation, listMessages, markConversationRead, openConversation,
  sendMessage, unblockUser, uploadChatImage,
  type ChatMessage, type ConversationDetail, type SendResult,
} from '@/api/chat'
import { useChatStore } from '@/stores/chat'
import { chooseChatImage } from '@/utils/image'
import { resolveApiUrl } from '@/utils/request'
import { ensureCampus } from '../buddy/guard'

const POLL_MS = 3000

const chat = useChatStore()
const detail = ref<ConversationDetail | null>(null)
const messages = ref<ChatMessage[]>([])
const draft = ref('')
const meId = ref('')
const anchor = ref('')
const loading = ref(false)
const sending = ref(false)
const busy = ref(false)
const hasMore = ref(false)
const activityId = ref('')

const blockHint = computed(() => {
  if (!detail.value) return ''
  if (detail.value.blockedByMe) return '你已拉黑对方，取消拉黑后才能继续私聊'
  if (detail.value.blockedByPeer) return '你在对方的黑名单中，无法发送消息'
  return ''
})
const canSend = computed(() => Boolean(detail.value && detail.value.sendLimit.allowed && !blockHint.value))
const canSendImage = computed(() => Boolean(canSend.value && detail.value?.sendLimit.imageAllowed))
const relation = computed(() => {
  const current = detail.value
  if (!current) return ''
  if (blockHint.value) return blockHint.value
  const state = current.sendLimit.state
  if (state === 'accepted') return '可以正常私聊'
  if (state === 'rejected') return '对方已拒绝私聊'
  if (state === 'pending') return current.sendLimit.allowed ? '对方发来私聊，回复即视为接受' : '已发送，等待对方确认'
  return '陌生人可以先发一条文字，对方确认后才能继续聊'
})
const hint = computed(() => {
  const current = detail.value
  if (!current) return ''
  if (blockHint.value) return blockHint.value
  if (!current.sendLimit.allowed) return current.sendLimit.state === 'rejected' ? '对方已拒绝私聊，不能继续发送' : '等待对方确认后才能继续发送'
  if (!current.sendLimit.imageAllowed) return '陌生人仅能发文字，对方确认后可以发图片'
  return ''
})

let peerId = ''
let conversationId = ''
let alive = false
let pendingKey = ''
let pendingContent = ''
let pollTimer: ReturnType<typeof setInterval> | undefined
let unsubscribe: (() => void) | undefined

function clock(value: string) { return value.replace('T', ' ').slice(0, 16) }
function imageSrc(path: string) { return resolveApiUrl(path) }
function draftKey(id: string) { return `unilink_draft_${meId.value}_${id}` }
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
  detail.value = { ...detail.value, sendLimit: result.sendLimit }
}
function stick(id = messages.value[messages.value.length - 1]?.id) {
  if (!id) return
  anchor.value = ''
  nextTick(() => { anchor.value = `msg-${id}` })
}

async function markRead() {
  const current = detail.value
  const last = messages.value[messages.value.length - 1]
  if (!current || !last || !alive) return
  try {
    const result = await markConversationRead(current.id, last.id)
    chat.unread = Number(result.total) || 0
  } catch (error) { console.error(error) }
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
    chat.setActiveConversation(detail.value.id)
    if (!draft.value) {
      const saved: unknown = uni.getStorageSync(draftKey(detail.value.id))
      if (isRecord(saved) && typeof saved.content === 'string') {
        draft.value = saved.content
        pendingContent = saved.content
        pendingKey = typeof saved.key === 'string' ? saved.key : ''
      }
    }
    const page = await listMessages(detail.value.id, {})
    messages.value = page.items
    hasMore.value = page.hasMore
    stick()
    await markRead()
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
    const known = new Set(messages.value.map(message => message.id))
    messages.value = [...messages.value, ...page.items.filter(item => !known.has(item.id))]
      .sort((left, right) => compareMessageId(left.id, right.id))
    hasMore.value = page.hasMore
  } catch (error) {
    console.error(error)
  } finally {
    loading.value = false
  }
}

async function sendDraft() {
  const content = draft.value.trim()
  const current = detail.value
  if (!content || !current || !canSend.value || sending.value) return
  sending.value = true
  try {
    if (!pendingKey || pendingContent !== content) {
      pendingKey = `ul_${Date.now()}_${Math.random().toString(36).slice(2)}`
      pendingContent = content
    }
    uni.setStorageSync(draftKey(current.id), { content, key: pendingKey })
    apply(await sendMessage(current.id, { content }, pendingKey))
    draft.value = ''
    pendingKey = ''
    pendingContent = ''
    uni.removeStorageSync(draftKey(current.id))
  } catch (error) {
    console.error(error)
    detail.value = await getConversation(current.id)
  } finally {
    sending.value = false
  }
}

async function sendImage() {
  const current = detail.value
  if (!current || !canSendImage.value || sending.value) return
  let path = ''
  try { path = await chooseChatImage() } catch (error) { console.error(error); return }
  sending.value = true
  uni.showLoading({ title: '发送中…', mask: true })
  try {
    const { imageUrl } = await uploadChatImage(path)
    apply(await sendMessage(current.id, { imageUrl }))
  } catch (error) {
    console.error(error)
  } finally {
    uni.hideLoading()
    sending.value = false
  }
}

function preview(path: string) {
  const urls = messages.value.filter(message => message.imageUrl).map(message => imageSrc(message.imageUrl ?? ''))
  uni.previewImage({ urls, current: imageSrc(path) })
}

function toggleBlock() {
  const current = detail.value
  if (!current) return
  if (current.blockedByMe) {
    void applyBlock(current.peerUserId, false)
    return
  }
  uni.showModal({
    title: '拉黑',
    content: '拉黑后双方都不能再发私聊，可随时取消。',
    success: (result) => { if (result.confirm) void applyBlock(current.peerUserId, true) },
  })
}
async function applyBlock(peer: string, block: boolean) {
  busy.value = true
  try {
    if (block) await blockUser(peer)
    else await unblockUser(peer)
    await refresh()
  } catch (error) { console.error(error) } finally { busy.value = false }
}

watch(draft, value => {
  if (conversationId) uni.setStorageSync(draftKey(conversationId), { content: value, key: pendingKey })
})

function startPoll() {
  stopPoll()
  pollTimer = setInterval(async () => {
    const current = detail.value
    if (!alive || !current) return
    try {
      if (!chat.connected) {
        const last = messages.value[messages.value.length - 1]
        const page = await listMessages(current.id, last ? { afterId: last.id } : {})
        if (page.items.length) {
          page.items.forEach(upsert)
          await markRead()
        }
      }
      // 等待对方确认期间，定时刷新会话状态，确认后立即放开输入框与图片按钮。
      if (!current.sendLimit.allowed || !current.sendLimit.imageAllowed) {
        detail.value = await getConversation(current.id)
      }
    } catch (error) { console.error(error) }
  }, POLL_MS)
}
function stopPoll() { if (pollTimer) clearInterval(pollTimer); pollTimer = undefined }

function teardown() {
  alive = false
  stopPoll()
  unsubscribe?.()
  unsubscribe = undefined
  chat.setActiveConversation('')
}

onShow(async () => {
  const user = await ensureCampus()
  if (!user) return
  meId.value = String(user.id)
  alive = true
  unsubscribe?.()
  unsubscribe = chat.subscribe({
    message: (message) => {
      if (!detail.value || message.conversationId !== detail.value.id) return
      upsert(message)
      if (message.senderId !== meId.value) void markRead()
    },
  })
  await refresh()
  startPoll()
})
onHide(teardown)
onUnload(teardown)
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.header, .composer-row { display: flex; align-items: center; gap: 10px; }
.header { justify-content: space-between; }
.rf-contact-name { flex: 1; min-width: 0; }
.name { display: block; font-size: 18px; font-weight: 750; overflow-wrap: anywhere; }
.rf-settings { flex: none; min-height: 36px; padding: 0 10px; font-size: 12px; }
.thread { height: 480px; padding: 16px; box-sizing: border-box; background: #fff; border: 1px solid var(--ul-border, #e1e7e2); border-radius: 22px; box-shadow: 0 10px 32px rgba(35, 68, 54, .05); }
.older { margin: 0 auto 12px; min-height: 36px; }
.empty { padding: 28px 0; text-align: center; color: var(--ul-text-soft, #627168); }
.bubble-row { display: flex; align-items: flex-end; gap: 8px; margin: 10px 0; }
.bubble-row.mine { justify-content: flex-end; }
.bubble { display: flex; flex-direction: column; width: fit-content; max-width: 76%; padding: 10px 13px; border-radius: 16px 16px 16px 5px; color: #34463d; background: var(--ul-surface-soft, #f0f4f0); }
.bubble.mine { border-radius: 16px 16px 5px; color: #1e5140; background: var(--ul-primary-soft, #dcefe4); }
.bubble.is-image { padding: 5px; }
.bubble-image { display: block; width: 180px; max-width: 100%; border-radius: 12px; }
.content { white-space: pre-wrap; overflow-wrap: anywhere; }
.stamp { margin-top: 4px; font-size: 10px; }
.bubble.is-image .stamp { padding: 0 6px 2px; }
.limit { display: block; margin-bottom: 8px; color: #9b6d16; font-size: 12px; }
.composer-row .ul-input { flex: 1; }
.composer-row .ul-primary, .image-btn { flex: none; min-height: 40px; padding: 0 14px; font-size: 12px; }
.composer { position: sticky; bottom: 0; padding: 10px 0 8px; background: var(--ul-bg, #f7f8f3); }
@media (max-width: 600px) { .thread { height: 420px; } }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
<style scoped>
/* TDesign：气泡与输入栏使用 TDesign 令牌，我方气泡为品牌色 */
.refined-page.rf-chat .thread { background: var(--td-bg-color-page); border-radius: 0; }
.refined-page.rf-chat .bubble { border: 0; border-radius: var(--td-radius-large); background: var(--td-bg-color-container); color: var(--td-text-color-primary); }
.refined-page.rf-chat .bubble.mine { background: var(--td-brand-color); color: var(--td-text-color-anti); }
.refined-page.rf-chat .bubble.mine .stamp { color: rgba(255, 255, 255, .7); }
.refined-page.rf-chat .composer { background: var(--td-bg-color-container); border-top: 1px solid var(--td-component-stroke); }
.refined-page.rf-chat .composer-row .ul-input { border-radius: var(--td-radius-round); }
.older { display: flex; justify-content: center; }
</style>
