import { request } from '@/utils/request'
export interface ActivityItem { id: string; type: string; title: string; startTime: string; endTime: string; location: string; phase: string; participation: string; organizer: boolean }
export interface ActivityNotice { id: string; kind: string; refId: string; title: string; message: string; state: string; createdAt: string }
export interface ActivityChange {
  id: string; postId: string; title: string; kind: string
  oldLocation: string; newLocation: string; oldTime: string; newTime: string
  oldEndTime: string; newEndTime: string; deadline: string; state: string
  reason: string | null; applicantId: string | null; applicantNickname: string | null
}
export const listActivities = () => request<ActivityItem[]>({ url: '/activities/me' })
export const listNotices = () => request<ActivityNotice[]>({ url: '/notices/me' })
export const readNotice = (id: string) => request<null>({ url: `/notices/${id}/read`, method: 'PUT' })
export const getChange = (id: string) => request<ActivityChange>({ url: `/activities/changes/${id}` })
export const respondChange = (id: string, action: 'accept' | 'exit' | 'reject') => request<null>({ url: `/activities/changes/${id}/response`, method: 'POST', data: { action } })
export const changeActivity = (id: string, data: { startTime: string; endTime: string; location: string; deadline: string; reason: string }) => request<null>({ url: `/activities/${id}/changes`, method: 'POST', data })
export const cancelActivity = (id: string, reason: string) => request<null>({ url: `/activities/${id}/cancel`, method: 'POST', data: { reason } })
export const transferActivity = (id: string, userId: string, deadline: string) => request<null>({ url: `/activities/${id}/transfer`, method: 'POST', data: { userId, deadline } })
