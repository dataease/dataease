import { defineConfig } from "@playwright/test";

export default defineConfig({
  testDir: "./specs",
  testMatch: "datasource-exit.spec.mjs",
  workers: 1,
  retries: 0,
  reporter: "line",
  timeout: 30000,
  outputDir: "./output/datasource-exit-results",
  use: {
    channel: "chrome",
    baseURL: "http://127.0.0.1:4205",
    headless: true,
    screenshot: "only-on-failure",
    trace: "retain-on-failure",
  },
  webServer: {
    command: "node fixtures/datasource-exit/server.mjs",
    url: "http://127.0.0.1:4205",
    reuseExistingServer: Boolean(process.env.DATASOURCE_EXIT_SERVER),
    timeout: 30000,
  },
});
