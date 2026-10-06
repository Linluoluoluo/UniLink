import { request } from '@/utils/request'

export interface PunctualityProfile {
  userId: string; nickname: string; successCount: number; noShowCount: number
  score: number; exemptAvailable: boolean; exemptMonth: string
}
export interface PunctualityNotice { id: string; message: string; createdAt: string }
export interface PunctualityOutcome {
  id: string; postId: string; userId: string; nickname: string; title: string; result: string
  createdAt: string; updatedAt: string
}
export function getPunctuality() { return request<PunctualityProfile>({ url: '/punctuality/me' }) }
export function markAttendance(postId: string, targetId: string, result: 'attended' | 'absent') {
  return request<PunctualityOutcome>({ url: `/punctuality/posts/${postId}/marks`, method: 'POST', data: { targetId, result } })
}
export function getPunctualityNotices() { return request<PunctualityNotice[]>({ url: '/punctuality/notices' }) }
export function readPunctualityNotice(id: string) { return request<void>({ url: `/punctuality/notices/${id}/read`, method: 'PUT' }) }
