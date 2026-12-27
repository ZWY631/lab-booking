// 预约。依据 backend/接口说明.md 第 8 节。
import http from './http'

/** 8.2 POST /api/reservations/conflict-check */
export function checkReservationConflict(body) {
  return http.post('/reservations/conflict-check', body)
}

/** 8.3 POST /api/reservations */
export function submitReservation(form) {
  return http.post('/reservations', form)
}

/** 8.4 GET /api/reservations/mine */
export function listMyReservations(query) {
  return http.get('/reservations/mine', { params: query })
}

/** 8.6 GET /api/reservations/{id} */
export function getReservation(id) {
  return http.get(`/reservations/${id}`)
}

/** 8.7 GET /api/reservations/{id}/status-logs */
export function getReservationStatusLogs(id) {
  return http.get(`/reservations/${id}/status-logs`)
}

/** 8.8 POST /api/reservations/{id}/cancel（申请人，原因可选） */
export function cancelMyReservation(id, reason) {
  return http.post(`/reservations/${id}/cancel`, { reason: reason || null })
}

/** 8.5 GET /api/reservations */
export function listAllReservations(query) {
  return http.get('/reservations', { params: query })
}

/** 8.5 待审核列表：GET /api/reservations?status=PENDING */
export function listPendingReservations(query) {
  return http.get('/reservations', { params: { ...query, status: 'PENDING' } })
}

/** 8.9 POST /api/reservations/{id}/audit，action=APPROVE */
export function approveReservation(id, comment) {
  return http.post(`/reservations/${id}/audit`, { action: 'APPROVE', comment: comment || null })
}

/** 8.9 POST /api/reservations/{id}/audit，action=REJECT，comment 必填 */
export function rejectReservation(id, reason) {
  return http.post(`/reservations/${id}/audit`, { action: 'REJECT', comment: reason })
}

/** 8.8 POST /api/reservations/{id}/cancel（管理员，原因必填） */
export function cancelReservationByAdmin(id, reason) {
  return http.post(`/reservations/${id}/cancel`, { reason })
}
