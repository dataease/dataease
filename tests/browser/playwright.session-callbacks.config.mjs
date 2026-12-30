import { defineConfig } from "@playwright/test";
import base from "./playwright.config.mjs";
const port = process.env.DE_CALLBACK_PORT || "4286";
const baseURL = "http://127.0.0.1:" + port;
export default defineConfig({
  ...base,
  reporter: "list",
  outputDir: "output/session-callbacks-" + port,
  use: { ...base.use, trace: "off" },
  webServer: {
    command: "node fixtures/session-callbacks/server.mjs",
    url: baseURL,
    reuseExistingServer: false,
  },
  projects: [
    {
      name: "session-callbacks",
      testMatch: "session-callbacks.spec.cjs",
      use: { baseURL },
    },
  ],
});
