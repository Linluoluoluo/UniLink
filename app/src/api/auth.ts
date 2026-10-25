import { request } from '@/utils/request'

export interface AuthUser {
  id: number
  nickname: string
  email: string
  verifiedEmail: string | null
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
  user: AuthUser
}

export interface SendCodeResult {
  devCode?: string
  demoMailbox?: DemoMailbox
}

export interface DemoMailbox {
  email: string
  inboxUrl: string
  username: string
  password: string
}

export type SendCodeScene = 'register' | 'login' | 'verify'

export function sendCode(email: string, scene: SendCodeScene): Promise<SendCodeResult> {
  return request<SendCodeResult>({ url: '/auth/code', method: 'POST', data: { email, scene } })
}

export function allocateDemoMailbox(): Promise<SendCodeResult> {
  return request<SendCodeResult>({
    url: '/auth/code',
    method: 'POST',
    data: { scene: 'register', allocateDemoMailbox: true },
  })
}

export function registerByEmailCode(
  email: string,
  code: string,
  nickname: string,
  realName: string
): Promise<LoginResult> {
  return request<LoginResult>({
    url: '/auth/register',
    method: 'POST',
    data: { email, code, nickname, realName },
  })
}

export function loginByEmailCode(email: string, code: string): Promise<LoginResult> {
  return request<LoginResult>({ url: '/auth/login', method: 'POST', data: { email, code } })
}

export function verifyCampusEmail(email: string, code: string): Promise<AuthUser> {
  return request<AuthUser>({ url: '/auth/email-verify', method: 'POST', data: { email, code } })
}

export function submitManualVerify(photo: string): Promise<AuthUser> {
  return request<AuthUser>({ url: '/auth/manual-verify', method: 'POST', data: { photo } })
}

export function fetchMe(): Promise<AuthUser> {
  return request<AuthUser>({ url: '/auth/me' })
}
