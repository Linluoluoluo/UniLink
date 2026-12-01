import { request } from '@/utils/request'
import type { AdminConversation, PageResult } from '@/api/chat'

/** 成员范围：学校 ID；0 表示尚未绑定学校（未完成身份认证）的成员。 */
export const UNASSIGNED_SCOPE = 0

export interface AdminUser {
  id: string; schoolId: number | null; email: string; nickname: string; realName: string | null
  identity: string; authStatus: string; role: string; college: string | null; major: string | null
  grade: string | null; avatar: string | null; createdAt: string; messageCount: number; postCount: number
  banned: boolean; bannedUntil: string | null; muted: boolean; mutedUntil: string | null
  moderationNote: string | null; treeholeBanned: boolean
}
export interface AdminUserStats {
  total: number; approved: number; pending: number; banned: number; muted: number; newThisWeek: number
}
export interface AdminUserPost {
  id: string; type: string; title: string; content: string | null; activityTime: string | null
  hidden: boolean; moderationReason: string | null; createdAt: string
}
export interface AdminUserDetail { user: AdminUser; conversations: AdminConversation[]; posts: AdminUserPost[] }
export type UserStatusFilter = '' | 'normal' | 'muted' | 'banned'
export type ModerationKind = 'mute' | 'ban'

export function listUsers(schoolId: number, keyword: string, status: UserStatusFilter, page: number) {
  const parameters = new URLSearchParams({ schoolId: String(schoolId), page: String(page), pageSize: '20' })
  if (keyword) parameters.set('keyword', keyword)
  if (status) parameters.set('status', status)
  return request<PageResult<AdminUser>>({ url: `/admin/users?${parameters}` })
}
export function getUserStats(schoolId: number) {
  return request<AdminUserStats>({ url: `/admin/users/stats?schoolId=${schoolId}` })
}
export function getUserDetail(schoolId: number, id: string) {
  return request<AdminUserDetail>({ url: `/admin/users/${id}?schoolId=${schoolId}` })
}
/** days：0 解除，-1 永久，其余为从现在起的天数。 */
export function moderateUser(kind: ModerationKind, id: string, schoolId: number, days: number, reason: string) {
  return request<AdminUser>({ url: `/admin/users/${id}/${kind}`, method: 'PUT', data: { schoolId, days, reason } })
}
export function deleteUser(id: string, schoolId: number) {
  return request<void>({ url: `/admin/users/${id}?schoolId=${schoolId}`, method: 'DELETE' })
}

const AUTH_LABELS: Record<string, string> = { approved: '已认证', pending: '待审核', rejected: '已驳回', none: '未认证' }
const IDENTITY_LABELS: Record<string, string> = { student: '在校生', alumni: '校友', teacher: '教师' }
const POST_TYPE_LABELS: Record<string, string> = { buddy: '同伴邀约', treehole: '树洞' }
export function authLabel(value: string) { return AUTH_LABELS[value] ?? value }
export function identityLabel(value: string) { return IDENTITY_LABELS[value] ?? value }
export function postTypeLabel(value: string) { return POST_TYPE_LABELS[value] ?? value }
/** 永久处罚在库里记为 9999-12-31。 */
export function untilLabel(value: string | null) {
  if (!value) return '—'
  return value.startsWith('9999') ? '永久' : '至 ' + value.replace('T', ' ').slice(0, 16)
}
