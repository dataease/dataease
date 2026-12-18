import { test, expect } from "@playwright/test";

const rows = Array.from({ length: 7 }, (_, row) =>
  Array.from({ length: 17 }, (_, col) => `R${row + 1} C${col + 1}`)
);

async function usePreview(
  page,
  sheetRows,
  columns,
  targetFieldTypes = {},
  targetFields
) {
  await page.route("**/fixture-preview", (route) =>
    route.fulfill({
      json: {
        code: 0,
        data: {
          fileFingerprint: "fixture",
          sheets: [
            {
              sheetName: "Orders",
              targetSheetName: "Orders",
              sourceColumns: columns,
              targetFields:
                targetFields ||
                Array.from({ length: 17 }, (_, i) => `field_${i + 1}`),
              targetFieldTypes,
              data: sheetRows,
              estimatedRows: sheetRows.length,
              status: "MATCHED",
              mappings: [],
            },
          ],
        },
      },
    })
  );
  await page.goto("/");
  await expect(page.locator(".append-data-drawer")).toBeVisible();
  await expect(page.locator(".preview-actions")).toBeVisible();
}

test("empty and populated preview only scroll inside the table when needed", async ({
  page,
}) => {
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  await usePreview(page, [], []);
  const empty = page.locator(".preview-scroll");
  await expect(
    page.getByText("没有可追加的数据", { exact: true })
  ).toBeVisible();
  await expect(empty).toHaveCSS("overflow-x", "hidden");
  await expect(empty.locator("table")).toHaveCount(0);
  const emptyMetrics = await empty.evaluate((el) => ({
    clientWidth: el.clientWidth,
    scrollWidth: el.scrollWidth,
    clientHeight: el.clientHeight,
    scrollHeight: el.scrollHeight,
  }));
  expect(emptyMetrics.scrollWidth).toBe(emptyMetrics.clientWidth);
  expect(emptyMetrics.scrollHeight).toBe(emptyMetrics.clientHeight);

  const columns = Array.from({ length: 17 }, (_, i) => `column_${i + 1}`);
  await page.unroute("**/fixture-preview");
  await usePreview(page, rows, columns);
  const scroller = page.locator(".preview-scroll");
  await expect(scroller.locator("tbody tr")).toHaveCount(7);
  await expect(scroller.locator("thead th")).toHaveCount(17);
  const metrics = await scroller.evaluate((el) => ({
    clientWidth: el.clientWidth,
    scrollWidth: el.scrollWidth,
    clientHeight: el.clientHeight,
    scrollHeight: el.scrollHeight,
  }));
  expect(metrics.scrollWidth).toBe(Math.max(800, 17 * 150));
  await scroller.evaluate((el) => (el.scrollLeft = el.scrollWidth));
  await expect(
    scroller.locator("tbody tr").last().locator("td").last()
  ).toHaveText("R7 C17");
  expect(await scroller.evaluate((el) => el.scrollLeft > 0)).toBe(true);
  const lastRow = scroller.locator("tbody tr").last();
  await scroller.evaluate((el) => (el.scrollTop = 200));
  await expect(lastRow.locator("td").last()).toBeVisible();
  const header = scroller.locator("thead th").first();
  await expect(header).toHaveCSS("position", "sticky");
  await page.setViewportSize({ width: 720, height: 900 });
  await expect(scroller.locator("tbody td").last()).toBeVisible();
  expect(errors).toEqual([]);
});

