const { test, expect } = require("@playwright/test");
const { editorLosses, expireEditor, expectConversationRoute } = require("../fixtures/dataset-editor/conversations.cjs");
const proposal =
  "SELECT SUM(actual_amt) AS total FROM orders WHERE pay_code = 'P'";
const initial = "select 1";
const control = (page, part) =>
  page.getByTestId("dataset-sql-assistant-" + part);
const editor = (page) => page.locator(".sql-drawer-fullscreen:visible");
const citeDraft = (page) =>
  editor(page)
    .locator(".editor-placeholder")
    .getByRole("button", { name: "引用到助手", exact: true });
const composer = (page) =>
  control(page, "input")
    .locator("textarea")
    .or(page.locator('textarea[data-testid="dataset-sql-assistant-input"]'));
const pauseWarning = "当前对话已暂停。请点击「新对话」后继续。";
async function enter(page, options = "") {
  await page.goto("/?sqlNode=1" + options);
  await expect(page.locator(".sql-result .preview-data")).toContainText(
    "orders:"
  );
  await page.getByRole("button", { name: "数据表关联", exact: true }).click();
  await reopen(page);
}
async function reopen(page) {
  const row = page
    .locator(".node-items .node-item")
    .filter({ has: page.getByRole("button", { name: "items", exact: true }) });
  await row.locator(".hover-icon").click();
  await page
    .locator(".menu-more_popper:visible")
    .getByRole("menuitem", { name: "编辑SQL", exact: true })
    .click();
  await expect(editor(page).locator(".cm-content")).toBeVisible();
}
async function expand(page) {
  await control(page, "toggle").click();
  await expect(control(page, "panel")).toBeVisible();
}
async function ask(page, question = "按已确认支付口径汇总实付金额") {
  await composer(page).fill(question);
  await control(page, "send").click();
}
async function expectPaused(page) {
  const toggle = control(page, "toggle");
  await expect(toggle).toBeVisible();
  if ((await toggle.getAttribute("aria-expanded")) === "false")
    await expand(page);
  const panel = control(page, "panel");
  await expect(panel.getByText(pauseWarning, { exact: true })).toBeVisible();
  await expect(composer(page)).not.toBeEditable();
  await expect(control(page, "send")).toBeDisabled();
  await composer(page).press("Enter");
}
async function startNewConversation(page) {
  const panel = control(page, "panel");
  await panel.getByRole("button", { name: "新建对话", exact: true }).click();
  await expect(panel.getByRole("article")).toHaveCount(0);
  await expect(panel.getByText(pauseWarning, { exact: true })).toHaveCount(0);
  await expect(composer(page)).toHaveValue("");
}
async function selectSource(page, name) {
  await editor(page).locator(".ds-list").click();
  await page.getByRole("treeitem", { name }).click();
}
async function closeEditor(page) {
  await editor(page).locator(".save-or-cancel > .hover-icon").click();
  const confirm = page.locator(".ed-message-box:visible");
  if (await confirm.isVisible())
    await confirm.getByRole("button", { name: /^(OK|确定)$/ }).click();
  await expect(editor(page).locator(".cm-content")).toHaveCount(0);
}
async function backend(page, options = {}) {
  const state = {
    available: true,
    opens: [],
    checks: 0,
    stops: 0,
    closes: 0,
    releases: [],
    reads: 0,
    previews: [],
    ...options,
  };
  const sessions = new Map();
  const completedResults = new Map();
  await page.route("**/fixture-api/dataset/previewSql", async (route) => {
    const request = route.request().postDataJSON();
    state.previews.push(request);
    return route.fulfill({
      json: {
        previewEvidence: "fixture-success-" + request.previewRunId,
        data: {
          data: [{ total: state.previewTotals?.shift() ?? "200" }],
          fields: [{ originName: "total", deType: 2 }],
        },
      },
    });
  });
  await page.route("**/fixture-api/ai/**", async (route) => {
    const req = route.request(),
      path = new URL(req.url()).pathname;
    if (/\/conversations\/[^/]+\/subscriptions$/.test(path)) return route.fulfill({ json: {} });
    const body = req.postDataJSON() || {};
    const reply = (json) => route.fulfill({ json });
    if (path === "/fixture-api/ai/availability")
      return reply({
        available: state.available,
        revision: "r1",
        reason: state.availabilityReason,
      });
    if (path === "/fixture-api/ai/conversations") {
      state.opens.push(body);
      if (body.previousSessionId && state.denyHistory)
        return route.fulfill({
          status: 403,
          json: { messageKey: "i18n_ai_forbidden" },
        });
      if (state.onOpen) await state.onOpen();
      const id = "session-" + state.opens.length;
      const scope = {
        sessionId: id,
        contextVersion: "context-" + id,
        scene: body.scene,
        resourceId: body.resourceId,
        resourceName:
          body.resourceId === "second" ? "Warehouse B" : "Fixture MySQL",
        editorId: body.editorId,
        resourceVersion: "source-v1",
        draftVersion: "draft-" + id,
        isCross: body.isCross,
        expiresAt: 0,
      };
      sessions.set(id, scope);
      return reply(scope);
    }
    const id = path.split("/")[4],
      sc = sessions.get(id);
    if (req.method() === "DELETE") {
      state.closes++;
      state.releases.push([id, new URL(req.url()).searchParams.get("userInitiated")]);
      return reply({});
    }
    if (!sc) throw Error("Unexpected session: " + path);
    const run = {
      ...sc,
      executionId: "run-" + id,
      status: "RUNNING",
      deadline: Date.now() + 60000,
    };
    const result = {
      ...sc,
      type: state.explain ? "EXPLANATION" : "SQL_SUGGESTION",
      text: state.answer ?? "已核对两笔已支付订单。",
      sql: state.explain
        ? null
        : sc.resourceId === "second"
        ? "SELECT 2"
        : state.query || proposal,
      evidence: state.evidence,
      candidateId: state.alternate ? "primary" : undefined,
    };
    if (path.endsWith("/executions")) {
      state.starts = (state.starts ?? 0) + 1;
      state.lastQuestion = body.text;
      state.lastChoice = body.choice;
      return reply(run);
    }
    if (path.endsWith("/check-application")) {
      state.checks++;
      state.lastCheck = { id, target: body.targetResourceId };
      state.targetIsCross = body.targetIsCross;
      if (state.onCheck) await state.onCheck();
      if (state.checkDenied)
        return route.fulfill({
          status: 403,
          json: { messageKey: "forbidden" },
        });
      return reply(completedResults.get(id));
    }
    if (path.endsWith("/stop")) {
      state.stops++;
      return reply({
        ...run,
        status: "CANCELLED",
        cursor: 1,
        ...state.stoppedAttempt,
        events: [{ sequence: 1, type: "CANCELLED", error: "cancelled" }],
      });
    }
    if (path.endsWith("/events")) {
      state.reads++;
      if (state.readFailures > 0) {
        state.readFailures--;
        return route.fulfill({ status: 503, json: {} });
      }
      if (state.onRead) await state.onRead();
      if (state.slow) return reply({ ...run, cursor: 0, events: [] });
      if (state.truncated)
        return reply({
          ...run,
          status: "FAILED",
          cursor: 2,
          events: [
            { sequence: 1, type: "TEXT", text: "部分 SQL 解释" },
            { sequence: 2, type: "FAILED", error: "response_truncated" },
          ],
        });
      if (state.failed)
        return reply({
          ...run,
          diagnosticId: run.executionId,
          status: "FAILED",
          recovery: {
            stepKind: state.failedKind ?? "MODEL",
            technicalRetries: 0,
            corrections: 0,
          },
          cursor: 1,
          events: [{
            sequence: 1,
            type: "FAILED",
            ...state.failed,
            error: state.failed.error ?? "model_unavailable",
          }],
        });
      completedResults.set(id, result);
      const events =
        state.events?.slice() ??
        (state.tools ?? []).map((tool, index) => ({
          sequence: index + 1,
          type: "TOOL",
          tool,
        }));
      events.push({ sequence: events.length + 1, type: "COMPLETED" });
      return reply({
        ...run,
        status: "COMPLETED",
        cursor: events.length,
        events,
        metering: state.metering,
        result,
        suggestions: state.alternate
          ? [{ ...result, ...state.alternate, candidateId: "alternate" }, result]
          : undefined,
      });
    }
    throw Error("Unexpected API: " + path);
  });
  return state;
}
test("the editor uses one route for its first request, follow-up reads and close", async ({ page }) => {
  const calls = [];
  page.on("request", (request) => {
    const url = new URL(request.url());
    if (url.pathname.startsWith("/fixture-api/ai/conversations"))
      calls.push({ method: request.method(), url });
  });
  await backend(page);
  await enter(page);
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toBeVisible();
  await closeEditor(page);
  await expect.poll(() => calls.some(call => call.method === "DELETE")).toBe(true);
  expect(calls[0].url.pathname).toBe("/fixture-api/ai/conversations");
  const route = calls[0].url.searchParams.get("de_ai_route");
  expectConversationRoute(route);
  expect(calls.every(call => call.url.searchParams.get("de_ai_route") === route)).toBe(true);
  const events = calls.find(call => call.url.pathname.endsWith("/events"));
  expect(events.url.searchParams.get("after")).toBe("0");
});

