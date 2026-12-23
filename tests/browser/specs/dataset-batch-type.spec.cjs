const { test, expect } = require(process.env.PLAYWRIGHT_TEST_MODULE ||
  "@playwright/test");
async function openRelations(page, url) {
  await page.goto(url);
  await expect(page.locator(".sql-result .preview-data")).toContainText(
    "orders:"
  );
  await page.getByRole("button", { name: "数据表关联", exact: true }).click();
}

for (const variant of ["", "calcAbsent=1&", "calcNull=1&"]) {
  test(`batch URL then restore, calc field variant: ${
    variant || "legacy defined"
  }`, async ({ page }) => {
    await openRelations(page, `/?dependency=1&${variant}`);
    await page.getByRole("button", { name: "下一步，数据处理" }).click();
    await page.getByRole("tab", { name: "批量管理", exact: true }).click();
    const rows = page.locator(".batch-area .ed-table__body tr");
    const row = (field) => rows.filter({ hasText: field }).first();
    const select = (field) =>
      row(field).locator(".ed-table-column--selection .ed-checkbox").click();
    const batchInput = page.locator(".batch-operate .ed-cascader input");
    const typeInput = (field) =>
      row(field).locator(".ed-cascader input").first();
    const pick = async (text) => {
      await page
        .locator(".ed-cascader__dropdown:visible")
        .last()
        .getByText(text, { exact: true })
        .first()
        .click();
    };
    await select("orders_id");
    await select("计算字段");
    await expect
      .poll(() => batchInput.isEnabled(), { timeout: 10000 })
      .toBe(true);
    await batchInput.click();
    await pick("URL");
    await expect(typeInput("orders_id")).toHaveValue("URL");
    await expect(typeInput("计算字段")).toHaveValue("URL");
    await expect
      .poll(() => batchInput.isEnabled(), { timeout: 10000 })
      .toBe(true);
    await batchInput.click();
    await pick("文本");
    await expect(typeInput("orders_id")).toHaveValue("文本");
    await expect(typeInput("计算字段")).toHaveValue("文本");
  });
}

for (const width of [1024, 1440]) {
  test(`batch bar controls stay visible without overlap at ${width}px`, async ({
    page,
  }) => {
    await page.setViewportSize({ width, height: 840 });
    await openRelations(page, "/?dependency=1");
    await page.getByRole("button", { name: "下一步，数据处理" }).click();
    await page.getByRole("tab", { name: "批量管理", exact: true }).click();
    await page
      .locator(".batch-area .ed-table__body tr")
      .filter({ hasText: "orders_id" })
      .first()
      .locator(".ed-table-column--selection .ed-checkbox")
      .click();
    await expect(page.locator(".batch-operate")).toBeVisible();
    const layout = await page.evaluate(() => {
      const rect = (element) => element.getBoundingClientRect();
      const visible = (selector) =>
        [...document.querySelectorAll(selector)].find(
          (element) => rect(element).width > 0
        );
      const cascader = rect(
        visible(".batch-operate .cascader-batch .ed-cascader")
      );
      const convert = rect(visible(".batch-operate .batch-convert-button"));
      const hit = (box) =>
        !!document
          .elementFromPoint(box.left + box.width / 2, box.top + box.height / 2)
          ?.closest(".cascader-batch, .batch-convert-button");
      return {
        cascader: { left: cascader.left, right: cascader.right },
        convert: { left: convert.left, right: convert.right },
        width: window.innerWidth,
        cascaderHit: hit(cascader),
        convertHit: hit(convert),
      };
    });
    expect(layout.cascader.left).toBeGreaterThanOrEqual(0);
    expect(layout.convert.right).toBeLessThanOrEqual(layout.width);
    expect(layout.cascader.right).toBeLessThanOrEqual(layout.convert.left);
    expect(layout.cascaderHit).toBe(true);
    expect(layout.convertHit).toBe(true);
    await page.getByRole("button", { name: "转换为指标", exact: true }).click();
    await expect(page.locator(".batch-operate")).toBeHidden();
    const quotaRow = page
      .locator(".quota-manage-header .ed-table__body tr")
      .filter({ hasText: "orders_id" })
      .first();
    await expect(quotaRow).toBeVisible();
    await quotaRow.locator(".ed-table-column--selection .ed-checkbox").click();
    await page.getByRole("button", { name: "转换为维度", exact: true }).click();
    await expect(page.locator(".batch-operate")).toBeHidden();
    await expect(
      page
        .locator(".dimension-manage-header .ed-table__body tr")
        .filter({ hasText: "orders_id" })
        .first()
    ).toBeVisible();
  });
}

