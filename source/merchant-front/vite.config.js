import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    // 商户中心独立站点：与运营台（5176）分开跑，同一个后端 8099
    port: 5177,
    proxy: {
      '/api': {
        target: 'http://localhost:8099',
        changeOrigin: true
      },
      // chaipay 网关接口单独开一段：收银台与模拟付款走的是 /openapi，不带 /api 前缀
      '/openapi': {
        target: 'http://localhost:8099',
        changeOrigin: true
      }
    }
  }
})