test("clarification keeps answer numbers after rejected admission and marks only clicked choices", async ({
  page,
}) => {
  const state = await backend(page, {
    explain: true,
    answer: "您想查询哪些数据？\n1、订单数量\n2、订单数量\n3、销售金额",
  });
  await page.route("**/session-1/executions?*", (route) =>
    route.fulfill({
      status: 409,
      json: { category: "CONFLICT", messageKey: "i18n_ai_interactive_queue_full" },
    })
  );
  await enter(page);
  await expand(page);
  const panel = control(page, "panel");
  const input = panel.locator("textarea");
  await input.fill("查询");
  await input.dispatchEvent("keydown", { key: "Enter", isComposing: true });
  await expect(input).toHaveValue("查询");
  await input.press("Shift+Enter");
  await expect(input).toHaveValue("查询\n");
  await input.press("Enter");
  await expect(panel.getByRole("alert")).toContainText("助手繁忙，本次请求未开始");
  await expect(panel.getByRole("article")).toHaveCount(0);
  await expect(input).toHaveValue("查询\n");
  await input.press("Enter");
  const first = panel.getByRole("article").first();
  await expect(first.locator(".clarification-choices button")).toHaveCount(2);
  const choice = first.getByRole("button", { name: /^3[、.)]\s*销售金额$/ });
  await expect(choice).toBeEnabled();
  await expect(panel.getByRole("alert")).toHaveCount(0);
  expect(state.starts).toBe(1);
  state.events = [
    { sequence: 1, type: "TEXT", text: "已核对订单。\n\n" + state.answer },
    { sequence: 2, type: "TOOL", tool: { callId: "1", name: "get_table_fields", status: "SUCCEEDED", parameters: {} } },
    { sequence: 3, type: "TEXT", text: state.answer + "\n\n" + state.answer },
  ];
  await choice.click();
  await expect(choice).toBeDisabled();
  await expect(choice).toHaveAttribute("aria-pressed", "true");
  await expect.poll(() => state.lastQuestion).toMatch(/回答.*1.*选项.*3.*销售金额/);
  expect(state.lastChoice).toEqual({ answerNumber: 1, optionNumber: 3, text: "销售金额" });
  const second = panel.getByRole("article").nth(1);
  await expect(second.getByRole("button", { name: /^1[、.)]\s*订单数量$/ })).toBeEnabled();
  await expect(second.locator(".assistant-answer")).toHaveText(["已核对订单。", "您想查询哪些数据？"]);
  const typedChoice = "回答 2，选项 3 · 销售金额";
  await input.fill(typedChoice);
  await input.press("Enter");
  await expect.poll(() => state.lastQuestion).toBe(typedChoice);
  expect(state.lastChoice).toBeUndefined();
  expect(state.starts).toBe(3);
});
test("a choice preceding a terminal proposal tool keeps the SQL and sends its original option", async ({
  page,
}) => {
  const question = "如果统计口径不同，请选择：";
  const option = "销售  金额";
  const state = await backend(page, {
    answer: "",
    events: [
      {
        sequence: 1,
        type: "TEXT",
        text:
          "1. 订单数：按笔计数\n2. " + option + "：汇总实付\n3. " + option + "：扣除退款\n\n" +
          question + "\n\n1. 订单数\n2. " + option + "\n3. " + option,
      },
      {
        sequence: 2,
        type: "TOOL",
        tool: {
          callId: "1",
          name: "propose_sql",
          status: "SUCCEEDED",
          parameters: {},
        },
      },
    ],
  });
  await enter(page);
  await expand(page);
  await ask(page);
  const articles = control(page, "panel").getByRole("article");
  const first = articles.first();
  await expect(first.getByText(question, { exact: true })).toBeVisible();
  await expect(first.locator(".suggestion-code pre code")).toHaveText(proposal);
  await expect(first.locator(".assistant-answer")).not.toContainText("订单数");
  const choice = first.getByRole("button", { name: /^2\.\s*销售 金额：汇总实付$/ });
  await expect(first.getByRole("button", { name: /^3\.\s*销售 金额：扣除退款$/ })).toBeEnabled();
  // Later prose supersedes the earlier question, even when a code sample ends like a list.
  state.events.push({
    sequence: 3,
    type: "TEXT",
    text: "```text\n示例？\n1. 数量\n2. 金额",
  });
  await choice.click();
  const next = articles.nth(1);
  await expect(next.locator(".suggestion-code pre code")).toHaveText(proposal);
  await expect(next.locator(".assistant-answer pre code")).toContainText(
    "2. 金额"
  );
  await expect(next.locator(".clarification-choices button")).toHaveCount(0);
  await expect(choice).toBeDisabled();
  expect(state.lastChoice).toEqual({
    answerNumber: 1,
    optionNumber: 2,
    text: option,
  });
  expect(state.opens[1].sql).toBe(proposal);
  state.events = [];
  state.answer = "核对步骤如下：\n\n1. 读取订单\n2. 检查金额";
  await ask(page, "说明核对步骤");
  const steps = articles.nth(2);
  await expect(steps.locator(".assistant-answer ol li")).toHaveCount(2);
  await expect(steps.locator(".clarification-choices button")).toHaveCount(0);
});
test("Markdown examples and the authorized SQL proposal can each be copied once", async ({page, context}) => {
  await context.grantPermissions(["clipboard-read", "clipboard-write"]);
  const snippet = "SUM(\n  actual_amt\n)";
  const state = await backend(page, {
    answer: ["- 金额示例", "", "> 分组后求和", "", "| 字段 | 单位 |", "| --- | --- |", "| actual_amt | 元 |", "",
      "```sql", snippet, "```", "", "```sql", proposal, "```", "", "<button>外来按钮</button>"].join("\n"),
  });
  await enter(page);
  await expand(page);
  await ask(page);
  const article = control(page, "panel").getByRole("article");
  await expect(article.getByRole("cell", {name: "actual_amt"})).toBeVisible();
  await expect(article.getByRole("listitem").filter({hasText: "金额示例"})).toBeVisible();
  await expect(article.locator("blockquote")).toContainText("分组后求和");
  await expect(article.getByRole("button", {name: "外来按钮"})).toHaveCount(0);
  await expect(article.getByText(proposal, {exact: true})).toHaveCount(2);
  const copy = article.getByRole("button", {name: "复制代码"});
  await copy.first().click();
  await expect.poll(() => page.evaluate(() => navigator.clipboard.readText())).toBe(snippet);
  await copy.last().click();
  await expect.poll(() => page.evaluate(() => navigator.clipboard.readText())).toBe(proposal);
  expect(state.checks).toBe(0);
  await article.getByRole("button", {name: "复制 SQL"}).click();
  await expect.poll(() => page.evaluate(() => navigator.clipboard.readText())).toBe(proposal);
  expect(state.checks).toBe(1);
  await expect(editor(page).locator(".cm-content")).toHaveText(initial);
});

async function assertUnrun(page, state) {
  expect(state.previews).toEqual([]);
  expect(await page.evaluate(() => window.saved)).toBeUndefined();
}
for (const cross of [false, true]) {
  test(
    "SQL assistant suggestion is applied and manually previewed (cross=" +
      cross +
      ")",
    async ({ page }) => {
      const state = await backend(page);
      await enter(page, cross ? "&cross=1" : "");
      await expand(page);
      await ask(page);
      await expect(control(page, "apply")).toBeVisible();
      expect(state.opens).toMatchObject([
        {
          scene: "dataset-sql",
          resourceId: "source",
          sql: initial,
          isCross: cross,
        },
      ]);
      await expect(editor(page).locator(".cm-content")).toHaveText(initial);
      await assertUnrun(page, state);
      await control(page, "toggle").click();
      await expect(control(page, "panel")).toBeHidden();
      await expand(page);
      await control(page, "apply").click();
      const confirm = page.locator(".ed-message-box:visible");
      await confirm.getByRole("button", { name: "取消", exact: true }).click();
      expect(state.checks).toBe(0);
      await expect(editor(page).locator(".cm-content")).toHaveText(initial);
      await control(page, "apply").click();
      await confirm.getByRole("button", { name: "确定", exact: true }).click();
      await expect(editor(page).locator(".cm-content")).toHaveText(proposal);
      expect(state.checks).toBe(1);
      await assertUnrun(page, state);
      await editor(page)
        .getByRole("button", { name: "运行", exact: true })
        .click();
      await expect(editor(page).locator(".table-scroll")).toContainText("200");
      expect(state.previews).toMatchObject([
        {
          isCross: cross,
          datasourceId: "source",
          sql: Buffer.from(proposal).toString("base64"),
        },
      ]);
      await editor(page)
        .getByRole("button", { name: "保存", exact: true })
        .click();
      await closeEditor(page);
      await reopen(page);
      await expect(editor(page).locator(".cm-content")).toHaveText(proposal);
    }
  );
}
test("only a suggestion applies to a blank draft", async ({ page }) => {
  const state = await backend(page, { explain: true, metering: {
    elapsedMillis: 1250, usageStatus: "COMPLETE", inputTokens: 0, outputTokens: 0,
  } });
  await enter(page, "&assistantBlank=1");
  await expand(page);
  await expect(citeDraft(page)).toHaveCount(0);
  await ask(page);
  await expect(control(page, "panel")).toContainText("已核对两笔已支付订单。");
  await expect(control(page, "panel").locator(".assistant-process")).toHaveCount(0);
  const footer = control(page, "panel").getByRole("article").locator("footer");
  await expect(footer).toContainText("总耗时 1.25 s");
  await expect(footer).toContainText("输入 Token 0");
  await expect(footer).toContainText("输出 Token 0");
  await expect(control(page, "apply")).toHaveCount(0);
  await assertUnrun(page, state);
  state.explain = false;
  await ask(page);
  await control(page, "apply").click();
  await expect(editor(page).locator(".cm-content")).toHaveText(proposal);
  expect(state.opens[1].previousSessionId).toBe("session-1");
  expect(state.checks).toBe(1);
  await assertUnrun(page, state);
});
test("organization shutdown keeps SQL history live, but an application denial pauses it", async ({
  page,
}) => {
  const state = await backend(page, { available: false });
  await enter(page, "&assistantBlank=1");
  await expect(control(page, "toggle")).toHaveCount(0);
  state.available = true;
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expand(page);
  await ask(page, "停用前的 SQL 问题");
  await expect(control(page, "apply")).toBeVisible();
  state.available = false;
  state.availabilityReason = "organization_disabled";
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  const panel = control(page, "panel");
  await expect(panel.getByRole("status")).toContainText("当前工作空间已停用 AI 服务，请联系管理员。");
  await expect(panel.getByRole("status")).toContainText("恢复后可继续提问。");
  const old = panel.getByRole("article").first();
  await expect(old).toContainText("停用前的 SQL 问题");
  await expect(old).toContainText("已核对两笔已支付订单。");
  await expect(control(page, "reference")).toBeDisabled();
  await expect(control(page, "apply")).toBeEnabled();
  await composer(page).fill("恢复后继续问");
  await composer(page).press("Enter");
  await expect(control(page, "send")).toBeDisabled();
  await control(page, "toggle").click();
  await expand(page);
  await expect(composer(page)).toHaveValue("恢复后继续问");

  state.available = true;
  state.availabilityReason = null;
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(control(page, "send")).toBeEnabled();
  expect(state.starts).toBe(1);
  expect(state.closes).toBe(0);
  await control(page, "send").click();
  await expect(control(page, "apply")).toHaveCount(2);
  expect(state.opens[1].previousSessionId).toBe("session-1");
  expect(state.checks).toBe(1);
  state.checkDenied = true;
  await control(page, "apply").last().click();
  await expect(panel.getByRole("alert")).toBeVisible();
  await expectPaused(page);
  await expect(old).toContainText("历史对话 · 仅供查看");
  await expect(editor(page).locator(".cm-content")).toHaveText("");
  expect(state.checks).toBe(2);
  await assertUnrun(page, state);
});
for (const followUp of [false, true]) {
  test(`a disabled SQL ${followUp ? "follow-up" : "first question"} keeps the draft and bound editor`, async ({ page }) => {
    const state = await backend(page);
    const deniedSession = followUp ? 2 : 1;
    await page.route(`**/conversations/session-${deniedSession}/executions?*`, route =>
      route.fulfill({
        status: 403,
        json: { category: "FORBIDDEN", messageKey: "i18n_ai_disabled", requestId: "unaccepted" },
      })
    );
    await enter(page);
    await expand(page);
    if (followUp) {
      await ask(page);
      await control(page, "reference").click();
    }
    await ask(page, "  还没有发出的问题  ");
    const panel = control(page, "panel");
    await expect(panel.getByRole("status")).toContainText("AI 服务已关闭，请联系管理员。");
    await expect(composer(page)).toHaveValue("  还没有发出的问题  ");
    await expect(control(page, "send")).toBeDisabled();
    await expect(panel.getByRole("article")).toHaveCount(deniedSession - 1);
    await expect(panel).not.toContainText("unaccepted");
    await page.evaluate(() => window.dispatchEvent(new Event("focus")));
    await expect(control(page, "send")).toBeEnabled();
    expect(state.opens).toHaveLength(deniedSession);
    expect(state.closes).toBe(0);
    if (followUp) {
      await expect(panel.locator("footer.composer .assistant-reference")).toContainText("建议 #1");
    }
    await control(page, "send").click();
    await expect(control(page, "apply")).toHaveCount(deniedSession);
    await expect(panel.locator(".assistant-reference")).toHaveCount(0);
    expect(state.opens[deniedSession].previousSessionId).toBe("session-" + deniedSession);
    expect(state.starts).toBe(deniedSession);
  });
}

