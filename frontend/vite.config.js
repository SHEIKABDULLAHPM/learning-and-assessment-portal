import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import fs from 'fs'
import path from 'path'
import { fileURLToPath } from 'url'

const __filename = fileURLToPath(import.meta.url)
const __dirname = path.dirname(__filename)

const certDir = path.join(__dirname, '.certs')
const env = globalThis.process?.env || {}
const keyPath = env.VITE_HTTPS_KEY || path.join(certDir, 'localhost-key.pem')
const certPath = env.VITE_HTTPS_CERT || path.join(certDir, 'localhost.pem')
const hmrHost = env.VITE_HMR_HOST
const httpsConfig = fs.existsSync(keyPath) && fs.existsSync(certPath)
  ? { key: fs.readFileSync(keyPath), cert: fs.readFileSync(certPath) }
  : undefined

// https://vite.dev/config/
export default defineConfig({
  base: env.VITE_BASE_PATH || '/assessment/',
  plugins: [react()],
  // sockjs-client@1.6.1 references Node's `global` at module load (lib/utils/browser-crypto.js),
  // which crashes in the browser with "global is not defined". Alias it to globalThis.
  define: {
    global: 'globalThis',
  },
  build: {
    sourcemap: false,
  },
  server: {
    https: httpsConfig,
    host: true,
    strictPort: true,
    ...(hmrHost
      ? {
          hmr: {
            host: hmrHost,
          },
        }
      : {}),
    proxy: {
      '/assessment/api': {
        target: 'http://localhost:8081',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/assessment\/api/, '/api'),
      },
      '/assessment/ws': {
        target: 'http://localhost:8081',
        changeOrigin: true,
        ws: true,
        rewrite: (path) => path.replace(/^\/assessment\/ws/, '/ws'),
      },
      '/uploads': {
        target: 'http://localhost:8081',
        changeOrigin: true,
      },
    },
  },
})
