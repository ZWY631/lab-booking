<template>
  <el-result icon="warning" title="无权访问" sub-title="当前角色没有访问该页面的权限。">
    <template #extra>
      <el-button type="primary" @click="router.replace(homePathFor(auth.role))">返回首页</el-button>
    </template>
  </el-result>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { homePathFor } from '../constants/roles'
const router = useRouter()
const auth = useAuthStore()
</script>