for (const [code, stage, reason] of [
  [
    "tool_batch_limit",
    "工具调用校验未通过",
    "单次模型回复中的工具调用数量超过限制",
  ],
  ["duplicate_tool_call", "工具调用校验未通过", "模型重复请求了相同的工具调用"],
  ["tool_result_limit", "工具结果处理未完成", "工具返回的数据超过大小限制"],
  ["input_limit", "输入准备未完成", "本轮输入超过长度限制"],
  ["output_limit", "输出处理未完成", "本轮输出超过长度限制"],
  ["response_truncated", "输出处理未完成", "回答已被截断"],
  ["timeout", "模型调用失败", "模型服务请求超时"],
  ["upstream_failed", "模型调用阶段中断", "本轮在调用模型服务时中断，具体原因尚未确认。"],
  ["tool_call_invalid", "工具调用校验未通过", "模型返回的工具调用格式异常，请重试。"],
  ["tool_unavailable", "工具调用校验未通过", "模型请求了当前不可用的操作，请重试。"],
  ["tool_execution_failed", "工具执行失败", "当前操作执行失败，请稍后重试。"],
  ["tool_result_invalid", "工具结果处理未完成", "无法处理本次操作的结果，请联系管理员排查。"],
  ["table_outside_task", "业务校验未通过", "助手在本轮查询中还没有找到或确认这一步要用的表。"],
  ["sql_validation_failed", "SQL 校验未通过", "助手生成的 SQL 未通过校验。"],
  ["sql_read_query_required", "SQL 校验未通过", "助手生成的 SQL 不符合单条只读查询要求。"],
  ["sql_references_unverified", "SQL 校验未通过", "助手无法核实 SQL 引用的表或字段。"],
  ["sql_unsupported_shape", "SQL 校验未通过", "助手无法校验这条 SQL 的结构。"],
  ["step_limit", "未完成", "本轮已向模型请求 3 次，达到上限 3 次"],
]) {
  test(
    "SQL assistant identifies the phase and cause of " + code,
    async ({ page }) => {
      await backend(page, {
        failed: { error: code, modelRequests: 3, maxModelRequests: 3 },
      });
      await enter(page);
      await expand(page);
      await ask(page);
      const alert = control(page, "panel").getByRole("alert");
      await expect(alert.locator("strong")).toHaveText(stage);
      await expect(alert).toContainText(reason);
      if (code === "table_outside_task" || code.startsWith("sql_")) {
        await expect(alert).not.toContainText("这条建议无法应用到草稿。");
        await alert.getByText("诊断详情", { exact: true }).click();
        await expect(alert.getByText("执行编号（用于查询 AI 执行审计）：run-session-1", { exact: true })).toBeVisible();
      }
    }
  );
}

test("authentication failure directs the SQL author to the administrator and copies a standalone diagnostic", async ({
  page,
  context,
}) => {
  await backend(page, {
    failed: { error: "provider_authentication", text: "private-model-payload" },
  });
  await enter(page);
  await expand(page);
  await ask(page);
  const alert = control(page, "panel").getByRole("alert");
  await expect(alert).toContainText(
    "模型服务拒绝访问，请联系管理员核对认证信息和访问权限。"
  );
  await expect(alert.locator("strong")).toHaveText("模型调用失败");
  const copy = alert.getByRole("button", { name: "复制诊断信息" });
  await expect(copy).toBeHidden();
  await alert.getByText("诊断详情", { exact: true }).click();
  await expect(alert).toContainText("执行编号（用于查询 AI 执行审计）");
  await context.grantPermissions(["clipboard-read", "clipboard-write"]);
  await copy.click();
  const blank = await context.newPage();
  await blank.setContent('<textarea aria-label="诊断记录"></textarea>');
  const record = blank.getByRole("textbox", { name: "诊断记录" });
  await record.press("ControlOrMeta+v");
  const diagnostic = await record.inputValue();
  expect(diagnostic).toContain("SQL 助手");
  expect(diagnostic).toContain("模型调用失败");
  expect(diagnostic).toContain("模型服务拒绝访问");
  expect(diagnostic).toContain(
    "执行编号（用于查询 AI 执行审计）：run-session-1"
  );
  expect(diagnostic).not.toContain("private-model-payload");
});

test("failed and stopped executions preserve the active draft", async ({
  page,
}) => {
  const state = await backend(page, { failed: { error: "model_unavailable" } });
  await enter(page);
  await expand(page);
  await ask(page);
  const error = control(page, "panel").getByRole("article").getByRole("alert");
  await expect(error).toContainText("模型调用失败");
  await expect(error).toContainText("当前模型不可用，请联系管理员检查模型配置。");
  await expect(
    error.getByRole("button", { name: "复制诊断信息" })
  ).toBeHidden();
  await expect(control(page, "apply")).toHaveCount(0);
  state.failed = false;
  state.slow = true;
  await ask(page);
  await expect.poll(() => state.reads).toBeGreaterThan(1);
  state.available = false;
  state.availabilityReason = "disabled";
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(control(page, "panel").getByText(/AI 服务已关闭/)).toBeVisible();
  await control(page, "stop").click();
  await expect.poll(() => state.stops).toBe(1);
  await expect(control(page, "send")).toBeVisible();
  await expect(editor(page).locator(".cm-content")).toHaveText(initial);
  await assertUnrun(page, state);
});
test("a corrected table lookup explains the catalog miss and keeps both suggestions", async ({
  page,
}) => {
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toBeVisible();
  state.tools = [
    {
      callId: "miss",
      name: "get_table_fields",
      status: "SUCCEEDED",
      parameters: { table: '"other"."orders"' },
      outcome: "NO_MATCH",
      result: JSON.stringify({
        status: "NO_MATCH",
        code: "table_not_found",
        nextTool: "search_physical_tables",
      }),
    },
    {
      callId: "legacy-search",
      name: "search_semantics",
      status: "SUCCEEDED",
      parameters: { terms: "订单" },
    },
    {
      callId: "hit",
      name: "get_table_fields",
      status: "SUCCEEDED",
      parameters: { table: "orders" },
      fieldCount: 5,
    },
  ];
  await ask(page, "检查字段并生成 SQL");
  await expect(control(page, "apply")).toHaveCount(2);
  const process = control(page, "panel")
    .getByRole("article")
    .last()
    .locator(".assistant-process");
  await process.locator(":scope > button").click();
  await expect(process.locator(".tool-step > summary")).toContainText([
    "当前表目录没有匹配项",
    "查找已登记的表 订单",
    "5 个字段",
  ]);
  expect(state.closes).toBe(0);
});
test("a table outside the task is explained in current and legacy tool steps", async ({ page }) => {
  const code = "table_outside_task";
  await backend(page, {
    tools: [{ status: "INVALID", code, message: "fixture diagnostic" }, { code }].map((result, index) => ({
      callId: String(index + 1),
      name: "get_table_fields",
      status: "SUCCEEDED",
      parameters: {},
      result: JSON.stringify(result),
    })),
  });
  await enter(page);
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toBeVisible();
  const process = control(page, "panel").locator(".assistant-process");
  await process.locator(":scope > button").click();
  const steps = process.locator(".tool-step");
  await expect(steps).toHaveCount(2);
  for (const step of await steps.all()) {
    const summary = step.locator("summary");
    await expect(summary).toContainText("尚未确认目标表");
    await summary.click();
    await expect(step.locator(".tool-value p")).toContainText("可以换个关键词，或说明想查哪类业务数据");
    await expect(step.locator(".tool-value pre")).toHaveCount(0);
  }
});

test("a failed metadata tool leaves earlier authorized SQL available", async ({
  page,
}) => {
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toBeVisible();
  state.failedKind = "TOOL";
  state.failed = { error: "upstream_failed" };
  await ask(page, "再查一次字段");
  const panel = control(page, "panel");
  await expect(
    panel.getByRole("article").last().getByRole("alert")
  ).toContainText("工具执行失败");
  await expect(panel.getByRole("article").last().getByRole("alert")).toContainText(
    "本轮在执行工具时中断，具体原因尚未确认。"
  );
  await expect(panel.getByRole("article")).toHaveCount(2);
  await expect(control(page, "apply")).toHaveCount(1);
  await control(page, "apply").click();
  await page
    .locator(".ed-message-box:visible")
    .getByRole("button", { name: "确定", exact: true })
    .click();
  await expect(editor(page).locator(".cm-content")).toHaveText(proposal);
  expect(state.closes).toBe(0);
});
test("revocation during a progress read pauses history and shows the public reason without identifiers", async ({
  page,
}) => {
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toBeVisible();
  const requestId = "deadbeef00112233445566778899aabb";
  await page.route(
    "**/session-2/executions/run-session-2/events?**",
    (route) =>
      route.fulfill({
        status: 403,
        headers: { "X-DE-AI-Audit-Request": "1" },
        json: { messageKey: "i18n_ai_forbidden", requestId },
      })
  );
  await ask(page, "继续检查字段");
  const panel = control(page, "panel");
  const alert = panel.getByRole("alert").filter({ hasText: "进度读取中断" });
  await expect(alert).toContainText("当前权限不足，无法继续查看本轮回答。");
  await expect(alert.getByText("诊断详情", { exact: true })).toHaveCount(0);
  await expect(alert).not.toContainText("run-session-2");
  await expect(alert).not.toContainText(requestId);
  const articles = panel.getByRole("article");
  await expect(articles).toHaveCount(2);
  await expect(articles.first()).toContainText("已核对两笔已支付订单。");
  await expect(articles.last()).toContainText("继续检查字段");
  await expect(panel.getByText("历史对话 · 仅供查看", { exact: true })).toHaveCount(2);
  await expectPaused(page);
  await expect(control(page, "apply")).toHaveCount(0);
  await expect(control(page, "reference")).toHaveCount(0);
  await expect(control(page, "resume")).toHaveCount(0);
  await expect(editor(page).locator(".cm-content")).toHaveText(initial);
  expect(state.starts).toBe(2);
  expect(state.opens).toHaveLength(2);
  expect(state.stops).toBe(0);
  expect(state.releases).toEqual([]);

  await startNewConversation(page);
  await expect.poll(() => [...state.releases].sort()).toEqual([
    ["session-1", "true"],
    ["session-2", "true"],
  ]);
  await ask(page, "单独检查字段");
  await expect(control(page, "apply")).toBeVisible();
  expect(state.starts).toBe(3);
  expect(state.opens).toHaveLength(3);
  expect(state.opens[2].previousSessionId).toBeUndefined();
});
test("a new conversation refreshes availability and ignores a late denial", async ({ page }) => {
  await backend(page);
  await enter(page);
  await expand(page);
  let release;
  const held = new Promise((resolve) => (release = resolve));
  let polls = 0;
  await page.route("**/fixture-api/ai/availability", async (route) => {
    if (++polls === 1) {
      await held;
      return route.fulfill({ status: 403, json: { messageKey: "i18n_ai_forbidden" } });
    }
    return route.fulfill({ json: { available: false, reason: "disabled" } });
  });
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  try {
    await expect.poll(() => polls).toBe(1);
    await startNewConversation(page);
    await expect.poll(() => polls).toBe(2);
  } finally {
    release();
  }
  await expect(control(page, "panel")).toContainText("AI 服务已关闭，请联系管理员。");
  await expect(composer(page)).toBeEditable();
  await composer(page).fill("new draft");
  await expect(control(page, "send")).toBeDisabled();
});

