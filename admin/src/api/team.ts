import { request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export interface AdminTeamGap { id: string; skillTagId: string; tagName: string; count: number; filled: number; note: string | null }
export interface AdminTeamMember { userId: string; nickname: string; owner: boolean }
export interface AdminTeam {
  id: string; competitionId: string; competitionName: string; category: 'competition' | 'research'; name: string; intro: string | null
  status: string; hidden: boolean; moderationReason: string | null; memberCount: number
  openSlots: number; gaps: AdminTeamGap[]; members: AdminTeamMember[]
}
export interface TeamMatchingStatus {
  enabled: boolean; available: boolean; policyName: string | null; error: string | null
}

export function getTeamMatchingStatus() {
  return request<TeamMatchingStatus>({ url: '/admin/team/matching/status' })
}

export function listAdminTeams(schoolId: number, page: number, competitionId: string) {
  const query = competitionId ? `&competitionId=${competitionId}` : ''
  return request<PageResult<AdminTeam>>({ url: `/admin/team/teams?schoolId=${schoolId}&page=${page}&pageSize=20${query}` })
}
export function getAdminTeam(schoolId: number, id: string) {
  return request<AdminTeam>({ url: `/admin/team/teams/${id}?schoolId=${schoolId}` })
}
export function moderateAdminTeam(schoolId: number, id: string, hidden: boolean, reason: string) {
  return request<AdminTeam>({ url: `/admin/team/teams/${id}/moderation`, method: 'PUT', data: { schoolId, hidden, reason } })
}
export function teamStatus(status: string) {
  if (status === 'recruiting') return '招募中'
  if (status === 'closed') return '已满员'
  return status
}
