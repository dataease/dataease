import { defineConfig } from "@playwright/test";

export default defineConfig({
  testDir: "./specs",
  testMatch: ["excel-append.spec.mjs", "tapd-1081874.spec.mjs"],
  workers: 1,
  retries: 0,
  reporter: "dot",
  outputDir: "./output/excel-append-results",
  use: {
    channel: "chrome",
    baseURL: "http://127.0.0.1:4201",
    screenshot: "only-on-failure",
    trace: "retain-on-failure",
  },
  webServer: {
    command: "node fixtures/excel-append/server.mjs",
    url: "http://127.0.0.1:4201",
    reuseExistingServer: Boolean(process.env.EXCEL_APPEND_SERVER),
    timeout: 30000,
  },
});
