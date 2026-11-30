import { API_BASE_URL } from '@/config'
import { getToken, request, upload } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export interface BlockItem { id: string; userId: string; nickname: string; createdAt: string | null }
/** state：new 未发过 / pending 已发一条等对方确认 / accepted 已确认可互聊 / rejected 被拒绝 */
export type GateState = 'new' | 'pending' | 'accepted' | 'rejected'
export interface SendLimit { allowed: boolean; imageAllowed: boolean; state: GateState }
export interface ConversationItem {
  id: string; peerUserId: string; peerNickname: string; peerAvatar: string | null
  blockedByMe: boolean; blockedByPeer: boolean; state: GateState; awaitingMyReply: boolean
  lastContent: string | null; lastAt: string | null; unreadCount: number
}
export interface ConversationDetail {
  id: string; peerUserId: string; peerNickname: string; peerAvatar: string | null
  blockedByMe: boolean; blockedByPeer: boolean; sendLimit: SendLimit
}
export interface ChatMessage {
  id: string; conversationId: string; senderId: string; senderNickname: string
  content: string; imageUrl: string | null; createdAt: string
}
export interface MessagePage { items: ChatMessage[]; hasMore: boolean }
export interface SendResult { message: ChatMessage; sendLimit: SendLimit }
export interface Unread { total: number }

export function blockUser(peerUserId: string) {
  return request<BlockItem>({ url: '/chat/blocks', method: 'POST', data: { peerUserId } })
}
export function listBlocks(page: number) {
  return request<PageResult<BlockItem>>({ url: '/chat/blocks', data: { page, pageSize: 20 } })
}
export function unblockUser(userId: string) {
  return request<null>({ url: `/chat/blocks/${userId}`, method: 'DELETE' })
}
export function openConversation(peerUserId: string) {
  return request<ConversationDetail>({ url: '/chat/conversations', method: 'POST', data: { peerUserId } })
}
export function listConversations(page: number) {
  return request<PageResult<ConversationItem>>({ url: '/chat/conversations', data: { page, pageSize: 20 } })
}
export function getConversation(id: string) {
  return request<ConversationDetail>({ url: `/chat/conversations/${id}` })
}
export function listMessages(id: string, cursor: { beforeId?: string; afterId?: string }) {
  const data: Record<string, unknown> = { limit: 30 }
  if (cursor.beforeId) data.beforeId = cursor.beforeId
  if (cursor.afterId) data.afterId = cursor.afterId
  return request<MessagePage>({ url: `/chat/conversations/${id}/messages`, data })
}
export function sendMessage(id: string, payload: { content?: string; imageUrl?: string }, clientId?: string) {
  return request<SendResult>({ url: `/chat/conversations/${id}/messages`, method: 'POST', data: { ...payload, clientId } })
}
export function markConversationRead(id: string, messageId?: string) {
  return request<Unread>({
    url: `/chat/conversations/${id}/read`,
    method: 'POST',
    data: messageId ? { messageId } : {},
    showErrToast: false,
  })
}
export function fetchUnread() {
  return request<Unread>({ url: '/chat/unread', showErrToast: false })
}
export function uploadChatImage(filePath: string) {
  return upload<{ imageUrl: string }>('/chat/images', filePath)
}

export function chatSocketUrl(): string {
  const token = encodeURIComponent(getToken())
  const path = `/ws/chat?token=${token}`
  if (API_BASE_URL.startsWith('https://') || API_BASE_URL.startsWith('http://')) {
    return `${API_BASE_URL.replace(/^http/, 'ws')}${path}`
  }
  if (typeof location !== 'undefined' && location.host) {
    const protocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
    return `${protocol}//${location.host}${API_BASE_URL}${path}`
  }
  return ''
}

export function compareMessageId(left: string, right: string) {
  if (left.length !== right.length) return left.length - right.length
  if (left === right) return 0
  return left < right ? -1 : 1
}
