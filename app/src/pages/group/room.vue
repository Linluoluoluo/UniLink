<template>
  <view class="page refined-page rf-chat ul-page room">
    <view v-if="group" class="ul-panel header rf-conversation-head">
      <text class="rf-mark">{{ Array.from(group.name)[0] || '聊' }}</text>
      <view class="rf-contact-name">
        <text class="name">{{ group.name }}</text>
        <view class="owner-line"><text>{{ ownerName }}</text><text class="ul-tag">群主</text></view>
        <text class="ul-muted">{{ group.memberCount }}/{{ group.memberLimit }} 人 · {{ group.status === 'dormant' ? '休眠中，发言后回到列表' : '活跃' }}</text>
      </view>
      <button class="rf-link rf-settings" :aria-expanded="settingsOpen" @click="settingsOpen = !settingsOpen">群设置</button>
    </view>
    <view v-if="group && settingsOpen" class="ul-panel actions rf-compact-actions">
      <button class="ul-secondary" @click="toggleMute">{{ muted ? '恢复群消息提醒' : '静音普通群消息' }}</button>
      <button v-if="group.owner" class="ul-secondary ul-danger" :disabled="busy" @click="disband">解散</button>
      <button v-else class="ul-secondary" :disabled="busy" @click="leave">退出</button>
    </view>
    <scroll-view scroll-y class="thread" :scroll-into-view="anchor">
      <view v-if="!messages.length && !loading" class="empty">还没有消息</view>
      <view v-for="message in messages" :id="'msg-' + message.id" :key="message.id" class="bubble" :class="{ mine: message.senderId === meId }">
        <view class="who-row">
          <text class="who">{{ message.senderId === meId ? '我' : message.senderNickname }}</text>
          <text v-if="group && message.senderId === group.ownerId" class="ul-tag">群主</text>
        </view>
        <text class="content">{{ message.content }}</text><text class="ul-muted">{{ message.createdAt.slice(11, 16) }}</text>
      </view>
    </scroll-view>
    <view class="composer">
      <view class="composer-row">
        <input v-model="draft" aria-label="消息内容" class="ul-input" placeholder="在群里说一句" confirm-type="send" @confirm="sendDraft">
        <button class="ul-primary" :disabled="sending" @click="sendDraft">发送</button>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { request } from '@/utils/request'
import { computed, nextTick, ref, watch } from 'vue'
import { onHide, onLoad, onShow, onUnload } from '@dcloudio/uni-app'
import {
  chatSocketUrl, compareMessageId, disbandGroup, getGroup, leaveGroup, listGroupMessages, sendGroupMessage,
  type GroupDetail, type GroupMessage,
} from '@/api/group'
import { ensureCampus } from '../buddy/guard'

interface ChatSocket {
  onOpen(callback: () => void): void
  onMessage(callback: (result: { data: string | ArrayBuffer }) => void): void
  onError(callback: () => void): void
  onClose(callback: () => void): void
  send(options: { data: string }): void
  close(options: Record<string, never>): void
}

const group = ref<GroupDetail | null>(null)
const messages = ref<GroupMessage[]>([])
const settingsOpen = ref(false)
const draft = ref('')
const meId = ref('')
const anchor = ref('')
const loading = ref(false)
const sending = ref(false)
const busy = ref(false), muted = ref(false)
async function toggleMute() { try { await request({ url: `/groups/${groupId}/mute`, method: 'PUT', data: { muted: !muted.value } }); muted.value = !muted.value } catch (e) { console.error(e) } }
const ownerName = computed(() => group.value?.members.find(member => member.owner)?.nickname ?? '')
let groupId = ''
let pendingKey = '', pendingContent = ''
watch(draft, content => { if (groupId) uni.setStorageSync(`unilink_group_draft_${meId.value}_${groupId}`, { content, key: pendingKey }) })
let alive = false
let socketOpen = false
let socket: ChatSocket | null = null
let pollTimer: ReturnType<typeof setInterval> | undefined

function isSocket(value: unknown): value is ChatSocket {
  return typeof value === 'object' && value !== null && 'onOpen' in value && 'onMessage' in value
}
function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}
onLoad((options) => { groupId = String(options?.id ?? '') })

function upsert(message: GroupMessage) {
  if (messages.value.some(item => item.id === message.id)) return
  messages.value = [...messages.value, message].sort((left, right) => compareMessageId(left.id, right.id))
  anchor.value = ''
  nextTick(() => { anchor.value = `msg-${message.id}` })
}

