const { test, expect } = require("@playwright/test");
const {
  ask,
  button,
  openAssistant,
  serveAnswers,
} = require("../fixtures/dataset-editor/reference.cjs");

async function serveRetry(page, laterAnswer) {
  await serveAnswers(page, [null, { type: "EXPLANATION", text: laterAnswer }]);
  const firstExecution = {
    sessionId: "s1",
    executionId: "e1",
    contextVersion: "v1",
    attemptId: "a1",
  };
  await page.route("**/executions/e1/events?*", (route) =>
    route.fulfill({
      json: {
        ...firstExecution,
        status: "FAILED",
        cursor: 1,
        retryEligible: true,
        events: [{ sequence: 1, type: "FAILED", error: "timeout" }],
      },
    })
  );
  const retry = { ...firstExecution, executionId: "retry1", attemptId: "a2" };
  await page.route("**/executions/e1/retry?*", (route) =>
    route.fulfill({ json: { ...retry, status: "RUNNING" } })
  );
  return retry;
}

for (const title of ["SQL 助手", "计算字段助手"]) {
  test(
    title + " keeps an unresolved submission distinct from a failed execution",
    async ({ page }) => {
      await serveAnswers(page, []);
      const submissions = [];
      await page.route("**/s1/executions?*", (route) => {
        submissions.push(route.request().postDataJSON());
        if (submissions.length === 1) return route.abort("connectionreset");
        return route.fulfill({ status: 403, json: { msg: "拒绝读取" } });
      });
      const panel = await openAssistant(page, title);
      await ask(panel, "解释当前草稿");
      await expect(panel).toContainText("当前对话已暂停");
      await expect(panel).toContainText("无法确认这次提交是否已受理。");
      await expect(panel).not.toContainText("提交问题失败");
      await expect(panel.getByRole("textbox")).toHaveValue("");
      expect(submissions).toHaveLength(2);
      expect(submissions[0].subscription).toBeTruthy();
      expect(submissions[1]).toEqual(
        Object.fromEntries(
          Object.entries(submissions[0]).filter(
            ([key]) => key !== "subscription"
          )
        )
      );
    }
  );
}

test("retrying an earlier SQL question keeps its progress in view above a long later answer", async ({
  page,
}) => {
  const laterAnswer = "逐个说明订单字段。\n".repeat(90) + "说明结束。";
  const retry = await serveRetry(page, laterAnswer);
  let complete;
  const retryPending = new Promise((resolve) => (complete = resolve));
  await page.route("**/executions/retry1/events?*", async (route) => {
    await retryPending;
    await route.fulfill({
      json: {
        ...retry,
        status: "COMPLETED",
        cursor: 1,
        events: [],
        result: { type: "EXPLANATION", text: "重试回答已完成。" },
      },
    });
  });

  const panel = await openAssistant(page, "SQL 助手");
  await ask(panel, "统计每天的订单");
  const first = panel.getByRole("article").first();
  const retryButton = button(first, "重试");
  await expect(retryButton).toBeVisible();
  await ask(panel, "说明每个订单字段");
  const second = panel.getByRole("article").nth(1);
  await expect(second).toContainText("说明结束。");
  await expect(retryButton).not.toBeInViewport();
  await retryButton.click();
  try {
    await expect(first.getByRole("status")).toBeInViewport({ ratio: 1 });
  } finally {
    complete();
  }
  await expect(first.getByText("重试回答已完成。")).toBeInViewport({
    ratio: 1,
  });
  await expect(panel.getByRole("article")).toHaveCount(2);
  await expect(second).toContainText("说明结束。");
});

test("an accepted retry rereads a temporary conflict but reports a final conflict and allows the next question", async ({
  page,
}) => {
  await serveRetry(page, "下一问已完成。");
  const cursors = [];
  await page.route("**/executions/retry1/events?*", (route) => {
    cursors.push(new URL(route.request().url()).searchParams.get("after"));
    return route.fulfill({
      status: 409,
      json: {
        category: "CONFLICT",
        messageKey:
          cursors.length === 1 ? "i18n_error_conflict" : "i18n_ai_conflict",
        msg:
          cursors.length === 1 ? "请稍后再试。" : "本次执行的进度已不可读取。",
      },
    });
  });
  const panel = await openAssistant(page, "SQL 助手");
  await ask(panel, "统计每天的订单");
  await button(panel, "重试").click();
  const issue = panel.getByRole("alert").filter({ hasText: "进度读取中断" });
  await expect(issue).toContainText("本次执行的进度已不可读取。");
  await expect(button(panel, "继续读取原执行")).toHaveCount(0);
  await ask(panel, "再说明订单字段");
  await expect(panel.getByText("下一问已完成。")).toBeVisible();
  expect(cursors).toEqual(["0", "0"]);
});

