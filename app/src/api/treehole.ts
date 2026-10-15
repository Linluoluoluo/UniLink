import { request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export interface TreeholePost {
  id: string; anonymousNickname: string; content: string | null
  hugCount: number; huggedByMe: boolean; createdAt: string
}
export interface CreateTreehole { content: string }
export function listTreeholePosts(page: number) {
  return request<PageResult<TreeholePost>>({ url: '/treehole/posts', data: { page, pageSize: 20 } })
}
export function getTreeholePost(id: string) { return request<TreeholePost>({ url: `/treehole/posts/${id}` }) }
export function createTreeholePost(data: CreateTreehole) { return request<TreeholePost>({ url: '/treehole/posts', method: 'POST', data: { ...data } }) }
export function hugTreehole(id: string) { return request<TreeholePost>({ url: `/treehole/posts/${id}/hug`, method: 'POST' }) }
export function unhugTreehole(id: string) { return request<TreeholePost>({ url: `/treehole/posts/${id}/hug`, method: 'DELETE' }) }
export function reportTreehole(id: string, reason: string) { return request<void>({ url: `/treehole/posts/${id}/report`, method: 'POST', data: { reason } }) }

export const reportReasons = ['色情低俗', '人身攻击', '广告骚扰', '违法违规', '其他']
export function timeAgo(value: string) {
  const diff = Date.now() - new Date(`${value}+08:00`).getTime()
  const minute = 60 * 1000
  if (diff < minute) return '刚刚'
  if (diff < 60 * minute) return `${Math.floor(diff / minute)} 分钟前`
  if (diff < 24 * 60 * minute) return `${Math.floor(diff / (60 * minute))} 小时前`
  return `${Math.floor(diff / (24 * 60 * minute))} 天前`
}
