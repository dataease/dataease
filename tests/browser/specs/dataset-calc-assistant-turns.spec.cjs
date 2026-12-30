const { test, expect } = require("@playwright/test");

const { editorLosses, expireEditor } = require("../fixtures/dataset-editor/conversations.cjs");

const first = "[orders_id] - [items_id]";
const second = "([orders_id] - [items_id]) / [orders_id]";
const manual = "[items_id] * 2";
const expressions = [first, second, "1", "2", "3", "4"];
const button = (scope, name) =>
  scope.getByRole("button", { name, exact: true });
const pauseNotice = (scope) =>
  scope
    .getByRole("status")
    .filter({ hasText: /^当前对话已暂停。请点击「新对话」后继续。$/ });

async function serveTurns(page) {
  const state = {
    availability: { available: true },
    opens: [],
    checks: [],
    closed: [],
    replied: [],
    beforeResult: null,
    expressions: [...expressions],
  };
  await page.route("**/fixture-api/ai/**", async (route) => {
    const request = route.request();
    const path = new URL(request.url()).pathname;
    if (/\/conversations\/[^/]+\/subscriptions$/.test(path)) return route.fulfill({ json: {} });
    const reply = (json) => route.fulfill({ json });
    if (path.endsWith("/availability")) return reply(state.availability);
    if (path.endsWith("/conversations")) {
      const opening = request.postDataJSON();
      const index = state.opens.push(opening);
      return reply({
        editorId: opening.editorId,
        resourceId: opening.resourceId,
        resourceName: "Fixture MySQL",
        resourceVersion: "r1",
        sessionId: "s" + index,
        contextVersion: "v" + index,
        draftVersion: "d" + index,
        expiresAt: 0,
      });
    }
    const sessionId = path.split("/")[4];
    const n = Number(sessionId.slice(1));
    const executionId = "e" + n;
    const opening = state.opens[n - 1];
    if (request.method() === "DELETE") {
      state.closed.push(sessionId);
      return reply({});
    }
    if (path.endsWith("/executions"))
      return reply({ executionId, status: "RUNNING" });
    const result = state.clarification && n === 1 ? {
      type: "EXPLANATION",
      text: state.clarification,
    } : {
      type: "CALC_FIELD_SUGGESTION",
      text: state.answerText ?? "已生成公式。",
      calcField: {
        expression: state.expressions[n - 1],
        name: "建议名" + n,
        groupType: "q",
        deType: 3,
        validation: "DETAIL_PASS",
      },
      resourceId: opening.resourceId,
      resourceVersion: "r1",
      editorId: opening.editorId,
      draftVersion: "d" + n,
    };
    const alternateResult =
      n === 1 && state.initialAlternate
        ? {
            ...result,
            candidateId: "alternate",
            calcField: { ...result.calcField, expression: state.initialAlternate },
          }
        : undefined;
    if (path.endsWith("/check-application")) {
      state.checks.push(sessionId);
      return reply(
        request.postDataJSON().candidateId === "alternate" ? alternateResult : result
      );
    }
    if (path.endsWith("/events")) {
      if (state.beforeResult) await state.beforeResult(n);
      await reply({
        sessionId,
        executionId,
        contextVersion: "v" + n,
        status: "COMPLETED",
        cursor: 1,
        events: [],
        result: alternateResult ? { ...result, candidateId: "primary" } : result,
        suggestions: alternateResult ? [alternateResult] : undefined,
      });
      state.replied.push(sessionId);
      return;
    }
    throw Error("Unexpected AI call: " + path);
  });
  return state;
}

async function openDrawer(page) {
  await button(page, "新建计算字段").click();
  const drawer = page.locator(".calc-field-drawer");
  await button(drawer, "计算字段助手").click();
  return drawer;
}

async function ask(drawer, question) {
  await drawer.locator("textarea").fill(question);
  await button(drawer, "发送").click();
}

async function completed(drawer, index) {
  const turn = drawer.getByRole("article").nth(index - 1);
  await expect(button(turn, "应用到当前草稿")).toBeEnabled();
  return turn;
}

test("a queued question keeps its original wait time and can stop before any model request", async ({ page }) => {
  await serveTurns(page);
  const run = {
    sessionId: "s1",
    executionId: "e1",
    contextVersion: "v1",
    attemptId: "a1",
    status: "QUEUED",
  };
  const queued = { sequence: 1, type: "QUEUED" };
  await page.route("**/s1/executions?*", route => {
    run.acceptedAt = Date.now() - 20000;
    return route.fulfill({ json: run });
  });
  let stopped = false;
  const terminal = () => ({
    ...run,
    status: "CANCELLED",
    retryEligible: true,
    cursor: 2,
    events: [{ sequence: 2, type: "CANCELLED", modelRequests: 0 }],
    metering: { elapsedMillis: 22000, usageStatus: "MISSING" },
  });
  await page.route("**/executions/e1/events?*", route => {
    const after = Number(new URL(route.request().url()).searchParams.get("after"));
    const result = stopped ? terminal() : { ...run, cursor: 1, events: [] };
    if (!after) result.events.unshift(queued);
    return route.fulfill({ json: result });
  });
  await page.route("**/executions/e1/stop?*", route => {
    stopped = true;
    return route.fulfill({ json: terminal() });
  });
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "计算利润率");
  const question = drawer.getByRole("article");
  await expect(question).toContainText("计算利润率");
  const timer = question.getByRole("timer");
  const seconds = async () => Number((await timer.innerText()).match(/已等待 (\d+) 秒/)[1]);
  const initial = await seconds();
  expect(initial).toBeGreaterThanOrEqual(20);
  await expect.poll(seconds).toBeGreaterThan(initial);
  await button(drawer, "停止生成").click();
  await expect(timer).toHaveCount(0);
  await expect(question).toContainText("回答已停止");
  await expect(question).toContainText("未向模型发送请求");
  await expect(button(question, "重试")).toBeEnabled();
});

test("a timed-out model answer retains its original formula and retries under the same question", async ({ page, context }) => {
  const state = await serveTurns(page);
  const retryRequests = [];
  await page.route("**/executions/e1/events?*", route => route.fulfill({ json: {
    sessionId: "s1", executionId: "e1", contextVersion: "v1", attemptId: "a1",
    diagnosticId: "e1",
    retryEligible: true, status: "FAILED", cursor: 1,
    recovery: { stepKind: "MODEL", technicalRetries: 1, corrections: 0 },
    events: [{ sequence: 1, type: "FAILED", error: "timeout" }]
  }}));
  await page.route("**/executions/e1/retry?*", route => {
    retryRequests.push(route.request().postDataJSON());
    return route.fulfill({ json: { sessionId: "s1", executionId: "e2", contextVersion: "v1", attemptId: "a2", sourceAttemptId: "a1", status: "RUNNING" } });
  });
  await page.route("**/executions/e2/events?*", route => route.fulfill({ json: {
    sessionId: "s1", executionId: "e2", contextVersion: "v1", status: "COMPLETED", cursor: 1,
    events: [], result: { type: "EXPLANATION", text: "请确认分母字段。" }
  }}));
  await page.goto("/");
  const drawer = await openDrawer(page);
  const editor = drawer.locator(".cm-content");
  await editor.fill(first);
  await ask(drawer, "用这个公式算增长率");
  const question = drawer.getByRole("article");
  const error = question.getByRole("alert");
  await expect(error).toContainText("模型调用");
  await expect(error).toContainText("超时");
  await expect(error).toContainText("尚未生成公式");
  await context.grantPermissions(["clipboard-read", "clipboard-write"]);
  await error.getByText("诊断详情", { exact: true }).click();
  await button(error, "复制诊断信息").click();
  const diagnostic = await page.evaluate(() => navigator.clipboard.readText());
  expect(diagnostic).toContain("模型调用失败");
  expect(diagnostic).toContain("尚未生成公式");
  expect(diagnostic).toContain("计算字段助手");
  expect(diagnostic).toContain("执行编号（用于查询 AI 执行审计）：e1");
  expect(diagnostic).not.toContain(first);
  await editor.fill(manual);
  await button(error, "重试").click();
  await expect(question.getByText("请确认分母字段。")).toBeVisible();
  await expect(question).toHaveCount(1);
  await expect(question.getByText("用这个公式算增长率", { exact: true })).toHaveCount(1);
  await expect(error).toBeHidden();
  await question.locator("summary").filter({hasText:"上次回答"}).click();
  await expect(error).toBeVisible();
  await expect(editor).toHaveText(manual);
  expect(state.opens.map(open => open.sql)).toEqual([first]);
  expect(retryRequests).toEqual([{expectedAttemptId: "a1", retryKey: expect.any(String)}]);
});

