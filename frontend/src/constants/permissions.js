// 权限编码与角色对应关系，依据 requirements/04-系统总体设计.md 第 3.2 节角色-功能矩阵，
// 编码名称沿用 database/表结构说明.md 第 15 节。前端只用于菜单、路由和按钮的显示控制，安全校验以后端为准。
import { ROLES } from './roles'

const S = ROLES.STUDENT
const T = ROLES.TEACHER
const A = ROLES.LAB_ADMIN

export const PERMISSIONS = Object.freeze({
  EQUIPMENT_VIEW: 'equipment:view',
  EQUIPMENT_MANAGE: 'equipment:manage',
  RESERVATION_APPLY: 'reservation:apply',
  RESERVATION_VIEW_OWN: 'reservation:view_own',
  RESERVATION_CANCEL_OWN: 'reservation:cancel_own',
  RESERVATION_VIEW_ALL: 'reservation:view_all',
  RESERVATION_AUDIT: 'reservation:audit',
  RESERVATION_CANCEL_ALL: 'reservation:cancel_all',
  USAGE_VIEW_OWN: 'usage:view_own',
  USAGE_REGISTER: 'usage:register',
  USAGE_VIEW_ALL: 'usage:view_all',
  CONSUMABLE_VIEW: 'consumable:view',
  CONSUMABLE_MANAGE: 'consumable:manage',
  STOCK_IN: 'stock:in',
  STOCK_OUT: 'stock:out',
  STOCK_REVERSE: 'stock:reverse',
  STOCK_TXN_VIEW_OWN: 'stock:txn_view_own',
  STOCK_TXN_VIEW_ALL: 'stock:txn_view_all',
  STOCK_ALERT: 'stock:alert',
  STATS_VIEW: 'stats:view',
  USER_MANAGE: 'user:manage',
})

export const ROLE_PERMISSIONS = Object.freeze({
  [S]: [
    'equipment:view',
    'reservation:apply', 'reservation:view_own', 'reservation:cancel_own',
    'usage:view_own',
    'consumable:view', 'stock:txn_view_own',
  ],
  [T]: [
    'equipment:view',
    'reservation:apply', 'reservation:view_own', 'reservation:cancel_own',
    'usage:view_own',
    'consumable:view', 'stock:txn_view_own',
    'stats:view',
  ],
  [A]: [
    'equipment:view', 'equipment:manage',
    'reservation:view_all', 'reservation:audit', 'reservation:cancel_all',
    'usage:register', 'usage:view_all',
    'consumable:view', 'consumable:manage',
    'stock:in', 'stock:out', 'stock:reverse', 'stock:txn_view_all', 'stock:alert',
    'stats:view',
    'user:manage',
  ],
})

export function roleHas(role, permission) {
  if (!permission) return true
  return (ROLE_PERMISSIONS[role] || []).includes(permission)
}
