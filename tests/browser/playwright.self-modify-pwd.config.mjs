import { defineConfig } from '@playwright/test'
import base from './playwright.config.mjs'
export default defineConfig({
  ...base,
  webServer: {
    command: 'node fixtures/self-modify-pwd/server.mjs',
    url: 'http://127.0.0.1:4199',
    reuseExistingServer: false,
    timeout: 30000,
  },
  projects: [
    {
      name: 'self-modify-pwd',
      testMatch: 'self-modify-pwd.spec.mjs',
      use: { baseURL: 'http://127.0.0.1:4199' },
    },
  ],
})
