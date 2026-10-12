import { request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export interface AlumniUser {
  userId: string; nickname: string; realName: string; email: string
  identity: string; graduationYear: number | null; authStatus: string
}
export interface GraduateResult { updated: number }
export function listAdminUsers(schoolId: number, page: number) {
  return request<PageResult<AlumniUser>>({ url: `/admin/users?schoolId=${schoolId}&page=${page}&pageSize=20` })
}
export function updateUserIdentity(userId: string, schoolId: number, identity: string, graduationYear: number | null) {
  return request<AlumniUser>({ url: `/admin/users/${userId}/identity`, method: 'PUT', data: { schoolId, identity, graduationYear } })
}
export function graduateUsers(schoolId: number, year: number) {
  return request<GraduateResult>({ url: '/admin/users/graduate', method: 'POST', data: { schoolId, year } })
}
export function identityLabel(value: string) { return value === 'alumni' ? '校友' : value === 'student' ? '在校生' : value }
export function authStatusLabel(value: string) {
  const labels: Record<string, string> = { approved: '已认证', pending: '待认证', banned: '已封禁' }
  return labels[value] ?? value
}