for (const [stepKind, heading, reason] of [
  ["MODEL", "模型调用阶段中断", "本轮在调用模型服务时中断，具体原因尚未确认。"],
  ["TOOL", "工具执行失败 · read_dialect_guide", "本轮在执行工具时中断，具体原因尚未确认。"],
]) {
  test(`an unknown ${stepKind} failure identifies its confirmed phase`, async ({ page }) => {
    await serveTurns(page);
    const events = [];
    if (stepKind === "TOOL") {
      events.push({
        sequence: 1,
        type: "TOOL",
        tool: { callId: "tool-1", name: "read_dialect_guide", status: "FAILED" },
      });
    }
    events.push({ sequence: events.length + 1, type: "FAILED", error: "upstream_failed" });
    await page.route("**/executions/e1/events?*", (route) => route.fulfill({
      json: {
        sessionId: "s1", executionId: "e1", contextVersion: "v1", attemptId: "a1",
        diagnosticId: "e1",
        retryEligible: true, status: "FAILED", cursor: events.length,
        recovery: { stepKind, technicalRetries: 0, corrections: 0 }, events,
      },
    }));
    await page.goto("/");
    const drawer = await openDrawer(page);
    await ask(drawer, "计算订单差额");
    const failure = drawer.getByRole("article").getByRole("alert");
    await expect(failure.locator("strong")).toHaveText(heading);
    await expect(failure).toContainText(reason);
    await failure.getByText("诊断详情", { exact: true }).click();
    await expect(failure).toContainText("执行编号（用于查询 AI 执行审计）：e1");
    await expect(button(failure, "重试")).toBeEnabled();
  });
}

test("a step limit explains why the answer stopped after a successful model call", async ({ page }) => {
  await serveTurns(page);
  await page.route("**/executions/e1/events?*", (route) =>
    route.fulfill({
      json: {
        sessionId: "s1",
        executionId: "e1",
        contextVersion: "v1",
        attemptId: "a1",
        retryEligible: true,
        status: "FAILED",
        cursor: 2,
        recovery: { stepKind: "MODEL", technicalRetries: 0, corrections: 0 },
        events: [
          {
            sequence: 1,
            type: "TOOL",
            tool: {
              name: "propose_calc_field",
              callId: "proposal-1",
              status: "SUCCEEDED",
              parameters: { name: "更新时间" },
              outcome: "INVALID",
              result: JSON.stringify({
                status: "INVALID",
                code: "unsupported_formula_function",
                function: "DATE_FORMAT",
              }),
            },
          },
          {
            sequence: 2,
            type: "FAILED",
            error: "step_limit",
            modelRequests: 2,
            maxModelRequests: 2,
          },
        ],
      },
    })
  );
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "按日期展示更新时间");
  const error = drawer.getByRole("alert");
  await expect(error.locator("strong")).toHaveText("未完成");
  await expect(error).toContainText(
    "本轮已向模型请求 2 次，达到上限 2 次，无法继续请求。"
  );
  await expect(error).not.toContainText(/输出长度|检查服务状态/);
  await drawer.locator(".assistant-process > button").click();
  await drawer.locator(".tool-step > summary").click();
  await expect(drawer.locator(".tool-detail")).toContainText(
    "计算字段助手暂不支持函数 DATE_FORMAT。"
  );
  await expect(button(error, "重试")).toBeEnabled();
});

test("clarification accepts a free-text calculation period before suggesting a formula", async ({ page }) => {
  const state = await serveTurns(page);
  state.clarification = "增长率应对比哪个期间？\n1. 上月\n2. 去年同期";
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "算增长率");
  const question = drawer.getByRole("article").first();
  const lastMonth = button(question, /^1[、.)]\s*上月$/);
  await expect(lastMonth).toBeEnabled();
  await expect(button(question, "应用到当前草稿")).toHaveCount(0);
  const input = drawer.locator("textarea");
  await input.fill("使用上周的订单量");
  await input.press("Enter");
  await completed(drawer, 2);
  await expect(lastMonth).toBeDisabled();
  await expect(lastMonth).toHaveAttribute("aria-pressed", "false");
  expect(state.opens[1].previousSessionId).toBe("s1");
});

test("numbered clarification choices fit the narrow panel and accept a typed number", async ({
  page,
}) => {
  const state = await serveTurns(page);
  const labels = [
    "下单日期",
    "按订单完成支付的日期统计。若订单跨月完成支付，将其计入实际支付的月份。",
    "payment" + "Settlement".repeat(12),
  ];
  state.clarification = [
    "使用哪个日期？",
    ...labels.map((label, index) => `${index + 1}、${label}`),
  ].join("\n");
  await page.goto("/");
  const drawer = await openDrawer(page);
  await page.setViewportSize({ width: 800, height: 680 });
  await ask(drawer, "按月汇总订单");
  const turn = drawer.getByRole("article").first();
  const choices = turn.getByRole("button", { name: /^\d+[、.)]/ });
  await expect(choices).toHaveCount(labels.length);
  const content = await turn.boundingBox();
  let previousBottom = content.y;
  let labelLeft;
  for (const [index, label] of labels.entries()) {
    const choice = choices.nth(index);
    await expect(choice).toHaveAccessibleName(
      new RegExp(`^${index + 1}[、.)]\\s*${label}$`)
    );
    const box = await choice.boundingBox();
    expect(box.x).toBeCloseTo(content.x, 0);
    expect(box.width).toBeCloseTo(content.width, 0);
    expect(box.y).toBeGreaterThanOrEqual(previousBottom);
    previousBottom = box.y + box.height;
    const lines = await choice
      .getByText(label, { exact: true })
      .evaluate((text) => {
        const range = document.createRange();
        range.selectNodeContents(text);
        return Array.from(range.getClientRects(), (line) => ({
          left: line.left,
          right: line.right,
          bottom: line.bottom,
        }));
      });
    expect(lines.length).toBeGreaterThan(index === 0 ? 0 : 1);
    labelLeft ??= lines[0].left;
    for (const line of lines) {
      expect(line.left).toBeCloseTo(labelLeft, 0);
      expect(line.right).toBeLessThanOrEqual(box.x + box.width + 1);
      expect(line.bottom).toBeLessThanOrEqual(previousBottom + 1);
    }
  }
  const history = drawer.getByRole("log");
  expect(
    await history.evaluate((el) => el.scrollWidth - el.clientWidth)
  ).toBeLessThanOrEqual(1);
  await turn.screenshot({
    path: test.info().outputPath("numbered-choices.png"),
  });
  await ask(drawer, "2");
  await completed(drawer, 2);
  await expect(choices.nth(1)).toBeDisabled();
  await expect(choices.nth(1)).toHaveAttribute("aria-pressed", "false");
  await expect(choices.nth(0)).toHaveAttribute("aria-pressed", "false");
});

test("formats only the formula preview and keeps the original for copy and apply", async ({
  page,
  context,
}) => {
  const state = await serveTurns(page);
  const field = "[payment_provider_transaction_reference]";
  const formula = `CONCAT(${field}, '  ', [orders_id])`;
  const example = formula.replace("'  '", "' '");
  const fenced = (text) => ["```", text, "```"].join("\n");
  state.expressions[0] = formula;
  state.answerText = [
    "标签包含交易流水号和订单编号。",
    "按以下顺序拼接。",
    "1. 读取交易流水号。\n2. 追加订单编号。\n   - 两者之间保留两个空格。",
    fenced(`CONCAT(\n  ${field}, '  ',\n  [orders_id]\n)`),
    "如果只需要一个空格，可以使用这个写法。",
    fenced(example),
  ].join("\n\n");
  await context.grantPermissions(["clipboard-read", "clipboard-write"]);
  await page.setViewportSize({ width: 800, height: 1120 });
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "生成订单标签");
  const turn = await completed(drawer, 1);
  const answer = turn.locator(".assistant-answer");
  const firstBox = await answer
    .getByText("标签包含交易流水号和订单编号。", { exact: true })
    .boundingBox();
  const secondBox = await answer
    .getByText("按以下顺序拼接。", { exact: true })
    .boundingBox();
  expect(secondBox.y).toBeGreaterThan(firstBox.y + firstBox.height);
  const items = answer.locator("ol > li");
  await expect(items).toHaveCount(2);
  const nested = items.last().getByRole("listitem");
  await expect(nested).toHaveText("两者之间保留两个空格。");
  expect((await nested.boundingBox()).x).toBeGreaterThan(
    (await items.last().boundingBox()).x
  );
  const examples = answer.locator("pre code");
  await expect(examples).toHaveCount(2);
  await expect(examples.first()).toContainText(field);
  expect((await examples.last().textContent()).trim()).toBe(example);

  const card = turn.locator(".suggestion-code");
  const formatted = button(card, "排版");
  await expect(formatted).toHaveAttribute("aria-pressed", "true");
  const title = await card
    .getByText("建议 #1 · 建议名1", { exact: true })
    .boundingBox();
  const status = await card
    .getByText("预览校验通过", { exact: true })
    .boundingBox();
  const copy = button(card, "复制公式");
  const copyBox = await copy.boundingBox();
  expect(title.x + title.width).toBeLessThanOrEqual(copyBox.x);
  expect(Math.max(title.y + title.height, copyBox.y + copyBox.height))
    .toBeLessThanOrEqual(status.y + 1);
  expect(status.y + status.height).toBeLessThanOrEqual(
    (await formatted.boundingBox()).y
  );
  const code = card.locator("pre code");
  const preview = await code.textContent();
  expect(preview).toContain("\n");
  expect(preview).toContain(field);
  expect(preview).toContain("'  '");
  await button(card, "原文").click();
  expect(await code.textContent()).toBe(formula);
  await formatted.click();
  await expect.poll(() => code.textContent()).toBe(preview);
  expect(await card.evaluate((el) => el.scrollWidth - el.clientWidth))
    .toBeLessThanOrEqual(1);
  await turn.screenshot({
    path: test.info().outputPath("structured-formula.png"),
  });
  await copy.click();
  await expect
    .poll(() => page.evaluate(() => navigator.clipboard.readText()))
    .toBe(formula);
  await button(turn, "应用到当前草稿").click();
  await expect
    .poll(() => drawer.locator(".cm-content").textContent())
    .toBe(formula);
  const input = drawer.locator(".editor-placeholder");
  await button(input, "排版").click();
  const readonly = input.locator('.cm-content[aria-readonly="true"]');
  await expect(readonly).toBeVisible();
  await expect(readonly).toHaveAttribute("contenteditable", "false");
  await button(input, "原文").click();
  await expect.poll(() => input.locator(".cm-content").textContent()).toBe(formula);
});

