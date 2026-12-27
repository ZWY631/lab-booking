// 使用登记。依据 backend/接口说明.md 第 9 节。
import http from './http'

/** 9.2 POST /api/reservations/{id}/usage/start */
export function registerUsageStart(reservationId, form) {
  return http.post(`/reservations/${reservationId}/usage/start`, form)
}

/** 9.3 POST /api/reservations/{id}/usage/finish */
export function registerUsageEnd(reservationId, form) {
  return http.post(`/reservations/${reservationId}/usage/finish`, form)
}

/** 9.4 POST /api/reservations/{id}/no-show */
export function registerNoShow(reservationId, note) {
  return http.post(`/reservations/${reservationId}/no-show`, { note: note || null })
}

/** 9.5 GET /api/usage-records（管理员：全部） */
export function listAllUsageRecords(query) {
  return http.get('/usage-records', { params: query })
}

/** 9.5 GET /api/usage-records（学生、教师：后端只返回本人预约对应的记录） */
export function listMyUsageRecords(query) {
  return http.get('/usage-records', { params: query })
}

/** 9.6 GET /api/usage-records/{id} */
export function getUsageRecord(id) {
  return http.get(`/usage-records/${id}`)
}
