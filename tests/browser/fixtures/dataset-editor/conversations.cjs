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

// Exercise the same product recovery path in both editor fixtures. The Java
// HTTP/STOMP regression owns the clock boundary and verifies actual reclamation.
module.exports.expireEditor = async function expireEditor(page) {
  const draft = page.getByRole("textbox", { name: "消息", exact: true });
  await draft.fill("保留这条草稿");
  const layout = () =>
    draft.evaluate(input => {
      const panel = input.closest("aside");
      const log = panel.querySelector('[role="log"]');
      return [log.clientHeight, log.scrollTop, input.getBoundingClientRect().top];
    });
  const onlineLayout = await layout();
  const bind = /\/ai\/conversations\/[^/]+\/subscriptions(?:\?|$)/;
  let gone = false;
  const missingNode = page.waitForResponse(r => bind.test(r.url()) && r.status() === 502);
  await page.route(bind, route =>
    route.fulfill({
      status: gone ? 404 : 502,
      json: gone
        ? { category: "NOT_FOUND", messageKey: "i18n_ai_editor_ended" }
        : { messageKey: "i18n_ai_execution_route_unavailable" },
    })
  );
  await page.evaluate(() => window.dropEditorConnection());
  const reconnecting = page.getByText("正在重连，暂时无法发送", { exact: true });
  await expect(reconnecting).toBeVisible();
  expect(await layout()).toEqual(onlineLayout);
  await reconnecting.hover();
  await expect(page.getByRole("tooltip")).toContainText("正在尝试恢复原对话");
  await expect(page.getByRole("button", { name: "发送", exact: true })).toBeDisabled();
  await expect(draft).toHaveValue("保留这条草稿");
  await missingNode;
  gone = true;
  await expect(page.getByText("原对话已结束。历史问答仍可查看，发送新消息将开始新对话。")).toBeVisible({ timeout: 10000 });
  await expect(reconnecting).toHaveCount(0);
  await expect(draft).toHaveValue("保留这条草稿");
  await page.unroute(bind);
};
