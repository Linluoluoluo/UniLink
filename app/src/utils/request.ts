import { API_BASE_URL } from '@/config'

export interface ApiResult<T> {
  code: number
  msg: string
  data: T | null
}

const TOKEN_KEY = 'unilink_token'

const CODE_SUCCESS = 0
const CODE_UNAUTHORIZED = 40100

export function getToken(): string {
  return (uni.getStorageSync(TOKEN_KEY) || '') as string
}

export function setToken(token: string): void {
  uni.setStorageSync(TOKEN_KEY, token)
}

export function clearToken(): void {
  uni.removeStorageSync(TOKEN_KEY)
}

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'DELETE'

interface RequestOptions {
  url: string
  method?: HttpMethod
  data?: Record<string, unknown> | unknown[]
  header?: Record<string, string>
  showErrToast?: boolean
}

function rawRequest(
  options: RequestOptions
): Promise<UniApp.RequestSuccessCallbackResult> {
  return new Promise((resolve, reject) => {
    const header: Record<string, string> = { ...options.header }
    const token = getToken()
    if (token) {
      header.Authorization = `Bearer ${token}`
    }
    uni.request({
      url: `${API_BASE_URL}${options.url}`,
      method: options.method ?? 'GET',
      data: options.data,
      header,
      success: resolve,
      fail: reject,
    })
  })
}

export async function request<T>(options: RequestOptions): Promise<T> {
  const res = await rawRequest(options)
  if (res.statusCode < 200 || res.statusCode >= 300) {
    const msg = `网络请求失败（HTTP ${res.statusCode}）`
    if (options.showErrToast !== false) {
      uni.showToast({ title: msg, icon: 'none' })
    }
    throw new Error(msg)
  }
  const body = res.data as ApiResult<T>
  if (body.code === CODE_SUCCESS) {
    return body.data as T
  }
  if (body.code === CODE_UNAUTHORIZED) {
    clearToken()
    if (options.showErrToast !== false) {
      uni.showToast({ title: body.msg || '请先登录', icon: 'none' })
    }
    uni.reLaunch({ url: '/pages/auth/login' })
    throw new Error(body.msg || '请先登录')
  }
  if (options.showErrToast !== false) {
    uni.showToast({ title: body.msg || '请求失败', icon: 'none' })
  }
  throw new Error(body.msg || '请求失败')
}