test("long conversations scroll inside the calculated field drawer", async ({
  page,
}) => {
  await page.setViewportSize({ width: 1280, height: 720 });
  const state = await serveTurns(page);
  await page.goto("/");
  const drawer = await openDrawer(page);
  const history = drawer.getByRole("log");
  const editor = drawer.locator(".cm-content");
  const editorTop = (await editor.boundingBox()).y;
  for (let i = 1; i <= 5; i++) {
    await ask(drawer, "第 " + i + " 次调整计算公式");
    await completed(drawer, i);
  }
  expect(
    await history.evaluate((el) => el.scrollHeight - el.clientHeight)
  ).toBeGreaterThan(0);
  const latest = history.getByRole("article").last();
  await expect(button(latest, "应用到当前草稿")).toBeInViewport({ ratio: 1 });
  await expect(drawer.locator("textarea")).toBeInViewport({ ratio: 1 });
  await expect(button(drawer, "发送")).toBeInViewport({ ratio: 1 });
  await drawer.screenshot({
    path: test.info().outputPath("calc-field-conversation.png"),
  });

  let release;
  const hold = new Promise((resolve) => {
    release = resolve;
  });
  state.beforeResult = () => hold;
  await ask(drawer, "继续调整公式");
  const oldest = history.getByRole("article").first();
  await oldest.scrollIntoViewIfNeeded();
  release();
  await completed(drawer, 6);
  await expect(oldest).toBeInViewport({ ratio: 1 });
  await expect(drawer.locator("textarea")).toBeInViewport({ ratio: 1 });
  expect((await editor.boundingBox()).y).toBe(editorTop);
  const header = drawer.locator("header");
  for (const action of ["计算字段助手", "取消", "校验", "确认"]) {
    await expect(button(header, action)).toBeInViewport({ ratio: 1 });
  }
});

test("the current formula or any selected turn is frozen as the basis of each question", async ({
  page,
}) => {
  const state = await serveTurns(page);
  const suggestedFormula = Array(24).fill(first).join(" +\n  ");
  state.expressions[0] = suggestedFormula;
  let finishFollowUp;
  const followUpResult = new Promise((resolve) => {
    finishFollowUp = resolve;
  });
  state.beforeResult = (n) => (n === 2 ? followUpResult : undefined);
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "逐行生成差额");
  const initial = await completed(drawer, 1);
  await button(drawer, "计算字段助手").click();
  await expect(drawer.getByRole("log")).toBeHidden();
  await button(drawer, "计算字段助手").click();
  await ask(drawer, "再改成毛利率");
  const followUp = drawer.getByRole("article").nth(1);
  const basis = followUp.locator("details").filter({ hasText: "生成依据" });
  await expect(followUp.getByText("正在生成", { exact: true })).toBeVisible();
  await basis.locator("summary").click();
  await expect(basis.getByText(/Fixture MySQL/)).toBeVisible();
  const snapshot = basis.locator("pre");
  expect(await snapshot.textContent()).toBe(suggestedFormula);
  const scroll = await snapshot.evaluate((el) => {
    el.scrollTop = el.scrollHeight;
    return el.scrollTop;
  });
  expect(scroll).toBeGreaterThan(0);
  finishFollowUp();
  await completed(drawer, 2);
  expect(state.opens[1]).toMatchObject({
    previousSessionId: "s1",
    sql: suggestedFormula,
  });
  await expect(basis).toHaveAttribute("open", "");
  expect(await snapshot.evaluate((el) => el.scrollTop)).toBe(scroll);
  await drawer.locator(".cm-content").fill(manual);
  await ask(drawer, "保留两位小数");
  const manualTurn = await completed(drawer, 3);
  expect(state.opens[2].sql).toBe(manual);
  await button(initial, "基于此建议追问").click({ timeout: 3000 });
  await ask(drawer, "除以十");
  await completed(drawer, 4);
  expect(state.opens[3]).toMatchObject({
    previousSessionId: "s3",
    sql: suggestedFormula,
  });
  await button(drawer, "引用到助手").click();
  await ask(drawer, "每条记录计为一");
  await completed(drawer, 5);
  expect(state.opens[4].sql).toBe(manual);
  await button(followUp, "基于此建议追问").click();
  await ask(drawer, "保留三位小数");
  await completed(drawer, 6);
  expect(state.opens[5].sql).toBe(second);
  expect(state.checks).toEqual(["s1", "s1", "s2"]);
  await manualTurn.locator("summary").click();
  await expect(manualTurn.locator("details pre")).toHaveText(manual);
  await expect(drawer.locator(".cm-content")).toHaveText(manual);
});

test("asking about a previous validation preserves the edited formula and original step", async ({ page }) => {
  const state = await serveTurns(page);
  const question = "第一条回答的第 1 步校验的是哪个公式？";
  const submits = [];
  page.on("request", request => {
    if (request.method() === "POST" && new URL(request.url()).pathname.endsWith("/executions"))
      submits.push(request.postDataJSON().text);
  });
  await page.route("**/executions/e1/events?*", route => route.fulfill({ json: {
    sessionId: "s1", executionId: "e1", contextVersion: "v1", status: "COMPLETED", cursor: 2,
    events: [{ sequence: 1, type: "TOOL", tool: {
      callId: "validation-a", name: "propose_calc_field", status: "SUCCEEDED", stepNumber: 1,
      parameters: { expression: first }, result: JSON.stringify({ status: "DETAIL_PASS" })
    } }, { sequence: 2, type: "COMPLETED" }],
    result: { type: "CALC_FIELD_SUGGESTION", text: "已校验原公式", calcField: {
      expression: first, name: "差额", groupType: "q", deType: 3, validation: "DETAIL_PASS"
    } }
  } }));
  const explanation = "当时校验通过的是 " + first;
  await page.route("**/executions/e2/events?*", route => route.fulfill({ json: {
    sessionId: "s2", executionId: "e2", contextVersion: "v2", status: "COMPLETED", cursor: 1,
    events: [{ sequence: 1, type: "COMPLETED" }], result: { type: "EXPLANATION", text: explanation }
  } }));
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "校验原公式");
  const original = await completed(drawer, 1);
  await expect(original).toContainText("步骤 1");
  await drawer.locator(".cm-content").fill(manual);
  await ask(drawer, question);
  const answer = drawer.getByRole("article").nth(1);
  await expect(answer).toContainText(explanation);
  expect(submits.at(-1)).toContain(question);
  expect(state.opens[1]).toMatchObject({ previousSessionId: "s1", sql: manual });
  await expect(button(answer, "应用到当前草稿")).toHaveCount(0);
  await expect(drawer.locator(".cm-content")).toHaveText(manual);
});

test("the selected draft stays visible when asking to revalidate with a pending suggestion", async ({ page }) => {
  const state = await serveTurns(page);
  await page.goto("/");
  const drawer = await openDrawer(page);
  await drawer.locator(".cm-content").fill(manual);
  await ask(drawer, "给这个公式提一个建议");
  await completed(drawer, 1);
  await button(drawer, "引用到助手").click();
  await expect(button(drawer, "查看公式")).toContainText("编辑器当前公式");
  await ask(drawer, "重新校验当前公式");
  await completed(drawer, 2);
  await expect(drawer.locator(".assistant-reference")).toHaveCount(0);
  expect(state.opens[1].sql).toBe(manual);
  expect(state.checks).toEqual([]);
});

