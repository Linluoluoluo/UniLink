import { API_BASE_URL } from '@/config'
import { getToken, request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export interface ChatUser { userId: string; nickname: string; college: string | null; academy: string | null; major: string | null }
export interface FriendRequest { id: string; userId: string; nickname: string; status: string; createdAt: string }
export interface FriendItem { userId: string; nickname: string; since: string }
export interface BlockItem { id: string; userId: string; nickname: string; createdAt: string | null }
export interface SendLimit { allowed: boolean; retryAfterSeconds: number; friend: boolean }
export interface ConversationItem {
  id: string; peerUserId: string; peerNickname: string; friend: boolean
  blockedByMe: boolean; blockedByPeer: boolean
  lastContent: string | null; lastAt: string | null
}
export interface ConversationDetail {
  id: string; peerUserId: string; peerNickname: string; friend: boolean
  blockedByMe: boolean; blockedByPeer: boolean; sendLimit: SendLimit; topics: string[]
}
export interface ChatMessage {
  id: string; conversationId: string; senderId: string; senderNickname: string; content: string; createdAt: string
}
export interface MessagePage { items: ChatMessage[]; hasMore: boolean }
export interface SendResult { message: ChatMessage; sendLimit: SendLimit; topics: string[] }

export function searchUsers(keyword: string) {
  return request<ChatUser[]>({ url: '/chat/users', data: { keyword } })
}
export function requestFriend(peerUserId: string) {
  return request<FriendRequest>({ url: '/chat/friends/requests', method: 'POST', data: { peerUserId } })
}
export function listRequests(box: 'incoming' | 'outgoing', page: number) {
  return request<PageResult<FriendRequest>>({ url: '/chat/friends/requests', data: { box, page, pageSize: 20 } })
}
export function acceptRequest(id: string) {
  return request<FriendItem>({ url: `/chat/friends/requests/${id}/accept`, method: 'POST' })
}
export function rejectRequest(id: string) {
  return request<null>({ url: `/chat/friends/requests/${id}/reject`, method: 'POST' })
}
export function listFriends(page: number) {
  return request<PageResult<FriendItem>>({ url: '/chat/friends', data: { page, pageSize: 20 } })
}
export function deleteFriend(userId: string) {
  return request<null>({ url: `/chat/friends/${userId}`, method: 'DELETE' })
}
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
export function sendMessage(id: string, content: string, clientId?: string) {
  return request<SendResult>({ url: `/chat/conversations/${id}/messages`, method: 'POST', data: { content, clientId } })
}
export function sendIcebreaker(id: string, topic: string) {
  return request<SendResult>({ url: `/chat/conversations/${id}/icebreaker`, method: 'POST', data: { topic } })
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

export function requestStatus(status: string) {
  if (status === 'pending') return '待处理'
  if (status === 'accepted') return '已同意'
  if (status === 'rejected') return '已拒绝'
  return status
}

export function waitText(seconds: number) {
  const safe = Math.max(0, seconds)
  const hours = Math.floor(safe / 3600)
  const minutes = Math.floor((safe % 3600) / 60)
  const remain = safe % 60
  if (hours > 0) return `${hours}小时${minutes}分${remain}秒`
  if (minutes > 0) return `${minutes}分${remain}秒`
  return `${remain}秒`
}

export function compareMessageId(left: string, right: string) {
  if (left.length !== right.length) return left.length - right.length
  if (left === right) return 0
  return left < right ? -1 : 1
}
