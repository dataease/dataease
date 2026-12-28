import { defineConfig } from "@playwright/test";
import base from "./playwright.config.mjs";
const port = process.env.DE_REFRESH_PORT || "4271";
const url = "http://127.0.0.1:" + port;
const testMatch = [
  "auth-refresh.spec.mjs",
  "refresh-contexts.spec.cjs",
  "ai-refresh-recovery.spec.cjs",
];
export default defineConfig({
  ...base,
  outputDir: "output/refresh-" + port,
  reporter: "list",
  use: { ...base.use, trace: "off" },
  webServer: {
    command: "node fixtures/refresh/server.mjs",
    url,
    reuseExistingServer: false,
  },
  projects: [
    {
      name: "refresh",
      testMatch,
      use: { baseURL: url },
    },
    {
      name: "refresh-http",
      testMatch,
      grep: /HMAC on:|embedded 401|isolates login/,
      use: {
        baseURL: "http://refresh-http.test:" + port,
        launchOptions: {
          args: [
            "--no-proxy-server",
            "--host-resolver-rules=MAP refresh-http.test 127.0.0.1",
          ],
        },
      },
    },
  ],
});
