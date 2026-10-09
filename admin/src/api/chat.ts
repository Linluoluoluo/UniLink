import { request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export interface AdminConversation {
  id: string; userLowNickname: string; userHighNickname: string
  lastContent: string | null; lastAt: string | null; messageCount: number
}
export interface AdminMessage {
  id: string; conversationId: string; senderId: string; senderNickname: string
  content: string; createdAt: string
}
export interface AdminFriend {
  id: string; userLowId: string; userLowNickname: string; userHighId: string
  userHighNickname: string; status: string; updatedAt: string
}
export interface AdminBlock {
  id: string; blockerId: string; blockerNickname: string; blockedId: string
  blockedNickname: string; createdAt: string
}

export function listChatConversations(schoolId: number, page: number) {
  return request<PageResult<AdminConversation>>({ url: `/admin/chat/conversations?schoolId=${schoolId}&page=${page}&pageSize=20` })
}
export function listChatMessages(schoolId: number, id: string) {
  return request<{ items: AdminMessage[]; hasMore: boolean }>({ url: `/admin/chat/conversations/${id}/messages?schoolId=${schoolId}&limit=50` })
}
export function listChatFriends(schoolId: number, page: number) {
  return request<PageResult<AdminFriend>>({ url: `/admin/chat/friendships?schoolId=${schoolId}&page=${page}&pageSize=20` })
}
export function listChatBlocks(schoolId: number, page: number) {
  return request<PageResult<AdminBlock>>({ url: `/admin/chat/blocks?schoolId=${schoolId}&page=${page}&pageSize=20` })
}

export function friendStatus(status: string) {
  if (status === 'active') return '正常'
  if (status === 'dissolved') return '已解除'
  return status
}
export function clock(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}
