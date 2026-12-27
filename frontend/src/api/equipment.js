// 设备与实验室。依据 backend/接口说明.md 第 6.2、7 节。
import http from './http'

/** 7.2 GET /api/equipment */
export function listEquipment(query) {
  return http.get('/equipment', { params: query })
}

/** 7.3 GET /api/equipment/{id} */
export function getEquipment(id) {
  return http.get(`/equipment/${id}`)
}

/** 7.4 GET /api/equipment/{id}/occupancy?date= */
export function getEquipmentOccupancy(id, date) {
  return http.get(`/equipment/${id}/occupancy`, { params: { date } })
}

/** 6.2 GET /api/laboratories */
export function listLaboratories(status) {
  return http.get('/laboratories', { params: { status } })
}

/** 7.5 POST /api/equipment */
export function createEquipment(form) {
  return http.post('/equipment', form)
}

/** 7.6 PUT /api/equipment/{id} */
export function updateEquipment(id, form) {
  return http.put(`/equipment/${id}`, form)
}

/** 7.7 PUT /api/equipment/{id}/status，返回 { equipment, affectedReservations } */
export function changeEquipmentStatus(id, status) {
  return http.put(`/equipment/${id}/status`, { status })
}

/** 7.8 DELETE /api/equipment/{id} */
export function deleteEquipment(id) {
  return http.delete(`/equipment/${id}`)
}
