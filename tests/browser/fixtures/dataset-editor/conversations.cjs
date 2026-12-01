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

async function usePriceDataset(page) {
  await page.addInitScript(() => {
    const field = {
      id: "102",
      datasetTableId: "1",
      datasourceId: "11",
      name: "Price",
      originName: "ID",
      checked: true,
      deType: 2,
      extField: 0,
      groupType: "q",
      deExtractType: 0,
    };
    window.fixturePhysicalTables = {
      AI_PROBE: [{ ...field, name: "ID", type: "BIGINT" }],
    };
    const table = {
      id: "1",
      datasourceId: "11",
      type: "db",
      name: "AI_PROBE",
      tableName: "AI_PROBE",
      info: JSON.stringify({ table: "AI_PROBE" }),
    };
    sessionStorage.setItem(
      "savedDataset",
      JSON.stringify({
        id: "42",
        name: "收入",
        pid: "0",
        isCross: false,
        union: [
          {
            currentDs: table,
            currentDsFields: [field],
            childrenDs: [],
            unionToParent: { unionType: "left", unionFields: [] },
          },
        ],
        allFields: [field],
      })
    );
  });
}

module.exports = { usePriceDataset, test, expect, expectConversationRoute };
