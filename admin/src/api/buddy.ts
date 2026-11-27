import { request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export interface BuddyMember { userId: string; nickname: string; organizer: boolean; result: string; myMark: string | null; canEvaluate: boolean }
export interface BuddyPost {
  id: string; title: string; content: string | null; category: string; activityTime: string
  locationText: string; capacity: number; joinedCount: number; threshold: string; status: string
  authorNickname: string; authorSuccessCount: number; authorNoShowCount: number
  hidden: boolean; moderationReason: string | null; members: BuddyMember[]
  activityProject: string | null; minimumPeople: number; smartRecruitment: boolean
  matchingDeadline: string | null; keywords: string[]
}
export interface CandidateGroupAudit {
  id: string; activityProject: string; status: string; score: number; policyName: string
  version: number; memberCount: number; acceptedCount: number; expiresAt: string; createdAt: string
}
export interface MatchingPolicyStatus {
  configuredPolicy: string; activePolicy: string; modelReady: boolean
  usingFallback: boolean; detail: string
}
export interface PunctualityUser {
  userId: string; nickname: string; successCount: number; noShowCount: number
  score: number; exemptAvailable: boolean; exemptMonth: string
}
export interface PunctualityRecord {
  id: string; postId: string; userId: string; nickname: string; title: string; result: string
  createdAt: string; updatedAt: string
}
export interface PunctualityVote {
  targetId: string; targetNickname: string; markerId: string; markerNickname: string
  result: string; createdAt: string
}
export function getPunctualityVotes(schoolId: number, postId: string) {
  return request<PunctualityVote[]>({ url: `/admin/punctuality/posts/${postId}/votes?schoolId=${schoolId}` })
}
export function listBuddyPosts(schoolId: number, page: number) {
  return request<PageResult<BuddyPost>>({ url: `/admin/buddy/posts?schoolId=${schoolId}&page=${page}&pageSize=20` })
}
export function getBuddyPost(schoolId: number, id: string) {
  return request<BuddyPost>({ url: `/admin/buddy/posts/${id}?schoolId=${schoolId}` })
}
export function moderateBuddy(schoolId: number, id: string, hidden: boolean, reason: string) {
  return request<BuddyPost>({ url: `/admin/buddy/posts/${id}/moderation`, method: 'PUT', data: { schoolId, hidden, reason } })
}
export function listCandidateGroups(schoolId: number, page: number) {
  return request<PageResult<CandidateGroupAudit>>({ url: `/admin/buddy/candidate-groups?schoolId=${schoolId}&page=${page}&pageSize=20` })
}
export function getMatchingPolicyStatus(schoolId: number) {
  return request<MatchingPolicyStatus>({ url: `/admin/buddy/candidate-groups/policy-status?schoolId=${schoolId}` })
}
export function listPunctualityUsers(schoolId: number, page: number) {
  return request<PageResult<PunctualityUser>>({ url: `/admin/punctuality/users?schoolId=${schoolId}&page=${page}&pageSize=20` })
}
export function listPunctualityRecords(schoolId: number, page: number) {
  return request<PageResult<PunctualityRecord>>({ url: `/admin/punctuality/records?schoolId=${schoolId}&page=${page}&pageSize=20` })
}
export function thresholdLabel(value: string | null | undefined) {
  const legacy: Record<string, string> = { beginner: '菜鸟友好', basic: '需要基础' }
  const text = value?.trim() ?? ''
  return legacy[text] ?? (text || '不限门槛')
}
export function resultLabel(value: string) {
  const labels: Record<string, string> = { pending: '待判定', attended: '赴约', no_show: '缺席', exempt: '自动豁免', abandoned: '超时放弃' }
  return labels[value] ?? value
}
