import { request } from '@/utils/request'

export interface AdminUser {
  id: number
  nickname: string
  email: string
  identity: string
  authStatus: string
  authType: string | null
  schoolId: number | null
  schoolName: string | null
  role: string
  college: string | null
  academy: string | null
  major: string | null
  grade?: string | null
  avatar?: string | null
  hasPassword?: boolean
}

export interface LoginResult {
  token: string
  user: AdminUser
}

export interface SendCodeResult {
  devCode?: string
}

export function sendLoginCode(email: string): Promise<SendCodeResult> {
  return request<SendCodeResult>({
    url: '/auth/code',
    method: 'POST',
    data: { email, scene: 'login' },
  })
}

export function loginByEmailCode(email: string, code: string): Promise<LoginResult> {
  return request<LoginResult>({ url: '/auth/login', method: 'POST', data: { email, code } })
}

export function loginByPassword(email: string, password: string): Promise<LoginResult> {
  return request<LoginResult>({
    url: '/auth/login-password',
    method: 'POST',
    data: { email, password },
  })
}

export function resetPasswordByCode(
  email: string,
  code: string,
  newPassword: string,
): Promise<LoginResult> {
  return request<LoginResult>({
    url: '/auth/reset-password',
    method: 'POST',
    data: { email, code, newPassword },
  })
}

export function fetchMe(): Promise<AdminUser> {
  return request<AdminUser>({ url: '/auth/me' })
}
