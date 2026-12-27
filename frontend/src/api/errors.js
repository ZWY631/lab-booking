/**
 * 统一错误类型与“后端提示文字”的提取。
 *
 * 依据 backend/接口说明.md：
 * - 1.2 统一响应结构 { code, message, data }，message 为“中文提示，可直接展示给用户”
 * - 1.3 HTTP 状态码：401 未登录，403 越权，409 业务规则冲突（时段冲突、库存不足等）
 * - 1.5 参数校验失败时 data 可为 { errors: [{ field, message }] }
 *
 * 页面不直接解析后端响应；预约冲突、库存不足、越权等失败都经过 extractBackendMessage() 取出 message，
 * 再由 utils/feedback.js 显示给用户。
 */

export class ApiError extends Error {
  constructor({ message, status, code, body, kind = 'business' }) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.body = body
    this.kind = kind
  }
}

/**
 * 从后端响应体中取出提示文字。
 * @param {any} body 后端响应体
 * @returns {string}
 */
export function extractBackendMessage(body) {
  if (!body || typeof body !== 'object') return ''
  let msg = typeof body.message === 'string' ? body.message : ''
  const errors = body.data && Array.isArray(body.data.errors) ? body.data.errors : null
  if (errors && errors.length) {
    const detail = errors.map((e) => e && e.message).filter(Boolean).join('；')
    if (detail) msg = msg ? `${msg}：${detail}` : detail
  }
  return msg
}

/** 取不到后端提示时的兜底文字（前端自己的文字，不是后端返回） */
export function fallbackMessage(status) {
  if (status === 401) return '登录已失效或尚未登录，请重新登录'
  if (status === 403) return '没有权限执行该操作'
  if (status >= 500) return '服务器处理失败，请稍后重试'
  return '操作失败，请稍后重试'
}

/** 按 HTTP 状态码和业务码归类（接口说明 1.3、1.4） */
export function classify(status, code) {
  if (status === 401) return 'unauthenticated'
  if (status === 403) return 'forbidden'
  return 'business'
}
