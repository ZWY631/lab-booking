// 统计分析。依据 backend/接口说明.md 第 12 节。
import http from './http'

/** 12.1 GET /api/statistics/equipment-utilization */
export function getEquipmentUtilization(query) {
  return http.get('/statistics/equipment-utilization', { params: query })
}

/** 12.2 GET /api/statistics/consumable-consumption */
export function getConsumableConsumption(query) {
  return http.get('/statistics/consumable-consumption', { params: query })
}
