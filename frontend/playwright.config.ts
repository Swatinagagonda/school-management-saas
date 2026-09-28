import { defineConfig, devices } from '@playwright/test'

/**
 * Browser journeys through the real application.
 *
 * Needs the backend running on :8080 (`./mvnw spring-boot:run` in backend/)
 * against a development database. The Vite dev server is started here if it
 * is not already running. Each run registers a brand-new school, so journeys
 * never depend on, or disturb, data anyone else created.
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 120_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  workers: 1,
  reporter: [['list']],
  use: {
    baseURL: 'http://localhost:5173',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    { name: 'desktop', use: { ...devices['Desktop Chrome'] } },
  ],
  webServer: {
    command: 'npx vite --port 5173 --strictPort',
    url: 'http://localhost:5173',
    reuseExistingServer: true,
    timeout: 60_000,
  },
})
