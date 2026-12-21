import { test, expect } from "@playwright/test";

// 隔离回归：真实抽屉、编译样式和 Element Plus 的基础浮层样式；不通过校验接口，也不保存数据。
test("sheet error tooltip wraps short messages and scrolls only overflow content", async ({
  page,
}) => {
  const pageErrors = [];
  page.on("pageerror", (error) => pageErrors.push(error.message));
  await page.route("**/fixture-preview", (route) =>
    route.fulfill({
      json: { code: 0, data: { fileFingerprint: "fixture", sheets: [] } },
    })
  );
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto("/");
  await expect(page.locator(".append-data-drawer")).toBeVisible();
  await page.evaluate(() => {
    // 提示通过 body 挂载，仅继承组件库默认浮层样式；贴边的提示将由真实 tooltip 定位器移入视口。
    const popper = document.createElement("div");
    popper.className = "ed-popper is-dark sheet-error-tooltip";
    popper.setAttribute("role", "tooltip");
    const tips = document.createElement("div");
    tips.className = "sheet-error-tips";
    popper.append(tips);
    document.body.append(popper);
    Object.assign(window, { __tips: tips, __popper: popper });
  });

  for (const messages of [
    ["required field is empty: 编号"],
    [
      "required field is empty: 编号",
      "required field is empty: 客户名称",
      "value exceeds field length: 编号",
    ],
    Array.from({ length: 30 }, () => "required field is empty: 编号"),
    [
      "required field is empty: 编号_WITHOUT_SPACES_012345678901234567890123456789",
    ],
  ]) {
    await page.evaluate((entries) => {
      window.__tips.replaceChildren(
        ...entries.map((text) => {
          const item = document.createElement("span");
          item.className = "sheet-error-tip-item";
          item.textContent = text;
          return item;
        })
      );
    }, messages);
    for (const width of [1440, 450]) {
      await page.setViewportSize({ width, height: 900 });
      await page.evaluate(() => {
        const popper = window.__popper;
        Object.assign(popper.style, { top: "380px", left: "12px" });
        window.__tips.scrollTop = 0;
      });
      await page.evaluate(
        () => new Promise((resolve) => requestAnimationFrame(resolve))
      );
      const layout = await page.evaluate(() => {
        const popper = window.__popper;
        const tips = window.__tips;
        const style = getComputedStyle(popper);
        const box = popper.getBoundingClientRect();
        return {
          box: { x: box.x, y: box.y, width: box.width, height: box.height },
          viewportWidth: document.documentElement.clientWidth,
          maxWidth: style.maxWidth,
          maxHeight: style.maxHeight,
          overflowX: style.overflowX,
          overflowY: style.overflowY,
          padding:
            parseFloat(style.paddingTop) + parseFloat(style.paddingBottom),
          border:
            parseFloat(style.borderTopWidth) +
            parseFloat(style.borderBottomWidth),
          tips: {
            messages: [...tips.children].map((item) => item.textContent),
            clientHeight: tips.clientHeight,
            scrollHeight: tips.scrollHeight,
            maxHeight: getComputedStyle(tips).maxHeight,
            overflowY: getComputedStyle(tips).overflowY,
          },
        };
      });
      const { box, tips } = layout;
      expect(tips.messages).toEqual(messages);
      expect(layout.maxHeight).toBe("none");
      expect(layout.overflowY).not.toBe("auto");
      expect(layout.overflowX).not.toBe("auto");
      expect(layout.maxWidth).toBe(width > 504 ? "480px" : `${width - 24}px`);
      expect(tips.maxHeight).toBe("260px");
      expect(tips.overflowY).toBe("auto");
      expect(box.width).toBeLessThanOrEqual(width - 24);
      expect(tips.clientHeight).toBeLessThanOrEqual(260);
      expect(box.height).toBeCloseTo(
        tips.clientHeight + layout.padding + layout.border,
        1
      );
      if (tips.scrollHeight > tips.clientHeight) {
        expect(tips.scrollHeight).toBeGreaterThan(tips.clientHeight);
        await page.evaluate(() => {
          window.__tips.scrollTop = window.__tips.scrollHeight;
        });
        const movement = await page.evaluate(() => ({
          moved: window.__tips.scrollTop,
          atBottom:
            window.__tips.scrollTop + window.__tips.clientHeight >=
            window.__tips.scrollHeight,
        }));
        if (messages.length === 30 && width === 1440)
          expect(movement.moved).toBeGreaterThan(0);
        expect(movement.atBottom).toBe(true);
        await page.evaluate(() => {
          window.__tips.scrollTop = 0;
        });
      } else {
        expect(tips.scrollHeight).toBe(tips.clientHeight);
        expect(tips.clientHeight).toBeGreaterThanOrEqual(
          messages.length * 20 + (messages.length - 1) * 6
        );
      }
    }
  }
  expect(pageErrors).toEqual([]);
});
