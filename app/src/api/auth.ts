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
  grade?: string | null
  avatar?: string | null
  hasPassword?: boolean
  profileInitialized?: boolean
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
  password?: string,
  nickname?: string,
  realName?: string,
): Promise<LoginResult> {
  const payload: Record<string, string> = { email, code }
  if (password && password.trim()) payload.password = password.trim()
  if (nickname && nickname.trim()) payload.nickname = nickname.trim()
  if (realName && realName.trim()) payload.realName = realName.trim()
  return request<LoginResult>({
    url: '/auth/register',
    method: 'POST',
    data: payload,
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

export function verifyCampusEmail(email: string, code: string): Promise<AuthUser> {
  return request<AuthUser>({ url: '/auth/email-verify', method: 'POST', data: { email, code } })
}

export function submitManualVerify(photo: string, realName?: string): Promise<AuthUser> {
  const payload: Record<string, string> = { photo }
  if (realName && realName.trim()) payload.realName = realName.trim()
  return request<AuthUser>({ url: '/auth/manual-verify', method: 'POST', data: payload })
}

export function fetchMe(): Promise<AuthUser> {
  return request<AuthUser>({ url: '/auth/me' })
}

export function routeAfterAuth(user: AuthUser | null) {
  if (user && user.authStatus === 'approved' && user.schoolId !== null) {
    if (user.profileInitialized !== false) {
      uni.reLaunch({ url: '/pages/index/index' })
    } else {
      uni.reLaunch({ url: '/pages/auth/setup-profile' })
    }
  } else {
    uni.reLaunch({ url: '/pages/auth/guide' })
  }
}
