import { request } from '@/utils/request'
import type { AuthUser } from './auth'

export interface UpdateProfilePayload {
  nickname: string
  avatar: string | null
  college: string | null
  academy: string | null
  major: string | null
  grade: string | null
}

export function updateNickname(nickname: string): Promise<AuthUser> {
  return request<AuthUser>({ url: '/user/nickname', method: 'PUT', data: { nickname } })
}

export function updateProfile(payload: UpdateProfilePayload): Promise<AuthUser> {
  return request<AuthUser>({ url: '/user/profile', method: 'PUT', data: { ...payload } })
}

export function updatePassword(oldPassword: string, newPassword: string): Promise<AuthUser> {
  return request<AuthUser>({
    url: '/user/password',
    method: 'PUT',
    data: { oldPassword, newPassword },
  })
}

/** 点头像查看的同校公开名片（不含邮箱、真实姓名）。 */
export interface UserCard {
  userId: string
  nickname: string
  avatar: string | null
  schoolName: string | null
  college: string | null
  academy: string | null
  major: string | null
  grade: string | null
  skillTags: string[]
  weeklyHours: number | null
  self: boolean
  blockedByMe: boolean
}

export function fetchUserCard(userId: string): Promise<UserCard> {
  return request<UserCard>({ url: `/user/${userId}/card` })
}
