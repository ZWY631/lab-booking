<template>
  <el-container class="layout">
    <el-aside width="220px" class="aside">
      <div class="brand">实验室设备预约<br />与耗材管理系统</div>
      <el-menu :default-active="activeMenu" router class="menu" background-color="#1f2d3d" text-color="#c0c4cc" active-text-color="#ffd04b">
        <el-menu-item v-for="m in menus" :key="m.path" :index="m.path">
          <el-icon><component :is="icons[m.icon] || icons.Menu" /></el-icon>
          <span>{{ m.title }}</span>
        </el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="header">
        <span class="title">{{ route.meta.title }}</span>
        <div class="user">
          <el-tag :type="roleTagType" effect="plain">{{ roleLabel(auth.role) }}</el-tag>
          <span class="name">{{ auth.displayName }}</span>
          <el-button link type="primary" @click="router.push('/password')">修改密码</el-button>
          <el-button link type="danger" @click="onLogout">退出登录</el-button>
        </div>
      </el-header>
      <el-main class="main">
        <el-alert
          v-if="errorBanner.visible"
          :title="errorBanner.message"
          :type="errorBanner.kind === 'pending' ? 'warning' : 'error'"
          show-icon
          class="error-banner"
          @close="clearError"
        />
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import * as icons from '@element-plus/icons-vue'
import { useAuthStore } from '../stores/auth'
import { MENUS } from '../router/menus'
import { roleHas } from '../constants/permissions'
import { roleLabel, ROLES } from '../constants/roles'
import { errorBanner, clearError } from '../utils/feedback'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const menus = computed(() =>
  MENUS.filter((m) => roleHas(auth.role, m.permission) && !(m.hideIf && roleHas(auth.role, m.hideIf))),
)

const activeMenu = computed(() => {
  const p = route.path
  if (p.startsWith('/equipment/')) return auth.can('equipment:manage') ? '/admin/equipment' : '/equipment'
  if (p.startsWith('/admin/usage')) return '/admin/usage'
  return p
})

const roleTagType = computed(() =>
  auth.role === ROLES.LAB_ADMIN ? 'danger' : auth.role === ROLES.TEACHER ? 'warning' : 'success',
)

watch(() => route.fullPath, () => clearError())

async function onLogout() {
  await auth.logout()
  router.replace('/login')
}
</script>

<style scoped>
.layout { height: 100%; }
.aside { background: #1f2d3d; display: flex; flex-direction: column; }
.brand { color: #fff; font-weight: 600; text-align: center; padding: 18px 8px; line-height: 1.5; border-bottom: 1px solid #2c3e50; }
.menu { border-right: none; flex: 1; overflow-y: auto; }
.header { background: #fff; display: flex; align-items: center; justify-content: space-between; border-bottom: 1px solid #e4e7ed; }
.header .title { font-size: 16px; font-weight: 600; }
.user { display: flex; align-items: center; gap: 12px; }
.user .name { color: #606266; }
.main { padding: 16px; }
.error-banner { margin-bottom: 12px; }
</style>
