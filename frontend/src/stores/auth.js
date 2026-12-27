import { defineStore } from 'pinia'
import { authApi } from '../api'
import { loadSession, saveSession, clearSession } from './session'
import { roleHas } from '../constants/permissions'
import { ROLES } from '../constants/roles'

const saved = loadSession()

export const useAuthStore = defineStore('auth', {
  state: () => ({
    credential: saved?.credential ?? null, // 接口说明 5.1 的 token
    user: saved?.user ?? null, // { id, username, realName, role, roleName }，role 取自 roleCode
    permissions: saved?.permissions ?? [], // 接口说明 5.1 返回的权限编码，仅供参考；菜单与路由按本地权限矩阵（04 第 3.2 节）
  }),
  getters: {
    isLoggedIn: (s) => !!s.credential && !!s.user && !!s.user.role,
    role: (s) => s.user?.role ?? null,
    displayName: (s) => s.user?.realName || s.user?.username || '',
    isAdmin: (s) => s.user?.role === ROLES.LAB_ADMIN,
    isApplicant: (s) => s.user?.role === ROLES.STUDENT || s.user?.role === ROLES.TEACHER,
  },
  actions: {
    can(permission) {
      return roleHas(this.role, permission)
    },
    /** 登录。失败时抛出 ApiError，由登录页显示后端 message（账号或密码错误、账号已停用） */
    async login(form) {
      const data = await authApi.login(form)
      const u = data?.user || {}
      this.credential = data?.token ?? null
      this.user = { id: u.id, username: u.username, realName: u.realName, role: u.roleCode, roleName: u.roleName }
      this.permissions = Array.isArray(data?.permissions) ? data.permissions : []
      saveSession({ credential: this.credential, user: this.user, permissions: this.permissions })
    },
    async logout() {
      try {
        await authApi.logout()
      } catch {
        // 退出接口失败也清除本地会话
      }
      this.clear()
    },
    clear() {
      this.credential = null
      this.user = null
      this.permissions = []
      clearSession()
    },
  },
})
