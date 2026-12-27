// 用户管理与院系。依据 backend/接口说明.md 第 6 节。
import http from './http'

/** 6.4 GET /api/users */
export function listUsers(query) {
  return http.get('/users', { params: query })
}

/** 6.1 GET /api/departments */
export function listDepartments() {
  return http.get('/departments')
}

/** 6.6 POST /api/users */
export function createUser(form) {
  return http.post('/users', form)
}

/** 6.7 PUT /api/users/{id} */
export function updateUser(id, form) {
  return http.put(`/users/${id}`, form)
}

/** 6.8 PUT /api/users/{id}/status */
export function changeUserStatus(id, status) {
  return http.put(`/users/${id}/status`, { status })
}

/** 6.9 PUT /api/users/{id}/password */
export function resetUserPassword(id, newPassword) {
  return http.put(`/users/${id}/password`, { newPassword })
}
