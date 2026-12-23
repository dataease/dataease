import { test, expect } from "@playwright/test";

// 合成远程 Excel 数据源，仅装载真实数据源抽屉与远程 Excel 详情页：不访问产品后端，也不保存任何内容。
const remoteDatasource = (message) => ({
  id: "remote-1",
  name: message || "远程订单",
  type: "ExcelRemote",
  pid: "0",
  description: "",
  editType: 0,
  creator: "fixture",
  configuration: {
    url: "https://example.invalid/orders.xlsx",
    userName: "",
    passwd: "",
    domain: "",
    maxFileSizeMb: 100,
    transferTimeoutSeconds: 120,
  },
  syncSetting: {
    updateType: "add_scope",
    syncRate: "RIGHTNOW",
    simpleCronValue: "1",
    simpleCronType: "minute",
    startTime: "",
    endTime: "",
    endLimit: "0",
    cron: "0 0/1 * * * ? *",
  },
});

async function openRemoteEditor(page, message) {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto("/");
  await page.waitForFunction(() => !!window.__editor?.value);
  await page.evaluate((source) => {
    window.__dsFixture = {
      log: { toast: [], confirm: [] },
      emitted: [],
      datasource: source,
    };
    window.__origDatasource = JSON.parse(JSON.stringify(source));
    window.mountDatasourceForm(source);
  }, remoteDatasource(message));
  await expect(page.locator(".ed-drawer__header")).toContainText("修改");
  await expect(page.locator(".ed-message-box")).toHaveCount(0);
  // 等待初始化链的 nextTick、远程 Excel 子组件挂载及后续异步步骤完成。
  await expect(
    page.locator(".ed-drawer__body .title-form_primary").first()
  ).toContainText("基本信息");
  await expect(page.locator(".ed-drawer__body .ed-form").first()).toBeVisible();
  await expect(
    page.locator(".editor-footer").getByRole("button", { name: "取消" })
  ).toBeVisible();
  await expect(page.locator(".editor-detail")).toBeVisible();
  await expect(page.locator(".ed-drawer__body input").first()).toHaveValue(
    message || "远程订单"
  );
}

test("remote Excel edit still warns when configuration was changed", async ({
  page,
}) => {
  await openRemoteEditor(page);
  const nameInput = page.locator(".ed-drawer__body input").first();
  await expect(nameInput).toHaveValue("远程订单");
  await nameInput.fill("远程订单-已修改");
  await nameInput.blur();
  await page
    .locator(".editor-footer")
    .getByRole("button", { name: "取消" })
    .click();
  const box = page.locator(".ed-message-box");
  await expect(box).toBeVisible();
  await expect(box).toContainText("当前的更改尚未保存,确定退出吗?");
  // 取消后继续编辑，再确认退出。
  await box.getByRole("button", { name: "取消" }).click();
  await expect(box).toBeHidden();
  await expect(page.locator(".datasource-drawer-fullscreen")).toBeVisible();
  await page
    .locator(".editor-footer")
    .getByRole("button", { name: "取消" })
    .click();
  await expect(box).toBeVisible();
  await box.getByRole("button", { name: "确认" }).click();
  await expect(page.locator(".datasource-drawer-fullscreen")).toBeHidden();
});

test("remote Excel edit exits directly without a warning after loading derived preview", async ({
  page,
}) => {
  await openRemoteEditor(page);
  // 用户在编辑页点击「加载数据」读取服务端既有追加规则与预览；这不属于用户配置修改。
  const loadButton = page
    .locator(".editor-detail")
    .getByRole("button", { name: "加载数据" })
    .first();
  await expect(loadButton).toBeVisible();
  await loadButton.click();
  await page.waitForTimeout(400);
  await expect(page.locator(".ed-message-box")).toHaveCount(0);
  await page
    .locator(".editor-footer")
    .getByRole("button", { name: "取消" })
    .click();
  await page.waitForTimeout(200);
  expect(
    await page
      .locator(".ed-message-box")
      .isVisible()
      .catch(() => false),
    "加载数据不应被当作未保存的配置更改"
  ).toBe(false);
  await expect(page.locator(".datasource-drawer-fullscreen")).toBeHidden();
});

test("remote Excel edit closes directly when nothing was changed", async ({
  page,
}) => {
  await openRemoteEditor(page);
  await page
    .locator(".editor-footer")
    .getByRole("button", { name: "取消" })
    .click();
  await page.waitForTimeout(200);
  expect(
    await page
      .locator(".ed-message-box")
      .isVisible()
      .catch(() => false),
    "未修改关闭不应出现未保存确认"
  ).toBe(false);
  await expect(page.locator(".datasource-drawer-fullscreen")).toBeHidden();
});

test("reopening the editor after an abandoned edit starts clean", async ({
  page,
}) => {
  await openRemoteEditor(page);
  const nameInput = page.locator(".ed-drawer__body input").first();
  await nameInput.fill("临时改名");
  await nameInput.blur();
  const box = page.locator(".ed-message-box");
  await page
    .locator(".editor-footer")
    .getByRole("button", { name: "取消" })
    .click();
  await expect(box).toBeVisible();
  await box.getByRole("button", { name: "确认" }).click();
  await expect(page.locator(".datasource-drawer-fullscreen")).toBeHidden();
  // 再次打开同一远程 Excel 数据源的编辑页，但基于服务端原始数据且不做任何修改。
  await page.evaluate(() => {
    window.mountDatasourceForm(
      JSON.parse(JSON.stringify(window.__origDatasource))
    );
  });
  await expect(page.locator(".ed-drawer__header")).toContainText("修改");
  await expect(page.locator(".ed-drawer__body input").first()).toHaveValue(
    "远程订单"
  );
  await page.waitForTimeout(300);
  await page
    .locator(".editor-footer")
    .getByRole("button", { name: "取消" })
    .click();
  await page.waitForTimeout(200);
  expect(
    await box.isVisible().catch(() => false),
    "重新打开且未修改时不应沿用上次的脏标记"
  ).toBe(false);
  await expect(page.locator(".datasource-drawer-fullscreen")).toBeHidden();
});