for (const longList of [false, true]) {
  test(`batch field groups keep the expected layout with ${
    longList ? "many" : "few"
  } fields`, async ({ page }) => {
    if (longList) await page.setViewportSize({ width: 960, height: 720 });
    if (longList) {
      await page.addInitScript(() => {
        const field = (index, groupType) => ({
          id: `field-${index}`,
          name: `field-${index}`,
          originName: `field-${index}`,
          type: "VARCHAR",
          deType: 0,
          deExtractType: 0,
          extField: 0,
          groupType,
          checked: true,
          datasetTableId: "orders",
          datasourceId: "source",
        });
        const fields = Array.from({ length: 44 }, (_, index) =>
          field(index, index < 40 ? "d" : "q")
        );
        window.fixturePhysicalTables = { orders: fields };
        sessionStorage.setItem(
          "savedDataset",
          JSON.stringify({
            id: "dataset",
            name: "测试数据集",
            pid: "0",
            isCross: false,
            union: [
              {
                currentDs: {
                  id: "orders",
                  tableName: "orders",
                  datasourceId: "source",
                  type: "db",
                  info: JSON.stringify({ table: "orders", sql: "" }),
                },
                currentDsFields: fields,
                childrenDs: [],
              },
            ],
            allFields: fields,
          })
        );
      });
    }
    await openRelations(page, "/?dependency=1");
    await page.getByRole("button", { name: "下一步，数据处理" }).click();
    await page.getByRole("tab", { name: "批量管理", exact: true }).click();

    const dimension = page.locator(".dimension-manage-header");
    const quota = page.locator(".quota-manage-header");
    const dimensionHeader = dimension.locator(".ed-collapse-item__header");
    const quotaHeader = quota.locator(".ed-collapse-item__header");
    const container = page.locator(".manage-container");
    const positions = () =>
      page.evaluate(() => {
        const rect = (selector) =>
          document.querySelector(selector).getBoundingClientRect();
        return {
          dimensionBottom: rect(".dimension-manage-header").bottom,
          quotaTop: rect(".quota-manage-header").top,
          quotaBottom: rect(".quota-manage-header").bottom,
          containerBottom: rect(".manage-container").bottom,
        };
      });
    const adjacent = async () => {
      await expect
        .poll(async () => {
          const { dimensionBottom, quotaTop } = await positions();
          return Math.abs(quotaTop - dimensionBottom);
        })
        .toBeLessThan(2);
    };

    await expect(dimensionHeader).toBeVisible();
    await expect(quotaHeader).toBeVisible();
    await adjacent();
    if (!longList) {
      await expect
        .poll(() =>
          dimension.evaluate((item) => {
            const lastRow = item.querySelector(".ed-table__body tr:last-child");
            return (
              item.getBoundingClientRect().bottom -
              lastRow.getBoundingClientRect().bottom
            );
          })
        )
        .toBeLessThan(20);
    }
    await dimensionHeader.click();
    await adjacent();
    await quotaHeader.click();
    await adjacent();
    await dimensionHeader.click();
    if (longList) {
      await expect
        .poll(() =>
          dimension
            .locator(".ed-table__body-wrapper .ed-scrollbar__wrap")
            .evaluate((element) => element.scrollHeight > element.clientHeight)
        )
        .toBe(true);
    }
    await adjacent();
    await expect
      .poll(async () => {
        const { quotaBottom, containerBottom } = await positions();
        return quotaBottom <= containerBottom + 1;
      })
      .toBe(true);
    await dimension
      .locator(".ed-table__body tr")
      .first()
      .locator(".ed-table-column--selection .ed-checkbox")
      .click();
    await expect(page.locator(".batch-operate")).toBeVisible();
    await adjacent();
    await expect
      .poll(async () => {
        const { quotaBottom, containerBottom } = await positions();
        return quotaBottom <= containerBottom + 1;
      })
      .toBe(true);
    if (!longList) {
      // 1920 宽屏无横向滚动时保持按表格列对齐
      await page.setViewportSize({ width: 1920, height: 900 });
      const batchAlign = () =>
        page.evaluate(() => {
          const rect = (element) => element.getBoundingClientRect();
          const visible = (selector) =>
            [...document.querySelectorAll(selector)].find(
              (element) => rect(element).width > 0
            );
          return {
            typeOffset:
              rect(visible(".batch-operate .cascader-batch .ed-cascader"))
                .left -
              rect(
                visible(
                  ".batch-area .ed-table__body .field-type-cell .ed-cascader"
                )
              ).left,
            convertOffset:
              rect(visible(".batch-operate .batch-convert-button")).left -
              rect(
                [
                  ...document.querySelectorAll(
                    ".batch-area .ed-table__header th"
                  ),
                ].find(
                  (th) =>
                    ["维度", "指标"].includes(th.textContent.trim()) &&
                    rect(th).width > 0
                )
              ).left,
          };
        });
      await expect
        .poll(async () => Math.abs((await batchAlign()).typeOffset))
        .toBeLessThan(2);
      await expect
        .poll(async () => Math.abs((await batchAlign()).convertOffset))
        .toBeLessThan(2);
    }
    await page.getByRole("button", { name: "清空", exact: true }).click();
    await expect(container).toBeVisible();
    await quotaHeader.click();
    await adjacent();
  });
}
