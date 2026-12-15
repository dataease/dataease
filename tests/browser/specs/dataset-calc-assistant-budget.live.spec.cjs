const {
  test,
  expect,
  usePriceDataset,
} = require("../fixtures/dataset-editor/conversations.cjs");
const { appendFile } = require("node:fs/promises");

test.skip(
  !process.env.DATASET_ASSISTANT_BACKEND,
  "requires the controlled model and editor HTTP fixture"
);

for (const [scene, probe] of [
  ["dataset-sql", "probe-budget"],
  ["dataset-calc-field", "probe-budget"],
  ["dataset-sql", "probe-auth"],
  ["dataset-sql", "probe-saved-candidate"],
  ["dataset-calc-field", "probe-saved-candidate"],
]) {
  test(
    scene + " shows the terminal event for " + probe,
    async ({ page, context }) => {
      await page.route("**/fixture-api/ai/availability", (route) =>
        route.fulfill({ json: { available: true } })
      );
      if (scene === "dataset-calc-field") await usePriceDataset(page);
      // The SQL editor needs a SQL node, while the formula editor uses regular tables.
      await page.goto(scene === "dataset-sql" ? "/?sqlNode=1" : "/");
      if (scene === "dataset-sql") {
        await page
          .getByRole("button", { name: "数据表关联", exact: true })
          .click();
        const row = page.locator(".node-items .node-item").filter({
          has: page.getByRole("button", { name: "items", exact: true }),
        });
        await row.locator(".hover-icon").click();
        await page
          .getByRole("menuitem", { name: "编辑SQL", exact: true })
          .click();
      } else {
        await page
          .getByRole("button", { name: "新建计算字段", exact: true })
          .click();
      }

      const assistant = scene === "dataset-sql" ? "SQL 助手" : "计算字段助手";
      await page.getByTestId("dataset-sql-assistant-toggle").click();
      const panel = page.getByTestId("dataset-sql-assistant-panel");
      const started = page.waitForResponse(
        (response) =>
          response.request().method() === "POST" &&
          (/\/executions$/.test(new URL(response.url()).pathname) ||
            (!response.ok() &&
              new URL(response.url()).pathname.endsWith("/ai/conversations")))
      );
      await panel.locator("textarea").fill(probe);
      await panel.getByRole("button", { name: "发送", exact: true }).click();
      const admission = await started;
      const endpoint = new URL(admission.url()).pathname;
      expect(
        admission.ok(),
        "Editor request " + endpoint + " returned HTTP " + admission.status()
      ).toBeTruthy();
      const { executionId } = await admission.json();

      const alert = panel.getByRole("alert");
      const savedCandidate = probe === "probe-saved-candidate";
      const budget = probe === "probe-budget" || savedCandidate;
      const sql = scene === "dataset-sql";
      const reason = budget
        ? "本轮已向模型请求 2 次，达到上限 2 次，无法继续请求。"
        : "模型服务拒绝访问，请联系管理员核对认证信息和访问权限。";
      await expect(alert).toContainText(reason);
      await alert.getByText("诊断详情", { exact: true }).click();
      await context.grantPermissions(["clipboard-read", "clipboard-write"]);
      await alert.getByRole("button", { name: "复制诊断信息" }).click();
      const diagnostic = await page.evaluate(() =>
        navigator.clipboard.readText()
      );
      expect(diagnostic).toContain(assistant);
      expect(diagnostic).toContain(reason);
      expect(diagnostic).toContain(
        "执行编号（用于查询 AI 执行审计）：" + executionId
      );

      const url = new URL(admission.url());
      url.pathname += "/" + executionId + "/events";
      url.searchParams.set("after", "0");
      const response = await page.request.get(url.href);
      expect(response.ok()).toBeTruthy();
      const pageEvents = await response.json();
      expect(pageEvents.executionId).toBe(executionId);
      const terminal = pageEvents.events.at(-1);
      expect(terminal).toMatchObject({
        type: "FAILED",
        error: budget ? "step_limit" : "provider_authentication",
        modelRequests: budget ? 2 : 1,
        maxModelRequests: 2,
      });
      const toolCalls = pageEvents.events
        .filter(
          (event) => event.type === "TOOL" && event.tool.status === "SUCCEEDED"
        )
        .map((event) => ({ id: event.tool.callId, name: event.tool.name }));
      if (budget) {
        const proposal = sql ? "propose_sql" : "propose_calc_field";
        expect(toolCalls.map((call) => call.name)).toEqual(
          savedCandidate
            ? [proposal, proposal]
            : [sql ? "list_dialect_topics" : proposal, "list_dialect_topics"]
        );
        await panel.locator(".assistant-process > button").click();
        await expect(panel.locator(".tool-step")).toHaveCount(2);
        if (!sql) {
          const invalid = savedCandidate ? 1 : 0;
          await panel.locator(".tool-step > summary").nth(invalid).click();
          await expect(panel.locator(".tool-detail").nth(invalid)).toContainText(
            "invalid_formula"
          );
        }
      } else expect(toolCalls).toHaveLength(0);
      if (savedCandidate) {
        const cards = panel.locator(".suggestion");
        await expect(cards).toHaveCount(1);
        if (sql) {
          await expect(cards.locator(".suggestion-heading small")).toHaveText("建议 SQL");
        } else {
          await expect(cards).toContainText("预览校验通过");
        }
        const original = sql ? "SELECT ID FROM AI_PROBE" : "[Price] * 2";
        await expect(cards.locator("pre")).toHaveText(original);
        const editor = page.locator(
          sql ? ".sql-drawer-fullscreen:visible .cm-content" : ".calc-field-drawer .cm-content"
        );
        await editor.fill(sql ? "SELECT 77" : "5 + 2");
        const checked = page.waitForRequest(request =>
          request.method() === "POST" && new URL(request.url()).pathname.endsWith("/check-application")
        );
        await cards.getByRole("button", { name: "应用到当前草稿", exact: true }).click();
        const confirm = page.locator(".ed-message-box:visible");
        await expect(confirm).toContainText("覆盖");
        await confirm.getByRole("button", { name: "确定", exact: true }).click();
        expect((await checked).postDataJSON().candidateId).toBe(pageEvents.suggestions[0].candidateId);
        await expect(editor).toHaveText(original);
        await expect(alert).toContainText(reason);
        await expect(cards).toHaveCount(1);
      }
      if (process.env.DATASET_BUDGET_EVIDENCE) {
        const { modelRequests, maxModelRequests } = terminal;
        await appendFile(
          process.env.DATASET_BUDGET_EVIDENCE,
          JSON.stringify({
            scene,
            probe,
            executionId,
            modelRequests,
            maxModelRequests,
            toolCalls,
            reason,
            diagnostic,
          }) + "\n"
        );
      }
    }
  );
}
