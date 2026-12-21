import { test, expect } from "@playwright/test";

const rows = Array.from({ length: 7 }, (_, row) =>
  Array.from({ length: 17 }, (_, col) => `R${row + 1} C${col + 1}`)
);

async function usePreview(
  page,
  sheetRows,
  columns,
  targetFieldTypes = {},
  targetFields,
  mappings = []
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
              mappings,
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

function makeSheets(count, longNames = false) {
  return Array.from({ length: count }, (_, index) => {
    const name = longNames
      ? `目标数据表_${String(index + 1).padStart(3, "0")}_客户订单明细核对字段名称示例`
      : `数据表${index + 1}`;
    return {
      sheetName: name,
      targetSheetName: name,
      sourceColumns: ["sheet_data"],
      targetFields: ["sheet_data"],
      targetFieldTypes: {},
      data: [[`sheet-${index + 1}`]],
      estimatedRows: 1,
      status: "MATCHED",
      mappings: [],
    };
  });
}

async function useSheets(page, sheets) {
  await page.route("**/fixture-preview", (route) =>
    route.fulfill({
      json: { code: 0, data: { fileFingerprint: "fixture", sheets } },
    })
  );
  await page.goto("/");
  await expect(page.locator(".append-data-drawer")).toBeVisible();
  await expect(page.locator(".sheet-tabs")).toBeVisible();
}

async function activeTabIsInsideScroller(page) {
  return page.evaluate(() => {
    const scroller = document.querySelector(".sheet-tabs-scroller");
    const active = scroller?.querySelector(".sheet-tab.active");
    if (!scroller || !active) return false;
    const scrollerRect = scroller.getBoundingClientRect();
    const activeRect = active.getBoundingClientRect();
    return (
      activeRect.left >= scrollerRect.left - 1 &&
      activeRect.right <= scrollerRect.right + 1
    );
  });
}

async function waitForSheetScrollToSettle(page) {
  let previous = -1;
  let stableTicks = 0;
  for (let attempt = 0; attempt < 100; attempt++) {
    const current = await page
      .locator(".sheet-tabs-scroller")
      .evaluate((el) => el.scrollLeft);
    stableTicks = Math.abs(current - previous) < 0.5 ? stableTicks + 1 : 0;
    if (stableTicks >= 4) return;
    previous = current;
    await page.waitForTimeout(50);
  }
  throw new Error("Sheet tab scroll did not settle");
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

test("append drawer reserves only the footer padding and keeps the confirmation step reachable", async ({
  page,
}) => {
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  const columns = ["订单编号", "结算金额"];
  const mappings = columns.map((name) => ({
    sourceColumn: name,
    targetField: name,
  }));
  let submitted = null;
  await page.route("**/fixture-append?action=validate", (route) => {
    const payload = route.request().postDataJSON();
    return route.fulfill({
      json: {
        code: 0,
        data: {
          status: "PASS",
          sheets: payload.sheets.map((sheet) => ({ ...sheet, status: "PASS" })),
        },
      },
    });
  });
  await page.route("**/fixture-append?action=confirm", (route) => {
    submitted = route.request().postDataJSON();
    return route.fulfill({ json: { code: 0, data: {} } });
  });
  await usePreview(
    page,
    [["ORD-001", "999"], ["ORD-002", "150"]],
    columns,
    {},
    columns,
    mappings
  );
  for (const { width, height } of [
    { width: 1920, height: 972 },
    { width: 1713, height: 866 },
    { width: 1440, height: 900 },
    { width: 1280, height: 720 },
  ]) {
    await page.setViewportSize({ width, height });
    const body = page.locator(".append-data-drawer .ed-drawer__body");
    const footer = page.locator(".append-data-drawer .ed-drawer__footer");
    const form = page.locator(".append-data-drawer .excel-append");
    await expect(body).toHaveClass(/append-drawer-body/);
    await expect(body).toHaveCSS("padding", "0px");
    await expect(body).toHaveCSS("overflow-y", "auto");
    await expect(form).toHaveCSS("padding", "25px 0px 0px");
    await expect(footer).toHaveCSS("position", "static");
    await expect(footer).toHaveCSS("height", "64px");
    const layout = await page.evaluate(() => {
      const drawer = document.querySelector(".append-data-drawer .ed-drawer__body");
      const content = document.querySelector(".append-data-drawer .excel-append");
      return {
        overflow: drawer.scrollHeight - drawer.clientHeight,
        padding: parseFloat(getComputedStyle(content).paddingBottom),
      };
    });
    // footer 正常占位后，正文放得下时不应出现纵向滚动；仅高度不足时滚动。
    expect(layout.padding).toBe(0);
    if (height >= 866) expect(layout.overflow).toBe(0);
    expect(layout.overflow).toBeGreaterThanOrEqual(0);
    await body.evaluate((el) => el.scrollTo({ top: el.scrollHeight }));
    if (layout.overflow > 0) {
      expect(await body.evaluate((el) => el.scrollTop)).toBeGreaterThan(0);
    }
    const clearance = await page.evaluate(() => {
      const footer = document.querySelector(".append-data-drawer .ed-drawer__footer");
      const preview = document.querySelector(".append-data-drawer .editor-preview");
      return footer.getBoundingClientRect().top - preview.getBoundingClientRect().bottom;
    });
    expect(clearance).toBeGreaterThanOrEqual(0);
    await expect(page.locator(".append-data-drawer .preview-scroll")).toHaveCSS(
      "overflow-x",
      "auto"
    );
    expect(
      await page
        .locator(".append-data-drawer .preview-scroll")
        .evaluate((el) => el.scrollWidth <= el.clientWidth)
    ).toBe(true);

    const save = footer.getByRole("button", { name: "保存", exact: true });
    const cancel = footer.getByRole("button", { name: "取消", exact: true });
    await expect(save).toBeInViewport();
    await expect(cancel).toBeInViewport();
    await save.click();
    const dialog = page.locator(".append-confirm-dialog");
    await expect(dialog).toBeVisible();
    const confirmFooter = dialog.locator(".ed-dialog__footer");
    const confirmCancel = confirmFooter.getByRole("button", { name: "取消", exact: true });
    const confirmAdd = confirmFooter.getByRole("button", { name: "确认追加", exact: true });
    await expect(confirmFooter).toHaveCSS("display", "flex");
    await expect(confirmFooter).toHaveCSS("gap", "10px");
    const [footerBox, cancelBox, addBox] = await Promise.all([
      confirmFooter.boundingBox(),
      confirmCancel.boundingBox(),
      confirmAdd.boundingBox(),
    ]);
    expect(addBox.x - (cancelBox.x + cancelBox.width)).toBeCloseTo(10, 2);
    expect(addBox.y).toBeCloseTo(cancelBox.y, 2);
    expect(footerBox.x + footerBox.width - (addBox.x + addBox.width)).toBeCloseTo(24, 2);
    const validationRow = dialog.locator(".confirm-table tbody tr");
    await expect(validationRow).toHaveCount(1);
    await expect(validationRow.getByRole("checkbox")).toBeChecked();
    await expect(validationRow).toContainText("通过");
    await dialog.getByRole("button", { name: "确认追加", exact: true }).click();
    await expect(dialog).toBeHidden();
    await expect(page.locator(".append-data-drawer")).toBeHidden();
    expect(submitted).not.toBeNull();
    expect(submitted.sheets).toHaveLength(1);
    expect(submitted.sheets[0]).toMatchObject({
      sheetName: "Orders",
      targetSheetName: "Orders",
      mappings: [
        { sourceColumn: "订单编号", targetField: "订单编号" },
        { sourceColumn: "结算金额", targetField: "结算金额" },
      ],
    });
    expect(submitted.force).toBe(false);

    await page.reload();
    await expect(page.locator(".append-data-drawer .excel-append")).toBeVisible();
  }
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

test("100 sheet tabs scroll inside the tab strip and every sheet stays reachable", async ({
  page,
}) => {
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  await useSheets(page, makeSheets(100));

  const scroller = page.locator(".sheet-tabs-scroller");
  const tabs = scroller.locator(".sheet-tab");
  const nav = page.locator(".sheet-tab-nav");
  const prev = nav.getByRole("button", { name: "向左滚动 Sheet 页签" });
  const next = nav.getByRole("button", { name: "向右滚动 Sheet 页签" });
  const body = page.locator(".append-data-drawer .ed-drawer__body");

  await expect(tabs).toHaveCount(100);
  await expect(nav).toBeVisible();
  await expect(prev).toBeDisabled();
  await expect(next).toBeEnabled();
  await expect(scroller.locator(".sheet-tab.active")).toHaveText("数据表1");
  await expect(scroller.locator(".sheet-tab.active")).toHaveAttribute(
    "aria-current",
    "true"
  );

  const layout = await page.evaluate(() => {
    const strip = document.querySelector(".sheet-tabs-scroller");
    const form = document.querySelector(".excel-append");
    const drawerBody = document.querySelector(
      ".append-data-drawer .ed-drawer__body"
    );
    const stripRect = strip.getBoundingClientRect();
    const formRect = form.getBoundingClientRect();
    return {
      scrollLeft: strip.scrollLeft,
      scrollWidth: strip.scrollWidth,
      clientWidth: strip.clientWidth,
      overflowX: getComputedStyle(strip).overflowX,
      left: stripRect.left,
      right: stripRect.right,
      formLeft: formRect.left,
      formRight: formRect.right,
      bodyScrollWidth: drawerBody.scrollWidth,
      bodyClientWidth: drawerBody.clientWidth,
      bodyScrollLeft: drawerBody.scrollLeft,
    };
  });
  expect(layout.scrollLeft).toBe(0);
  expect(layout.scrollWidth).toBeGreaterThan(layout.clientWidth);
  expect(layout.overflowX).toBe("auto");
  expect(layout.left).toBeGreaterThanOrEqual(layout.formLeft - 1);
  expect(layout.right).toBeLessThanOrEqual(layout.formRight + 1);
  expect(layout.bodyScrollWidth).toBeLessThanOrEqual(layout.bodyClientWidth);
  expect(layout.bodyScrollLeft).toBe(0);

  const initiallyVisible = await tabs.evaluateAll(
    (buttons) =>
      buttons.filter((button) => {
        const rect = button.getBoundingClientRect();
        return rect.left >= 0 && rect.right <= innerWidth;
      }).length
  );
  expect(initiallyVisible).toBeLessThan(100);

  await next.click();
  await waitForSheetScrollToSettle(page);
  await expect
    .poll(() => scroller.evaluate((el) => el.scrollLeft))
    .toBeGreaterThan(0);
  await expect(prev).toBeEnabled();
  expect(await body.evaluate((el) => el.scrollLeft)).toBe(0);
  expect(
    await body.evaluate((el) => el.scrollWidth <= el.clientWidth)
  ).toBe(true);

  for (let step = 0; step < 30; step++) {
    if (await next.isDisabled()) break;
    const before = await scroller.evaluate((el) => el.scrollLeft);
    const maxScrollLeft = await scroller.evaluate(
      (el) => el.scrollWidth - el.clientWidth
    );
    if (before >= maxScrollLeft - 0.5) break;
    await next.click();
    await waitForSheetScrollToSettle(page);
    await expect
      .poll(() => scroller.evaluate((el) => el.scrollLeft))
      .toBeGreaterThan(before);
  }
  await expect(next).toBeDisabled();
  await expect(prev).toBeEnabled();
  const last = tabs.last();
  await expect(last).toHaveText("数据表100");
  expect(
    await scroller.evaluate((el) => {
      const tab = el.querySelector(".sheet-tab:last-child");
      const tabRect = tab.getBoundingClientRect();
      const scrollerRect = el.getBoundingClientRect();
      return (
        tabRect.left >= scrollerRect.left - 1 &&
        tabRect.right <= scrollerRect.right + 1
      );
    })
  ).toBe(true);
  await expect(scroller.locator(".sheet-tab.active")).toHaveText("数据表1");

  await last.click();
  await expect(last).toHaveClass(/active/);
  await expect(scroller.locator(".sheet-tab.active")).toHaveText("数据表100");
  await expect(last).toHaveAttribute("aria-current", "true");
  await expect(page.locator(".preview-table tbody td").first()).toHaveText(
    "sheet-100"
  );
  expect(await activeTabIsInsideScroller(page)).toBe(true);

  const desktopStripWidth = await scroller.evaluate((el) => el.clientWidth);
  await page.setViewportSize({ width: 720, height: 900 });
  await expect
    .poll(() => scroller.evaluate((el) => el.clientWidth))
    .toBeLessThan(desktopStripWidth);
  await expect.poll(() => activeTabIsInsideScroller(page)).toBe(true);
  expect(await scroller.evaluate((el) => el.scrollWidth > el.clientWidth)).toBe(
    true
  );
  expect(
    await body.evaluate((el) => el.scrollWidth <= el.clientWidth)
  ).toBe(true);
  await expect(nav).toBeVisible();

  await page.setViewportSize({ width: 1440, height: 900 });
  await expect
    .poll(() => scroller.evaluate((el) => el.clientWidth))
    .toBeGreaterThanOrEqual(desktopStripWidth);
  expect(await activeTabIsInsideScroller(page)).toBe(true);
  expect(
    await body.evaluate((el) => el.scrollWidth <= el.clientWidth)
  ).toBe(true);

  const beforePrev = await scroller.evaluate((el) => el.scrollLeft);
  await prev.click();
  await expect
    .poll(() => scroller.evaluate((el) => el.scrollLeft))
    .toBeLessThan(beforePrev);
  expect(
    await body.evaluate((el) => el.scrollWidth <= el.clientWidth)
  ).toBe(true);
  expect(errors).toEqual([]);
});

test("sheet tab arrows render equal-sized SVG icons inside matching buttons", async ({
  page,
}) => {
  await useSheets(page, makeSheets(100));
  const nav = page.locator(".sheet-tab-nav");

  for (const viewport of [
    { width: 1905, height: 975 },
    { width: 720, height: 900 },
    { width: 1905, height: 975 },
  ]) {
    await page.setViewportSize(viewport);
    await expect(nav).toBeVisible();
    // 夹具保留实际 svgLoader 渲染的 SVG，核对图形和按钮的最终几何尺寸。
    const icons = await nav
      .locator("button svg")
      .evaluateAll((svgs) => svgs.map((svg) => svg.outerHTML));
    expect(icons).toHaveLength(2);
    expect(icons[0]).not.toBe(icons[1]);

    const bounds = await nav.locator("button").evaluateAll((buttons) =>
      buttons.map((button) => {
        const box = button.getBoundingClientRect();
        const svg = button.querySelector("svg");
        const graphic = svg.getBoundingClientRect();
        const style = getComputedStyle(svg);
        return {
          button: [box.width, box.height],
          icon: [graphic.width, graphic.height],
          centerOffset: [
            graphic.x + graphic.width / 2 - (box.x + box.width / 2),
            graphic.y + graphic.height / 2 - (box.y + box.height / 2),
          ],
          scaled: style.transform !== "none" || style.zoom !== "1",
          hasPath: Boolean(svg.querySelector("path")),
        };
      })
    );
    expect(bounds[0]).toMatchObject({
      button: [24, 24],
      icon: [12, 12],
      centerOffset: [expect.closeTo(0, 1), expect.closeTo(0, 1)],
      scaled: false,
      hasPath: true,
    });
    expect(bounds[1]).toEqual(bounds[0]);
  }
});

test("sheet tab navigation appears only when the responsive strip overflows", async ({
  page,
}) => {
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  await useSheets(page, makeSheets(8));

  const scroller = page.locator(".sheet-tabs-scroller");
  const tabs = scroller.locator(".sheet-tab");
  const nav = page.locator(".sheet-tab-nav");
  const body = page.locator(".append-data-drawer .ed-drawer__body");
  const next = nav.getByRole("button", { name: "向右滚动 Sheet 页签" });
  const prev = nav.getByRole("button", { name: "向左滚动 Sheet 页签" });

  await expect(tabs).toHaveCount(8);
  await expect(nav).toHaveCount(0);
  expect(await scroller.evaluate((el) => el.scrollWidth <= el.clientWidth)).toBe(
    true
  );
  expect(
    await body.evaluate((el) => el.scrollWidth <= el.clientWidth)
  ).toBe(true);
  await tabs.last().click();
  await expect(tabs.last()).toHaveClass(/active/);
  await expect(page.locator(".preview-table tbody td").first()).toHaveText(
    "sheet-8"
  );
  expect(await activeTabIsInsideScroller(page)).toBe(true);

  await page.setViewportSize({ width: 720, height: 900 });
  await expect(nav).toBeVisible();
  await expect(prev).toBeEnabled();
  await expect(next).toBeDisabled();
  await expect
    .poll(() => scroller.evaluate((el) => el.scrollWidth > el.clientWidth))
    .toBe(true);
  await expect.poll(() => activeTabIsInsideScroller(page)).toBe(true);
  expect(
    await body.evaluate((el) => el.scrollWidth <= el.clientWidth)
  ).toBe(true);

  const beforePrev = await scroller.evaluate((el) => el.scrollLeft);
  await prev.click();
  await expect
    .poll(() => scroller.evaluate((el) => el.scrollLeft))
    .toBeLessThan(beforePrev);
  await expect(prev).toBeDisabled();
  await tabs.first().click();
  await expect(tabs.first()).toHaveClass(/active/);
  await expect.poll(() => activeTabIsInsideScroller(page)).toBe(true);
  await expect(page.locator(".preview-table tbody td").first()).toHaveText(
    "sheet-1"
  );

  await page.setViewportSize({ width: 1905, height: 975 });
  await expect(nav).toHaveCount(0);
  await expect
    .poll(() => scroller.evaluate((el) => el.scrollWidth <= el.clientWidth))
    .toBe(true);
  await expect.poll(() => activeTabIsInsideScroller(page)).toBe(true);
  expect(
    await body.evaluate((el) => el.scrollWidth <= el.clientWidth)
  ).toBe(true);
  expect(errors).toEqual([]);
});