test("confirmed session invalidation during a progress read explains why the chat paused", async ({
  page,
}) => {
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await page.route("**/session-1/executions/run-session-1/events?**", (route) =>
    route.fulfill({
      status: 403,
      json: { category: "FORBIDDEN", messageKey: "i18n_ai_session_invalidated" },
    })
  );
  await ask(page, "会话失效前已受理的问题");
  const panel = control(page, "panel");
  const alert = panel.getByRole("alert").filter({ hasText: "进度读取中断" });
  await expect(alert).toContainText("当前 AI 对话已失效，无法继续读取本轮进度。");
  await expect(panel.getByRole("article")).toContainText("会话失效前已受理的问题");
  await expectPaused(page);
  expect(state.starts).toBe(1);
  expect(state.releases).toEqual([]);
  await closeEditor(page);
  await expect.poll(() => state.releases).toEqual([["session-1", null]]);
});
test("closing the real drawer discards its late result and any old turn", async ({
  page,
}) => {
  let release;
  const held = new Promise((resolve) => (release = resolve));
  const state = await backend(page, { onRead: () => held });
  await enter(page);
  await expand(page);
  await ask(page);
  await expect.poll(() => state.reads).toBe(1);
  try {
    await closeEditor(page);
    await expect.poll(() => state.closes).toBe(1);
    await reopen(page);
    await expand(page);
  } finally {
    release();
  }
  await expect(control(page, "panel").getByRole("log")).toBeEmpty();
  state.onRead = null;
  await ask(page);
  await expect(control(page, "apply")).toHaveCount(1);
  expect(state.opens[1].editorId).not.toBe(state.opens[0].editorId);
  expect(state.opens[1].previousSessionId).toBeUndefined();
  await assertUnrun(page, state);
});
test("the next suggestion follows the prior suggestion until the author edits the draft", async ({
  page,
}) => {
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toHaveCount(1);
  await ask(page);
  await expect(control(page, "apply")).toHaveCount(2);
  expect(state.opens[1].sql).toBe(proposal);
  await expect(control(page, "panel").locator("article").nth(1)).toContainText(
    "建议 #1"
  );
  await editor(page).locator(".cm-content").fill("SELECT 77");
  await ask(page);
  await expect(control(page, "apply")).toHaveCount(3);
  expect(state.opens[2].sql).toBe("SELECT 77");
  await assertUnrun(page, state);
});

test("older suggestions can be copied to another source after a combined edit warning", async ({
  page,
}) => {
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toBeVisible();
  await editor(page).locator(".cm-content").fill("SELECT 77");
  await editor(page).locator(".ds-list").click();
  await page.getByRole("treeitem", { name: "Warehouse B" }).click();
  await ask(page);
  await expect(control(page, "apply")).toHaveCount(2);
  expect(state.opens[1]).toMatchObject({
    resourceId: "second",
    sql: "SELECT 77",
    previousSessionId: "session-1",
  });
  const old = control(page, "apply").first();
  state.available = false;
  state.availabilityReason = "organization_disabled";
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(control(page, "reference").first()).toBeDisabled();
  await old.click();
  const dialog = page.locator(".ed-message-box:visible");
  await expect(dialog).toContainText("Fixture MySQL");
  await expect(dialog).toContainText("Warehouse B");
  await expect(dialog).toContainText("覆盖");
  await dialog.getByRole("button", { name: "取消", exact: true }).click();
  await expect(editor(page).locator(".cm-content")).toHaveText("SELECT 77");
  await old.click();
  await dialog.getByRole("button", { name: "确定", exact: true }).click();
  await expect(editor(page).locator(".cm-content")).toHaveText(proposal);
  expect(state.lastCheck).toEqual({ id: "session-1", target: "second" });
  expect(state.checks).toBe(1);
  await assertUnrun(page, state);
  await expect(
    control(page, "panel").locator(".suggestion-heading").getByText("建议 SQL", { exact: true }).first()
  ).toBeVisible();
  await editor(page).getByRole("button", { name: "运行", exact: true }).click();
  await expect(editor(page).locator(".table-scroll")).toContainText("200");
  expect(state.previews).toHaveLength(1);
  expect(await page.evaluate(() => window.saved)).toBeUndefined();
});

test("a late suggestion stays tied to its original source after switching sources in Calcite", async ({ page }) => {
  const state = await backend(page);
  await enter(page, "&cross=1");
  await expand(page);
  const draft = editor(page).locator(".cm-content");
  let release;
  const pending = new Promise((resolve) => (release = resolve));
  state.onRead = () => pending;
  try {
    await ask(page);
    await expect.poll(() => state.reads).toBeGreaterThan(0);
    await selectSource(page, "Warehouse B");
  } finally {
    release();
  }

  const historical = control(page, "apply").first();
  await expect(historical).toHaveText("复制为草稿");
  await expect(draft).toHaveText(initial);

  await ask(page, "解释当前草稿");
  await expect(control(page, "apply")).toHaveCount(2);
  expect(state.opens[1]).toMatchObject({ resourceId: "second", isCross: true, sql: initial });
  await historical.click();
  const dialog = page.locator(".ed-message-box:visible");
  await expect(dialog).toContainText("Calcite");
  await dialog.getByRole("button", { name: "确定", exact: true }).click();
  await expect(draft).toHaveText(proposal);
  expect(state.lastCheck).toEqual({ id: "session-1", target: "second" });
  expect(state.targetIsCross).toBe(true);
  await ask(page, "继续改写");
  await expect(control(page, "apply")).toHaveCount(3);
  expect(state.opens[2]).toMatchObject({
    resourceId: "second",
    isCross: true,
    sql: proposal,
    suggestionReference: { sessionId: "session-1", executionId: "run-session-1" },
  });
  await assertUnrun(page, state);
});

test("switching the target away and back while copy authorization is pending preserves the draft", async ({ page }) => {
  const state = await backend(page);
  await enter(page);
  await expand(page);
  const draft = editor(page).locator(".cm-content");
  await ask(page);
  await expect(control(page, "apply")).toBeVisible();
  await selectSource(page, "Warehouse B");
  let release;
  const pending = new Promise((resolve) => (release = resolve));
  state.onCheck = () => pending;
  try {
    await control(page, "apply").click();
    await page.locator(".ed-message-box:visible").getByRole("button", { name: "确定", exact: true }).click();
    await expect.poll(() => state.checks).toBe(1);
    await selectSource(page, "Fixture MySQL");
    await selectSource(page, "Warehouse B");
  } finally {
    release();
  }
  await expect(control(page, "panel")).toContainText("目标或草稿已变化");
  await expect(draft).toHaveText(initial);
  await assertUnrun(page, state);
});

test("copy rechecks the SQL target after authorization during shutdown", async ({ page, context }) => {
  await context.grantPermissions(["clipboard-read", "clipboard-write"]);
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await ask(page);
  const panel = control(page, "panel");
  const copy = panel.getByRole("button", { name: "复制 SQL" });
  await expect(copy).toBeEnabled();
  state.available = false;
  state.availabilityReason = "disabled";
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(control(page, "reference")).toBeDisabled();
  await page.evaluate(() => navigator.clipboard.writeText("unchanged"));
  let release;
  const pending = new Promise(resolve => { release = resolve; });
  state.onCheck = () => pending;
  try {
    await copy.click();
    await expect.poll(() => state.checks).toBe(1);
    await selectSource(page, "Warehouse B");
  } finally {
    release();
  }
  await expect(panel.getByRole("alert")).toContainText("目标或草稿已变化");
  await expect(copy).toBeEnabled();
  expect(await page.evaluate(() => navigator.clipboard.readText())).toBe("unchanged");
  await copy.click();
  await expect.poll(() => page.evaluate(() => navigator.clipboard.readText())).toBe(proposal);
  expect(state.lastCheck).toEqual({ id: "session-1", target: "second" });
  expect(state.targetIsCross).toBe(false);
  expect(state.checks).toBe(2);
  await expect(editor(page).locator(".cm-content")).toHaveText(initial);
  await assertUnrun(page, state);
});

test("reopening SQL inherits the dataset mode for preview and assistance and saving preserves it", async ({ page }) => {
  const state = await backend(page);
  await enter(page);
  await expect(editor(page).getByRole("switch")).toHaveCount(0);
  await closeEditor(page);
  const header = page.locator(".dataset-db > .table-list .table-list-top");
  const mode = header.getByRole("switch");
  await expect(mode).toHaveAttribute("aria-checked", "false");
  await header.locator(".ed-switch__core").click();
  await expect(mode).toHaveAttribute("aria-checked", "true");
  await reopen(page);
  await expect(editor(page).getByRole("switch")).toHaveCount(0);
  await editor(page).locator(".cm-content").fill("SELECT 77");
  await editor(page).getByRole("button", { name: "运行", exact: true }).click();
  await expect(editor(page).locator(".table-scroll")).toContainText("200");
  expect(state.previews[0]).toMatchObject({ datasourceId: "source", isCross: true });
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toBeVisible();
  expect(state.opens[0]).toMatchObject({ resourceId: "source", isCross: true, sql: "SELECT 77" });
  await editor(page).getByRole("button", { name: "保存", exact: true }).click();
  await closeEditor(page);
  await expect(mode).toHaveAttribute("aria-checked", "true");
});

test("a workspace change invalidates a lost opening even with an empty collapsed panel", async ({ page }) => {
  await page.clock.install();
  const state = await backend(page);
  const opens = [];
  await page.route("**/fixture-api/ai/conversations?*", (route) => {
    opens.push(route.request().postDataJSON().openKey);
    return route.abort("connectionreset");
  });
  await enter(page);
  await expand(page);
  await ask(page, "old workspace");
  await expect.poll(() => opens.length).toBeGreaterThan(0);
  await expect(composer(page)).toHaveValue("old workspace");
  await composer(page).fill("");
  await control(page, "toggle").click();
  const beforeSwitch = opens.length;
  const refreshed = page.waitForResponse("**/fixture-api/ai/availability");
  await page.evaluate(() => window.aiSwitchUser("workspace"));
  await refreshed;
  await page.clock.fastForward(2000);
  await expectPaused(page);
  expect(opens).toHaveLength(beforeSwitch);
  await startNewConversation(page);
  expect(state.releases).toEqual([]);
});

for (const scope of ["user", "workspace", "proxy"]) {
  test(scope + " change preserves the prior editor activity as read-only", async ({ page }) => {
    const state = await backend(page);
    await enter(page);
    await expand(page);
    await ask(page, "身份变化前的 SQL 问题");
    await expect(control(page, "apply")).toBeVisible();
    await page.evaluate((scope) => window.aiSwitchUser(scope), scope);
    await expectPaused(page);
    const old = control(page, "panel").getByRole("article");
    await expect(old).toContainText("身份变化前的 SQL 问题");
    await expect(old).toContainText("已核对两笔已支付订单。");
    await expect(old).toContainText("历史对话 · 仅供查看");
    await expect(control(page, "apply")).toHaveCount(0);
    await expect(control(page, "reference")).toHaveCount(0);
    await expect(editor(page).locator(".cm-content")).toHaveText(initial);
    expect(state.checks).toBe(0);
    expect(state.starts).toBe(1);
  });
}

