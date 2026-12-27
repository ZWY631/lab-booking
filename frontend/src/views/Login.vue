<template>
  <div class="login-page">
    <el-card class="login-card">
      <h2 class="login-title">实验室设备预约与耗材管理系统</h2>
      <p class="muted login-sub">基于 Spring Boot 与 Vue · 学生 / 教师 / 实验室管理员</p>
      <el-alert v-if="errorText" :title="errorText" :type="errorKind === 'pending' ? 'warning' : 'error'" show-icon :closable="false" class="login-error" />
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="onSubmit">
        <el-form-item label="账号" prop="username">
          <el-input v-model="form.username" placeholder="请输入账号" autocomplete="username" :prefix-icon="User" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" placeholder="请输入密码" show-password autocomplete="current-password" :prefix-icon="Lock" @keyup.enter="onSubmit" />
        </el-form-item>
        <el-button type="primary" class="login-btn" :loading="loading" native-type="submit" @click="onSubmit">登 录</el-button>
      </el-form>
      <p class="muted login-tip">账号由实验室管理员创建，系统不开放自行注册。</p>
    </el-card>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { User, Lock } from '@element-plus/icons-vue'
import { useAuthStore } from '../stores/auth'
import { homePathFor } from '../constants/roles'
import { messageOf } from '../utils/feedback'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const formRef = ref()
const loading = ref(false)
const errorText = ref('')
const errorKind = ref('')
const form = reactive({ username: '', password: '' })
const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

async function onSubmit() {
  if (loading.value) return
  const ok = await formRef.value.validate().catch(() => false)
  if (!ok) return
  loading.value = true
  errorText.value = ''
  try {
    await auth.login({ ...form })
    if (!auth.isLoggedIn) {
      errorText.value = '登录结果中没有识别到角色，请检查接口对接'
      return
    }
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    router.replace(redirect || homePathFor(auth.role))
  } catch (err) {
    // 账号或密码错误、账号停用等失败：显示后端返回的提示
    errorText.value = messageOf(err)
    errorKind.value = err?.kind || ''
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page { height: 100%; display: flex; align-items: center; justify-content: center; background: linear-gradient(135deg, #e8f0fe, #f5f7fa); }
.login-card { width: 400px; padding: 8px 12px; }
.login-title { margin: 8px 0 4px; text-align: center; font-size: 20px; }
.login-sub { text-align: center; margin: 0 0 16px; }
.login-error { margin-bottom: 12px; }
.login-btn { width: 100%; margin-top: 4px; }
.login-tip { text-align: center; margin: 16px 0 4px; }
</style>
