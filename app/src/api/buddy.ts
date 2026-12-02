import { request } from '@/utils/request'
import type { IconName } from '@/components/icons'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export type BuddyMode = 'active' | 'mine' | 'participating'
export interface BuddyMember {
  userId: string; nickname: string; organizer: boolean
}
export interface BuddyLeaveRequest {
  id: string; userId: string; nickname: string; reason: string
  createdAt: string; deadline: string; state: string
}
export interface BuddyPost {
  id: string; title: string; content: string | null; category: string
  activityTime: string; endTime: string; locationText: string; capacity: number; joinedCount: number
  threshold: string; status: string; authorNickname: string; joined: boolean; organizer: boolean
  hidden: boolean; moderationReason: string | null; members: BuddyMember[]
  leaveRequests: BuddyLeaveRequest[]
  activityProject: string | null; minimumPeople: number; smartRecruitment: boolean
  matchingDeadline: string | null; organizerWillingness: boolean; keywords: string[]
}
export interface CreateBuddy {
  title: string; content: string; category: string; activityTime: string; endTime?: string
  locationText: string; capacity: number; threshold: string
  activityProject: string; minimumPeople: number; smartRecruitment: boolean
  matchingDeadline?: string; keywords: string[]
}
export function listBuddies(mode: BuddyMode, category: string, page: number) {
  return request<PageResult<BuddyPost>>({ url: '/buddy/posts', data: { mode, category, page, pageSize: 20 } })
}
export function getBuddy(id: string) { return request<BuddyPost>({ url: `/buddy/posts/${id}` }) }
export function createBuddy(data: CreateBuddy) { return request<BuddyPost>({ url: '/buddy/posts', method: 'POST', data: { ...data } }) }
export function joinBuddy(id: string) { return request<BuddyPost>({ url: `/buddy/posts/${id}/join`, method: 'POST' }) }
export function leaveBuddy(id: string) { return request<BuddyPost>({ url: `/buddy/posts/${id}/join`, method: 'DELETE' }) }
export function requestLeaveBuddy(id: string, reason: string) {
  return request<BuddyPost>({ url: `/buddy/posts/${id}/leave-requests`, method: 'POST', data: { reason } })
}

export interface ActivityCategory {
  value: string; label: string; icon: IconName; titleExample: string; projects: string[]; keywords: string[]
}
export const categories: ActivityCategory[] = [
  { value: 'meal', label: '吃饭', icon: 'meal', titleExample: '例如：今晚一起去食堂吃饭', projects: ['食堂约饭', '校外聚餐', '探店', '夜宵', '下午茶或咖啡'], keywords: ['聊天', '尝鲜', '庆祝', '快速用餐', '拍照', '小范围', '轻松交流'] },
  { value: 'sport', label: '运动', icon: 'sport', titleExample: '例如：今晚一起打羽毛球', projects: ['羽毛球', '篮球', '足球', '乒乓球', '排球', '跑步', '健身', '骑行', '游泳', '射箭', '武术'], keywords: ['新手', '练发球', '双打', '对抗', '轻松', '规律训练', '赛前练习', '互相指导'] },
  { value: 'study', label: '学习自习', icon: 'study', titleExample: '例如：今晚一起去图书馆复习', projects: ['期末复习', '考研备考', '课程作业', '语言学习', '共同阅读', '学科答疑'], keywords: ['安静复习', '互相答疑', '番茄钟', '冲刺', '背单词', '刷题', '共同阅读', '资料共享'] },
  { value: 'carpool', label: '出行拼车', icon: 'travel', titleExample: '例如：周五一起去高铁站', projects: ['高铁站接驳', '机场接驳', '汽车站接驳', '校区之间出行', '市区出行', '返校出行'], keywords: ['少量行李', '提前沟通', '准时出发', '可分摊', '同行照应', '临近出发'] },
  { value: 'leisure', label: '休闲娱乐', icon: 'leisure', titleExample: '例如：周末一起看电影', projects: ['桌游', '看电影', '逛展', '摄影', '散步', '唱歌', '跳舞', '画画', '练琴'], keywords: ['新手友好', '拍照', '轻松聊天', '周末', '小范围', '体验为主', '共同创作'] },
  { value: 'campus', label: '校园活动', icon: 'campus', titleExample: '例如：一起去听讲座', projects: ['听讲座', '参加社团活动', '志愿活动', '参观校园', '运动会', '招聘会'], keywords: ['结伴参加', '活动交流', '志愿服务', '现场学习', '共同报名', '会后交流'] },
]

export interface MatchingTimeWindow { start: string; end: string }
export interface BuddyIntentInput {
  activityCategory: string; activityProject: string; timeWindows: MatchingTimeWindow[]
  minimumPeople: number; maximumPeople: number; matchingDeadline: string
  organizerWillingness: boolean; keywords: string[]
}
export interface BuddyIntent extends BuddyIntentInput {
  id: string; status: string; committedGroupId: string | null; version: number; createdAt: string
}
export interface CandidateMember {
  userId: string; nickname: string; entityType: 'intent' | 'post'; entityId: string
  title: string | null; activityProject: string; keywords: string[]; accepted: boolean
}
export interface CandidateGroup {
  id: string; activityCategory: string; activityProject: string
  suggestedStart: string; suggestedEnd: string; minimumPeople: number; maximumPeople: number
  score: number; timeScore: number; status: string; version: number; policyName: string
  expiresAt: string; myDecision: string; selectedElsewhere: boolean; members: CandidateMember[]
}
export function listIntents() { return request<BuddyIntent[]>({ url: '/buddy/matching/intents' }) }
export function createIntent(data: BuddyIntentInput) { return request<BuddyIntent>({ url: '/buddy/matching/intents', method: 'POST', data: { ...data } }) }
export function updateIntent(id: string, data: BuddyIntentInput) { return request<BuddyIntent>({ url: `/buddy/matching/intents/${id}`, method: 'PUT', data: { ...data } }) }
export function cancelIntent(id: string) { return request<void>({ url: `/buddy/matching/intents/${id}`, method: 'DELETE' }) }
export function listCandidateGroups() { return request<CandidateGroup[]>({ url: '/buddy/matching/candidate-groups' }) }
export function decideCandidateGroup(id: string, decision: 'accept' | 'reject', expectedVersion: number) {
  return request<CandidateGroup>({ url: `/buddy/matching/candidate-groups/${id}/decision`, method: 'POST', data: { decision, expectedVersion } })
}
export function thresholdLabel(value: string | null | undefined) {
  const legacy: Record<string, string> = { beginner: '菜鸟友好', basic: '需要基础', any: '不限门槛', none: '不限门槛' }
  const text = value?.trim() ?? ''
  return legacy[text] ?? (text || '不限门槛')
}
export function categoryIcon(value: string) { return categories.find(c => c.value === value)?.icon ?? 'sparkle' }
export function nameInitial(value: string) { return Array.from(value)[0] ?? 'U' }
export function categoryLabel(value: string) { return categories.find(c => c.value === value)?.label ?? (value === 'show' ? '演出（历史）' : value === 'other' ? '其他（历史）' : value) }
export function beijingTime(value: string) { return value.replace('T', ' ').slice(0, 16) }
export function hasStarted(value: string) { return Date.now() >= new Date(`${value}+08:00`).getTime() }
