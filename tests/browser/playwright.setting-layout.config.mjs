import { defineConfig } from '@playwright/test'
import base from './playwright.config.mjs'

const port = process.env.SETTING_LAYOUT_TEST_PORT || '4213'
export default defineConfig({
  ...base,
  reporter: [['dot']],
  outputDir: 'output/setting-layout-results',
  webServer: {
    command: 'node fixtures/setting-layout/server.mjs',
    url: `http://127.0.0.1:${port}`,
    reuseExistingServer: false,
    timeout: 30000
  },
  projects: [
    {
      name: 'setting-layout',
      testMatch: 'setting-layout.spec.mjs',
      use: { baseURL: `http://127.0.0.1:${port}` }
    }
  ]
})
