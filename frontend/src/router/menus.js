// 三类角色的菜单。每项的 permission 对应 constants/permissions.js，菜单按当前角色的权限过滤。
import { PERMISSIONS as P } from '../constants/permissions'

export const MENUS = [
  { path: '/equipment', title: '设备查询', permission: P.EQUIPMENT_VIEW, hideIf: P.EQUIPMENT_MANAGE, icon: 'Monitor' },
  { path: '/reservations/apply', title: '预约申请', permission: P.RESERVATION_APPLY, icon: 'Calendar' },
  { path: '/reservations/mine', title: '我的预约', permission: P.RESERVATION_VIEW_OWN, icon: 'Tickets' },
  { path: '/usage/mine', title: '我的使用记录', permission: P.USAGE_VIEW_OWN, icon: 'Clock' },
  { path: '/consumables', title: '耗材目录', permission: P.CONSUMABLE_VIEW, hideIf: P.CONSUMABLE_MANAGE, icon: 'Box' },
  { path: '/stock/my-receipts', title: '我的领用记录', permission: P.STOCK_TXN_VIEW_OWN, icon: 'Document' },

  { path: '/admin/equipment', title: '设备信息维护', permission: P.EQUIPMENT_MANAGE, icon: 'Monitor' },
  { path: '/admin/reservations', title: '全部预约', permission: P.RESERVATION_VIEW_ALL, icon: 'Tickets' },
  { path: '/admin/audit', title: '预约审核', permission: P.RESERVATION_AUDIT, icon: 'Checked' },
  { path: '/admin/usage', title: '使用登记', permission: P.USAGE_REGISTER, icon: 'Clock' },
  { path: '/admin/consumables', title: '耗材信息维护', permission: P.CONSUMABLE_MANAGE, icon: 'Box' },
  { path: '/admin/stock-in', title: '耗材入库', permission: P.STOCK_IN, icon: 'Download' },
  { path: '/admin/stock-out', title: '耗材出库', permission: P.STOCK_OUT, icon: 'Upload' },
  { path: '/admin/transactions', title: '出入库流水与冲销', permission: P.STOCK_TXN_VIEW_ALL, icon: 'Document' },
  { path: '/admin/alerts', title: '库存预警', permission: P.STOCK_ALERT, icon: 'Bell' },
  { path: '/admin/users', title: '用户管理', permission: P.USER_MANAGE, icon: 'User' },

  { path: '/stats', title: '统计分析', permission: P.STATS_VIEW, icon: 'DataAnalysis' },
  { path: '/password', title: '修改密码', permission: null, icon: 'Lock' },
]