test("an explicit suggestion applies only once before automatic selection resumes", async ({
  page,
}) => {
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toBeVisible();
  await editor(page).locator(".cm-content").fill("SELECT 77");
  await control(page, "reference").first().click();
  await expect(composer(page)).toBeFocused();
  state.query = "SELECT 88";
  await ask(page);
  await expect(control(page, "apply")).toHaveCount(2);
  expect(state.opens[1].sql).toBe(proposal);
  await expect(control(page, "panel").locator(".assistant-reference")).toHaveCount(0);
  await ask(page);
  await expect(control(page, "apply")).toHaveCount(3);
  expect(state.opens[2]).toMatchObject({
    sql: "SELECT 88",
    suggestionReference: { sessionId: "session-2", executionId: "run-session-2" },
    previousSessionId: "session-2",
  });
  await expect(
    control(page, "panel")
      .locator("article")
      .last()
      .getByText(/生成依据/)
  ).toContainText("建议 #2");
});

test("a source continuation denied by permissions pauses SQL history until a manual new conversation", async ({
  page,
}) => {
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toBeVisible();
  await editor(page).locator(".ds-list").click();
  await page.getByRole("treeitem", { name: "Warehouse B" }).click();
  state.denyHistory = true;
  await ask(page, "独立核对当前数据源");
  await expectPaused(page);
  await expect(composer(page)).toHaveValue("独立核对当前数据源");
  const old = control(page, "panel").getByRole("article").first();
  await expect(old).toContainText("已核对两笔已支付订单。");
  await expect(old).toContainText("历史对话 · 仅供查看");
  await expect(control(page, "apply")).toHaveCount(0);
  expect(state.opens).toHaveLength(2);
  expect(state.opens[1].previousSessionId).toBe("session-1");
  expect(state.starts).toBe(1);

  await startNewConversation(page);
  await ask(page, "独立核对当前数据源");
  await expect(control(page, "apply")).toHaveCount(1);
  expect(state.opens).toHaveLength(3);
  expect(state.opens[2]).toMatchObject({ resourceId: "second", sql: initial });
  expect(state.opens[2].previousSessionId).toBeUndefined();
  expect(state.starts).toBe(2);
  await assertUnrun(page, state);
});

test("a natural reference cannot restart on a different datasource after history permission is lost", async ({ page }) => {
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toBeVisible();
  await editor(page).locator(".ds-list").click();
  await page.getByRole("treeitem", { name: "Warehouse B" }).click();
  state.denyHistory = true;
  await ask(page, "刚才 orders 的时间字段");
  await expectPaused(page);
  expect(state.opens).toHaveLength(2);
  expect(state.starts).toBe(1);
  expect(state.opens[1].previousSessionId).toBe("session-1");
});

test("a written reference leaves the edited SQL selected", async ({
  page,
}) => {
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toBeVisible();
  await editor(page).locator(".cm-content").fill("SELECT 77");
  await control(page, "input")
    .locator("textarea")
    .or(page.locator('textarea[data-testid="dataset-sql-assistant-input"]'))
    .fill("基于第一版建议再加日期");
  await control(page, "send").click();
  await expect(control(page, "apply")).toHaveCount(2);
  expect(state.opens[1].sql).toBe("SELECT 77");
});

test("each suggestion expands its own table and field evidence", async ({
  page,
}) => {
  const state = await backend(page, {
    evidence: [
      {
        table: "orders",
        inspected: true,
        description: "销售订单",
        grain: "每笔订单一行",
        relations: [{
          name: "下单客户",
          leftTable: "orders",
          rightTable: "customers",
          cardinality: "MANY_TO_ONE",
          joinType: "LEFT",
          actual: { leftTable: "customers", joinType: "INNER", rightTable: "orders" },
          conditions: [
            {leftField: "tenant_id", rightField: "tenant_id"},
            {leftField: "buyer_id", rightField: "cid"},
          ],
        }],
        fields: [
          {
            name: "pay_code",
            type: "CHAR",
            comment: "支付状态",
            businessName: "支付状态",
            description: "订单当前的付款状态",
            values: [{ value: "P", meaning: "已支付" }],
          },
        ],
      },
    ],
  });
  await enter(page);
  await expand(page);
  await ask(page);
  const cards = control(page, "panel").locator("article");
  await expect(cards.first().getByText("每笔订单一行")).toBeHidden();
  const evidence = cards.locator("details").filter({
    has: page.locator("summary", { hasText: "用表与字段依据" }),
  });
  await evidence.first().locator("summary").click();
  const fields = evidence.first().getByRole("table", { name: "orders" });
  await expect(fields.getByRole("columnheader")).toHaveText([
    "字段名",
    "字段类型",
    "字段说明",
  ]);
  const field = fields.getByRole("row").filter({
    has: page.getByRole("rowheader", { name: "pay_code", exact: true }),
  });
  await expect(field.getByRole("cell").first()).toHaveText("CHAR");
  const meaning = field.getByRole("cell").last();
  await expect(meaning).toContainText("订单当前的付款状态");
  await expect(meaning).toContainText("P → 已支付");
  await expect(fields.getByText("支付状态", { exact: true })).toHaveCount(1);
  for (const label of [
    "登记关联 · 下单客户 · MANY_TO_ONE",
    "orders LEFT JOIN customers",
    "customers INNER JOIN orders",
    "orders.tenant_id = customers.tenant_id",
    "orders.buyer_id = customers.cid",
  ]) {
    await expect(evidence.first()).toContainText(label);
  }
  state.query = "SELECT count(*) FROM items";
  state.evidence = [{ table: "items", inspected: false, fields: [] }];
  await ask(page);
  await evidence.nth(1).locator("summary").click();
  await expect(evidence.nth(1)).toContainText("items");
  await expect(evidence.nth(1)).not.toContainText("pay_code");
  await expect(cards.first()).toContainText("每笔订单一行");
  for (const [index, sql] of [proposal, state.query].entries()) {
    await expect(cards.nth(index).locator("summary, strong, small, pre")).toContainText([
      "用表与字段依据",
      `建议 #${index + 1} · 按已确认支付口径汇总实付金额`,
      /^建议 SQL$/,
      sql,
    ]);
  }
  await assertUnrun(page, state);
});

test("multiple SQL candidates in one answer keep evidence next to their own SQL", async ({
  page,
}) => {
  const state = await backend(page, {
    evidence: [{ table: "orders", inspected: false, fields: [] }],
    alternate: {
      sql: "SELECT COUNT(*) FROM items",
      evidence: [{ table: "items", inspected: false, fields: [] }],
    },
  });
  await enter(page);
  await expand(page);
  await ask(page);
  const answer = control(page, "panel").locator("article");
  const cards = answer.locator(".suggestion");
  await expect(cards).toHaveCount(2);
  await expect(answer.locator(".sql-evidence")).toHaveCount(2);
  for (const [i, { table, sql }] of [
    { table: "items", sql: state.alternate.sql },
    { table: "orders", sql: proposal },
  ].entries()) {
    const card = cards.nth(i);
    const evidence = card.locator(".sql-evidence");
    await evidence.locator("summary").click();
    await expect(evidence.locator(".table-title code")).toHaveText([table]);
    await expect(card.locator(".suggestion-code pre")).toHaveText(sql);
  }
  await assertUnrun(page, state);
});

test("the layout switch never dirties the SQL draft and falls back to editable source", async ({
  page,
}) => {
  const state = await backend(page);
  await enter(page);
  const drawer = editor(page);
  const draft = drawer.locator('.cm-content[contenteditable="true"]');
  const save = drawer.getByRole("button", { name: "保存", exact: true });
  const layout = drawer.getByRole("button", { name: "排版", exact: true });
  const original = drawer.getByRole("button", { name: "原文", exact: true });
  await expect(save).toBeDisabled();
  await layout.click();
  await expect(draft).toBeHidden();
  await expect(drawer.locator('.cm-content[aria-readonly="true"]')).toBeVisible();
  await expect(save).toBeDisabled();
  await original.click();
  await expect(draft).toHaveText(initial);
  await expect(save).toBeDisabled();
  await draft.fill("SELECT * FROM t WHERE $DE_PARAM{id = $[]}");
  await layout.click();
  await expect(drawer.getByRole("status")).toContainText("已保留原文");
  await expect(draft).toBeEditable();
  await expect(original).toHaveAttribute("aria-pressed", "true");
  await draft.fill("");
  await expect(layout).toBeDisabled();
  await assertUnrun(page, state);
});

test("system variable suggestions use editor identifiers without sending variable values", async ({
  page,
}) => {
  await page.addInitScript(() => {
    window.fixtureSystemVariables = [
      {
        id: "449000000000000003",
        name: "订单月份",
        type: "text",
        value: "private-fixture-value",
      },
    ];
  });
  const query =
    "SELECT SUM(actual_amt) AS total FROM orders WHERE $DE_PARAM{order_month = $f2cde[订单月份]} AND $DE_PARAM{pay_code = $f2cde[账号]}";
  const state = await backend(page, {
    query,
    previewTotals: ["100"],
  });
  await enter(page, "&assistantBlank=1");
  await expand(page);
  await ask(page, "按订单月份和当前账号筛选");
  const card = editor(page).locator(".suggestion-code");
  await expect(card.getByRole("button", { name: "排版" })).toHaveAttribute(
    "aria-pressed", "true"
  );
  expect(await card.locator("code").textContent()).toContain(
    "$DE_PARAM{order_month = $f2cde[订单月份]}"
  );
  await control(page, "apply").click();
  await expect(editor(page).locator(".cm-content")).toContainText("订单月份");
  const input = editor(page).locator(".editor-placeholder");
  await input.getByRole("button", { name: "排版" }).click();
  await expect(input.locator('.cm-content[aria-readonly="true"]')).toContainText("订单月份");
  const opening = state.opens[0];
  expect(opening.systemVariableNames).toEqual(
    expect.arrayContaining(["账号", "订单月份"])
  );
  const { systemVariableIds, ...otherFields } = opening;
  expect(systemVariableIds).toMatchObject({
    账号: "sysParams.userId",
    订单月份: "449000000000000003",
  });
  expect(JSON.stringify(otherFields)).not.toContain("449000000000000003");
  expect(JSON.stringify(opening)).not.toContain("private-fixture-value");
  await assertUnrun(page, state);
  await editor(page).getByRole("button", { name: "运行", exact: true }).click();
  await expect(editor(page).locator(".table-scroll")).toContainText("100");
  expect(Buffer.from(state.previews[0].sql, "base64").toString()).toBe(
    query
      .replace("订单月份", "449000000000000003")
      .replace("账号", "sysParams.userId")
  );
});