async function refresh() {
  if (!groupId) return
  loading.value = true
  try {
    group.value = await getGroup(groupId)
    if(!draft.value){const saved: unknown=uni.getStorageSync(`unilink_group_draft_${meId.value}_${groupId}`);if(isRecord(saved)&&typeof saved.content==='string'){draft.value=saved.content;pendingContent=saved.content;pendingKey=typeof saved.key==='string'?saved.key:''}}
    muted.value = await request<boolean>({ url: `/groups/${groupId}/mute` })
    const page = await listGroupMessages(groupId, {})
    messages.value = page.items
    const last = messages.value[messages.value.length - 1]
    if (last) anchor.value = `msg-${last.id}`
  } catch (error) { console.error(error) } finally { loading.value = false }
}

async function sendDraft() {
  const content = draft.value.trim()
  if (!content || !group.value || sending.value) return
  sending.value = true
  try {
    if(!pendingKey || pendingContent !== content){pendingKey=`group_${Date.now()}_${Math.random().toString(36).slice(2)}`;pendingContent=content}
    uni.setStorageSync(`unilink_group_draft_${meId.value}_${groupId}`,{ content, key: pendingKey })
    upsert(await sendGroupMessage(groupId,content,pendingKey))
    draft.value='';pendingKey='';pendingContent='';uni.removeStorageSync(`unilink_group_draft_${meId.value}_${groupId}`)

  } catch (error) { console.error(error) } finally { sending.value = false }
}

function leave() {
  uni.showModal({
    title: '退出群聊',
    content: '退出后不再收到这个群的消息。',
    success: async (result) => {
      if (!result.confirm || !group.value) return
      busy.value = true
      try { await leaveGroup(group.value.id); uni.navigateBack() } catch (error) { console.error(error) } finally { busy.value = false }
    },
  })
}
function disband() {
  uni.showModal({
    title: '解散群聊',
    content: '解散后成员都不能再发言。',
    success: async (result) => {
      if (!result.confirm || !group.value) return
      busy.value = true
      try { await disbandGroup(group.value.id); uni.navigateBack() } catch (error) { console.error(error) } finally { busy.value = false }
    },
  })
}

function handlePacket(raw: string) {
  let packet: unknown
  try { packet = JSON.parse(raw) } catch (error) { console.error(error); return }
  if (!isRecord(packet) || !isRecord(packet.data) || packet.data.groupId !== groupId) return
  if ((packet.type === 'group-message' || packet.type === 'group-ack') && typeof packet.data.id === 'string') {
    upsert(packet.data as unknown as GroupMessage)
    if (group.value?.status === 'dormant') group.value = { ...group.value, status: 'active' }
  }
}
function startPoll() {
  if (pollTimer || !alive) return
  pollTimer = setInterval(async () => {
    if (!alive || socketOpen || !groupId) return
    const last = messages.value[messages.value.length - 1]
    try {
      const page = await listGroupMessages(groupId, last ? { afterId: last.id } : {})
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
  } catch (error) { console.error(error); startPoll() }
}
function teardown() {
  alive = false
  socketOpen = false
  stopPoll()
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
})
onHide(teardown)
onUnload(teardown)
</script>

<style scoped src="../buddy/buddy-ui.css"></style>
<style scoped>
.header, .composer-row, .actions { display: flex; align-items: center; gap: 10px; }
.header { justify-content: space-between; }
.name { display: block; font-size: 20px; font-weight: 750; }
.owner-line, .who-row { display: flex; align-items: center; gap: 6px; }
.owner-line { margin-top: 6px; }
.actions button, .composer-row .ul-primary { min-height: 38px; padding: 0 14px; font-size: 12px; }
.thread { height: 480px; padding: 16px; box-sizing: border-box; background: #fff; border: 1px solid #e8ecf4; border-radius: 22px; }
.empty { padding: 28px 0; text-align: center; color: #8b97ad; }
.bubble { display: flex; flex-direction: column; width: fit-content; max-width: 78%; margin: 10px 0; padding: 12px 14px; border-radius: 16px; background: #f4f6fb; }
.bubble.mine { margin-left: auto; background: #e7ebff; }
.who { font-size: 11px; color: #7d8aa3; }
.content { white-space: pre-wrap; overflow-wrap: anywhere; }
.composer-row .ul-input { flex: 1; }
.composer { position: sticky; bottom: 0; padding-bottom: 8px; background: #f8f8f8; }
</style>

<style scoped src="../../components/refined-mobile.css"></style>
