import { request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export type InfoCategory = 'academic' | 'lecture' | 'job' | 'logistics'
export interface InfoItem {
  id: string; category: InfoCategory; source: string; title: string; content: string | null
  link: string | null; locationText: string | null; eventTime: string | null; pinned: boolean
  hidden: boolean; favoriteCount: number; favorited: boolean; publishedAt: string
}
export interface InfoSave {
  schoolId: number; category: InfoCategory; source: string; title: string; content: string
  link: string; locationText: string; eventTime: string | null; pinned: boolean; hidden: boolean
}

export const infoCategoryOptions: { value: InfoCategory; label: string }[] = [
  { value: 'academic', label: '教务' },
  { value: 'lecture', label: '讲座' },
  { value: 'job', label: '招聘' },
  { value: 'logistics', label: '后勤' },
]
export function infoCategoryLabel(value: string) {
  return infoCategoryOptions.find(item => item.value === value)?.label ?? value
}

export function listAdminInfo(schoolId: number, category: string, keyword: string, page: number) {
  const parameters = new URLSearchParams({ schoolId: String(schoolId), page: String(page), pageSize: '20' })
  if (category) parameters.set('category', category)
  if (keyword) parameters.set('keyword', keyword)
  return request<PageResult<InfoItem>>({ url: `/admin/info/items?${parameters}` })
}
export function createInfo(data: InfoSave) {
  return request<InfoItem>({ url: '/admin/info/items', method: 'POST', data })
}
export function updateInfo(id: string, data: InfoSave) {
  return request<InfoItem>({ url: `/admin/info/items/${id}`, method: 'PUT', data })
}
export function deleteInfo(id: string, schoolId: number) {
  return request<void>({ url: `/admin/info/items/${id}?schoolId=${schoolId}`, method: 'DELETE' })
}