test("an accepted retry pauses the conversation when progress belongs to a different scope", async ({
  page,
}) => {
  const retry = await serveRetry(page, "新对话已完成。");
  await page.route("**/executions/retry1/events?*", (route) =>
    route.fulfill({
      json: {
        ...retry,
        contextVersion: "other",
        status: "COMPLETED",
        cursor: 1,
        events: [],
        result: { type: "EXPLANATION", text: "其他范围的回答" },
      },
    })
  );
  const panel = await openAssistant(page, "SQL 助手");
  await ask(panel, "统计每天的订单");
  await button(panel, "重试").click();
  await expect(
    panel.getByText("输入或数据使用范围已变化，请重新检查权限并确认。")
  ).toBeVisible();
  await expect(
    panel.getByText("当前对话已暂停。请点击「新对话」后继续。")
  ).toBeVisible();
  await expect(panel.getByText("其他范围的回答")).toHaveCount(0);
  await button(panel, "新对话").click();
  await ask(panel, "重新统计订单");
  await expect(panel.getByText("新对话已完成。")).toBeVisible();
});

test("the shared panel accepts ordinary questions and answers without editor data", async ({
  page,
}) => {
  await page.goto("/assistant-chat.html");
  const panel = page.getByRole("complementary", { name: "问答" });
  await expect(panel.getByRole("article")).toHaveCount(1);
  await expect(panel.getByText("第一条回答")).toBeVisible();
  await panel.getByRole("textbox").fill("第二条提问");
  await panel.getByRole("button", { name: "发送", exact: true }).click();
  await expect(panel.getByRole("article").nth(1)).toContainText("第二条提问");
  await expect(panel.getByRole("article").nth(1)).toContainText("第二条回答");
  await expect(panel.getByRole("button")).toHaveCount(1);
  await expect(panel.getByText("本轮引用")).toHaveCount(0);
});

test("a growing reply stays at the bottom until the reader scrolls up and resumes on return", async ({
  page,
}) => {
  await page.goto("/assistant-chat.html");
  const log = page.getByRole("log");
  await expect(log.getByText("第一条回答")).toBeVisible();
  const afterLayout = () =>
    page.evaluate(
      () =>
        new Promise((resolve) =>
          requestAnimationFrame(() => requestAnimationFrame(resolve))
        )
    );
  const update = async (value) => {
    await page.evaluate((change) => window.updateAssistantReply(change), value);
    await afterLayout();
  };
  const bottomGap = () =>
    log.evaluate((el) => el.scrollHeight - el.clientHeight - el.scrollTop);
  const moveTo = (bottom) =>
    log.evaluate(async (el, bottom) => {
      const moved = new Promise((resolve) =>
        el.addEventListener("scroll", resolve, { once: true })
      );
      el.scrollTop = bottom ? el.scrollHeight : 0;
      await moved;
    }, bottom);

  const first = "第一批回答内容。\n".repeat(50);
  await update({ answer: first, running: true });
  await expect
    .poll(() => log.evaluate((el) => el.scrollTop))
    .toBeGreaterThan(0);
  await expect.poll(bottomGap).toBeLessThanOrEqual(1);

  const second = first + "回答继续展开。\n".repeat(25);
  await update({ answer: second });
  await expect(log).toContainText("回答继续展开。");
  await expect.poll(bottomGap).toBeLessThanOrEqual(1);

  await moveTo(false);
  const third = second + "下一批回答内容。\n".repeat(25);
  await update({ answer: third });
  await expect(log).toContainText("下一批回答内容。");
  expect(await log.evaluate((el) => el.scrollTop)).toBe(0);

  await moveTo(true);
  await update({
    answer: third + "最终回答。\n".repeat(25),
    running: false,
  });
  await expect(log).toContainText("最终回答。");
  await expect.poll(bottomGap).toBeLessThanOrEqual(1);
  await update({
    answer: third + "最终回答补充说明。\n".repeat(40),
    detail: "执行记录。\n".repeat(50),
  });
  await expect(log).toContainText("最终回答补充说明。");
  await expect.poll(bottomGap).toBeLessThanOrEqual(1);

  const summary = log.getByText("展开详情", { exact: true });
  await summary.click();
  await expect(log.locator("details")).toHaveAttribute("open", "");
  await afterLayout();
  await expect(summary).toBeInViewport({ ratio: 1 });
  expect(await bottomGap()).toBeGreaterThan(300);
});

