import { ElMessage } from 'element-plus'
import { API_BASE_URL } from '@/config'

export interface ApiResult<T> {
  code: number
  msg: string
  data: T | null
}

const TOKEN_KEY = 'unilink_admin_token'

const CODE_SUCCESS = 0
const CODE_UNAUTHORIZED = 40100

export function getToken(): string {
  return window.localStorage.getItem(TOKEN_KEY) ?? ''
}

export function setToken(token: string): void {
  window.localStorage.setItem(TOKEN_KEY, token)
}

export function clearToken(): void {
  window.localStorage.removeItem(TOKEN_KEY)
}

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'DELETE'

interface RequestOptions {
  url: string
  method?: HttpMethod
  data?: unknown
  showErr?: boolean
}

export async function request<T>(options: RequestOptions): Promise<T> {
  const headers: Record<string, string> = {}
  const token = getToken()
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }
  let body: string | undefined
  if (options.data !== undefined) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(options.data)
  }
  let res: Response
  try {
    res = await fetch(`${API_BASE_URL}${options.url}`, {
      method: options.method ?? 'GET',
      headers,
      body,
    })
  } catch (e) {
    if (options.showErr !== false) {
      ElMessage.error('网络连接失败，请检查服务端是否启动')
    }
    throw e
  }
  if (!res.ok) {
    if (options.showErr !== false) {
      ElMessage.error(`请求失败（HTTP ${res.status}）`)
    }
    throw new Error(`HTTP ${res.status}`)
  }
  const result = (await res.json()) as ApiResult<T>
  if (result.code === CODE_SUCCESS) {
    return result.data as T
  }
  if (result.code === CODE_UNAUTHORIZED) {
    clearToken()
    if (options.showErr !== false) {
      ElMessage.error(result.msg || '请先登录')
    }
    window.location.hash = '#/login'
    throw new Error(result.msg || '请先登录')
  }
  if (options.showErr !== false) {
    ElMessage.error(result.msg || '请求失败')
  }
  throw new Error(result.msg || '请求失败')
}
