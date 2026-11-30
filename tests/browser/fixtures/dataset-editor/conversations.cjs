const { test: base, expect } = require("@playwright/test");

const test = base.extend({
  page: async ({ page }, use) => {
    const opened = [];
    const closed = new Set();
    page.on("response", (response) => {
      if (!response.ok()) return;
      const method = response.request().method();
      if (method === "POST" && new URL(response.url()).pathname.endsWith("/ai/conversations"))
        opened.push(response);
      if (method === "DELETE") closed.add(response.url());
    });

    await use(page);

    // Both browser suites share the same backend actor across editor lifetimes.
    for (const response of opened) {
      const { sessionId } = await response.json();
      expect(sessionId).toBeTruthy();
      const url = new URL(response.url());
      url.pathname += "/" + encodeURIComponent(sessionId);
      if (closed.has(url.href)) continue;
      await expect(await page.request.delete(url.href)).toBeOK();
      closed.add(url.href);
    }
  },
});

function expectConversationRoute(value) {
  expect(value).toMatch(/^[\da-f]{8}-[\da-f]{4}-4[\da-f]{3}-[89ab][\da-f]{3}-[\da-f]{12}$/);
}

module.exports = { test, expect, expectConversationRoute };
