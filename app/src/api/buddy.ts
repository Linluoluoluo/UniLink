import { request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export type BuddyMode = 'active' | 'mine' | 'participating'
export interface BuddyMember {
  userId: string; nickname: string; organizer: boolean; result: string
  myMark: string | null; canEvaluate: boolean
}
export interface BuddyPost {
  id: string; title: string; content: string | null; category: string
  activityTime: string; endTime: string; locationText: string; capacity: number; joinedCount: number
  threshold: string; status: string; authorNickname: string; authorSuccessCount: number
  authorNoShowCount: number; pinned: boolean; joined: boolean; organizer: boolean
  hidden: boolean; moderationReason: string | null; confirmDeadline: string; members: BuddyMember[]
}
export interface CreateBuddy {
  title: string; content: string; category: string; activityTime: string; endTime?: string
  locationText: string; capacity: number; threshold: string
}
export function listBuddies(mode: BuddyMode, category: string, page: number) {
  return request<PageResult<BuddyPost>>({ url: '/buddy/posts', data: { mode, category, page, pageSize: 20 } })
}
export function getBuddy(id: string) { return request<BuddyPost>({ url: `/buddy/posts/${id}` }) }
export function createBuddy(data: CreateBuddy) { return request<BuddyPost>({ url: '/buddy/posts', method: 'POST', data: { ...data } }) }
export function joinBuddy(id: string) { return request<BuddyPost>({ url: `/buddy/posts/${id}/join`, method: 'POST' }) }
export function leaveBuddy(id: string) { return request<BuddyPost>({ url: `/buddy/posts/${id}/join`, method: 'DELETE' }) }

export const categories = [
  { value: 'meal', label: '吃饭', icon: '🍜', titleExample: '例如：今晚一起去食堂吃饭' }, { value: 'sport', label: '运动', icon: '🏸', titleExample: '例如：今晚一起打羽毛球' },
  { value: 'study', label: '自习', icon: '📖', titleExample: '例如：今晚一起去图书馆自习' }, { value: 'carpool', label: '拼车', icon: '🚘', titleExample: '例如：周五一起拼车去高铁站' }, { value: 'other', label: '其他', icon: '✨', titleExample: '例如：数学建模竞赛组队招聘' },
]
export function thresholdLabel(value: string | null | undefined) {
  const legacy: Record<string, string> = { beginner: '菜鸟友好', basic: '需要基础' }
  const text = value?.trim() ?? ''
  return legacy[text] ?? (text || '不限门槛')
}
export function categoryIcon(value: string) { return categories.find(c => c.value === value)?.icon ?? '✨' }
export function nameInitial(value: string) { return Array.from(value)[0] ?? 'U' }
export function categoryLabel(value: string) { return categories.find(c => c.value === value)?.label ?? (value === 'show' ? '演出（历史）' : value) }
export function beijingTime(value: string) { return value.replace('T', ' ').slice(0, 16) }
export function hasStarted(value: string) { return Date.now() >= new Date(`${value}+08:00`).getTime() }
export function outcomeLabel(value: string) {
  const labels: Record<string, string> = { pending: '待确认', attended: '已赴约', no_show: '缺席', exempt: '已自动豁免', abandoned: '确认已过期' }
  return labels[value] ?? value
}
