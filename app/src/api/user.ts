import { request } from '@/utils/request'
import type { AuthUser } from './auth'

export function updateNickname(nickname: string): Promise<AuthUser> {
  return request<AuthUser>({ url: '/user/nickname', method: 'PUT', data: { nickname } })
}
