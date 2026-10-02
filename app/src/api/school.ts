import { request } from '@/utils/request'

export interface SchoolItem {
  id: number
  name: string
  emailDomain: string
}

export function listSchools(): Promise<SchoolItem[]> {
  return request<SchoolItem[]>({ url: '/schools' })
}
