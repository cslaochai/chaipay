import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  // 后端地址默认指本机 8099；联调多实例时用 VITE_API_TARGET 覆盖，如 http://localhost:8097
  const apiTarget = loadEnv(mode, process.cwd(), '').VITE_API_TARGET || 'http://localhost:8099'

  return {
    plugins: [vue()],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url))
      }
    },
    server: {
      port: 5176,
      proxy: {
        '/api': {
          target: apiTarget,
          changeOrigin: true
        },
        // chaipay 网关接口单独开一段：收银台与模拟付款走的是 /openapi，不带 /api 前缀
        '/openapi': {
          target: apiTarget,
          changeOrigin: true
        }
      }
    }
  }
})