for (const legacy of [false, true]) {
  for (const cross of [false, true]) {
    test(`dashboard parameters reuse settings and preview defaults (legacy=${legacy}, cross=${cross})`, async ({
      page,
    }) => {
      const draft =
        "SELECT SUM(actual_amt) AS total FROM orders WHERE " +
        (legacy ? "oid >= ${minimum}" : "$DE_PARAM{oid >= $[minimum]}");
      const query =
        draft +
        " AND " +
        (legacy ? "pay_code = ${payment}" : "$DE_PARAM{pay_code = $[payment]}");
      const state = await backend(page, {
        query,
        previewTotals: ["140", "100"],
      });
      await enter(page, cross ? "&cross=1" : "");
      await editor(page).locator(".cm-content").fill(draft);
      const settings = page.locator(".sql-dataset-drawer .ed-drawer:visible");
      const openSettings = () =>
        editor(page)
          .getByRole("button", { name: "参数设置", exact: true })
          .click();
      const confirmSettings = () =>
        settings.getByRole("button", { name: "确认", exact: true }).click();
      await openSettings();
      const minimum = settings.getByRole("row").filter({ hasText: "minimum" });
      await minimum.locator(".select-type").click();
      await page
        .locator(".cascader-panel:visible")
        .getByText("数值", { exact: true })
        .click();
      await minimum.locator('input[type="number"]').fill("2");
      await confirmSettings();
      await expand(page);
      await ask(page, "保留最低订单号，增加支付状态仪表板参数");
      await control(page, "apply").click();
      await page
        .locator(".ed-message-box:visible")
        .getByRole("button", { name: "确定", exact: true })
        .click();
      await expect(editor(page).locator(".cm-content")).toHaveText(query);
      await assertUnrun(page, state);
      expect(state.opens[0].sql).toBe(draft);
      const run = () =>
        editor(page).getByRole("button", { name: "运行", exact: true }).click();
      await run();
      await expect(editor(page).locator(".table-scroll")).toContainText("140");
      const details = JSON.parse(state.previews[0].sqlVariableDetails);
      expect(details).toMatchObject([
        { variableName: "minimum", type: ["LONG"], defaultValue: "2" },
        { variableName: "payment", type: ["TEXT"], defaultValue: "" },
      ]);
      await openSettings();
      const payment = settings.getByRole("row").filter({ hasText: "payment" });
      await payment
        .locator('input[type="text"]:not([readonly])')
        .last()
        .fill("P");
      await confirmSettings();
      await run();
      await expect(editor(page).locator(".table-scroll")).toContainText("100");
      expect(JSON.parse(state.previews[1].sqlVariableDetails)[1]).toMatchObject(
        {
          variableName: "payment",
          type: ["TEXT"],
          defaultValue: "P",
          defaultValueScope: "EDIT",
        }
      );
      expect(await page.evaluate(() => window.saved)).toBeUndefined();
    });
  }
}

test("system variable catalog follows workspace changes in an open editor", async ({
  page,
}) => {
  await page.addInitScript(() => {
    window.fixtureSystemVariables = [
      { name: "旧空间变量", id: "449000000000000003", type: "text" },
    ];
  });
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await ask(page, "哪些系统变量可供查询？");
  await expect(control(page, "apply")).toBeVisible();
  expect(state.opens[0].systemVariableNames).toContain("旧空间变量");
  await page.evaluate(() => {
    window.fixtureSystemVariables = [
      { name: "新空间变量", id: "449000000000000004", type: "text" },
    ];
    window.aiSwitchUser("workspace");
  });
  await expectPaused(page);
  await startNewConversation(page);
  await ask(page, "哪些系统变量可供查询？");
  await expect.poll(() => state.opens.length).toBe(2);
  expect(state.opens[1].systemVariableNames).toContain("新空间变量");
  expect(state.opens[1].systemVariableNames).not.toContain("旧空间变量");
});

test("a current failed preview is used automatically for repair and a successful rerun stays private", async ({
  page,
}) => {
  const state = await backend(page, { previewTotals: ["row-secret"] });
  const failedSql = "SELECT misspelled_amt FROM orders";
  await page.route("**/fixture-api/dataset/previewSql", async (route) => {
    const request = route.request().postDataJSON();
    const sql = Buffer.from(request.sql, "base64").toString();
    if (sql !== failedSql) return route.fallback();
    state.previews.push(request);
    return route.fulfill({
      status: 400,
      json: {
        msg: "Unknown column 'misspelled_amt' in 'field list'; password=error-private",
        data: { previewEvidence: "fixture-failed-" + request.previewRunId },
      },
    });
  });
  await enter(page);
  const draft = editor(page).locator(".cm-content");
  await draft.fill(failedSql);
  const run = editor(page).getByRole("button", { name: "运行", exact: true });
  await expand(page);
  const panel = control(page, "panel");
  await run.click();
  await expect(page.getByText(/Unknown column 'misspelled_amt'/)).toBeVisible();
  await expect(panel.locator(".assistant-reference")).toHaveCount(0);
  await ask(page, "刚才为什么报错");
  await expect(control(page, "apply")).toHaveCount(1);
  expect(state.opens[0]).toMatchObject({
    sql: failedSql,
    preview: {
      outcome: "FAILED",
      runId: state.previews[0].previewRunId,
      evidence: "fixture-failed-" + state.previews[0].previewRunId,
      resourceId: "source",
      isCross: false,
    },
  });
  expect(state.opens[0].preview.revision).toBe(
    state.opens[0].preview.currentRevision
  );
  expect(JSON.stringify(state.opens)).not.toContain("error-private");
  await expect(panel.locator("article .generation-basis")).toContainText(/预览.*失败/);
  await control(page, "apply").click();
  await page
    .locator(".ed-message-box:visible")
    .getByRole("button", { name: "确定", exact: true })
    .click();
  await expect(draft).toHaveText(proposal);
  expect(state.previews).toHaveLength(1);
  await run.click();
  await expect(editor(page).locator(".table-scroll")).toContainText("row-secret");
  state.explain = true;
  await ask(page, "为什么订单重复");
  await expect(control(page, "panel").locator("article")).toHaveCount(2);
  await expect.poll(() => state.opens.length).toBe(2);
  expect(state.opens[1].sql).toBe(proposal);
  expect(state.opens[1].preview).toBeUndefined();
  expect(JSON.stringify(state.opens[1])).not.toContain("row-secret");
  expect(state.previews).toHaveLength(2);
  expect(await page.evaluate(() => window.saved)).toBeUndefined();
});

test("disabling AI during a manual preview preserves its table result", async ({
  page,
}) => {
  const state = await backend(page);
  let release;
  const gate = new Promise((resolve) => (release = resolve));
  let pending = false;
  await page.route("**/fixture-api/dataset/previewSql", async (route) => {
    pending = true;
    await gate;
    await route.fallback();
  });
  await enter(page);
  await expand(page);
  await editor(page).getByRole("button", { name: "运行", exact: true }).click();
  await expect.poll(() => pending).toBe(true);
  try {
    state.available = false;
    state.availabilityReason = "disabled";
    await page.evaluate(() => window.dispatchEvent(new Event("focus")));
    const panel = control(page, "panel");
    await expect(panel.getByRole("status")).toContainText("AI 服务已关闭，请联系管理员。");
    await expect(panel.getByRole("status")).toContainText("恢复后可继续提问。");
    await control(page, "toggle").click();
    await expand(page);
    await expect(panel.getByRole("status")).toContainText("AI 服务已关闭，请联系管理员。");
    await panel.getByRole("button", { name: "新对话", exact: true }).click();
    await expect(control(page, "toggle")).toHaveCount(0);
  } finally {
    release();
  }
  await expect(editor(page).locator(".table-scroll")).toContainText("200");
});

test("a late older preview cannot replace the newer result or cross datasource boundaries", async ({
  page,
}) => {
  const state = await backend(page);
  const staleSql = "SELECT delayed_column FROM orders";
  let release,
    started = false;
  const gate = new Promise((resolve) => (release = resolve));
  await page.route("**/fixture-api/dataset/previewSql", async (route) => {
    const req = route.request().postDataJSON();
    if (Buffer.from(req.sql, "base64").toString() !== staleSql)
      return route.fallback();
    started = true;
    await gate;
    await route.fulfill({
      status: 400,
      json: { msg: "Unknown column 'delayed_column'" },
    });
  });
  await enter(page);
  const draft = editor(page).locator(".cm-content");
  const run = editor(page).getByRole("button", { name: "运行", exact: true });
  await draft.fill(staleSql);
  await run.click();
  await expect.poll(() => started).toBe(true);
  const lateResponse = page.waitForResponse(
    (r) => r.url().endsWith("/previewSql") && r.status() === 400
  );
  try {
    const rerunHint = page.getByText(
      "草稿已更改，本次运行结果将被忽略。请重新运行以查看当前草稿的结果。",
      { exact: true }
    );
    await expect(rerunHint).toHaveCount(0);
    await draft.fill(proposal);
    await expect(rerunHint).toBeVisible();
    await run.click();
    await expect(editor(page).locator(".table-scroll")).toContainText("200");
  } finally {
    release();
  }
  await lateResponse;
  await expand(page);
  await ask(page, "为什么订单重复");
  await expect(control(page, "apply")).toBeVisible();
  expect(state.opens[0].sql).toBe(proposal);
  expect(state.opens[0].preview).toBeUndefined();
  await expect(editor(page).locator(".table-scroll")).toContainText("200");
  await expect(draft).toHaveText(proposal);
  await editor(page).locator(".ds-list").click();
  await page.getByRole("treeitem", { name: "Warehouse B" }).click();
  await draft.fill("SELECT 2");
  state.denyHistory = true;
  await ask(page, "刚才为什么报错");
  await expectPaused(page);
  expect(state.opens).toHaveLength(2);
  expect(state.starts).toBe(1);
  await startNewConversation(page);
  await ask(page, "检查当前草稿");
  await expect(control(page, "apply")).toBeVisible();
  expect(state.opens).toHaveLength(3);
  for (const open of state.opens.slice(1)) {
    expect(open).toMatchObject({ resourceId: "second", sql: "SELECT 2" });
    expect(open.preview).toBeUndefined();
  }
  expect(state.opens[2].previousSessionId).toBeUndefined();
});

test("a repair for a failed preview stays bound to its own source after switching the editor", async ({
  page,
}) => {
  const state = await backend(page);
  await page.route("**/fixture-api/dataset/previewSql", (route) =>
    route.fulfill({
      status: 400,
      json: { msg: "Unknown column 'missing_col'", data: { previewEvidence: "fixture-old-evidence" } },
    })
  );
  await enter(page);
  const draft = editor(page).locator(".cm-content");
  await draft.fill("SELECT missing_col FROM orders");
  await expand(page);
  await editor(page).getByRole("button", { name: "运行", exact: true }).click();
  await expect(page.getByText(/Unknown column 'missing_col'/)).toBeVisible();
  await ask(page, "刚才为什么报错");
  await expect(control(page, "apply")).toBeVisible();
  expect(state.opens[0]).toMatchObject({
    sql: "SELECT missing_col FROM orders",
    preview: { outcome: "FAILED", evidence: "fixture-old-evidence", currentResourceId: "source" },
  });
  expect(state.opens[0].resourceId).toBe(state.opens[0].preview.resourceId);
  await selectSource(page, "Warehouse B");
  await draft.fill("SELECT 2");
  await control(page, "apply").click();
  await expect(page.locator(".ed-message-box:visible")).toContainText(
    "Warehouse B"
  );
  await page
    .locator(".ed-message-box:visible")
    .getByRole("button", { name: /Cancel|取消/ })
    .click();
  await expect(draft).toHaveText("SELECT 2");
  await ask(page, "解释当前草稿");
  await expect.poll(() => state.opens.length).toBe(2);
  expect(state.opens[1]).toMatchObject({
    resourceId: "second",
    sql: "SELECT 2",
  });
  expect(state.opens[1].preview).toBeUndefined();
});

