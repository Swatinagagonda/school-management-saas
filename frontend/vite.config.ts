/// <reference types="vitest/config" />
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
// import.meta.dirname is the forward-compatible replacement for __dirname
import path from 'node:path'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],

  resolve: {
    alias: {
      // Lets us write "@/components/ui/Button" instead of "../../../components/ui/Button".
      '@': path.resolve(import.meta.dirname, './src'),
    },
  },

  server: {
    port: 5173,
    // Proxying /api to the backend means the browser only ever talks to one
    // origin in development, which mirrors how this is deployed behind a
    // reverse proxy in production.
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/actuator': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },

  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test/setup.ts'],
    css: false,
    // Browser journeys in e2e/ run under Playwright against real servers.
    include: ['src/**/*.test.{ts,tsx}'],
    // Half the cores. One jsdom per core starved the machine and made
    // unrelated tests time out at random; the suite is no slower this way.
    maxWorkers: '50%',
  },
})
