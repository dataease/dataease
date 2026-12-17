const { test, expect } = require("@playwright/test");
const {
  button,
  openAssistant,
  ask,
  serveAnswers,
} = require("../fixtures/dataset-editor/reference.cjs");

test("Escape collapses the formula preview and returns control to the drawer", async ({
  page,
}) => {
  await serveAnswers(page, []);
  const panel = await openAssistant(page, "计算字段助手");
  const reference = panel.locator("footer.composer .assistant-reference");
  const cite = button(panel, "引用编辑器公式");
  await expect(cite).toHaveCount(0);
  const expression = Array(24).fill("[orders_id] - [items_id]").join(" +\n  ");
  await page.locator(".calc-field-drawer .cm-content").fill(expression);
  await expect(cite).toBeVisible();
  await expect(panel.getByRole("combobox")).toHaveCount(0);
  await expect(reference).toHaveCount(0);
  await cite.click();
  await expect(panel.getByRole("textbox")).toBeFocused();
  await expect(cite).toHaveCount(0);
  const inspect = button(reference, "查看公式");
  await expect(inspect).toContainText("编辑器当前公式");
  await expect(reference).not.toContainText("[orders_id]");
  const drawer = page.getByRole("dialog");
  await drawer.evaluate((el) => {
    el.addEventListener("keydown", (event) => {
      if (event.key === "Escape") el.dataset.escape = "received";
    });
  });
  await inspect.press("Enter");
  await expect(button(reference, "收起公式")).toHaveAttribute(
    "aria-expanded",
    "true"
  );
  const detail = reference.locator(".reference-detail pre");
  expect(await detail.textContent()).toBe(expression);
  expect(
    await detail.evaluate((el) => el.scrollHeight > el.clientHeight)
  ).toBe(true);
  await expect(panel.getByRole("textbox")).toBeInViewport({ ratio: 1 });
  await detail.press("Escape");
  await expect(detail).toBeHidden();
  await expect(inspect).toBeFocused();
  await expect(inspect).toHaveAttribute("aria-expanded", "false");
  await expect(drawer).not.toHaveAttribute("data-escape", "received");
  await inspect.press("Escape");
  await expect(drawer).toHaveAttribute("data-escape", "received");
});

test("locate the original formula question from its retry suggestion while keeping the follow-up", async ({
  page,
}) => {
  await page.emulateMedia({ reducedMotion: "reduce" });
  const expression = "[orders_id] /\n  [items_id]";
  const openings = await serveAnswers(page, [
    null,
    { type: "EXPLANATION", text: "补充说明。\n".repeat(80) + "\n说明结束。" },
  ]);
  await page.route("**/executions/e1/events?*", (route) =>
    route.fulfill({
      json: {
        sessionId: "s1",
        executionId: "e1",
        contextVersion: "v1",
        attemptId: "a1",
        retryEligible: true,
        status: "FAILED",
        cursor: 1,
        recovery: { stepKind: "MODEL" },
        events: [{ sequence: 1, type: "FAILED", error: "timeout" }],
      },
    })
  );
  await page.route("**/executions/e1/retry?*", (route) =>
    route.fulfill({
      json: {
        sessionId: "s1",
        executionId: "retry1",
        contextVersion: "v1",
        attemptId: "a2",
        sourceAttemptId: "a1",
        status: "RUNNING",
      },
    })
  );
  await page.route("**/executions/retry1/events?*", (route) =>
    route.fulfill({
      json: {
        sessionId: "s1",
        executionId: "retry1",
        contextVersion: "v1",
        status: "COMPLETED",
        cursor: 1,
        events: [],
        result: {
          type: "CALC_FIELD_SUGGESTION",
          text: "公式未通过校验。",
          calcField: {
            name: "每单件数",
            expression,
            validation: "INVALID",
            groupType: "q",
            deType: 3,
          },
        },
      },
    })
  );
  const panel = await openAssistant(page, "计算字段助手");
  const editor = page.locator(".calc-field-drawer .cm-content");
  await editor.fill("[orders_id]");
  await ask(panel, "计算每个订单的件数");
  await button(panel, "重试").click();
  const first = panel.getByRole("article").first();
  await expect(
    first.getByText("建议 #2 · 每单件数", { exact: true })
  ).toBeVisible();
  await expect(button(first, "应用到当前草稿")).toBeDisabled();
  await expect(first.getByText(/^建议 #1/)).toHaveCount(0);
  await editor.fill("");
  await ask(panel, "补充说明");
  await expect(panel.getByRole("article").nth(1)).toContainText("补充说明。");
  const question = first.getByText("计算每个订单的件数", { exact: true });
  const input = panel.getByRole("textbox");
  await input.fill("保留我的半条追问");
  await button(first, "基于此建议追问").click();
  await expect(input).toBeFocused();
  const reference = panel.locator("footer.composer .assistant-reference");
  const inspect = button(reference, "查看公式");
  await expect(inspect).toContainText("建议 #2 · 每单件数");
  await inspect.press("Enter");
  const detail = reference.locator(".reference-detail pre");
  expect(await detail.textContent()).toBe(expression);
  await panel.getByText("说明结束。", { exact: true }).scrollIntoViewIfNeeded();
  await expect(question).not.toBeInViewport();
  const origin = button(reference, "定位到建议 #2的原提问");
  const outsideTop = await page.evaluate(() => window.scrollY);
  await origin.press("Enter", { timeout: 3000 });
  await expect(question).toBeInViewport({ ratio: 1 });
  await expect(question).toHaveCSS("outline-style", "solid");
  await expect(input).toHaveValue("保留我的半条追问");
  await expect(reference).toContainText("建议 #2 · 每单件数");
  expect(await page.evaluate(() => window.scrollY)).toBe(outsideTop);
  await expect(question).toHaveCSS("outline-style", "none");
  await editor.fill("[items_id] * 2");
  await button(panel, "引用编辑器公式").click();
  await expect(input).toBeFocused();
  await expect(input).toHaveValue("保留我的半条追问");
  await inspect.click();
  expect(await detail.textContent()).toBe("[items_id] * 2");
  await expect(origin).toHaveCount(0);
  expect(openings.map((opening) => opening.sql)).toEqual(["[orders_id]", ""]);
});

test("asking to start over preserves a manually selected suggestion for this turn", async ({
  page,
}) => {
  const openings = await serveAnswers(page, [
    {
      type: "CALC_FIELD_SUGGESTION",
      calcField: {
        name: "订单数",
        expression: "[orders_id]",
        validation: "DETAIL_PASS",
      },
    },
    { type: "EXPLANATION", text: "已说明。" },
  ]);
  const panel = await openAssistant(page, "计算字段助手");
  await ask(panel, "算订单");
  await button(panel, "基于此建议追问").click();
  const input = panel.getByRole("textbox");
  await input.fill("请从头写");
  await expect(button(panel, "查看公式")).toContainText("建议 #1 · 订单数");
  await ask(panel, "请从头写");
  expect(openings[1]).toMatchObject({ previousSessionId: "s1", sql: "[orders_id]" });
  await expect(panel.locator(".assistant-reference")).toHaveCount(0);
});
