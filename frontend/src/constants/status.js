// 状态取值来自 database/表结构说明.md 的 CHECK 约束，仅用于显示中文标签和前端按钮的可用性判断。
// 若接口返回的状态表示方式不同，在 src/api/adapters.js 中转换。

export const RESERVATION_STATUS = Object.freeze({
  PENDING: { label: '待审核', type: 'warning', occupies: true },
  APPROVED: { label: '已通过', type: 'success', occupies: true },
  REJECTED: { label: '已驳回', type: 'danger', occupies: false },
  CANCELLED: { label: '已取消', type: 'info', occupies: false },
  IN_USE: { label: '使用中', type: 'primary', occupies: true },
  COMPLETED: { label: '已完成', type: 'success', occupies: true },
  NO_SHOW: { label: '爽约', type: 'danger', occupies: true },
})

export const EQUIPMENT_STATUS = Object.freeze({
  AVAILABLE: { label: '可用', type: 'success' },
  MAINTENANCE: { label: '维修中', type: 'warning' },
  DISABLED: { label: '停用', type: 'info' },
  SCRAPPED: { label: '报废', type: 'danger' },
})

export const CONSUMABLE_STATUS = Object.freeze({
  ACTIVE: { label: '启用', type: 'success' },
  DISABLED: { label: '停用', type: 'info' },
})

export const USER_STATUS = Object.freeze({
  ACTIVE: { label: '启用', type: 'success' },
  DISABLED: { label: '停用', type: 'info' },
})

export const TXN_TYPE = Object.freeze({
  IN: { label: '入库', type: 'success' },
  OUT: { label: '出库', type: 'warning' },
  IN_REVERSE: { label: '入库冲销', type: 'info' },
  OUT_REVERSE: { label: '出库冲销', type: 'info' },
})

export const CONDITION_BEFORE = Object.freeze({
  NORMAL: { label: '正常', type: 'success' },
  ABNORMAL: { label: '异常', type: 'danger' },
})

export const CONDITION_AFTER = Object.freeze({
  NORMAL: { label: '正常', type: 'success' },
  ABNORMAL: { label: '异常', type: 'warning' },
  DAMAGED: { label: '损坏', type: 'danger' },
})

export function statusMeta(dict, value) {
  if (value === undefined || value === null || value === '') return { label: '—', type: 'info' }
  return dict[value] || { label: String(value), type: 'info' }
}

export function optionsOf(dict) {
  return Object.entries(dict).map(([value, meta]) => ({ value, label: meta.label }))
}
