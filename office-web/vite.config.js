import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 前端工程配置：开发代理指向后端 Spring Boot（8080）
// SSE 实时推送的代理配置在 W6.2（第 6 周）补充
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
    }
  }
})