test("an edit made during generation is preserved until the author confirms an older suggestion", async ({
  page,
}) => {
  const state = await serveTurns(page);
  await page.goto("/?dependency=1");
  await page.getByRole("tab", { name: "批量管理" }).click();
  const row = page.getByRole("row", { name: /计算字段/ });
  await row.locator("td").last().getByRole("button").last().click();
  const drawer = page.locator(".calc-field-drawer");
  const code = drawer.locator(".cm-content");
  await expect(code).toHaveText("[orders_id]");
  await button(drawer, "计算字段助手").click();
  let release;
  const hold = new Promise((resolve) => {
    release = resolve;
  });
  state.beforeResult = () => hold;
  await ask(drawer, "生成毛利");
  await expect.poll(() => state.opens.length).toBe(1);
  await code.fill(manual);
  const basis = drawer.getByRole("article").first().locator("details").first();
  await basis.locator("summary").click({ timeout: 3000 });
  await expect(basis.locator("pre")).toHaveText("[orders_id]");
  release();
  const original = await completed(drawer, 1);
  await expect(code).toHaveText(manual);
  await ask(drawer, "改成整数");
  await completed(drawer, 2);
  expect(state.opens[1].sql).toBe(manual);
  const applyOld = button(original, "应用到当前草稿");
  await applyOld.click();
  const confirm = page.locator(".ed-message-box:visible");
  await expect(confirm).toContainText("这会覆盖发问后对草稿的修改。");
  await button(confirm, "取消").click();
  await expect(code).toHaveText(manual);
  expect(state.checks).toEqual([]);
  await applyOld.click();
  await button(confirm, "确定").click();
  await expect(code).toHaveText(first);
  expect(state.checks).toEqual(["s1"]);
  await expect(drawer.getByPlaceholder("请输入字段名称")).toHaveValue(
    "计算字段"
  );
  await expect(button(drawer, "维度")).toHaveClass(/is-active/);
  await button(drawer, "确认").click();
  await button(page, "保存").click();
  await expect
    .poll(() =>
      page.evaluate(() => window.saved?.allFields.find((f) => f.id === "calc"))
    )
    .toMatchObject({
      name: "计算字段",
      groupType: "d",
      deType: 0,
      originName: "[orders1] - [items1]",
    });
});

test("closing a pending drawer drops its late result and starts another editing activity", async ({
  page,
}) => {
  const state = await serveTurns(page);
  let release, received;
  const hold = new Promise((resolve) => {
    release = resolve;
  });
  const pending = new Promise((resolve) => {
    received = resolve;
  });
  state.beforeResult = async (n) => {
    if (n === 1) {
      received();
      await hold;
    }
  };
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "稍后返回的建议");
  await pending;
  await button(drawer, "取消").click();
  await expect(drawer).toBeHidden();
  await openDrawer(page);
  await drawer.locator(".cm-content").fill(manual);
  await ask(drawer, "新字段的建议");
  await completed(drawer, 1);
  release();
  await expect.poll(() => state.replied).toContain("s1");
  await expect(drawer.getByRole("article")).toHaveCount(1);
  await expect(drawer.getByRole("log")).not.toContainText("稍后返回的建议");
  await expect(drawer.locator(".cm-content")).toHaveText(manual);
  expect(state.opens[1].previousSessionId).toBeUndefined();
  expect(state.opens[1].editorId).not.toBe(state.opens[0].editorId);
  expect(state.closed).toContain("s1");
});

for (const status of [401, 403]) {
  test("a generic " + status + " freezes partial output and input until explicit release", async ({ page }) => {
    const state = await serveTurns(page);
    const cursors = [];
    let deny;
    const ready = new Promise((resolve) => (deny = resolve));
    await page.route("**/executions/e2/events?*", async (route) => {
      const after = new URL(route.request().url()).searchParams.get("after");
      cursors.push(after);
      if (after === "0") {
        return route.fulfill({
          json: {
            sessionId: "s2", executionId: "e2", contextVersion: "v2",
            status: "RUNNING", cursor: 1,
            events: [{ sequence: 1, type: "TEXT", text: "已收到部分回答。\n\n```\n1 + 1\n```" }],
          },
        });
      }
      await ready;
      return route.fulfill({ status, json: {} });
    });
    await page.goto("/");
    const drawer = await openDrawer(page);
    await ask(drawer, "最初的问题");
    const old = await completed(drawer, 1);
    await ask(drawer, "继续检查");
    await expect(drawer.getByRole("log")).toContainText("已收到部分回答。");
    await expect(button(drawer, "复制代码")).toBeVisible();
    const input = drawer.locator("textarea");
    await input.fill("尚未发送的问题");
    await button(drawer, "计算字段助手").click();
    deny();
    await expect.poll(() => cursors).toEqual(["0", "1"]);
    await button(drawer, "计算字段助手").click();
    await expect(pauseNotice(drawer)).toBeVisible();
    await expect(drawer.getByRole("alert")).toContainText("当前请求被拒绝，无法确认访问资格。");
    await expect(drawer.getByRole("log")).toContainText("已收到部分回答。");
    await expect(input).toHaveValue("尚未发送的问题");
    await expect(input).not.toBeEditable();
    await expect(button(old, "复制公式")).toHaveCount(0);
    await expect(button(old, "应用到当前草稿")).toHaveCount(0);
    await expect(button(drawer, "复制代码")).toHaveCount(0);
    await expect(button(drawer, "停止生成")).toHaveCount(0);
    await page.evaluate(() => window.dispatchEvent(new Event("online")));
    expect(state.closed).toEqual([]);
    if (status === 401) await page.evaluate(() => window.aiSwitchUser("proxy"));
    await button(drawer, "取消").click();
    await expect(drawer).toBeHidden();
    const released = status === 401 ? [] : ["s1", "s2"];
    await expect.poll(() => [...state.closed].sort()).toEqual(released);
    expect(cursors).toEqual(["0", "1"]);
  });
}

test("a refused formula submission restores the question before freezing input", async ({ page }) => {
  const state = await serveTurns(page);
  await page.route("**/s1/executions?*", (route) => route.fulfill({ status: 403, json: {} }));
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "保留未受理的问题");
  await expect(pauseNotice(drawer)).toBeVisible();
  await expect(drawer.locator("textarea")).toHaveValue("保留未受理的问题");
  await expect(drawer.locator("textarea")).not.toBeEditable();
  await expect(drawer.getByRole("article")).toHaveCount(0);
  expect(state.closed).toEqual([]);
  await button(drawer, "新对话").click();
  await expect.poll(() => state.closed).toEqual(["s1"]);
  await expect(drawer.locator("textarea")).toHaveValue("");
});

for (const scope of ["user", "workspace", "proxy"]) {
  test(
    scope + " changes retain read-only formula history until the author starts a new conversation",
    async ({ page }) => {
      const state = await serveTurns(page);
      await page.goto("/");
      const drawer = await openDrawer(page);
      await drawer.locator(".cm-content").fill(manual);
      await ask(drawer, "建议一个比例");
      const old = await completed(drawer, 1);
      await drawer.locator("textarea").fill("锁定前的问题");
      await page.evaluate((scope) => window.aiSwitchUser(scope), scope);
      await expect(pauseNotice(drawer)).toBeVisible();
      await expect(old).toContainText("建议一个比例");
      await expect(old).toContainText("已生成公式。");
      await expect(old).toContainText("历史对话 · 仅供查看");
      await expect(button(old, "应用到当前草稿")).toHaveCount(0);
      await expect(button(old, "基于此建议追问")).toHaveCount(0);
      await expect(button(drawer, "引用到助手")).toHaveCount(0);
      await expect(drawer.locator("textarea")).toHaveValue("锁定前的问题");
      await expect(drawer.locator("textarea")).not.toBeEditable();
      await expect(button(drawer, "发送")).toBeDisabled();
      await drawer.locator("textarea").press("Enter");
      await expect(drawer.getByRole("article")).toHaveCount(1);
      expect(state.opens).toHaveLength(1);
      expect(state.closed).toEqual([]);

      await button(drawer, "新对话").click();
      await expect(pauseNotice(drawer)).toHaveCount(0);
      await expect(drawer.getByRole("article")).toHaveCount(0);
      await expect(drawer.locator(".cm-content")).toHaveText(manual);
      await ask(drawer, "新对话中的公式问题");
      await completed(drawer, 1);
      expect(state.closed).toEqual([]);
      expect(state.opens[1].previousSessionId).toBeUndefined();
      expect(state.opens[1].editorId).not.toBe(state.opens[0].editorId);
      expect(state.opens[1].sql).toBe(manual);
    }
  );
}

test("a disabled formula retry keeps its source and waits for a manual retry", async ({ page }) => {
  const state = await serveTurns(page);
  await page.route("**/executions/e1/events?*", route => route.fulfill({ json: {
    sessionId: "s1", executionId: "e1", contextVersion: "v1", attemptId: "a1",
    retryEligible: true, status: "FAILED", cursor: 1,
    events: [{ sequence: 1, type: "FAILED", error: "timeout" }],
  }}));
  let retries = 0;
  await page.route("**/executions/e1/retry?*", route => {
    retries++;
    if (retries === 1) return route.fulfill({
      status: 403,
      json: { category: "FORBIDDEN", messageKey: "i18n_ai_organization_disabled", requestId: "not-accepted" },
    });
    return route.fulfill({ json: { executionId: "e2", attemptId: "a2", status: "RUNNING" } });
  });
  await page.route("**/executions/e2/events?*", route => route.fulfill({ json: {
    sessionId: "s1", executionId: "e2", contextVersion: "v1", status: "COMPLETED", cursor: 1,
    events: [], result: { type: "EXPLANATION", text: "恢复后手动重试成功" },
  }}));
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "计算差额");
  const retry = button(drawer, "重试");
  await drawer.locator("textarea").fill("保留下一个问题");
  await retry.click();
  await expect(drawer.getByText(/当前工作空间已停用 AI 服务/)).toBeVisible();
  await expect(retry).toBeDisabled();
  await expect(drawer.getByRole("article")).toHaveCount(1);
  await expect(drawer).not.toContainText("not-accepted");
  await expect(drawer.locator("textarea")).toHaveValue("保留下一个问题");
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(retry).toBeEnabled();
  expect(retries).toBe(1);
  expect(state.closed).toEqual([]);
  await retry.click();
  await expect(drawer.getByText("恢复后手动重试成功")).toBeVisible();
  expect(retries).toBe(2);
});

