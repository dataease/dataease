const { test, expect } = require("@playwright/test");
const {
  button,
  openAssistant,
  ask,
  serveAnswers,
} = require("../fixtures/dataset-editor/reference.cjs");

test("switch from a suggestion to the edited SQL and keep that exact basis on the answer", async ({
  page,
}) => {
  const openings = await serveAnswers(page, [
    { type: "SQL_SUGGESTION", text: "已生成", sql: "SELECT 2" },
    { type: "EXPLANATION", text: "已解释" },
    { type: "EXPLANATION", text: "已另写" },
  ]);
  const panel = await openAssistant(page, "SQL 助手");
  await ask(panel, "生成月度汇总");
  const reference = panel.locator("footer.composer .assistant-reference");
  const input = panel.getByRole("textbox");
  const followUp = button(panel, "基于此建议追问");
  await expect(reference).toHaveCount(0);
  await followUp.click();
  await expect(input).toBeFocused();
  await expect(reference).toContainText("建议 #1 · 生成月度汇总");
  const editor = page.locator(
    ".sql-drawer-fullscreen:visible .editor-placeholder"
  );
  const draft = editor.locator(".cm-content");
  const sql =
    "SELECT\n" +
    Array.from({ length: 24 }, (_, i) => "  order_id AS col_" + i).join(",\n") +
    "\nFROM orders";
  await draft.fill(sql);
  await button(editor, "引用到助手").click();
  await expect(input).toBeFocused();
  await expect(button(reference, "查看 SQL")).toHaveText("编辑器当前 SQL");
  await expect(reference).not.toContainText("SELECT");
  await button(reference, "查看 SQL").press("Enter");
  expect(await reference.locator(".reference-detail pre").textContent()).toBe(
    sql
  );
  await expect(reference.getByRole("button", { name: /定位到/ })).toHaveCount(0);
  await ask(panel, "从头写，解释这次修改");
  await expect(reference).toHaveCount(0);
  const answer = panel.getByRole("article").nth(1);
  const basis = answer.locator("details").filter({ hasText: "生成依据" });
  const snapshot = basis.locator("pre");
  await expect(snapshot).toBeHidden();
  await basis.locator("summary").press("Enter");
  await expect(answer.getByText(/Fixture MySQL/)).toBeVisible();
  await snapshot.focus();
  await expect(snapshot).toBeFocused();
  await snapshot.press("End");
  await expect.poll(() => snapshot.evaluate((el) => el.scrollTop)).toBeGreaterThan(0);
  await draft.fill("SELECT 42");
  expect(await snapshot.textContent()).toBe(sql);
  expect(openings[1].sql).toBe(sql);
  await input.fill("参考上一版的思路解释表结构");
  await followUp.click();
  await button(reference, "取消引用").click();
  await expect(reference).toHaveCount(0);
  await expect(input).toHaveValue("参考上一版的思路解释表结构");
  await button(panel, "发送").click();
  await expect(panel.getByText("已另写")).toBeVisible();
  expect(openings[2]).toMatchObject({
    sql: "SELECT 42",
    previousSessionId: "s2",
  });
  expect(openings[2].suggestionReference).toBeUndefined();
});

