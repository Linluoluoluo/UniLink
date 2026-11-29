import { request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export interface BuddyMember { userId: string; nickname: string; organizer: boolean }
export interface BuddyLeaveRequest {
  id: string; userId: string; nickname: string; reason: string
  createdAt: string; deadline: string; state: string
}
export interface BuddyPost {
  id: string; title: string; content: string | null; category: string; activityTime: string
  locationText: string; capacity: number; joinedCount: number; threshold: string; status: string
  authorNickname: string
  hidden: boolean; moderationReason: string | null; members: BuddyMember[]
  leaveRequests: BuddyLeaveRequest[]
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
export function thresholdLabel(value: string | null | undefined) {
  const legacy: Record<string, string> = { beginner: '菜鸟友好', basic: '需要基础' }
  const text = value?.trim() ?? ''
  return legacy[text] ?? (text || '不限门槛')
}
