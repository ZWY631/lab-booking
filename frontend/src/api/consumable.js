// 耗材。依据 backend/接口说明.md 第 10 节。
import http from './http'

/** 10.3 GET /api/consumables */
export function listConsumables(query) {
  return http.get('/consumables', { params: query })
}

/** 10.4 GET /api/consumables/{id} */
export function getConsumable(id) {
  return http.get(`/consumables/${id}`)
}

/** 10.2 GET /api/consumable-categories */
export function listConsumableCategories() {
  return http.get('/consumable-categories')
}

/** 10.5 POST /api/consumables */
export function createConsumable(form) {
  return http.post('/consumables', form)
}

/** 10.6 PUT /api/consumables/{id}（含 warningThreshold） */
export function updateConsumable(id, form) {
  return http.put(`/consumables/${id}`, form)
}

/** 10.7 PUT /api/consumables/{id}/status */
export function changeConsumableStatus(id, status) {
  return http.put(`/consumables/${id}/status`, { status })
}

/** 10.8 DELETE /api/consumables/{id} */
export function deleteConsumable(id) {
  return http.delete(`/consumables/${id}`)
}