test("global shutdown lets an accepted formula finish and allows manual follow-up after recovery", async ({ page }) => {
  const state = await serveTurns(page);
  let release;
  const pending = new Promise(resolve => { release = resolve; });
  state.beforeResult = () => pending;
  await page.goto("/");
  const drawer = await openDrawer(page);
  const reading = page.waitForRequest("**/executions/e1/events?*");
  await ask(drawer, "停用前的公式问题");
  await reading;
  try {
    state.availability = { available: false, reason: "disabled" };
    await page.evaluate(() => window.dispatchEvent(new Event("focus")));
    await expect(drawer.getByText("AI 服务已关闭，请联系管理员。 恢复后可继续提问。")).toBeVisible();
    await expect(button(drawer, "停止生成")).toBeEnabled();
    await drawer.locator("textarea").fill("服务恢复后继续");
  } finally {
    release();
  }
  const old = await completed(drawer, 1);
  await expect(button(old, "基于此建议追问")).toBeDisabled();
  await expect(button(drawer, "发送")).toBeDisabled();
  await expect(old).toContainText("预览校验通过");
  await expect(drawer.locator(".cm-content")).toHaveText("");
  await button(old, "应用到当前草稿").click();
  await expect(drawer.locator(".cm-content")).toHaveText(first);
  const cite = button(drawer, "引用到助手");
  await expect(cite).toHaveCount(0);
  expect(state.checks).toEqual(["s1"]);
  state.availability = { available: true, revision: "2:1" };
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(button(drawer, "发送")).toBeEnabled();
  await expect(cite).toBeVisible();
  await expect(drawer.locator("textarea")).toHaveValue("服务恢复后继续");
  expect(state.opens).toHaveLength(1);
  expect(state.closed).toEqual([]);
  await button(drawer, "发送").click();
  await completed(drawer, 2);
  expect(state.opens[1].previousSessionId).toBe("s1");
});

test("shutdown preserves the selected formula until an application check denies access", async ({ page, context }) => {
  await context.grantPermissions(["clipboard-read", "clipboard-write"]);
  const state = await serveTurns(page);
  state.initialAlternate = manual;
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "给出两个公式");
  const turn = drawer.getByRole("article");
  const alternate = turn.locator(".suggestion").filter({ hasText: "#1.1" });
  await expect(alternate).toContainText("预览校验通过");
  state.availability = { available: false, reason: "organization_disabled" };
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(button(alternate, "基于此建议追问")).toBeDisabled();
  await button(alternate, "复制公式").click();
  await expect.poll(() => page.evaluate(() => navigator.clipboard.readText())).toBe(manual);
  const draft = drawer.locator(".cm-content");
  await expect(draft).toHaveText("");
  await button(alternate, "应用到当前草稿").click();
  await expect(draft).toHaveText(manual);
  expect(state.checks).toEqual(["s1", "s1"]);
  expect(await page.evaluate(() => window.saved)).toBeUndefined();

  await page.route("**/check-application**", route => route.fulfill({ status: 403, json: {} }));
  const denied = page.waitForResponse(response =>
    response.url().includes("/check-application") && response.status() === 403
  );
  await button(turn, "复制公式").last().click();
  await denied;
  await expect(turn).toContainText("历史对话 · 仅供查看");
  await expect(button(turn, "复制公式")).toHaveCount(0);
  await expect(button(turn, "应用到当前草稿")).toHaveCount(0);
  await expect(draft).toHaveText(manual);
  expect(await page.evaluate(() => navigator.clipboard.readText())).toBe(manual);
  expect(state.closed).toEqual([]);
});

test("unconfirmed availability after explicit shutdown still pauses formula history", async ({ page }) => {
  const state = await serveTurns(page);
  state.clarification = "选择计算方式？\n1. 求和\n2. 平均";
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "停用前的公式问题");
  const choice = drawer.getByRole("article").getByRole("button", { name: /求和/ });
  await expect(choice).toBeEnabled();
  await drawer.locator("textarea").fill("保留待发问题");
  state.availability = { available: false, reason: "organization_disabled" };
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(choice).toBeDisabled();
  state.availability = { available: false, reason: "fixture_unconfirmed" };
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(drawer.getByText(/助手当前不可用/)).toBeVisible();
  await expect(drawer.getByRole("article")).toContainText("历史对话 · 仅供查看");
  await expect(drawer.locator("textarea")).toHaveValue("保留待发问题");
  await expect(drawer.locator("textarea")).not.toBeEditable();
  state.availability = { available: true };
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(pauseNotice(drawer)).toBeVisible();
  await expect(button(drawer, "发送")).toBeDisabled();
  expect(state.opens).toHaveLength(1);

  await button(drawer, "新对话").click();
  await ask(drawer, "恢复后重新提问");
  await completed(drawer, 1);
  expect(state.opens[1].previousSessionId).toBeUndefined();
});

for (const loss of editorLosses) {
  test("online formula suggestions survive 30 minutes and become read-only after " + loss, async ({ page }) => {
    await page.clock.install();
    const state = await serveTurns(page);
    await page.goto("/");
    const drawer = await openDrawer(page);
    await drawer.locator(".cm-content").fill(manual);
    await ask(drawer, "原公式问题");
    const old = await completed(drawer, 1);
    await page.clock.fastForward(31 * 60 * 1000);
    await expect(button(old, "应用到当前草稿")).toBeEnabled();
    await expireEditor(page, loss, "s1", state.opens[0].editorId);
    await expect(old).toContainText("原公式问题");
    await expect(old).toContainText("已生成公式");
    await expect(button(old, "应用到当前草稿")).toHaveCount(0);
    await button(drawer, "发送").click();
    await completed(drawer, 2);
    expect(state.opens[1].previousSessionId).toBeFalsy();
    expect(state.opens[1].editorId).not.toBe(state.opens[0].editorId);
    await expect(drawer.getByRole("article").last()).toContainText("保留这条草稿");
    expect(state.opens[1].sql).toBe(manual);
    await expect(old).toContainText("原公式问题");
  });
}

test("a changed calculation parameter blocks applying and explains an archived reference", async ({
  page,
  context,
}) => {
  await context.grantPermissions(["clipboard-read", "clipboard-write"]);
  const state = await serveTurns(page);
  state.expressions[0] = "[orders_id] * [比例]";
  await page.goto("/");
  const drawer = await openDrawer(page);
  await drawer.locator(".hover-icon_quota").click();
  const param = page.locator(".create-dialog:visible");
  await param.getByRole("textbox").fill("比例");
  await param.getByRole("spinbutton").fill("3");
  await button(param, "确认").click();
  await ask(drawer, "按比例计算差额");
  const old = await completed(drawer, 1);
  state.availability = { available: false, reason: "disabled" };
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(button(old, "基于此建议追问")).toBeDisabled();
  await page.evaluate(() => navigator.clipboard.writeText("unchanged"));
  let release;
  const pending = new Promise(resolve => { release = resolve; });
  const checking = page.waitForRequest("**/check-application**");
  await page.route("**/check-application**", async route => {
    await pending;
    await route.fallback();
  });
  try {
    await button(old, "复制公式").click();
    await checking;
    const item = drawer.locator(".item-quota").filter({ hasText: /^比例$/ });
    await item.hover();
    await item.locator(".icon-right .hover-icon").first().click();
    await param.getByRole("textbox").fill("新比例");
    await button(param, "确认").click();
  } finally {
    release();
  }
  await expect(drawer.getByRole("alert")).toContainText("目标或草稿已变化");
  expect(await page.evaluate(() => navigator.clipboard.readText())).toBe("unchanged");
  await expect(button(old, "应用到当前草稿")).toBeEnabled();
  await button(old, "应用到当前草稿").click();
  const warning = page.locator(".ed-message-box:visible");
  if (await warning.isVisible()) await button(warning, "确定").click();
  await expect(drawer.getByRole("alert")).toContainText("目标或草稿已变化");
  await expect(pauseNotice(drawer)).toHaveCount(0);
  await expect(drawer.locator(".cm-content")).toHaveText("");
  expect(state.checks).toEqual(["s1"]);

  state.availability = { available: true };
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(button(old, "基于此建议追问")).toBeEnabled();
  await button(old, "复制公式").click();
  await expect(drawer.getByRole("alert")).toContainText(
    "计算字段、参数或数据集上下文已变化，无法沿用原建议。请基于当前草稿开启新对话。"
  );
  await expect(pauseNotice(drawer)).toBeVisible();
  await expect(old).toContainText("按比例计算差额");
  await expect(old).toContainText("历史对话 · 仅供查看");
  await expect(button(old, "应用到当前草稿")).toHaveCount(0);
  await expect(button(old, "复制公式")).toHaveCount(0);
  expect(state.checks).toEqual(["s1"]);

  await drawer.locator(".cm-content").fill(manual);
  await button(drawer, "新对话").click();
  await ask(drawer, "基于现有草稿调整公式");
  await completed(drawer, 1);
  expect(state.opens[1]).toMatchObject({ sql: manual });
  expect(state.opens[1].previousSessionId).toBeUndefined();
});

