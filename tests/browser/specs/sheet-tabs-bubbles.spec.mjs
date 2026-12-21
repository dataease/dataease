import { test, expect } from "@playwright/test";

test.use({ channel: process.env.PLAYWRIGHT_CHANNEL || "chrome" });

const expectedShort = ["required field is empty: 编号"];
const expectedLong = Array.from(
  { length: 30 },
  (_, index) => `第${index + 1}项：required field is empty: 编号`
);

test("shared error tooltip keeps short messages readable and scrolls long errors in its body", async ({
  page,
  browser,
}) => {
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  await page.setViewportSize({ width: 800, height: 720 });
  await page.goto("/");
  await expect(page.locator(".sheet-error-icon")).toHaveCount(1);
  await page.locator(".sheet-error-icon").click();
  const tooltip = page.locator(".sheet-tabs-error-tooltip:visible");
  const tips = tooltip.locator(".sheet-tabs-error-tooltip__body");
  await expect(tooltip).toBeVisible();
  await expect(tooltip).not.toHaveClass(/excel-append-error-tooltip/);
  await expect(tips).toHaveClass(/sheet-tabs-error-tooltip__body/);
  await expect(page.locator(".sheet-error-tooltip")).toHaveCount(0);
  await expect(tips.locator(".sheet-tabs-error-tooltip__item")).toHaveText(
    expectedShort
  );
  const inspect = async (page, locator) => {
    return locator.evaluate((el) => {
      const style = getComputedStyle(el);
      const root = getComputedStyle(el.parentElement);
      const outer = el.parentElement.getBoundingClientRect();
      return {
        box: {
          x: outer.x,
          y: outer.y,
          width: outer.width,
          height: outer.height,
        },
        messages: [...el.children].map((item) => item.textContent),
        clientHeight: el.clientHeight,
        scrollHeight: el.scrollHeight,
        scrollTop: el.scrollTop,
        rootOverflow: [root.overflowX, root.overflowY],
        itemOverflow: style.overflowY,
        maxWidth: root.maxWidth,
        outerHeight: ["Top", "Bottom"].reduce(
          (total, edge) =>
            total +
            parseFloat(root[`border${edge}Width`]) +
            parseFloat(root[`padding${edge}`]),
          0
        ),
      };
    });
  };
  const single = await inspect(page, tips);
  expect(single.messages).toEqual(expectedShort);
  expect(single.rootOverflow).toEqual(["visible", "visible"]);
  expect(single.box.x).toBeGreaterThanOrEqual(0);
  expect(single.box.x + single.box.width).toBeLessThanOrEqual(800);
  expect(single.box.width).toBeLessThanOrEqual(480);
  expect(single.scrollHeight).toBe(single.clientHeight);
  expect(single.box.height).toBeCloseTo(
    single.clientHeight + single.outerHeight,
    1
  );
  await expect(
    page.locator("body > .sheet-tabs-error-tooltip:visible")
  ).toHaveCount(0);
  expect(errors).toEqual([]);

  await page.goto("/?list-only");
  await expect(page.locator(".sheet-error-icon")).toHaveCount(1);
  await page.locator(".sheet-error-icon").click();
  await expect(tooltip).toBeVisible();
  await expect(tips.locator(".sheet-tabs-error-tooltip__item")).toHaveText(
    expectedLong
  );
  const list = await inspect(page, tips);
  expect(list.messages).toEqual(expectedLong);
  expect(list.rootOverflow).toEqual(["visible", "visible"]);
  expect(list.itemOverflow).toBe("auto");
  expect(list.clientHeight).toBeLessThanOrEqual(260);
  expect(list.box.height).toBeCloseTo(list.clientHeight + list.outerHeight, 1);
  expect(list.scrollHeight).toBeGreaterThan(list.clientHeight);
  await tips.evaluate((el) => {
    el.scrollTop = el.scrollHeight;
  });
  expect(await tips.evaluate((el) => el.scrollTop)).toBeGreaterThan(0);
  expect(
    await tips.evaluate(
      (el) => el.scrollTop + el.clientHeight >= el.scrollHeight
    )
  ).toBe(true);
  expect(await tooltip.evaluate((el) => el.scrollTop)).toBe(0);
  expect(await page.evaluate(() => document.documentElement.scrollTop)).toBe(0);

  const narrow = await browser.newPage({
    viewport: { width: 360, height: 720 },
  });
  try {
    await narrow.goto(new URL(page.url()).origin);
    await narrow.locator(".sheet-error-icon").click();
    const popup = narrow.locator(".sheet-tabs-error-tooltip:visible");
    await expect(popup).toBeVisible();
    const bounds = await popup
      .locator(".sheet-tabs-error-tooltip__body")
      .evaluate((el) => {
        const root = el.parentElement;
        const box = root.getBoundingClientRect();
        return {
          box,
          children: [...el.children].map((item) =>
            item.getBoundingClientRect().toJSON()
          ),
        };
      });
    expect(bounds.box.x).toBeGreaterThanOrEqual(0);
    expect(bounds.box.x + bounds.box.width).toBeLessThanOrEqual(360);
    expect(bounds.children).toHaveLength(1);
    expect(bounds.children[0].x).toBeGreaterThanOrEqual(0);
    expect(bounds.children[0].x + bounds.children[0].width).toBeLessThanOrEqual(
      360
    );
    expect(
      await narrow.evaluate(
        () =>
          document.documentElement.scrollWidth <=
          document.documentElement.clientWidth
      )
    ).toBe(true);
  } finally {
    await narrow.close();
  }
  expect(errors).toEqual([]);
});
