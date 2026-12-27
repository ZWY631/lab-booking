// 登录与账号。依据 backend/接口说明.md 第 5 节。
import http from './http'

/** 5.1 POST /api/auth/login，返回 { token, tokenType, expiresIn, user, permissions } */
export function login(form) {
  return http.post('/auth/login', { username: form.username, password: form.password })
}

/** 5.2 POST /api/auth/logout */
export function logout() {
  return http.post('/auth/logout')
}

/** 5.3 GET /api/auth/me */
export function fetchCurrentUser() {
  return http.get('/auth/me')
}

/** 5.4 PUT /api/auth/password */
export function changePassword(form) {
  return http.put('/auth/password', { oldPassword: form.oldPassword, newPassword: form.newPassword })
}