test("clearing the formula and cancelling a reference both recompute the automatic basis", async ({
  page,
}) => {
  const state = await serveTurns(page);
  await page.goto("/");
  const drawer = await openDrawer(page);
  const editor = drawer.locator(".cm-content");
  const reference = drawer.locator("footer.composer .assistant-reference");
  await editor.fill(manual);
  await ask(drawer, "按订单统计");
  const initial = await completed(drawer, 1);
  expect(state.opens[0].sql).toBe(manual);
  await expect(reference).toHaveCount(0);
  await editor.fill("");
  await expect(button(drawer, "引用到助手")).toHaveCount(0);
  await ask(drawer, "参考上一版的业务口径");
  const without = await completed(drawer, 2);
  expect(state.opens[1]).toMatchObject({ previousSessionId: "s1", sql: "" });
  await expect(without.getByText(/生成依据/)).toHaveCount(0);
  await expect(reference).toHaveCount(0);
  await drawer.locator("textarea").fill("结果保留两位小数");
  await button(initial, "基于此建议追问").click();
  await expect(reference).toContainText("建议 #1");
  await button(reference, "取消引用").click();
  await expect(reference).toHaveCount(0);
  await expect(drawer.locator("textarea")).toHaveValue("结果保留两位小数");
  await button(drawer, "发送").click();
  await completed(drawer, 3);
  expect(state.opens[2]).toMatchObject({ previousSessionId: "s2", sql: second });
  expect(state.checks).toEqual(["s2"]);
});

test("new conversation closes a running formula reply and starts from the current field", async ({
  page,
}) => {
  const state = await serveTurns(page);
  let release;
  const pending = new Promise((resolve) => {
    release = resolve;
  });
  let oldReply;
  state.beforeResult = async (n) => {
    if (n === 1) {
      oldReply = true;
      await pending;
    }
  };
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "旧对话的问题");
  await expect.poll(() => oldReply).toBe(true);
  await drawer.locator(".cm-content").fill(manual);
  const cite = button(drawer, "引用到助手");
  try {
    await expect(cite).toHaveCount(0);
    await button(drawer, "新建对话").click({ timeout: 3000 });
    await expect(drawer.getByRole("article")).toHaveCount(0);
    await expect.poll(() => state.closed).toEqual(["s1"]);
    await expect(drawer.locator(".cm-content")).toHaveText(manual);
    await expect(drawer.locator(".assistant-reference")).toHaveCount(0);
    await expect(cite).toBeVisible();
    await ask(drawer, "新的问题");
    await completed(drawer, 1);
    expect(state.opens[1]).toMatchObject({
      sql: manual,
      resourceId: state.opens[0].resourceId,
    });
    expect(state.opens[1].previousSessionId).toBeUndefined();
    expect(state.opens[1].editorId).not.toBe(state.opens[0].editorId);
  } finally {
    release();
  }
  await expect.poll(() => state.replied).toContain("s1");
  await expect(drawer.getByRole("article")).toHaveCount(1);
  await expect(drawer.getByRole("log")).not.toContainText("旧对话的问题");
});

for (const [status, error, label, reason] of [
  ["CANCELLED", "cancelled", "已取消", "AI 请求已取消"],
  ["FAILED", "connection_interrupted", "失败", "本次回答因断线中断，已保留收到的部分。"],
]) {
  test(`a running tool shows its terminal reason and respects the open detail after ${error}`, async ({
    page,
  }) => {
    await serveTurns(page);
    const scope = { sessionId: "s1", contextVersion: "v1", executionId: "e1" };
    const tool = {
      callId: "formula",
      name: "propose_calc_field",
      parameters: { expression: first },
    };
    const ended = {
      ...scope,
      diagnosticId: scope.executionId,
      status,
      cursor: 3,
      events: [
        { sequence: 2, type: "TOOL", tool: { ...tool, status }, error },
        { sequence: 3, type: status, error },
      ],
    };
    let finish = false;
    await page.route("**/executions/e1/events**", (route) => {
      const after = Number(
        new URL(route.request().url()).searchParams.get("after")
      );
      return route.fulfill({
        json: finish
          ? ended
          : {
              ...scope,
              status: "RUNNING",
              cursor: 1,
              events: after
                ? []
                : [
                    {
                      sequence: 1,
                      type: "TOOL",
                      tool: { ...tool, status: "RUNNING" },
                    },
                  ],
            },
      });
    });
    await page.route("**/executions/e1/stop?*", (route) =>
      route.fulfill({ json: ended })
    );
    await page.goto("/");
    const drawer = await openDrawer(page);
    await ask(drawer, "检查正在执行的工具");
    const process = drawer.locator(".assistant-process");
    const detail = process.locator("details");
    const summary = detail.locator("summary");
    await expect(summary).toHaveText("步骤 1 · 校验公式 " + first + " · 执行中");
    await expect(detail).not.toHaveAttribute("open", "");
    if (status === "CANCELLED") {
      // The author explicitly expands the tool before stopping generation.
      await summary.click();
      await button(drawer, "停止生成").click();
      await expect(summary).toHaveText("步骤 1 · 校验公式 " + first + " · " + label);
      await expect(process.locator(":scope > button")).toHaveAttribute("aria-expanded", "true");
      await expect(detail).toHaveAttribute("open", "");
    } else {
      finish = true;
      await expect(summary).toHaveText("步骤 1 · 校验公式 " + first + " · " + label);
      await expect(process.locator(":scope > button")).toHaveAttribute("aria-expanded", "false");
      await expect(detail).not.toHaveAttribute("open", "");
      await process.locator(":scope > button").click();
      await summary.click();
    }
    await expect(detail).toHaveCount(1);
    await expect(detail.getByText(reason, { exact: false })).toBeVisible();
    if (status === "FAILED") {
      const alert = drawer.getByRole("article").getByRole("alert");
      await alert.getByText("诊断详情", { exact: true }).click();
      await expect(alert).toContainText("执行编号（用于查询 AI 执行审计）：e1");
    }
  });
}

test("formula correction shows both validation outcomes and keeps the detail being read", async ({
  page,
}) => {
  await serveTurns(page);
  const tool = (sequence, callId, status, expression, verdict) => ({
    sequence,
    type: "TOOL",
    tool: {
      callId,
      name: "propose_calc_field",
      status,
      parameters: { expression },
      result: verdict && JSON.stringify(verdict),
    },
  });
  let finish, entered;
  const hold = new Promise((resolve) => {
    finish = resolve;
  });
  const waiting = new Promise((resolve) => {
    entered = resolve;
  });
  await page.route("**/executions/e1/events**", async (route) => {
    const after = Number(
      new URL(route.request().url()).searchParams.get("after")
    );
    const scope = { sessionId: "s1", contextVersion: "v1", executionId: "e1" };
    if (!after)
      return route.fulfill({
        json: {
          ...scope,
          status: "RUNNING",
          cursor: 6,
          events: [
            { sequence: 1, type: "TEXT", text: "检查原公式。" },
            tool(2, "one", "STARTED", "[missing]"),
            tool(3, "one", "SUCCEEDED", "[missing]", {
              status: "INVALID",
              message: "字段不存在",
            }),
            { sequence: 4, type: "TEXT", text: "改用订单字段。" },
            tool(5, "two", "RUNNING", "[orders_id]"),
            { sequence: 6, type: "TEXT", text: "正在确认修正结果。" },
          ],
        },
      });
    entered();
    await hold;
    return route.fulfill({
      json: {
        ...scope,
        status: "COMPLETED",
        cursor: 9,
        metering: { elapsedMillis: 2670, usageStatus: "PARTIAL", inputTokens: null, outputTokens: 12 },
        events: [
          tool(7, "two", "SUCCEEDED", "[orders_id]", { status: "DETAIL_PASS" }),
          { sequence: 8, type: "TEXT", text: "已校验修正后的公式。" },
          { sequence: 9, type: "COMPLETED" },
        ],
        result: {
          type: "CALC_FIELD_SUGGESTION",
          text: "已校验修正后的公式。",
          calcField: { expression: "[orders_id]", validation: "DETAIL_PASS" },
        },
      },
    });
  });
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "检查订单公式");
  const process = drawer.locator(".assistant-process");
  const rejected = drawer
    .locator("details")
    .filter({ has: page.locator("summary", { hasText: "步骤 1 · 校验公式 [missing] · 未通过" }) })
    .last();
  const running = drawer
    .locator("details")
    .filter({ has: page.locator("summary", { hasText: "步骤 2 · 校验公式 [orders_id] · 执行中" }) })
    .last();
  const summary = process.locator(":scope > button");
  const answer = drawer.locator(".assistant-answer").last();
  try {
    await expect(rejected.locator("summary")).toBeVisible({ timeout: 3000 });
    await expect(rejected).not.toHaveAttribute("open", "");
    await expect(running).not.toHaveAttribute("open", "");
    await expect(answer).toHaveText("正在确认修正结果。");
    expect((await summary.boundingBox()).y).toBeLessThan((await answer.boundingBox()).y);
    await rejected.locator("summary").click();
    await expect(rejected).toContainText("字段不存在");
    await waiting;
  } finally {
    finish();
  }
  await expect(button(drawer, "应用到当前草稿")).toBeEnabled();
  await expect(process.locator(":scope > button")).toHaveAttribute("aria-expanded", "true");
  await expect(rejected).toHaveAttribute("open", "");
  await expect(summary).toHaveText("执行过程 · 总耗时 2.67 s");
  await expect(answer).toHaveText("正在确认修正结果。已校验修正后的公式。");
  expect((await summary.boundingBox()).y).toBeLessThan((await answer.boundingBox()).y);
  await summary.click();
  await expect(rejected.locator("summary")).toBeHidden();
  await expect(process.getByText("改用订单字段。")).toBeVisible();
  await expect(summary).toHaveText("执行过程 · 总耗时 2.67 s");
  await summary.click();
  await expect(rejected.getByText(/字段不存在/)).toBeVisible();
  const footer = drawer.getByRole("article").locator("footer");
  await expect(footer).toContainText("输入 Token —");
  await expect(footer).toContainText("输出 Token 12");
  await expect(footer).toContainText("用量不完整");
  await expect(process.locator("details")).toHaveCount(2);
  const passed = process.locator("details").last();
  await expect(passed.locator("summary")).toHaveText("步骤 2 · 校验公式 [orders_id] · 通过");
  await expect(passed).not.toHaveAttribute("open", "");
  await expect(process).not.toContainText("已校验修正后的公式。");
  await expect(answer).toBeVisible();
});

