import { defineConfig } from "@playwright/test";

export default defineConfig({
  testDir: "./specs",
  testMatch: "sheet-tabs-bubbles.spec.mjs",
  workers: 1,
  retries: 0,
  reporter: "line",
  timeout: 30000,
  outputDir: "./output/sheet-tabs-bubbles-results",
  use: {
    channel: "chrome",
    baseURL: "http://127.0.0.1:4204",
    headless: true,
    screenshot: "only-on-failure",
    trace: "retain-on-failure",
  },
  webServer: {
    command: "node fixtures/sheet-tabs-bubbles/server.mjs",
    url: "http://127.0.0.1:4204",
    reuseExistingServer: Boolean(process.env.SHEET_TABS_BUBBLES_SERVER),
    timeout: 30000,
  },
});