for (const assistant of ["SQL 助手", "计算字段助手"]) {
  test(
    assistant +
      " resizes within the editor and restores its responsive default",
    async ({ page }) => {
      await page.route("**/fixture-api/ai/availability", (route) =>
        route.fulfill({ json: { available: true } })
      );
      await page.goto("/?sqlNode=1");
      if (assistant === "SQL 助手") {
        await page
          .getByRole("button", { name: "数据表关联", exact: true })
          .click();
        const row = page.locator(".node-item").filter({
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
      await page.getByRole("button", { name: assistant, exact: true }).click();
      const panel = page.getByRole("complementary", { name: assistant });
      const initial = await panel.boundingBox();
      const grip = panel.getByRole("separator", { name: "调整助手宽度" });
      await grip.press("ArrowLeft", { timeout: 4000 });
      const wider = await panel.boundingBox();
      expect(wider.width).toBeGreaterThan(initial.width);
      expect(wider.x + wider.width).toBeCloseTo(initial.x + initial.width, 0);
      await grip.press("End");
      const maximum = await panel.boundingBox();
      expect(maximum.x).toBeGreaterThanOrEqual(200);
      if (assistant === "计算字段助手") {
        const form = page.locator(".calc-field-workspace .calcu-field");
        const formula = form.locator(".cm-content");
        const searches = form.locator(".padding-lr-content input");
        expect((await formula.boundingBox()).width).toBeGreaterThanOrEqual(250);
        for (const search of await searches.all()) {
          expect((await search.boundingBox()).width).toBeGreaterThan(120);
        }
        await searches.first().fill("orders_id");
        await form.getByText("orders_id", { exact: true }).click();
        await expect(formula).toContainText("orders_id");
        await searches.last().fill("ABS");
        await form.getByText("ABS(-1)", { exact: true }).click();
        await expect(formula).toContainText("ABS");
      }
      await grip.press("ArrowLeft");
      expect((await panel.boundingBox()).width).toBe(maximum.width);
      await grip.dblclick();
      expect((await panel.boundingBox()).width).toBe(initial.width);
      const box = await grip.boundingBox();
      await page.mouse.move(box.x + box.width / 2, box.y + 50);
      await page.mouse.down();
      await page.mouse.move(box.x - 80, box.y + 50);
      await page.mouse.up();
      expect((await panel.boundingBox()).width).toBeGreaterThan(
        initial.width + 70
      );
      await grip.press("Home");
      await grip.press("ArrowRight");
      expect((await panel.boundingBox()).width).toBe(initial.width);
      await page.setViewportSize({ width: 800, height: 680 });
      await expect
        .poll(async () => (await panel.boundingBox()).width)
        .toBe(288);
      await expect(panel.getByRole("textbox")).toBeInViewport();
      if (assistant === "计算字段助手") {
        await expect(grip).toHaveCount(0);
        const form = page.locator(".calc-field-workspace .calcu-field");
        await form.getByText("ABS(-1)", { exact: true }).click();
        await expect(form.locator(".cm-content")).toContainText(
          "ABS(-1)ABS(-1)"
        );
        await expect(panel.getByRole("textbox")).toBeInViewport();
      }
    }
  );
}

test("successive questions are right aligned and separated from the following reply group", async ({
  page,
}) => {
  await page.goto("/assistant-chat.html");
  const panel = page.getByRole("complementary", { name: "问答" });
  await panel.getByRole("textbox").fill("第二条提问");
  await panel.getByRole("textbox").press("Enter");
  const previous = panel.getByRole("article").first();
  const next = panel.getByRole("article").nth(1);
  const firstAnswer = previous.getByText("第一条回答");
  const question = next.getByText("第二条提问");
  const secondAnswer = next.getByText("第二条回答");
  await expect(secondAnswer).toBeVisible();
  const questionBox = await question.boundingBox();
  const answerBox = await secondAnswer.boundingBox();
  expect(questionBox.x).toBeGreaterThan(answerBox.x + 20);
  expect(answerBox.y - (questionBox.y + questionBox.height)).toBeCloseTo(10, 0);
  const previousBox = await firstAnswer.boundingBox();
  expect(
    questionBox.y - (previousBox.y + previousBox.height)
  ).toBeGreaterThanOrEqual(27);
  await expect(next).toHaveCSS("border-top-width", "1px");
  await expect(secondAnswer).toHaveCSS("font-size", "14px");
  await expect(secondAnswer).toHaveCSS("line-height", "22px");
});

test("question text stays readable in both the light and dark host palette", async ({
  page,
}) => {
  await page.goto("/assistant-chat.html");
  const question = page.getByText("第一条提问", { exact: true });
  const contrast = () =>
    question.evaluate((el) => {
      const ctx = document.createElement("canvas").getContext("2d");
      const luminance = (color) => {
        ctx.fillStyle = color;
        ctx.fillRect(0, 0, 1, 1);
        const rgb = Array.from(ctx.getImageData(0, 0, 1, 1).data)
          .slice(0, 3)
          .map((v) => {
            const channel = v / 255;
            return channel <= 0.04045
              ? channel / 12.92
              : ((channel + 0.055) / 1.055) ** 2.4;
          });
        return rgb[0] * 0.2126 + rgb[1] * 0.7152 + rgb[2] * 0.0722;
      };
      const style = getComputedStyle(el);
      const values = [
        luminance(style.color),
        luminance(style.backgroundColor),
      ].sort((a, b) => b - a);
      return (values[0] + 0.05) / (values[1] + 0.05);
    });
  expect(await contrast()).toBeGreaterThanOrEqual(4.5);
  await page.locator("#app").evaluate((host) => {
    host.style.colorScheme = "dark";
    host.style.setProperty("--ed-bg-color", "#232323");
    host.style.setProperty("--ed-text-color-primary", "#ebebeb");
    host.style.setProperty("--ed-border-color", "#434343");
  });
  expect(await contrast()).toBeGreaterThanOrEqual(4.5);
});
