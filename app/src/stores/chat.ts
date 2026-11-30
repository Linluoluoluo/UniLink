import { defineStore } from 'pinia'
import { ref } from 'vue'
import { chatSocketUrl, fetchUnread, type ChatMessage, type SendResult } from '@/api/chat'
import { getToken } from '@/utils/request'

interface ChatSocket {
  onOpen(callback: () => void): void
  onMessage(callback: (result: { data: string | ArrayBuffer }) => void): void
  onError(callback: () => void): void
  onClose(callback: () => void): void
  send(options: { data: string }): void
  close(options: Record<string, never>): void
}

export interface ChatBanner { conversationId: string; nickname: string; preview: string }
export interface SocketError { code: number; msg: string }
type Listener = {
  message?: (message: ChatMessage) => void
  ack?: (result: SendResult) => void
  error?: (error: SocketError) => void
}

const RECONNECT_MS = 5000
const POLL_MS = 15000
const BANNER_MS = 4000

function isSocket(value: unknown): value is ChatSocket {
  return typeof value === 'object' && value !== null && 'onOpen' in value && 'onMessage' in value
}
function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}
function isMessage(value: unknown): value is ChatMessage {
  return isRecord(value) && typeof value.id === 'string' && typeof value.conversationId === 'string'
    && typeof value.senderId === 'string'
}

/**
 * 全局私聊连接：整个 App 只维持一条 WebSocket，负责未读红点、顶部横幅，并把消息分发给正在打开的聊天页。
 * 断线时退化为定时拉取未读数，再定时重连。
 */
export const useChatStore = defineStore('chat', () => {
  const unread = ref(0)
  const banner = ref<ChatBanner | null>(null)
  const cardUserId = ref('')
  const connected = ref(false)
  let meId = ''
  let activeConversationId = ''
  let socket: ChatSocket | null = null
  let reconnectTimer: ReturnType<typeof setTimeout> | undefined
  let pollTimer: ReturnType<typeof setInterval> | undefined
  let bannerTimer: ReturnType<typeof setTimeout> | undefined
  let bannerHosts = 0
  const listeners = new Set<Listener>()

  async function refreshUnread() {
    if (!getToken()) return
    try { unread.value = Number((await fetchUnread()).total) || 0 } catch (error) { console.error(error) }
  }

  function showBanner(message: ChatMessage) {
    const preview = message.imageUrl ? '[图片]' : message.content
    if (bannerHosts === 0) {
      uni.showToast({ title: `${message.senderNickname}：${preview}`.slice(0, 40), icon: 'none' })
      return
    }
    banner.value = { conversationId: message.conversationId, nickname: message.senderNickname, preview }
    if (bannerTimer) clearTimeout(bannerTimer)
    bannerTimer = setTimeout(() => { banner.value = null }, BANNER_MS)
  }

  function handlePacket(raw: string) {
    let packet: unknown
    try { packet = JSON.parse(raw) } catch (error) { console.error(error); return }
    if (!isRecord(packet)) return
    if (packet.type === 'unread' && isRecord(packet.data) && packet.data.total !== undefined) {
      unread.value = Number(packet.data.total) || 0
      return
    }
    if (packet.type === 'message' && isMessage(packet.data)) {
      const message = packet.data
      listeners.forEach(listener => listener.message?.(message))
      if (message.senderId !== meId && message.conversationId !== activeConversationId) showBanner(message)
      return
    }
    if (packet.type === 'ack' && isRecord(packet.data) && isMessage(packet.data.message)) {
      const result = packet.data as unknown as SendResult
      listeners.forEach(listener => listener.ack?.(result))
      return
    }
    if (packet.type === 'error') {
      const error = { code: typeof packet.code === 'number' ? packet.code : 0, msg: typeof packet.msg === 'string' ? packet.msg : '发送失败' }
      listeners.forEach(listener => listener.error?.(error))
    }
  }

  function startPoll() {
    if (pollTimer) return
    pollTimer = setInterval(refreshUnread, POLL_MS)
  }
  function stopPoll() {
    if (pollTimer) clearInterval(pollTimer)
    pollTimer = undefined
  }
  function scheduleReconnect() {
    if (reconnectTimer || !meId) return
    reconnectTimer = setTimeout(() => { reconnectTimer = undefined; open() }, RECONNECT_MS)
  }

  function open() {
    if (socket || !meId || !getToken()) return
    const url = chatSocketUrl()
    if (!url) { startPoll(); return }
    try {
      const task = uni.connectSocket({ url, complete: () => undefined })
      if (!isSocket(task)) { startPoll(); return }
      socket = task
      task.onOpen(() => { connected.value = true; stopPoll(); void refreshUnread() })
      task.onMessage(event => { if (typeof event.data === 'string') handlePacket(event.data) })
      task.onError(() => { connected.value = false })
      task.onClose(() => {
        connected.value = false
        socket = null
        startPoll()
        scheduleReconnect()
      })
    } catch (error) {
      console.error(error)
      socket = null
      startPoll()
      scheduleReconnect()
    }
  }

  /** 登录后调用；重复调用安全。 */
  function connect(userId: string) {
    if (meId !== userId) disconnect()
    meId = userId
    void refreshUnread()
    open()
  }

  function disconnect() {
    meId = ''
    if (reconnectTimer) clearTimeout(reconnectTimer)
    reconnectTimer = undefined
    stopPoll()
    socket?.close({})
    socket = null
    connected.value = false
    unread.value = 0
  }

  /** 通过 WebSocket 发送文字消息；未连接时返回 false，由调用方改走 HTTP。 */
  function sendText(conversationId: string, content: string, clientId: string): boolean {
    if (!socket || !connected.value) return false
    socket.send({ data: JSON.stringify({ type: 'send', conversationId, content, clientId }) })
    return true
  }

  function subscribe(listener: Listener) {
    listeners.add(listener)
    return () => { listeners.delete(listener) }
  }

  function setActiveConversation(id: string) { activeConversationId = id }
  function registerBannerHost() {
    bannerHosts++
    return () => { bannerHosts = Math.max(0, bannerHosts - 1) }
  }
  function dismissBanner() { banner.value = null }
  function openCard(userId: string) { cardUserId.value = userId }
  function closeCard() { cardUserId.value = '' }

  return {
    unread, banner, cardUserId, connected,
    connect, disconnect, refreshUnread, sendText, subscribe, setActiveConversation,
    registerBannerHost, dismissBanner, openCard, closeCard,
  }
})
