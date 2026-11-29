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
