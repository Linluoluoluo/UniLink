import { beijingTime, nameInitial } from '@/api/buddy'
import { request } from '@/utils/request'

export { beijingTime, nameInitial }

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export type TeamMode = 'recruiting' | 'mine' | 'joined'

export interface SkillTag { id: string; name: string; preset: boolean }
/** 组队类型：competition 竞赛 / research 科研项目 */
export type TeamCategory = 'competition' | 'research'
export const teamCategories: { value: TeamCategory; label: string }[] = [
  { value: 'competition', label: '竞赛' },
  { value: 'research', label: '科研' },
]
export interface Competition { id: string; name: string; custom: boolean; category: TeamCategory }
export interface TeamGap { id: string; skillTagId: string; tagName: string; count: number; filled: number; reserved: number; note: string | null }
export interface TeamMember { userId: string; nickname: string; owner: boolean }
export interface Team {
  id: string; competitionId: string; competitionName: string; category: TeamCategory; name: string; intro: string | null
  status: string; joined: boolean; owner: boolean; hidden: boolean; moderationReason: string | null
  weeklyHours: number | null; durationWeeks: number | null; recruitDeadline: string | null; memberCount: number; openSlots: number; gaps: TeamGap[]; members: TeamMember[]
}
export interface TeamApplication {
  id: string; teamId: string; userId: string; nickname: string
  skillTags: string[]; statement: string | null; status: string; createdAt: string; gapId: string; availability: string; portfolioUrl: string | null; confirmDeadline: string | null; closeReason: string | null
}
export interface TeamMatching { teamId: string; teamName: string; competitionName: string; category: TeamCategory; matches: number; missingTags: string[] }
export interface TeamProfile { userId: string; skillTags: string[]; weeklyHours: number; targetEvent: string }

export function listSkillTags() { return request<SkillTag[]>({ url: '/team/skill-tags' }) }
export function createSkillTag(name: string) { return request<SkillTag>({ url: '/team/skill-tags', method: 'POST', data: { name } }) }
export function listCompetitions() { return request<Competition[]>({ url: '/team/competitions' }) }
export function createCompetition(name: string, category: TeamCategory) { return request<Competition>({ url: '/team/competitions', method: 'POST', data: { name, category } }) }
export function getMyTeamProfile() { return request<TeamProfile>({ url: '/team/profile/me' }) }
export function saveMyTeamProfile(data: { skillTags: string[]; weeklyHours: number; targetEvent: string }) {
  return request<TeamProfile>({ url: '/team/profile/me', method: 'PUT', data })
}
export function listTeams(mode: TeamMode, competitionId: string, page: number, category?: TeamCategory | '') {
  const data: Record<string, unknown> = { mode, page, pageSize: 20 }
  if (competitionId) data.competitionId = competitionId
  if (category) data.category = category
  return request<PageResult<Team>>({ url: '/team/teams', data })
}
export function getTeam(id: string) { return request<Team>({ url: `/team/teams/${id}` }) }
export function createTeam(data: { name: string; intro: string; competitionId: string; weeklyHours?: number; durationWeeks?: number; recruitDeadline?: string; gaps: Array<{ skillTagId: string; count: number; note: string }> }) {
  return request<Team>({ url: '/team/teams', method: 'POST', data })
}
export function leaveTeam(id: string) { return request<null>({ url: `/team/teams/${id}/membership`, method: 'DELETE' }) }
export function applyTeam(id: string, skillTags: string[], statement: string, gapId: string, availability: string, portfolioUrl: string) {
  return request<null>({ url: `/team/teams/${id}/applications`, method: 'POST', data: { skillTags, statement, gapId, availability, portfolioUrl } })
}
export function listTeamApplications(id: string) { return request<TeamApplication[]>({ url: `/team/teams/${id}/applications` }) }
export function decideTeamApplication(id: string, userId: string, action: 'accept' | 'reject') {
  return request<TeamApplication>({ url: `/team/teams/${id}/applications/${userId}/decision`, method: 'POST', data: { action } })
}
export function listMyApplications() { return request<TeamApplication[]>({ url: '/team/applications/me' }) }
export function listMatchingTeams(category?: TeamCategory | '') {
  return request<TeamMatching[]>({ url: '/team/matching', data: category ? { category } : {} })
}

export function statusLabel(team: Team) { return team.status === 'cancelled' ? '已取消' : team.status === 'closed' ? '已满员' : '招募中' }
export function applicationStatusLabel(status: string) {
  const labels: Record<string, string> = { invited: '等待确认岗位', closed: '邀请已关闭', pending: '待队长审批', accepted: '已入队', rejected: '未通过' }
  return labels[status] ?? status
}
