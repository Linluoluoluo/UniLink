import { request, upload } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export interface TreeholePost {
  id: string; anonymousNickname: string; content: string | null
  hugCount: number; huggedByMe: boolean; createdAt: string
  topic: string | null; commentCount: number
  /** 配图地址（/treehole/images/xx.jpg），用 resolveApiUrl 转成可访问地址 */
  images?: string[]
}
/** 红线：评论只有匿名称呼。host = 洞主本人；mine = 当前用户自己发的 */
export interface TreeholeComment {
  id: string; anonymousName: string; content: string; replyToName: string | null
  host: boolean; mine: boolean; createdAt: string
}
export type TreeholeSort = 'latest' | 'hot' | 'replied'
export const treeholeSorts: { value: TreeholeSort; label: string }[] = [
  { value: 'latest', label: '最新' }, { value: 'hot', label: '热门' }, { value: 'replied', label: '最新回复' },
]
export const treeholeTopics = ['日常', '学业', '情感', '求助', '吐槽', '失物招领']
export interface CreateTreehole { content: string; topic?: string | null; images?: string[] }
/** 树洞最多 3 张配图 */
export const TREEHOLE_MAX_IMAGES = 3
export function listTreeholePosts(page: number, topic = '', sort: TreeholeSort = 'latest') {
  return request<PageResult<TreeholePost>>({ url: '/treehole/posts', data: { page, pageSize: 20, topic, sort } })
}
export function listTreeholeComments(id: string) { return request<TreeholeComment[]>({ url: `/treehole/posts/${id}/comments` }) }
export function commentTreehole(id: string, content: string, replyToId: string | null) {
  return request<TreeholeComment>({ url: `/treehole/posts/${id}/comments`, method: 'POST', data: { content, replyToId } })
}
export function getTreeholePost(id: string) { return request<TreeholePost>({ url: `/treehole/posts/${id}` }) }
export function createTreeholePost(data: CreateTreehole) { return request<TreeholePost>({ url: '/treehole/posts', method: 'POST', data: { ...data } }) }
export function uploadTreeholeImage(filePath: string) {
  return upload<{ imageUrl: string }>('/treehole/images', filePath)
}
export function hugTreehole(id: string) { return request<TreeholePost>({ url: `/treehole/posts/${id}/hug`, method: 'POST' }) }
export function unhugTreehole(id: string) { return request<TreeholePost>({ url: `/treehole/posts/${id}/hug`, method: 'DELETE' }) }
export function reportTreehole(id: string, reason: string) { return request<void>({ url: `/treehole/posts/${id}/report`, method: 'POST', data: { reason } }) }

export function reportTreeholeComment(id: string, reason: string) { return request<void>({ url: `/treehole/comments/${id}/report`, method: 'POST', data: { reason } }) }
export const reportReasons = ['色情低俗', '人身攻击', '广告骚扰', '违法违规', '其他']
export function timeAgo(value: string) {
  const diff = Date.now() - new Date(`${value}+08:00`).getTime()
  const minute = 60 * 1000
  if (diff < minute) return '刚刚'
  if (diff < 60 * minute) return `${Math.floor(diff / minute)} 分钟前`
  if (diff < 24 * 60 * minute) return `${Math.floor(diff / (60 * minute))} 小时前`
  return `${Math.floor(diff / (24 * 60 * minute))} 天前`
}
