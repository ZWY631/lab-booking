import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { roleHas } from '../constants/permissions'
import { homePathFor } from '../constants/roles'
import { PERMISSIONS as P } from '../constants/permissions'

// meta.permission：访问该路由所需权限（见 04-系统总体设计.md 第 3.2 节）
// meta.public：无需登录
const routes = [
  { path: '/login', name: 'login', component: () => import('../views/Login.vue'), meta: { public: true, title: '登录' } },
  {
    path: '/',
    component: () => import('../layouts/MainLayout.vue'),
    children: [
      { path: '', name: 'home', redirect: () => homePathFor(useAuthStore().role) },

      // 三类角色共用
      { path: 'equipment', name: 'equipment', component: () => import('../views/equipment/EquipmentList.vue'), meta: { title: '设备查询', permission: P.EQUIPMENT_VIEW } },
      { path: 'equipment/:id', name: 'equipment-detail', component: () => import('../views/equipment/EquipmentDetail.vue'), meta: { title: '设备详情与占用时段', permission: P.EQUIPMENT_VIEW } },
      { path: 'consumables', name: 'consumables', component: () => import('../views/consumable/ConsumableCatalog.vue'), meta: { title: '耗材目录', permission: P.CONSUMABLE_VIEW } },
      { path: 'password', name: 'password', component: () => import('../views/account/ChangePassword.vue'), meta: { title: '修改密码' } },

      // 学生、教师（申请人）
      { path: 'reservations/apply', name: 'reservation-apply', component: () => import('../views/reservation/ReservationApply.vue'), meta: { title: '预约申请', permission: P.RESERVATION_APPLY } },
      { path: 'reservations/mine', name: 'reservation-mine', component: () => import('../views/reservation/MyReservations.vue'), meta: { title: '我的预约', permission: P.RESERVATION_VIEW_OWN } },
      { path: 'usage/mine', name: 'usage-mine', component: () => import('../views/usage/MyUsageRecords.vue'), meta: { title: '我的使用记录', permission: P.USAGE_VIEW_OWN } },
      { path: 'stock/my-receipts', name: 'my-receipts', component: () => import('../views/stock/MyReceipts.vue'), meta: { title: '我的领用记录', permission: P.STOCK_TXN_VIEW_OWN } },

      // 教师、管理员
      { path: 'stats', name: 'stats', component: () => import('../views/stats/Statistics.vue'), meta: { title: '统计分析', permission: P.STATS_VIEW } },

      // 实验室管理员
      { path: 'admin/equipment', name: 'admin-equipment', component: () => import('../views/equipment/EquipmentManage.vue'), meta: { title: '设备信息维护', permission: P.EQUIPMENT_MANAGE } },
      { path: 'admin/reservations', name: 'admin-reservations', component: () => import('../views/reservation/AllReservations.vue'), meta: { title: '全部预约', permission: P.RESERVATION_VIEW_ALL } },
      { path: 'admin/audit', name: 'admin-audit', component: () => import('../views/reservation/ReservationAudit.vue'), meta: { title: '预约审核', permission: P.RESERVATION_AUDIT } },
      { path: 'admin/usage', name: 'admin-usage', component: () => import('../views/usage/UsageRegister.vue'), meta: { title: '使用登记', permission: P.USAGE_REGISTER } },
      { path: 'admin/consumables', name: 'admin-consumables', component: () => import('../views/consumable/ConsumableManage.vue'), meta: { title: '耗材信息维护', permission: P.CONSUMABLE_MANAGE } },
      { path: 'admin/stock-in', name: 'admin-stock-in', component: () => import('../views/stock/StockIn.vue'), meta: { title: '耗材入库', permission: P.STOCK_IN } },
      { path: 'admin/stock-out', name: 'admin-stock-out', component: () => import('../views/stock/StockOut.vue'), meta: { title: '耗材出库', permission: P.STOCK_OUT } },
      { path: 'admin/transactions', name: 'admin-transactions', component: () => import('../views/stock/StockTransactions.vue'), meta: { title: '出入库流水与冲销', permission: P.STOCK_TXN_VIEW_ALL } },
      { path: 'admin/alerts', name: 'admin-alerts', component: () => import('../views/stock/StockAlerts.vue'), meta: { title: '库存预警', permission: P.STOCK_ALERT } },
      { path: 'admin/users', name: 'admin-users', component: () => import('../views/user/UserManage.vue'), meta: { title: '用户管理', permission: P.USER_MANAGE } },

      { path: '403', name: 'forbidden', component: () => import('../views/Forbidden.vue'), meta: { title: '无权访问' } },
    ],
  },
  { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('../views/NotFound.vue'), meta: { public: true, title: '页面不存在' } },
]

const router = createRouter({ history: createWebHistory(), routes })

router.beforeEach((to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    if (to.name === 'login' && auth.isLoggedIn) return homePathFor(auth.role)
    return true
  }
  if (!auth.isLoggedIn) return { name: 'login', query: { redirect: to.fullPath } }
  if (to.meta.permission && !roleHas(auth.role, to.meta.permission)) return { name: 'forbidden' }
  return true
})

router.afterEach((to) => {
  document.title = (to.meta.title ? to.meta.title + ' - ' : '') + '实验室设备预约与耗材管理系统'
})

export default router
