import { request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export interface AdminGroup {
  id: string; name: string; ownerNickname: string; memberCount: number
  status: string; lastActiveAt: string; sourceTitle: string | null
}
export interface AdminMember { userId: string; nickname: string; owner: boolean }
export interface AdminMessage {
  id: string; senderNickname: string; content: string; createdAt: string
}

export function listAdminGroups(schoolId: number, page: number) {
  return request<PageResult<AdminGroup>>({ url: `/admin/groups?schoolId=${schoolId}&page=${page}&pageSize=20` })
}
export function listAdminGroupMembers(schoolId: number, id: string) {
  return request<AdminMember[]>({ url: `/admin/groups/${id}/members?schoolId=${schoolId}` })
}
export function listAdminGroupMessages(schoolId: number, id: string) {
  return request<{ items: AdminMessage[] }>({ url: `/admin/groups/${id}/messages?schoolId=${schoolId}&limit=50` })
}
export function groupStatus(status: string) {
  if (status === 'active') return '活跃'
  if (status === 'dormant') return '休眠'
  if (status === 'disbanded') return '已解散'
  return status
}
export function clock(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}
