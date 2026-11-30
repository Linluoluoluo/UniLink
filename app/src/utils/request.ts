import { API_BASE_URL } from '@/config'

export interface ApiResult<T> {
  code: number
  msg: string
  data: T | null
}

const TOKEN_KEY = 'unilink_token'

const CODE_SUCCESS = 0
const CODE_UNAUTHORIZED = 40100
// uni.request 默认 60 秒超时；网络被代理 / VPN 黑洞时按钮会卡在「发送中」整整一分钟。
const REQUEST_TIMEOUT_MS = 20000
const UPLOAD_TIMEOUT_MS = 60000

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
      timeout: REQUEST_TIMEOUT_MS,
      success: resolve,
      fail: reject,
    })
  })
}

// 文案里不要出现「数字 + 秒」，验证码倒计时会把它当成服务端的重试等待时间解析。
function networkErrorMessage(err: unknown): string {
  const timedOut =
    typeof err === 'object' && err !== null && 'errMsg' in err && String(err.errMsg).includes('timeout')
  return timedOut ? '网络连接超时，请检查网络或代理后重试' : '网络连接失败，请检查网络或代理后重试'
}

function networkFailure(err: unknown, showErrToast: boolean): Error {
  const msg = networkErrorMessage(err)
  if (showErrToast) {
    uni.showToast({ title: msg, icon: 'none', duration: 3000 })
  }
  return new Error(msg)
}

function unwrap<T>(statusCode: number, data: unknown, showErrToast: boolean): T {
  if (statusCode < 200 || statusCode >= 300) {
    const msg = `网络请求失败（HTTP ${statusCode}）`
    if (showErrToast) {
      uni.showToast({ title: msg, icon: 'none' })
    }
    throw new Error(msg)
  }
  const body = data as ApiResult<T>
  if (body.code === CODE_SUCCESS) {
    return body.data as T
  }
  if (body.code === CODE_UNAUTHORIZED) {
    clearToken()
    if (showErrToast) {
      uni.showToast({ title: body.msg || '请先登录', icon: 'none' })
    }
    uni.reLaunch({ url: '/pages/auth/login' })
    throw new Error(body.msg || '请先登录')
  }
  if (showErrToast) {
    uni.showToast({ title: body.msg || '请求失败', icon: 'none' })
  }
  throw new Error(body.msg || '请求失败')
}

export async function request<T>(options: RequestOptions): Promise<T> {
  let res: UniApp.RequestSuccessCallbackResult
  try {
    res = await rawRequest(options)
  } catch (err) {
    throw networkFailure(err, options.showErrToast !== false)
  }
  return unwrap<T>(res.statusCode, res.data, options.showErrToast !== false)
}

/** 上传文件（multipart），同样带登录态并按统一响应 R 解析。 */
export async function upload<T>(url: string, filePath: string, showErrToast = true): Promise<T> {
  let res: UniApp.UploadFileSuccessCallbackResult
  try {
    res = await new Promise<UniApp.UploadFileSuccessCallbackResult>((resolve, reject) => {
      const header: Record<string, string> = {}
      const token = getToken()
      if (token) {
        header.Authorization = `Bearer ${token}`
      }
      uni.uploadFile({
        url: `${API_BASE_URL}${url}`,
        filePath,
        name: 'file',
        header,
        timeout: UPLOAD_TIMEOUT_MS,
        success: resolve,
        fail: reject,
      })
    })
  } catch (err) {
    throw networkFailure(err, showErrToast)
  }
  let body: unknown = null
  try {
    body = JSON.parse(res.data)
  } catch (err) {
    console.error(err)
  }
  return unwrap<T>(res.statusCode, body ?? {}, showErrToast)
}

/** 后端返回的相对资源路径（如私聊图片 /chat/images/xx.jpg）转成可直接访问的地址。 */
export function resolveApiUrl(path: string): string {
  return /^https?:\/\//.test(path) ? path : `${API_BASE_URL}${path}`
}
