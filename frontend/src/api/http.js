/**
 * HTTP 请求封装。依据 backend/接口说明.md：
 * - 1.1 基础路径 /api，JSON
 * - 1.2 统一响应 { code, message, data }，code 为 0 表示成功
 * - 1.6 认证方式：请求头 Authorization: Bearer <token>
 * 成功时直接返回 data；失败统一转换为 ApiError，提示文字为后端 message。
 */
import axios from 'axios'
import { ApiError, extractBackendMessage, fallbackMessage, classify } from './errors'
import { getCredential } from '../stores/session'

const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 15000,
})

http.interceptors.request.use((config) => {
  const token = getCredential()
  if (token) config.headers.Authorization = `Bearer ${token}`
  // 去掉空查询参数，避免把 '' 传给后端
  if (config.params) {
    const p = {}
    for (const [k, v] of Object.entries(config.params)) {
      if (v !== '' && v !== null && v !== undefined) p[k] = v
    }
    config.params = p
  }
  return config
})

let onUnauthenticated = null
export function setUnauthenticatedHandler(fn) { onUnauthenticated = fn }

function isLoginRequest(config) {
  return !!config && typeof config.url === 'string' && config.url.includes('/auth/login')
}

http.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 0) return body.data
      return Promise.reject(new ApiError({
        message: extractBackendMessage(body) || fallbackMessage(response.status),
        status: response.status,
        code: body.code,
        body,
        kind: classify(response.status, body.code),
      }))
    }
    return body
  },
  (error) => {
    if (!error.response) {
      return Promise.reject(new ApiError({ message: '无法连接服务器，请检查网络或后端服务是否启动', kind: 'network' }))
    }
    const { status, data } = error.response
    const code = data && typeof data === 'object' ? data.code : undefined
    const kind = classify(status, code)
    const apiError = new ApiError({
      message: extractBackendMessage(data) || fallbackMessage(status),
      status,
      code,
      body: data,
      kind,
    })
    // 登录接口本身返回 401（账号或密码错误、账号停用）时不跳转，由登录页显示提示
    if (kind === 'unauthenticated' && onUnauthenticated && !isLoginRequest(error.config)) onUnauthenticated(apiError)
    return Promise.reject(apiError)
  },
)

export default http