test("stop during continuation keeps the new idle context for the following question", async ({
  page,
}) => {
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toHaveCount(1);
  let release;
  const pending = new Promise((resolve) => (release = resolve));
  state.onOpen = () => pending;
  await ask(page, "continue");
  await expect.poll(() => state.opens.length).toBe(2);
  await composer(page).fill("next draft");
  await control(page, "stop").click();
  release();
  await expect(control(page, "send")).toBeVisible();
  await expect(composer(page)).toHaveValue("continue\nnext draft");
  await expect(control(page, "panel").getByRole("article")).toHaveCount(1);
  expect(state.stops).toBe(0);
  await ask(page, "which table did we use?");
  await expect(control(page, "apply")).toHaveCount(2);
  expect(state.opens[2].previousSessionId).toBe("session-2");
  expect(state.starts).toBe(2);
  expect(state.closes).toBe(0);
});

for (const lookup of [false, true]) {
  const outcome = lookup ? "lookup keeps the receipt unknown" : "submission restores the draft once";
  test(`editor ended on ${outcome}`, async ({ page }) => {
    const state = await backend(page);
    let release;
    const held = new Promise((resolve) => (release = resolve));
    const requests = [];
    await page.route("**/session-1/executions?*", async (route) => {
      requests.push(route.request().postDataJSON());
      await held;
      if (lookup && requests.length === 1) return route.abort("connectionreset");
      return route.fulfill({
        status: 404,
        json: { category: "NOT_FOUND", messageKey: "i18n_ai_editor_ended" },
      });
    });
    await enter(page);
    await expand(page);
    await ask(page, "original");
    try {
      await expect.poll(() => requests.length).toBe(1);
      await composer(page).fill("next draft");
    } finally {
      release();
    }
    const panel = control(page, "panel");
    await expect(panel).toContainText("原对话已结束");
    await expect(composer(page)).toHaveValue(lookup ? "next draft" : "original\nnext draft");
    await expect(panel.getByRole("article")).toHaveCount(lookup ? 1 : 0);
    if (lookup) {
      expect(requests[1].subscription).toBeUndefined();
      await expect(panel.getByRole("article")).toContainText("无法确认这次提交是否已受理");
    }
    await ask(page, "new question");
    await expect(control(page, "apply")).toBeVisible();
    expect(state.opens[1].previousSessionId).toBeUndefined();
  });
}

test("stop after submission waits for the same execution and leaves the next draft intact", async ({
  page,
}) => {
  const state = await backend(page, {
    stoppedAttempt: { attemptId: "first", retryEligible: true },
  });
  const submissions = [];
  let release;
  const pending = new Promise((resolve) => (release = resolve));
  await page.route("**/session-1/executions?*", async (route) => {
    submissions.push(route.request().postDataJSON());
    if (submissions.length === 1) return route.abort("connectionreset");
    await pending;
    return route.fulfill({
      json: { executionId: "run-session-1", status: "RUNNING" },
    });
  });
  await enter(page);
  await expand(page);
  await ask(page, "original");
  try {
    await expect.poll(() => submissions.length).toBe(2);
    await composer(page).fill("next draft");
    await control(page, "stop").click();
    expect(state.stops).toBe(0);
  } finally {
    release();
  }
  await expect.poll(() => state.stops).toBe(1);
  await expect(control(page, "send")).toBeEnabled();
  await expect(composer(page)).toHaveValue("next draft");
  await expect(control(page, "panel").getByRole("article")).toHaveCount(1);
  expect(submissions[0].subscription).toBeTruthy();
  expect(submissions[1].subscription).toBeUndefined();
  expect(submissions[1].submissionKey).toBe(submissions[0].submissionKey);
  await page.route("**/run-session-1/retry?*", (route) =>
    route.fulfill({ json: { executionId: "retry", attemptId: "second" } })
  );
  await page.route("**/retry/events?*", (route) =>
    route.fulfill({
      json: {
        sessionId: "session-1",
        contextVersion: "context-session-1",
        executionId: "retry",
        status: "COMPLETED",
        cursor: 1,
        events: [{ sequence: 1, type: "COMPLETED" }],
        result: { type: "EXPLANATION", text: "重试正常完成" },
      },
    })
  );
  const panel = control(page, "panel");
  await panel.getByRole("button", { name: "重试", exact: true }).click();
  await expect(panel).toContainText("重试正常完成");
  expect(state.stops).toBe(1);
});

for (const mismatch of ["stop", "stop with gap", "gap read"]) {
  test(`scope mismatch on ${mismatch} pauses the editor without further reads`, async ({ page }) => {
    const state = await backend(page);
    let release;
    const held = new Promise((resolve) => (release = resolve));
    let submitted = false;
    await page.route("**/session-1/executions?*", async (route) => {
      submitted = true;
      await held;
      return route.fallback();
    });
    const stopped = {
      sessionId: "session-1",
      executionId: "run-session-1",
      contextVersion: "context-session-1",
      status: "CANCELLED",
      cursor: mismatch === "stop" ? 0 : 2,
      events: [],
    };
    await page.route("**/run-session-1/stop?*", (route) =>
      route.fulfill({
        json: mismatch === "gap read" ? stopped : { ...stopped, executionId: "other" },
      })
    );
    let reads = 0;
    await page.route("**/run-session-1/events?*", (route) => {
      reads++;
      return route.fulfill({ json: { ...stopped, contextVersion: "other" } });
    });
    await enter(page);
    await expand(page);
    await ask(page, "original");
    try {
      await expect.poll(() => submitted).toBe(true);
      await control(page, "stop").click();
    } finally {
      release();
    }
    await expectPaused(page);
    await expect(control(page, "panel").getByRole("article")).toContainText("original");
    expect(reads).toBe(mismatch === "gap read" ? 1 : 0);
    expect(state.releases).toEqual([]);
  });
}

test("permission-version conflict during a progress read retries the same execution, while ordinary 409 only fails that turn", async ({
  page,
}) => {
  const state = await backend(page);
  await enter(page);
  await expand(page);
  await ask(page);
  await expect(control(page, "apply")).toHaveCount(1);

  const cursors = [];
  await page.route("**/session-2/executions/run-session-2/events?**", (route) => {
    cursors.push(new URL(route.request().url()).searchParams.get("after"));
    if (cursors.length === 1)
      return route.fulfill({
        status: 409,
        json: { category: "CONFLICT", messageKey: "i18n_error_conflict" },
      });
    return route.fallback();
  });
  await ask(page, "继续检查字段");
  await expect(control(page, "apply")).toHaveCount(2);
  await expect(control(page, "panel").getByRole("article")).toHaveCount(2);
  expect(cursors).toEqual(["0", "0"]);
  expect(state.starts).toBe(2);
  expect(state.opens).toHaveLength(2);
  expect(state.closes).toBe(0);

  let conflictReads = 0;
  await page.route("**/session-3/executions/run-session-3/events?**", (route) => {
    conflictReads++;
    return route.fulfill({
      status: 409,
      json: { category: "CONFLICT", messageKey: "i18n_ai_conflict" },
    });
  });
  await ask(page, "遇到普通冲突的 SQL 问题");
  const panel = control(page, "panel");
  await expect(panel.getByRole("article")).toHaveCount(3);
  await expect(panel.getByRole("alert")).toContainText("进度读取中断");
  await expect(panel.getByText(pauseWarning, { exact: true })).toHaveCount(0);
  await expect(control(page, "apply")).toHaveCount(2);
  await composer(page).fill("普通冲突后的第四问");
  await expect(control(page, "send")).toBeEnabled();
  expect(conflictReads).toBe(1);
  expect(state.starts).toBe(3);
  expect(state.closes).toBe(0);
});

test("recovers transient event reads and resumes the same execution after an outage", async ({
  page,
}) => {
  await page.clock.install();
  const state = await backend(page, { readFailures: Infinity });
  await enter(page);
  await expand(page);
  const recovering = control(page, "panel").getByText("连接中断，正在恢复", {
    exact: true,
  });
  await ask(page);
  await expect(recovering).toBeVisible();
  await page.clock.fastForward(18000);
  await expect(recovering).toBeVisible();
  await expect(control(page, "resume")).toHaveCount(0);
  state.readFailures = 0;
  await expect(control(page, "apply")).toHaveCount(1);
  expect(state.starts).toBe(1);

  state.readFailures = Infinity;
  await ask(page, "continue");
  await expect(recovering).toBeVisible();
  await page.clock.fastForward(31000);
  await expect(control(page, "resume")).toBeVisible();
  expect(state.starts).toBe(2);
  state.readFailures = 0;
  await control(page, "resume").click();
  await expect(control(page, "apply")).toHaveCount(2);
  expect(state.starts).toBe(2);

  state.readFailures = Infinity;
  await ask(page, "continue again");
  await expect(recovering).toBeVisible();
  await control(page, "stop").click();
  await expect(control(page, "send")).toBeVisible();
  expect(state.stops).toBe(1);
  expect(state.starts).toBe(3);
});

test("a new custom SQL node can apply its first suggestion before preview or save", async ({
  page,
}) => {
  const state = await backend(page);
  await page.goto("/?create=1");
  const canvas = page.locator(".drag-mask_dataset");
  await expect(canvas).toBeVisible();
  const dataTransfer = await page.evaluateHandle(() => {
    const drag = new DataTransfer();
    drag.setData(
      "text",
      JSON.stringify({
        tableName: "custom_sql",
        type: "sql",
        datasourceId: "source",
      })
    );
    return drag;
  });
  await canvas.dispatchEvent("drop", { dataTransfer });
  await expect(editor(page).locator(".cm-content")).toHaveText("");
  await expand(page);
  await ask(page);
  await control(page, "apply").click();
  await expect(editor(page).locator(".cm-content")).toHaveText(proposal);
  expect(state.opens[0].sql).toBe("");
  const panel = control(page, "panel");
  await startNewConversation(page);
  await expect(panel.locator(".assistant-reference")).toHaveCount(0);
  await expect(citeDraft(page)).toBeVisible();
  await ask(page, "解释当前 SQL");
  await expect(control(page, "apply")).toHaveCount(1);
  expect(state.opens[1]).toMatchObject({ sql: proposal, resourceId: "source" });
  expect(state.opens[1].previousSessionId).toBeUndefined();
  expect(state.previews).toHaveLength(0);
  expect(await page.evaluate(() => window.saved)).toBeUndefined();
});

