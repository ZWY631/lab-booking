// 出入库、冲销与库存预警。依据 backend/接口说明.md 第 6.3、11 节。
import http from './http'

/** 11.2 POST /api/stock/in */
export function stockIn(form) {
  return http.post('/stock/in', form)
}

/** 11.3 POST /api/stock/out */
export function stockOut(form) {
  return http.post('/stock/out', form)
}

/** 11.4 POST /api/stock/transactions/{id}/reverse */
export function reverseTransaction(txnId, reason) {
  return http.post(`/stock/transactions/${txnId}/reverse`, { reason })
}

/** 11.5 GET /api/stock/transactions */
export function listStockTransactions(query) {
  return http.get('/stock/transactions', { params: query })
}

/** 11.6 GET /api/stock/transactions/mine */
export function listMyReceipts(query) {
  return http.get('/stock/transactions/mine', { params: query })
}

/** 6.3 GET /api/users/options 学生、教师简表 */
export function listReceivers(keyword, roleCode) {
  return http.get('/users/options', { params: { keyword, roleCode } })
}

/** 11.7 GET /api/stock/warnings */
export function listStockAlerts(query) {
  return http.get('/stock/warnings', { params: query })
}

/** 11.8 GET /api/stock/alerts */
export function listStockAlertHistory(query) {
  return http.get('/stock/alerts', { params: query })
}