for (const legacyHeader of [true, false]) {
  test(`rejected HTTP admission shows only the public reason (legacy audit header: ${legacyHeader})`, async ({
    page,
  }) => {
    await serveTurns(page);
    const requestId = "deadbeef00112233445566778899aabb";
    await page.route("**/s1/executions?*", (route) =>
      route.fulfill({
        status: 409,
        headers: legacyHeader ? { "X-DE-AI-Audit-Request": "1" } : undefined,
        json: {
          code: 50005,
          category: "CONFLICT",
          messageKey: "i18n_ai_conflict",
          msg: "编辑版本已更新，请确认后重新提问。",
          requestId,
          data: { privateValue: "internal-fixture-only" },
        },
      })
    );
    await page.goto("/");
    const drawer = await openDrawer(page);
    await ask(drawer, "检查版本");
    const error = drawer.getByRole("alert");
    await expect(error).toContainText("编辑版本已更新，请确认后重新提问。");
    await expect(error).not.toContainText(requestId);
    await expect(error).not.toContainText("internal-fixture-only");
    await expect(error.getByText("诊断详情", { exact: true })).toHaveCount(0);
  });
}

test("new conversation retries the exact old session close after a route error", async ({
  page,
}) => {
  const state = await serveTurns(page);
  const closes = [];
  await page.route("**/ai/conversations/s1?*", (route) => {
    closes.push(route.request().url());
    if (closes.length === 1)
      return route.fulfill({
        status: 502,
        json: {
          category: "UPSTREAM",
          messageKey: "i18n_ai_execution_route_unavailable",
          msg: "Origin unavailable",
        },
      });
    return route.fallback();
  });
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "旧会话");
  await completed(drawer, 1);
  await button(drawer, "新对话").click();
  await ask(drawer, "新会话");
  await completed(drawer, 1);
  await expect.poll(() => state.closed, { timeout: 4000 }).toEqual(["s1"]);
  expect(closes).toHaveLength(2);
  expect(state.opens).toHaveLength(2);
});

test("new conversation releases a lost opening by its original key", async ({ page }) => {
  const state = await serveTurns(page);
  const cancelled = [];
  const opens = [];
  await page.route("**/fixture-api/ai/conversations**", async (route) => {
    const request = route.request();
    const path = new URL(request.url()).pathname;
    if (request.method() === "DELETE" && path.includes("/openings/")) {
      cancelled.push(path.split("/").at(-1));
      return route.fulfill({ json: {} });
    }
    if (request.method() === "POST" && path.endsWith("/conversations") && !cancelled.length) {
      opens.push(request.postDataJSON().openKey);
      return route.abort("connectionreset");
    }
    return route.fallback();
  });
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "回执丢失");
  await expect.poll(() => opens.length).toBeGreaterThan(0);
  const input = drawer.getByRole("textbox", { name: "消息", exact: true });
  await expect(input).toHaveValue("回执丢失");
  state.availability = { available: false };
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(input).not.toBeEditable();
  expect(cancelled).toEqual([]);
  state.availability = { available: true };
  await page.evaluate(() => window.dispatchEvent(new Event("focus")));
  await expect(pauseNotice(drawer)).toBeVisible();
  await button(drawer, "新对话").click();
  await expect.poll(() => cancelled).toEqual([opens[0]]);
  await ask(drawer, "新的问题");
  await completed(drawer, 1);
  expect(new Set(opens).size).toBe(1);
  expect(state.opens).toHaveLength(1);
  expect(state.opens[0].openKey).not.toBe(opens[0]);
});

test("a denied lookup preserves the lost opening for an explicit release", async ({
  page,
}) => {
  await serveTurns(page);
  const opens = [];
  const releases = [];
  await page.route("**/fixture-api/ai/conversations**", (route) => {
    const request = route.request();
    const path = new URL(request.url()).pathname;
    if (request.method() === "DELETE") {
      releases.push(path);
      return route.fulfill({ json: {} });
    }
    if (!path.endsWith("/conversations")) throw Error("Unexpected submission");
    opens.push(request.postDataJSON().openKey);
    if (opens.length === 1) return route.abort("connectionreset");
    return route.fulfill({ status: 403, json: { msg: "拒绝读取" } });
  });
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "未发送的问题");
  await expect(pauseNotice(drawer)).toBeVisible();
  await expect(drawer.locator("textarea")).toHaveValue("未发送的问题");
  expect(opens).toEqual([opens[0], opens[0]]);
  expect(releases).toEqual([]);
  await button(drawer, "新对话").click();
  await expect
    .poll(() => releases)
    .toEqual(["/fixture-api/ai/conversations/openings/" + opens[0]]);
});

test("lost open, submission and retry responses reconcile once and a reply follows the retried question", async ({
  page,
}) => {
  const state = await serveTurns(page);
  const accepted = new Map();
  const keys = new Map();
  const seen = new Set();
  await page.route("**/fixture-api/ai/conversations**", async (route) => {
    if (route.request().method() !== "POST") return route.fallback();
    const path = new URL(route.request().url()).pathname;
    const body = route.request().postDataJSON();
    const kind =
      path.endsWith("/conversations") && !body.previousSessionId
        ? "open"
        : path.endsWith("/s1/executions")
        ? "ask"
        : path.endsWith("/e1/retry")
        ? "retry"
        : undefined;
    if (!kind) return route.fallback();
    const key = body.openKey ?? body.submissionKey ?? body.retryKey;
    keys.set(kind, [...(keys.get(kind) ?? []), key]);
    if (!accepted.has(key)) {
      if (kind === "open") {
        accepted.set(key, {
          ...body,
          sessionId: "opened-only",
          contextVersion: "opened-version",
          expiresAt: 0,
        });
      } else
        accepted.set(key, {
          executionId: kind === "retry" ? "er" : "e1",
          attemptId: kind === "retry" ? "ar" : "a1",
          status: "RUNNING",
        });
    }
    if (!seen.has(kind)) {
      seen.add(kind);
      return route.abort("connectionreset");
    }
    return route.fulfill({ json: accepted.get(key) });
  });
  await page.route("**/s1/executions/e1/events?*", (route) =>
    route.fulfill({
      json: {
        sessionId: "s1",
        executionId: "e1",
        contextVersion: "v1",
        attemptId: "a1",
        retryEligible: true,
        status: "FAILED",
        cursor: 1,
        events: [{ sequence: 1, type: "FAILED", error: "timeout" }],
      },
    })
  );
  await page.route("**/s1/executions/er/events?*", (route) =>
    route.fulfill({
      json: {
        sessionId: "s1",
        executionId: "er",
        contextVersion: "v1",
        attemptId: "ar",
        status: "COMPLETED",
        cursor: 1,
        events: [],
        result: {
          type: "EXPLANATION",
          text: "按哪个期间？\n1. 上月\n2. 去年同期",
        },
      },
    })
  );
  await page.goto("/");
  const drawer = await openDrawer(page);
  await drawer.locator(".cm-content").fill(manual);
  await ask(drawer, "增长率 A");
  // Only the context was opened. Recover it, then let the author send the draft.
  await expect(drawer.getByRole("textbox", { name: "消息", exact: true })).toHaveValue("增长率 A");
  await expect(button(drawer, "发送")).toBeEnabled();
  expect(keys.has("ask")).toBe(false);
  await button(drawer, "发送").click();
  const old = drawer.getByRole("article").first();
  await expect(button(old, "重试")).toBeEnabled({ timeout: 4000 });
  expect(state.opens[0].previousSessionId).toBe("opened-only");
  await ask(drawer, "回答 B");
  await completed(drawer, 2);
  await button(old, "重试").click();
  await button(old, /^1[、.)]\s*上月$/).click({ timeout: 4000 });
  await completed(drawer, 3);
  expect(state.opens[2]).toMatchObject({
    previousSessionId: "s1",
    previousExecutionId: "er",
    sql: manual,
  });
  for (const kind of ["open", "ask", "retry"]) {
    const [first, replay] = keys.get(kind);
    expect(first).toBeTruthy();
    expect(replay).toBe(first);
  }
  expect(accepted.size).toBe(3);
});