test("field mapping has a single vertical scroll owner in desktop and narrow drawers", async ({
  page,
}) => {
  await usePreview(
    page,
    rows,
    Array.from({ length: 17 }, (_, i) => `column_${i + 1}`),
    { field_17: "900px" }
  );
  const drawer = page.locator(".append-data-drawer .ed-drawer__body");
  const area = page.locator(".mapping-area");
  const scroller = page.locator(".mapping-table-scroll");
  for (const { width, height } of [
    { width: 1440, height: 900 },
    { width: 1440, height: 560 },
    { width: 720, height: 900 },
    { width: 500, height: 560 },
  ]) {
    await page.setViewportSize({ width, height });
    const mappingTab = page.locator(".inline-tabs button").nth(1);
    await mappingTab.scrollIntoViewIfNeeded();
    await mappingTab.click();
    await expect(scroller).toBeVisible();
    const layout = await area.evaluate((el) => ({
      horizontal: el.scrollWidth - el.clientWidth,
      vertical: el.scrollHeight - el.clientHeight,
    }));
    expect(layout.horizontal, `字段区横向溢出 @${width}x${height}`).toBe(0);
    expect(layout.vertical, `字段区纵向溢出 @${width}x${height}`).toBe(0);
    await expect(scroller.locator("tbody tr")).toHaveCount(17);
    await expect(scroller.locator("thead th")).toHaveCount(4);
    await expect(scroller.locator("thead")).toBeVisible();
    const horizontalOverflow = await scroller.evaluate(
      (el) => el.scrollWidth > el.clientWidth
    );
    // 窄视口首个回归场景的“900px”是字典样式值，不是实际列宽。
    if (width === 1440)
      expect(
        horizontalOverflow,
        `普通字段表应贴合容器 @${width}x${height}`
      ).toBe(false);
    await expect(scroller).toHaveCSS("overflow-x", "auto");
    await scroller.evaluate((el) => (el.scrollTop = el.scrollHeight));
    const body = page.locator(".append-data-drawer .ed-drawer__body");
    await body.evaluate((el) => (el.scrollTop = el.scrollHeight));
    await expect(scroller.locator("tbody tr").last()).toBeVisible();
    expect(await scroller.evaluate((el) => el.scrollTop)).toBeGreaterThan(0);
    expect(await body.evaluate((el) => el.scrollTop)).toBeGreaterThan(0);
    await expect(scroller.getByRole("combobox")).toHaveCount(17);
    const header = scroller.locator("thead th").first();
    await expect(header).toHaveCSS("position", "sticky");
    const headerBefore = await header.boundingBox();
    await scroller.locator("tbody tr").last().getByRole("combobox").click();
    await expect(page.locator(".mapping-select input").last()).toBeFocused();
    expect(
      await area.evaluate((el) => el.scrollHeight <= el.clientHeight)
    ).toBe(true);
    if (width === 1440) {
      const footer = page.locator(".append-drawer-footer");
      const footerBefore = await footer.boundingBox();
      await expect(header).toBeVisible();
      expect(
        Math.abs((await footer.boundingBox()).y - footerBefore.y)
      ).toBeLessThan(1);
      expect(
        Math.abs((await header.boundingBox()).y - headerBefore.y)
      ).toBeLessThan(1);
      await scroller.evaluate((el) => (el.scrollTop = 0));
      await expect(header).toBeVisible();
      expect(
        Math.abs((await footer.boundingBox()).y - footerBefore.y)
      ).toBeLessThan(1);
    }
    await area.evaluate((el) => (el.scrollTop = 0));
    await scroller.locator("tbody tr").first().scrollIntoViewIfNeeded();
    await expect(scroller.locator("tbody tr").first()).toBeVisible();
  }
  expect(await drawer.evaluate((el) => el.scrollWidth <= el.clientWidth)).toBe(
    true
  );
});

