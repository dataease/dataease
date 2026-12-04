import { defineConfig } from '@playwright/test'
import base from './playwright.config.mjs'

export default defineConfig({
  ...base,
  webServer: undefined,
  projects: [
    {
      name: 'report-filter-relations',
      testMatch: 'report-filter-relations.spec.mjs'
    }
  ]
})
