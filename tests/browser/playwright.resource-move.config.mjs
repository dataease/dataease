import { defineConfig } from '@playwright/test'

export default defineConfig({
  testDir: './specs',
  testMatch: 'resource-move.spec.mjs',
  workers: 1,
  reporter: 'dot',
  outputDir: './output/resource-move-results',
  use: {
    channel: 'chrome',
    baseURL: 'http://127.0.0.1:4198',
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure'
  },
  webServer: {
    command: 'node fixtures/resource-move/server.mjs',
    url: 'http://127.0.0.1:4198',
    timeout: 30000
  }
})
