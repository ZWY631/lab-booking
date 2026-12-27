/**
 * 统一的错误显示路径。
 * 页面在 catch 中调用 showError(err)，即可把后端返回的提示（预约冲突、库存不足、越权等）显示给用户。
 * 同时写入 errorBanner，供布局顶部的提示条显示，避免消息一闪而过看不到。
 */
import { reactive } from 'vue'
import { ElMessage } from 'element-plus'

export const errorBanner = reactive({ visible: false, message: '', kind: '' })

export function messageOf(err) {
  if (!err) return '操作失败'
  if (typeof err === 'string') return err
  return err.message || '操作失败，请稍后重试'
}

export function showError(err) {
  const message = messageOf(err)
  const kind = err?.kind || 'business'
  errorBanner.visible = true
  errorBanner.message = message
  errorBanner.kind = kind
  if (kind === 'pending') ElMessage.warning(message)
  else ElMessage.error(message)
  return message
}

export function clearError() {
  errorBanner.visible = false
  errorBanner.message = ''
  errorBanner.kind = ''
}

export function showSuccess(message) {
  clearError()
  ElMessage.success(message)
}
