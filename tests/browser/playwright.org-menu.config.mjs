import { defineConfig } from '@playwright/test'
import base from './playwright.config.mjs'

const baseURL = 'http://127.0.0.1:' + (process.env.ORG_MENU_TEST_PORT || '4208')
export default defineConfig({
  ...base,
  webServer: {
    command: 'node fixtures/org-menu/server.mjs',
    url: baseURL,
    reuseExistingServer: false,
    timeout: 30000
  },
  projects: [
    {
      name: 'org-menu',
      testMatch: 'org-menu.spec.mjs',
      use: { baseURL }
    }
  ]
})
