import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

// 后端接口基础路径为 /api（backend/接口说明.md 1.1）。
// 开发时把 /api 代理到后端；后端地址通过 VITE_DEV_PROXY_TARGET 配置，默认 http://localhost:8080。
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const target = env.VITE_DEV_PROXY_TARGET || 'http://localhost:8080'
  return {
    plugins: [vue()],
    server: {
      port: 5173,
      proxy: { '/api': { target, changeOrigin: true } },
    },
  }
})
