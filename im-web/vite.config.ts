import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// @ts-expect-error import.meta.url 在 Vite 构建时可用
const srcDir = new URL('./src', import.meta.url).pathname.replace(/^\/([A-Z]:)/, '$1')

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': srcDir,
    },
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
