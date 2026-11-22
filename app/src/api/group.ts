import { chatSocketUrl, compareMessageId } from '@/api/chat'
import { request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export interface GroupMember { userId: string; nickname: string; owner: boolean }
export interface GroupItem {
  id: string; name: string; ownerId: string; memberCount: number; memberLimit: number
  status: string; lastContent: string | null; lastActiveAt: string; owner: boolean
}
export interface GroupDetail {
  id: string; name: string; ownerId: string; memberCount: number; memberLimit: number
  status: string; owner: boolean; members: GroupMember[]
}
export interface GroupMessage {
  id: string; groupId: string; senderId: string; senderNickname: string; content: string; createdAt: string
}
export interface MessagePage { items: GroupMessage[]; hasMore: boolean }

export function listGroups(status: 'active' | 'dormant', page: number) {
  return request<PageResult<GroupItem>>({ url: '/groups', data: { status, page, pageSize: 20 } })
}
export function createGroup(name: string, memberIds: string[]) {
  return request<GroupDetail>({ url: '/groups', method: 'POST', data: { name, memberIds } })
}
export function createGroupFromBuddy(postId: string, name: string) {
  return request<GroupDetail>({ url: '/groups/from-buddy', method: 'POST', data: { postId, name } })
}
export function getGroup(id: string) {
  return request<GroupDetail>({ url: `/groups/${id}` })
}
export function addGroupMembers(id: string, userIds: string[]) {
  return request<GroupDetail>({ url: `/groups/${id}/members`, method: 'POST', data: { userIds } })
}
export function leaveGroup(id: string) {
  return request<null>({ url: `/groups/${id}/members/me`, method: 'DELETE' })
}
export function disbandGroup(id: string) {
  return request<null>({ url: `/groups/${id}`, method: 'DELETE' })
}
export function listGroupMessages(id: string, cursor: { beforeId?: string; afterId?: string }) {
  const data: Record<string, unknown> = { limit: 30 }
  if (cursor.beforeId) data.beforeId = cursor.beforeId
  if (cursor.afterId) data.afterId = cursor.afterId
  return request<MessagePage>({ url: `/groups/${id}/messages`, data })
}
export function sendGroupMessage(id: string, content: string, clientId?: string) {
  return request<GroupMessage>({ url: `/groups/${id}/messages`, method: 'POST', data: { content, clientId } })
}
export { chatSocketUrl, compareMessageId }
