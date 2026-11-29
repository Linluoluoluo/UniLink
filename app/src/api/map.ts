import { request } from '@/utils/request'

export interface PageResult<T> { items: T[]; total: number; page: number; pageSize: number }
export type MapMode = 'all' | 'capsule'
export interface MapPlace { id: string; name: string; lng: number; lat: number }
export interface MapPost {
  id: string; title: string; content: string | null; locationName: string | null
  locationText: string | null; lng: number | null; lat: number | null
  tags: string[]; images: string[]; visibilityMode: string
  capsuleVisibleAt: string | null; expiresAt: string; createdAt: string
  authorNickname: string | null; likeCount: number; likedByMe: boolean; commentCount: number; mine: boolean
}
export interface MapComment {
  id: string; nickname: string; content: string; replyToName: string | null; mine: boolean; createdAt: string
}
export interface CreateMap {
  title: string; content: string; visibilityMode: string; capsuleVisibleAt: string | null
  locationName: string | null; locationText: string | null; lng: number | null; lat: number | null
  images: string[]; tags: string[]
}
export interface ReunionMember { userId: string; nickname: string }
export interface ReunionPost {
  id: string; title: string; content: string | null; activityTime: string; endTime: string
  locationText: string; capacity: number; joinedCount: number; allowStudent: boolean
  status: string; joined: boolean; organizer: boolean; authorNickname: string; members: ReunionMember[]
}
export interface CreateReunion {
  title: string; content: string; activityTime: string; endTime?: string; locationText: string
  capacity: number; allowStudent: boolean
}
export function listMapPosts(mode: MapMode, tag: string, page: number) {
  return request<PageResult<MapPost>>({ url: '/map/posts', data: { mode, tag, page, pageSize: 20 } })
}
export function getMapPost(id: string) { return request<MapPost>({ url: `/map/posts/${id}` }) }
export function createMapPost(data: CreateMap) { return request<MapPost>({ url: '/map/posts', method: 'POST', data: { ...data } }) }
export function likeMapPost(id: string) { return request<MapPost>({ url: `/map/posts/${id}/like`, method: 'POST' }) }
export function unlikeMapPost(id: string) { return request<MapPost>({ url: `/map/posts/${id}/like`, method: 'DELETE' }) }
export function listMapComments(id: string) { return request<MapComment[]>({ url: `/map/posts/${id}/comments` }) }
export function commentMapPost(id: string, content: string, replyToId: string | null) {
  return request<MapComment>({ url: `/map/posts/${id}/comments`, method: 'POST', data: { content, replyToId } })
}
export function listPlaces() { return request<MapPlace[]>({ url: '/map/places' }) }
export function listTags() { return request<string[]>({ url: '/map/tags' }) }
export function listUnlockedCapsules() { return request<MapPost[]>({ url: '/map/capsules/unlocked' }) }
export function listReunions(mode: 'active' | 'mine' | 'participating', page: number) {
  return request<PageResult<ReunionPost>>({ url: '/reunion/posts', data: { mode, page, pageSize: 20 } })
}
export function getReunion(id: string) { return request<ReunionPost>({ url: `/reunion/posts/${id}` }) }
export function createReunion(data: CreateReunion) { return request<ReunionPost>({ url: '/reunion/posts', method: 'POST', data: { ...data } }) }
export function joinReunion(id: string) { return request<ReunionPost>({ url: `/reunion/posts/${id}/join`, method: 'POST' }) }
export function leaveReunion(id: string) { return request<ReunionPost>({ url: `/reunion/posts/${id}/join`, method: 'DELETE' }) }