test("a long SQL question identifies the same suggestion on its card and in the composer", async ({
  page,
}) => {
  const question =
    "请统计👩🏽‍💻团队各月每个渠道新增用户的订单数量     并保留最后十一个完整字符";
  const caption = "建议 #1 · 请统计👩🏽‍💻团队各月…保留最后十一个完整字符";
  await serveAnswers(page, [
    {
      type: "SQL_SUGGESTION",
      sql: "SELECT order_id\n  FROM orders",
      text: "已生成查询。",
    },
    { type: "EXPLANATION", text: "后续说明。\n".repeat(90) + "\n说明结束。" },
  ]);
  const panel = await openAssistant(page, "SQL 助手");
  await ask(panel, question);
  const first = panel.getByRole("article").first();
  await expect(first.getByText(caption, { exact: true })).toBeVisible({
    timeout: 3000,
  });
  await ask(panel, "说明字段");
  const second = panel.getByRole("article").nth(1);
  await expect(second).toContainText("说明结束。");
  await expect(button(second, "基于此建议追问")).toHaveCount(0);
  const original = first.getByText(question, { exact: true });
  await panel.getByRole("textbox").fill("还要分组");
  await button(first, "基于此建议追问").click();
  const reference = panel.locator("footer.composer .assistant-reference");
  await expect(button(reference, "查看 SQL")).toContainText(caption);
  await button(reference, "查看 SQL").click();
  expect(await reference.locator(".reference-detail pre").textContent()).toBe(
    "SELECT order_id\n  FROM orders"
  );
  await second.getByText("说明结束。", { exact: true }).scrollIntoViewIfNeeded();
  await expect(original).not.toBeInViewport();
  await reference.getByRole("button", { name: /定位到建议 #1/ }).click();
  await expect(original).toBeInViewport({ ratio: 1 });
  await expect(panel.getByRole("textbox")).toHaveValue("还要分组");
  await expect(reference).toContainText(caption);
});

for (const [assistant, content, editorSelector] of [
  ["SQL 助手", " SQL", ".sql-drawer-fullscreen:visible .editor-placeholder"],
  ["计算字段助手", "公式", ".calc-field-drawer .editor-placeholder"],
]) {
  test(
    assistant + " keeps the draft button below code while open and enabled",
    async ({ page }) => {
      await serveAnswers(page, []);
      const panel = await openAssistant(page, assistant);
      const editor = page.locator(editorSelector);
      const cite = button(editor, "引用到助手");
      await editor.locator(".cm-content").fill("1 +\n".repeat(60) + "0");
      await expect(cite).toBeInViewport({ ratio: 1 });
      const [area, scroller, action] = await Promise.all(
        [editor, editor.locator(".cm-scroller"), cite].map((el) =>
          el.boundingBox()
        )
      );
      const codeBottom = scroller.y + scroller.height;
      const editorBottom = area.y + area.height;
      expect(Math.abs(editorBottom - codeBottom - 36)).toBeLessThanOrEqual(1);
      expect(action.y).toBeGreaterThanOrEqual(codeBottom);
      expect(action.y + action.height).toBeLessThanOrEqual(editorBottom);
      expect(action.x).toBeGreaterThan(area.x + area.width / 2);
      expect(action.x + action.width).toBeLessThanOrEqual(area.x + area.width);

      const toggle = button(page, assistant);
      await toggle.click();
      await expect(panel).toBeHidden();
      await expect(cite).toHaveCount(0);
      await toggle.click();
      await expect(cite).toBeVisible();
      await panel.getByRole("textbox").fill("解释当前内容");
      await page.route("**/fixture-api/ai/availability", (route) =>
        route.fulfill({ json: { available: false, reason: "disabled" } })
      );
      await page.evaluate(() => window.dispatchEvent(new Event("focus")));
      await expect(panel.getByRole("status")).toContainText("AI 服务已关闭");
      await expect(button(panel, "发送")).toBeDisabled();
      await expect(cite).toHaveCount(0);
    }
  );

  test(
    assistant +
      " keeps the reference controls on one line and long code readable in both palettes",
    async ({ page }) => {
      await serveAnswers(page, []);
      const panel = await openAssistant(page, assistant);
      const code =
        "  " +
        Array.from(
          { length: 60 },
          (_, i) => "coalesce(field_" + i + ", 0) +"
        ).join("\n") +
        "\n  0";
      const editor = page.locator(editorSelector);
      await editor.locator(".cm-content").fill(code);
      const reference = panel.locator("footer.composer .assistant-reference");
      const cite = button(editor, "引用到助手");
      await expect(panel.getByRole("combobox")).toHaveCount(0);
      await expect(reference).toHaveCount(0);
      await cite.click();
      await expect(panel.getByRole("textbox")).toBeFocused();
      await expect(cite).toBeHidden();
      const inspect = button(reference, "查看" + content);
      const cancel = button(reference, "取消引用");
      await expect(inspect).toContainText("编辑器当前" + content);
      await expect(reference).not.toContainText("coalesce");
      const grip = panel.getByRole("separator", { name: "调整助手宽度" });
      for (const width of [1440, 800]) {
        if (width === 800) await grip.press("Home");
        await page.setViewportSize({ width, height: 780 });
        if (width === 1440) await grip.press("End");
        else
          await expect
            .poll(async () => (await panel.boundingBox()).width)
            .toBeLessThan(width / 2);
        const [left, right] = await Promise.all(
          [inspect, cancel].map((el) => el.boundingBox())
        );
        expect(
          Math.abs(left.y + left.height / 2 - (right.y + right.height / 2))
        ).toBeLessThan(2);
        expect(left.x + left.width).toBeLessThanOrEqual(right.x);
        await expect(inspect).toBeInViewport({ ratio: 1 });
        await expect(cancel).toBeInViewport({ ratio: 1 });
      }
      await inspect.click();
      const full = reference.locator(".reference-detail pre");
      expect(await full.textContent()).toBe(code);
      expect(
        await full.evaluate((el) => el.scrollHeight > el.clientHeight)
      ).toBe(true);

      await full.evaluate((pre) => {
        pre.scrollTop = 75;
      });
      expect(await full.evaluate((pre) => pre.scrollTop)).toBe(75);
      const contrast = () =>
        full.evaluate((pre) => {
          const ctx = document.createElement("canvas").getContext("2d");
          const luminance = (color) => {
            ctx.fillStyle = color;
            ctx.fillRect(0, 0, 1, 1);
            const [r, g, b] = Array.from(ctx.getImageData(0, 0, 1, 1).data)
              .slice(0, 3)
              .map((n) => n / 255)
              .map((n) =>
                n <= 0.04045 ? n / 12.92 : ((n + 0.055) / 1.055) ** 2.4
              );
            return 0.2126 * r + 0.7152 * g + 0.0722 * b;
          };
          const fg = luminance(getComputedStyle(pre).color),
            bg = luminance(
              getComputedStyle(pre.closest(".assistant-reference")).backgroundColor
            );
          return (Math.max(fg, bg) + 0.05) / (Math.min(fg, bg) + 0.05);
        });
      expect(await contrast()).toBeGreaterThanOrEqual(4.5);
      await panel.evaluate((host) => {
        host.style.colorScheme = "dark";
        host.style.setProperty("--ed-bg-color", "#232323");
        host.style.setProperty("--ed-text-color-primary", "#ebebeb");
        host.style.setProperty("--ed-border-color", "#434343");
      });
      expect(await contrast()).toBeGreaterThanOrEqual(4.5);
      await expect(panel.getByRole("textbox")).toBeInViewport({ ratio: 1 });
      await full.press("Escape");
      await expect(full).toBeHidden();
      await expect(inspect).toBeFocused();
      await cancel.click();
      await expect(reference).toHaveCount(0);
      await expect(cite).toBeVisible();
    }
  );
}

test("editing SQL excludes stale successful and failed previews from automatic context", async ({
  page,
}) => {
  const openings = await serveAnswers(page, [
    { type: "EXPLANATION", text: "已完成" },
    { type: "EXPLANATION", text: "已完成" },
  ]);
  const sql = ["SELECT 7", "SELECT missing_column"];
  await page.route("**/fixture-api/dataset/previewSql", (route) => {
    const query = Buffer.from(
      route.request().postDataJSON().sql,
      "base64"
    ).toString();
    return query === sql[0]
      ? route.fulfill({
          json: {
            data: {
              data: [{ total: "row-secret" }],
              fields: [{ originName: "total", deType: 2 }],
            },
          },
        })
      : route.fulfill({
          status: 400,
          json: { msg: "Unknown column 'missing_column' in 'field list'" },
        });
  });
  const panel = await openAssistant(page, "SQL 助手");
  const drawer = page.locator(".sql-drawer-fullscreen:visible");
  const draft = drawer.locator(".cm-content");
  for (const [i, query] of sql.entries()) {
    await draft.fill(query);
    await button(drawer, "运行").click();
    if (i === 0)
      await expect(drawer.locator(".table-scroll")).toContainText("row-secret");
    else
      await expect(page.getByText(/Unknown column 'missing_column'/)).toBeVisible();
    await draft.fill("SELECT 3");
    await expect(panel.locator(".assistant-reference")).toHaveCount(0);
    await ask(panel, "解释依据");
    await expect(panel.getByRole("article").nth(i)).toContainText("已完成");
    expect(openings[i].sql).toBe("SELECT 3");
    expect(openings[i].preview).toBeUndefined();
    expect(JSON.stringify(openings[i])).not.toContain("row-secret");
  }
});
