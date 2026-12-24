import { defineConfig } from '@playwright/test'
import base from './playwright.config.mjs'

export default defineConfig({
  ...base,
  webServer: undefined,
  projects: [{ name: 'menu-hidden', testMatch: 'menu-hidden.spec.mjs' }]
})