test("wide mapping columns remain reachable inside a very narrow drawer without body overflow", async ({
  page,
}) => {
  const sampleRows = Array.from({ length: 7 }, (_, row) =>
    [1, 2, 3].map((col) => `R${row + 1} C${col}`)
  );
  await usePreview(
    page,
    sampleRows,
    ["来源字段一", "来源字段二", "来源字段三"],
    { field_17: "900px" }
  );
  await page.setViewportSize({ width: 360, height: 560 });
  const drawer = page.locator(".append-data-drawer .ed-drawer__body");
  const scroller = page.locator(".mapping-table-scroll");
  await page.locator(".inline-tabs button").nth(1).click();
  await scroller.scrollIntoViewIfNeeded();
  const { clientWidth, scrollWidth } = await scroller.evaluate((el) => ({
    clientWidth: el.clientWidth,
    scrollWidth: el.scrollWidth,
  }));
  expect(scrollWidth).toBeGreaterThan(clientWidth);
  await expect(scroller).toHaveCSS("overflow-x", "auto");
  expect(await drawer.evaluate((el) => el.scrollWidth)).toBe(
    await drawer.evaluate((el) => el.clientWidth)
  );
  const lastRow = scroller.locator("tbody tr").last();
  const firstRow = scroller.locator("tbody tr").first();
  const lastField = lastRow.locator("td").first();
  await scroller.evaluate((el) => (el.scrollLeft = el.scrollWidth));
  expect(await scroller.evaluate((el) => el.scrollLeft)).toBeGreaterThan(0);
  await expect(lastField).toBeVisible();
  await lastRow.getByRole("combobox").click();
  await page
    .locator(".ed-select-dropdown:visible")
    .getByText("来源字段一", { exact: true })
    .click();
  await expect(lastRow.locator(".mapping-select")).toContainText("来源字段一");
  await expect(lastRow.locator(".field-status")).toHaveText("已确认");
  await scroller.evaluate((el) => (el.scrollLeft = 0));
  await lastRow.getByRole("combobox").click();
  await page
    .locator(".ed-select-dropdown:visible")
    .getByText("来源字段二", { exact: true })
    .click();
  await expect(lastRow.locator(".mapping-select")).toContainText("来源字段二");
  expect(await drawer.evaluate((el) => el.scrollWidth)).toBe(
    await drawer.evaluate((el) => el.clientWidth)
  );
  await scroller.evaluate((el) => {
    el.scrollLeft = 0;
    el.scrollTop = 0;
  });
  await expect(page.locator(".ed-select-dropdown:visible")).toHaveCount(0);
  await firstRow.getByRole("combobox").click();
  await expect(page.locator(".ed-select-dropdown:visible")).toBeVisible();
  await page
    .locator(".ed-select-dropdown:visible")
    .getByText("来源字段一", { exact: true })
    .click();
  await expect(firstRow.locator(".mapping-select")).toContainText("来源字段一");
  await expect(firstRow.locator(".field-status")).toHaveText("已确认");
});

test("long field names scroll inside a desktop mapping table without clipping or body overflow", async ({
  page,
}) => {
  const longField =
    "订单明细渠道原始客户编码关联商品规格与结算币种核对字段说明明细".repeat(2);
  const columns = ["来源字段一", "来源字段二", "来源字段三"];
  const fields = [longField, "field_2"];
  await usePreview(page, [["A", "B", "C"]], columns, {}, fields);
  const scroller = page.locator(".mapping-table-scroll");
  const row = scroller.locator("tbody tr").first();
  const drawer = page.locator(".append-data-drawer .ed-drawer__body");
  for (const width of [1440, 801, 808, 823]) {
    await page.setViewportSize({ width, height: 900 });
    await page.locator(".inline-tabs button").nth(1).click();
    await expect(row.locator("td").first()).toHaveText(longField);
    await expect(scroller).toHaveCSS("overflow-x", "auto");
    const dimensions = await scroller.evaluate((el) => ({
      clientWidth: el.clientWidth,
      scrollWidth: el.scrollWidth,
      visibleTableWidth: el.querySelector("table").getBoundingClientRect()
        .width,
    }));
    expect(dimensions.scrollWidth).toBeGreaterThan(dimensions.clientWidth);
    expect(dimensions.visibleTableWidth).toBeGreaterThan(
      dimensions.clientWidth
    );
    expect(
      await drawer.evaluate((el) => el.scrollWidth <= el.clientWidth)
    ).toBe(true);
    await scroller.evaluate((el) => (el.scrollLeft = el.scrollWidth));
    expect(await scroller.evaluate((el) => el.scrollLeft)).toBeGreaterThan(0);
    await expect(row.locator(".field-status")).toBeVisible();
    await row.getByRole("combobox").click();
    await page
      .locator(".ed-select-dropdown:visible")
      .getByText("来源字段二", { exact: true })
      .click();
    await expect(row.locator(".mapping-select")).toContainText("来源字段二");
    await expect(row.locator(".field-status")).toHaveText("已确认");
    expect(
      await drawer.evaluate((el) => el.scrollWidth <= el.clientWidth)
    ).toBe(true);
  }
});
