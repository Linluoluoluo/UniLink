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

export function fetchMe(): Promise<AdminUser> {
  return request<AdminUser>({ url: '/auth/me' })
}