test("inspect the selected SQL before sending and keep its exact snapshot on the answer", async ({
  page,
}) => {
  await backend(page);
  await enter(page);
  const sql = "\nSELECT actual_amt\n    FROM orders";
  const draft = editor(page).locator(".cm-content");
  await draft.fill("SELECT actual_amt\n    FROM orders");
  await draft.press("ControlOrMeta+Home");
  await draft.press("Enter");
  await expand(page);
  const panel = control(page, "panel");
  const footer = panel.locator("footer.composer");
  await expect(footer).not.toContainText("SELECT actual_amt");
  await citeDraft(page).click();
  await expect(composer(page)).toBeFocused();
  const reference = footer.getByRole("button", {
    name: "查看 SQL",
    exact: true,
  });
  const full = footer.locator(".reference-detail pre");
  await expect(reference).toContainText("编辑器当前 SQL");
  await expect(footer).not.toContainText("SELECT actual_amt");
  await reference.hover();
  await expect(full).toBeHidden();
  await reference.focus();
  await expect(full).toBeHidden();
  await reference.press("Enter");
  await expect(full).toBeVisible();
  expect(await full.textContent()).toBe(sql);
  await panel
    .getByRole("button", { name: "收起 SQL", exact: true })
    .press("Enter");
  await expect(full).toBeHidden();
  await reference.click();
  await expect(full).toBeVisible();
  await expect(footer).toContainText("编辑器当前 SQL");
  await ask(page);
  const turn = panel.getByRole("article");
  const snapshot = turn.locator("details").filter({ hasText: "生成依据" });
  await snapshot.locator("summary").click();
  await draft.fill("SELECT 88");
  expect(await snapshot.locator("pre").textContent()).toBe(sql);
});

test.describe("touch reference inspection", () => {
  test.use({ hasTouch: true, viewport: { width: 960, height: 720 } });
  test("a long single-line SQL reference stays within the sidebar and scrolls in full on tap", async ({
    page,
  }) => {
    await backend(page);
    await enter(page);
    const sql = "SELECT " + "actual_amt + ".repeat(45) + "0 FROM orders";
    await editor(page).locator(".cm-content").fill(sql);
    await expand(page);
    const panel = control(page, "panel");
    await citeDraft(page).tap();
    const reference = panel.getByRole("button", {
      name: "查看 SQL",
      exact: true,
    });
    await expect(reference).toBeInViewport({ ratio: 1 });
    await expect(panel.locator("footer.composer")).not.toContainText("actual_amt");
    await reference.tap();
    const full = panel.locator("footer.composer .reference-detail pre");
    await expect(full).toBeInViewport({ ratio: 1 });
    expect(await full.textContent()).toBe(sql);
    expect(
      await full.evaluate((el) => {
        el.scrollLeft = 75;
        return el.scrollLeft;
      })
    ).toBe(75);
    await panel.getByRole("button", { name: "取消引用" }).tap();
    await expect(panel.locator(".assistant-reference")).toHaveCount(0);
  });
});

test("completed SQL process reads a large field result on expansion and pauses on denial", async ({ page }) => {
  const state = await backend(page);
  const scope = {
    sessionId: "session-1",
    contextVersion: "context-session-1",
    executionId: "run-session-1",
  };
  const field = "last_authorized_field";
  let reads = 0;
  await page.route("**/tools/4?*", (route) => {
    reads++;
    if (reads > 1) return route.fulfill({ status: 403, json: {} });
    return route.fulfill({
      json: {
        callId: "fields",
        name: "get_table_fields",
        status: "SUCCEEDED",
        parameters: { table: "orders" },
        result: JSON.stringify({
          fields: Array.from({ length: 80 }, (_, i) => ({
            name: i === 79 ? field : `order_field_${i}`,
          })),
        }),
      },
    });
  });
  await page.route("**/executions/*/events**", (route) =>
    route.fulfill({
      json: {
        ...scope,
        status: "COMPLETED",
        cursor: 6,
        metering: { elapsedMillis: 720, usageStatus: "MISSING", inputTokens: null, outputTokens: null },
        events: [
          { sequence: 1, type: "TEXT", text: "\n定位订单表。\n\n\n" },
          {
            sequence: 2,
            type: "TOOL",
            tool: {
              callId: "tables",
              name: "search_registered_tables",
              status: "SUCCEEDED",
              parameters: { terms: "订单" },
              result: '{"tables":["orders"]}',
            },
          },
          { sequence: 3, type: "TEXT", text: "核对订单表字段。" },
          {
            sequence: 4,
            type: "TOOL",
            tool: {
              callId: "fields",
              name: "get_table_fields",
              status: "SUCCEEDED",
              parameters: { table: "orders" },
              resultSequence: 4,
              stepNumber: 2,
              fieldCount: 80,
            },
          },
          { sequence: 5, type: "TEXT", text: "订单字段已核对。" },
          { sequence: 6, type: "COMPLETED" },
        ],
        result: {
          type: "SQL_SUGGESTION",
          text: "订单字段已核对。",
          sql: "SELECT order_id FROM orders",
          evidence: [{ table: "orders", inspected: true, fields: [] }],
        },
      },
    })
  );
  await enter(page);
  await expand(page);
  await ask(page, "检查订单表");
  const article = control(page, "panel").getByRole("article");
  const process = article.locator(".assistant-process");
  await expect(
    article.getByText("订单字段已核对。", { exact: true })
  ).toBeVisible();
  const summary = process.locator(":scope > button");
  await expect(summary).toHaveAttribute("aria-expanded", "false");
  await expect(summary).toHaveText("执行过程 · 总耗时 720 ms");
  await expect(process.getByText("定位订单表。", { exact: true })).toBeVisible();
  await expect(article.getByText("用表与字段依据", { exact: true })).toBeVisible();
  await expect(article.locator("footer")).toContainText("Token 未返回");
  await expect(article.locator("footer")).not.toContainText("总耗时");
  await summary.click();
  await expect(process.locator(".assistant-answer, .tool-step > summary")).toHaveText([
    "定位订单表。",
    "步骤 1 · 查找已登记的表 订单 · 成功",
    "核对订单表字段。",
    "步骤 2 · 读取 orders 表结构 · 80 个字段",
  ]);
  expect(reads).toBe(0);
  state.available = false;
  state.availabilityReason = "disabled";
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(control(page, "reference")).toBeDisabled();
  const fields = process.locator("details").last();
  await fields.locator("summary").click();
  await expect(fields.getByText(new RegExp(field))).toBeVisible();
  const result = fields.locator("dd").filter({ hasText: field });
  expect(await result.evaluate((el) => el.scrollHeight > el.clientHeight)).toBe(true);
  expect(reads).toBe(1);
  await fields.locator("summary").click();
  await fields.locator("summary").click();
  await expect(article).toContainText("历史对话 · 仅供查看");
  await expect(fields.getByText(new RegExp(field))).toBeVisible();
  await expect(control(page, "apply")).toHaveCount(0);
  await expect(composer(page)).not.toBeEditable();
  await fields.locator("summary").click();
  await fields.locator("summary").click();
  expect(reads).toBe(2);
  expect(state.closes).toBe(0);
});

test("a checked card appears during explanation and stop catches up the same answer", async ({ page }) => {
  const state = await backend(page);
  const scope = { sessionId: "session-1", contextVersion: "context-session-1", executionId: "run-session-1" };
  const suggestions = [{ type: "SQL_SUGGESTION", candidateId: "checked", sql: proposal, text: "" }];
  const events = [
    { sequence: 1, type: "TEXT", text: "仅汇总已支付订单。" },
    { sequence: 2, type: "TOOL", tool: { callId: "1", name: "propose_sql", status: "SUCCEEDED", parameters: {}, outcome: "NOT_RUN" } },
    { sequence: 3, type: "TEXT", text: "金额按订单计算" },
    { sequence: 4, type: "CANCELLED", error: "cancelled" },
  ];
  let stopped = false;
  await page.route("**/executions/*/events**", route => {
    const cursor = stopped ? 4 : 2;
    const after = Number(new URL(route.request().url()).searchParams.get("after"));
    return route.fulfill({ json: {
      ...scope, suggestions, cursor, status: stopped ? "CANCELLED" : "RUNNING",
      events: events.slice(after, cursor),
    } });
  });
  await page.route("**/executions/*/stop?*", route => {
    stopped = true;
    return route.fulfill({ json: { ...scope, suggestions, status: "CANCELLED", cursor: 4, events: events.slice(3) } });
  });
  await enter(page);
  await expand(page);
  await ask(page, "解释并优化这段 SQL");
  const article = control(page, "panel").getByRole("article");
  const apply = control(page, "apply");
  const reference = control(page, "reference");
  const copy = article.getByRole("button", { name: "复制 SQL" });
  await expect(article.locator(".suggestion-code")).toContainText(proposal);
  await expect(article.locator(".tool-step > summary")).toContainText("建议 SQL（未运行）");
  await expect(apply).toHaveText("回答生成中");
  await expect(apply).toContainClass("is-loading");
  const loadingWidth = (await apply.boundingBox()).width;
  await expect(apply).toBeDisabled();
  await expect(reference).toBeDisabled();
  await expect(copy).toBeDisabled();
  await control(page, "stop").click();
  await expect(article.locator(".assistant-answer")).toHaveText(["仅汇总已支付订单。", "金额按订单计算"]);
  await expect(article.locator(".suggestion-code")).toHaveCount(1);
  await expect(apply).toHaveText("应用到当前草稿");
  await expect(apply).not.toContainClass("is-loading");
  expect((await apply.boundingBox()).width).toBe(loadingWidth);
  await expect(apply).toBeEnabled();
  await expect(reference).toBeEnabled();
  await expect(copy).toBeEnabled();
  await expect(article.getByRole("alert")).toBeVisible();
  expect(state.starts).toBe(1);
  expect(state.checks).toBe(0);
  await assertUnrun(page, state);
});

test("a truncated response keeps its partial SQL explanation and gives the reason", async ({ page }) => {
  await backend(page, { truncated: true });
  await enter(page);
  await expand(page);
  await ask(page, "解释当前 SQL");
  const answer = control(page, "panel").getByRole("article");
  await expect(answer).toContainText("部分 SQL 解释");
  await expect(answer.getByRole("alert")).toContainText("回答已被截断");
  await expect(control(page, "apply")).toHaveCount(0);
  await expect(editor(page).locator(".cm-content")).toHaveText(initial);
});


for (const loss of editorLosses) {
  test("online SQL keeps suggestions past 30 minutes and preserves history after " + loss, async ({ page }) => {
    await page.clock.install();
    const state = await backend(page);
    await enter(page);
    await expand(page);
    await ask(page, "原 SQL 问题");
    await expect(control(page, "apply")).toBeVisible();
    await page.clock.fastForward(31 * 60 * 1000);
    await expect(control(page, "apply")).toBeEnabled();
    await editor(page).locator(".cm-content").fill("SELECT 77");
    await expireEditor(page, loss, "session-1", state.opens[0].editorId);
    await expect(control(page, "panel")).toContainText("原 SQL 问题");
    await expect(control(page, "panel")).toContainText("已核对两笔已支付订单。");
    await expect(control(page, "apply")).toHaveCount(0);
    await expect(control(page, "reference")).toHaveCount(0);
    await control(page, "send").click();
    await expect.poll(() => state.opens.length).toBe(2);
    expect(state.opens[1].previousSessionId).toBeFalsy();
    expect(state.opens[1].editorId).not.toBe(state.opens[0].editorId);
    await expect(control(page, "panel").getByRole("article").last()).toContainText("保留这条草稿");
    expect(state.opens[1].sql).toBe("SELECT 77");
    await expect(control(page, "apply")).toHaveCount(1);
    await expect(control(page, "panel")).toContainText("原 SQL 问题");
  });
}
