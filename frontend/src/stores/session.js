/**
 * 登录会话的本地保存。保存位置与格式是前端自己的实现，与后端无关。
 * 凭证的形式（JWT、会话 ID 等）由后端决定，这里按不透明值保存。
 */
const KEY = 'lab-booking.session'

export function loadSession() {
  try {
    const raw = sessionStorage.getItem(KEY)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

export function saveSession(session) {
  try { sessionStorage.setItem(KEY, JSON.stringify(session)) } catch { /* 忽略 */ }
}

export function clearSession() {
  try { sessionStorage.removeItem(KEY) } catch { /* 忽略 */ }
}

export function getCredential() {
  return loadSession()?.credential ?? null
}
