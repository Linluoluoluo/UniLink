import { request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export interface TreeholeReport {
  id: string; postId: string; reporterId: string; reporterNickname: string
  anonymousNickname: string; reason: string; status: string
  action: string | null; note: string | null; createdAt: string
  /** 被举报帖子的原文、状态与真实发帖人（仅管理后台可见）。 */
  postContent: string | null; postTopic: string | null; postHidden: boolean
  postModerationReason: string | null; postCreatedAt: string | null
  postAuthorId: string | null; postAuthorNickname: string | null; postAuthorEmail: string | null
  /** 同一对象（帖子或该回复）累计被举报次数。 */
  reportCount: number
  /** post：举报帖子；comment：举报帖下某条回复，comment* 为该回复内容与真实作者。 */
  targetType: 'post' | 'comment'; commentId: string | null; commentContent: string | null
  commentAnonymousName: string | null; commentHidden: boolean; commentCreatedAt: string | null
  commentAuthorNickname: string | null; commentAuthorEmail: string | null
  /** 被举报帖子的配图地址（/treehole/images/xx.jpg），落盘前已去除 EXIF。 */
  postImages?: string[]
}
export interface TreeholeAdminPost {
  id: string; authorId: string; authorNickname: string; authorEmail: string
  anonymousNickname: string; content: string; hugCount: number
  hidden: boolean; moderationReason: string | null; createdAt: string
  topic: string | null; commentCount: number
  images?: string[]
}
export interface TreeholeAdminComment {
  id: string; postId: string; authorId: string; authorNickname: string; authorEmail: string
  anonymousName: string; content: string; hidden: boolean; createdAt: string
}
export function listTreeholeComments(schoolId: number, postId: string) {
  return request<TreeholeAdminComment[]>({ url: `/admin/treehole/posts/${postId}/comments?schoolId=${schoolId}` })
}
export function hideTreeholeComment(schoolId: number, id: string) {
  return request<void>({ url: `/admin/treehole/comments/${id}/hide?schoolId=${schoolId}`, method: 'PUT' })
}
export function listTreeholeReports(schoolId: number, status: string, page: number) {
  const parameters = new URLSearchParams({ schoolId: String(schoolId), page: String(page), pageSize: '20' })
  if (status) parameters.set('status', status)
  return request<PageResult<TreeholeReport>>({ url: `/admin/treehole/reports?${parameters}` })
}
export function resolveTreeholeReport(id: string, schoolId: number, action: string, note: string) {
  return request<void>({ url: `/admin/treehole/reports/${id}/resolve`, method: 'PUT', data: { schoolId, action, note } })
}
export function listTreeholePosts(schoolId: number, page: number) {
  return request<PageResult<TreeholeAdminPost>>({ url: `/admin/treehole/posts?schoolId=${schoolId}&page=${page}&pageSize=20` })
}
export function statusLabel(value: string) { return value === 'pending' ? '待处理' : '已处理' }
export function actionLabel(value: string | null) {
  const labels: Record<string, string> = { hide: '下架帖子', warn: '警告', ban: '封禁并下架', dismiss: '驳回' }
  return value ? (labels[value] ?? value) : '—'
}