test("stopping a pending manual retry records that attempt and the next retry has a fresh key", async ({
  page,
}) => {
  await serveTurns(page);
  const keys = [];
  let release;
  const hold = new Promise((resolve) => {
    release = resolve;
  });
  let offline = true;
  const failed = {
    sessionId: "s1",
    executionId: "e1",
    contextVersion: "v1",
    attemptId: "a1",
    retryEligible: true,
    status: "FAILED",
    cursor: 1,
    events: [{ sequence: 1, type: "FAILED", error: "timeout" }],
  };
  await page.route("**/e1/events?*", (route) =>
    route.fulfill({ json: failed })
  );
  await page.route("**/e1/retry?*", async (route) => {
    keys.push(route.request().postDataJSON());
    await hold;
    if (offline) return route.abort("connectionreset");
    return route.fulfill({
      json: { executionId: "er", attemptId: "ar", status: "RUNNING" },
    });
  });
  await page.route("**/er/stop?*", (route) =>
    route.fulfill({
      json: {
        ...failed,
        executionId: "er",
        attemptId: "ar",
        status: "CANCELLED",
        events: [{ sequence: 1, type: "CANCELLED" }],
      },
    })
  );
  await page.route("**/er/retry?*", (route) => {
    keys.push(route.request().postDataJSON());
    return route.fulfill({
      json: { executionId: "er2", attemptId: "ar2", status: "RUNNING" },
    });
  });
  await page.route("**/er2/events?*", (route) =>
    route.fulfill({
      json: {
        ...failed,
        executionId: "er2",
        attemptId: "ar2",
        retryEligible: false,
        status: "COMPLETED",
        events: [],
        result: { type: "EXPLANATION", text: "本次回答已完成。" },
      },
    })
  );
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "按月汇总");
  await button(drawer, "重试").click();
  try {
    await expect.poll(() => keys.length).toBe(1);
    await button(drawer, "停止生成").click();
  } finally {
    release();
  }
  await expect(drawer).toContainText("这条消息的发送结果尚未确认。连接恢复后将核对。");
  await expect(button(drawer, "发送")).toHaveCount(0);
  offline = false;
  await page.evaluate(() => window.dispatchEvent(new Event("online")));
  await expect(drawer.getByText("回答已停止", { exact: true })).toBeVisible({
    timeout: 3000,
  });
  await button(drawer, "重试").click();
  await expect(drawer.getByText("本次回答已完成。")).toBeVisible();
  const original = keys.slice(0, -1);
  expect(original.length).toBeGreaterThan(1);
  expect(original.every(k => k.expectedAttemptId === "a1")).toBe(true);
  expect(new Set(original.map(k => k.retryKey)).size).toBe(1);
  expect(keys.at(-1).expectedAttemptId).toBe("ar");
  expect(keys[0].retryKey).not.toBe(keys.at(-1).retryKey);
});

test("a definite retry rejection shows its public reason and preserves the failed execution's diagnostic", async ({
  page,
  context,
}) => {
  await serveTurns(page);
  await page.route("**/e1/events?*", (route) =>
    route.fulfill({
      json: {
        sessionId: "s1",
        contextVersion: "v1",
        executionId: "e1",
        diagnosticId: "e1",
        attemptId: "a1",
        status: "FAILED",
        cursor: 2,
        retryEligible: true,
        events: [
          { sequence: 1, type: "TEXT", text: "已收到部分回答。" },
          { sequence: 2, type: "FAILED", error: "timeout" },
        ],
      },
    })
  );
  const requestId = "abc00112233445566778899aabbccdde";
  await page.route("**/e1/retry?*", (route) =>
    route.fulfill({
      status: 409,
      headers: { "X-DE-AI-Audit-Request": "1" },
      json: {
        category: "CONFLICT",
        messageKey: "i18n_ai_conflict",
        msg: "这次重答的上下文已更新。",
        requestId,
        data: { private: "hidden-retry-detail" },
      },
    })
  );
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "计算");
  const error = drawer.getByRole("alert");
  await button(error, "重试").click();
  await expect(error).toContainText("这次重答的上下文已更新。", {
    timeout: 3000,
  });
  await expect(error).not.toContainText(requestId);
  await expect(drawer.getByRole("article")).toContainText("已收到部分回答。");
  await context.grantPermissions(["clipboard-read", "clipboard-write"]);
  await error.getByText("诊断详情", { exact: true }).click();
  await button(error, "复制诊断信息").click();
  const info = await page.evaluate(() => navigator.clipboard.readText());
  expect(info).toContain("执行编号（用于查询 AI 执行审计）：e1");
  expect(info).toContain("这次重答的上下文已更新。");
  expect(info).not.toContain(requestId);
  expect(info).not.toContain("hidden-retry-detail");
  await expect(pauseNotice(drawer)).toHaveCount(0);

  await page.route("**/e1/retry?*", (route) =>
    route.fulfill({
      status: 403,
      headers: { "X-DE-AI-Audit-Request": "1" },
      json: {
        category: "FORBIDDEN",
        messageKey: "i18n_ai_forbidden",
        msg: "当前无权重试。",
        requestId,
      },
    })
  );
  await button(error, "重试").click();
  await expect(pauseNotice(drawer)).toBeVisible();
  const old = drawer.getByRole("article").first();
  await expect(old).toContainText("历史对话 · 仅供查看");
  await expect(old).toContainText("已收到部分回答。");
  await expect(old.getByRole("alert")).toContainText(
    "执行编号（用于查询 AI 执行审计）：e1"
  );
  await expect(button(old, "重试")).toHaveCount(0);
  const rejection = drawer.getByRole("alert").filter({
    has: page.getByText("重试提交失败", { exact: true }),
  });
  await expect(rejection).toContainText("当前无权重试。");
  await expect(rejection).not.toContainText(requestId);
  await expect(rejection.getByText("诊断详情", { exact: true })).toHaveCount(0);
});

test("a clarification after retry keeps the selected alternate suggestion as its basis", async ({
  page,
}) => {
  const state = await serveTurns(page);
  state.initialAlternate = manual;
  await page.route("**/e2/events?*", (route) =>
    route.fulfill({
      json: {
        sessionId: "s2",
        executionId: "e2",
        contextVersion: "v2",
        attemptId: "a2",
        status: "FAILED",
        retryEligible: true,
        cursor: 1,
        events: [{ sequence: 1, type: "FAILED", error: "timeout" }],
      },
    })
  );
  await page.route("**/e2/retry?*", (route) =>
    route.fulfill({
      json: {
        sessionId: "s2",
        executionId: "er",
        contextVersion: "v2",
        attemptId: "ar",
        status: "RUNNING",
      },
    })
  );
  await page.route("**/er/events?*", (route) =>
    route.fulfill({
      json: {
        sessionId: "s2",
        executionId: "er",
        contextVersion: "v2",
        status: "COMPLETED",
        cursor: 1,
        events: [],
        result: {
          type: "EXPLANATION",
          text: "按哪个期间？\n1. 上月\n2. 去年同期",
        },
      },
    })
  );
  await page.goto("/");
  const drawer = await openDrawer(page);
  await ask(drawer, "生成公式");
  const initial = drawer
    .getByRole("article")
    .first()
    .locator(".suggestion")
    .filter({ hasText: "#1.1" });
  await drawer.locator(".cm-content").fill(second);
  await button(initial, "基于此建议追问").click();
  await ask(drawer, "计算增长率");
  await button(drawer.getByRole("article").last(), "重试").click();
  const choice = button(drawer, /^1[、.)]\s*上月$/);
  await expect(choice).toBeEnabled();
  await expect(drawer.locator(".assistant-reference")).toHaveCount(0);
  const retry = drawer.getByRole("article").last().locator(".attempt").last();
  await expect(retry.locator(".generation-basis summary")).toContainText("建议 #1.1");
  const submission = page.waitForRequest((request) =>
    new URL(request.url()).pathname.endsWith("/s3/executions")
  );
  await choice.click();
  expect((await submission).postDataJSON().generationBasis).toEqual({
    kind: "SUGGESTION",
    number: 1,
    candidateNumber: 1,
    matchesDraft: false,
  });
  expect(state.opens[2].sql).toBe(manual);
});
