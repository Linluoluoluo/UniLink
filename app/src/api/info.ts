import { request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export type InfoCategory = 'academic' | 'lecture' | 'job' | 'logistics'
export interface InfoItem {
  id: string; category: InfoCategory; source: string; title: string; content: string | null
  link: string | null; locationText: string | null; eventTime: string | null; pinned: boolean
  hidden: boolean; favoriteCount: number; favorited: boolean; publishedAt: string
}
export interface CampusMoment { kind: 'buddy' | 'map' | 'reunion'; id: string; title: string; subtitle: string; time: string | null }

export const infoCategories: { value: InfoCategory | ''; label: string }[] = [
  { value: '', label: '全部' },
  { value: 'academic', label: '教务' },
  { value: 'lecture', label: '讲座' },
  { value: 'job', label: '招聘' },
  { value: 'logistics', label: '后勤' },
]

export function infoCategoryLabel(value: string) {
  return infoCategories.find(item => item.value === value)?.label ?? value
}

export function listInfo(params: { category: string; keyword: string; favorites: boolean; page: number }) {
  return request<PageResult<InfoItem>>({ url: '/info/items', data: { ...params, pageSize: 20 } })
}
export function getInfo(id: string) { return request<InfoItem>({ url: `/info/items/${id}` }) }
export function favoriteInfo(id: string) { return request<InfoItem>({ url: `/info/items/${id}/favorite`, method: 'POST' }) }
export function unfavoriteInfo(id: string) { return request<InfoItem>({ url: `/info/items/${id}/favorite`, method: 'DELETE' }) }
export function listMoments() { return request<CampusMoment[]>({ url: '/info/moments' }) }

export function momentUrl(moment: CampusMoment) {
  if (moment.kind === 'buddy') return `/pages/buddy/detail?id=${moment.id}`
  if (moment.kind === 'reunion') return `/pages/reunion/detail?id=${moment.id}`
  return `/pages/map/detail?id=${moment.id}`
}
