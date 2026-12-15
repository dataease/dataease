const { test, expect } = require("@playwright/test");
const {
  ask,
  openAssistant,
} = require("../fixtures/dataset-editor/reference.cjs");

async function backend(page, options = {}) {
  const state = { opens: [], checks: 0 };
  let opening, result;
  await page.route("**/fixture-api/ai/**", async (route) => {
    const req = route.request();
    const path = new URL(req.url()).pathname;
    if (/\/conversations\/[^/]+\/subscriptions$/.test(path)) return route.fulfill({ json: {} });
    const json = (value) => route.fulfill({ json: value });
    if (path.endsWith("/availability"))
      return json({ available: options.available ?? true });
    if (path.endsWith("/conversations")) {
      opening = req.postDataJSON();
      state.opens.push(opening);
      if (options.openError)
        return route.fulfill({
          status: options.openError.status,
          json: {
            requestId: "0123456789abcdef0123456789abcdef",
            ...options.openError.body,
          },
        });
      return json({
        scene: opening.scene,
        resourceId: opening.resourceId,
        resourceName: "Fixture MySQL",
        editorId: opening.editorId,
        sessionId: "s1",
        contextVersion: "v1",
        resourceVersion: "r1",
        draftVersion: "d1",
        expiresAt: 0,
      });
    }
    if (path.endsWith("/executions"))
      return json({ executionId: "e1", status: "RUNNING" });
    if (path.endsWith("/events")) {
      result = {
        type: "CALC_FIELD_SUGGESTION",
        sql: null,
        text: options.text ?? "按行计算差额。",
        calcField: {
          boundExpression: options.boundExpression,
          expression: options.expression ?? "[orders_id] - [items_id]",
          name: "差额",
          groupType: "q",
          deType: 3,
          validation: options.validation ?? "DETAIL_PASS",
          reason: options.reason,
        },
        resourceId: opening.resourceId,
        resourceVersion: "r1",
        editorId: opening.editorId,
        draftVersion: "d1",
      };
      return json({
        sessionId: "s1",
        contextVersion: "v1",
        executionId: "e1",
        status: "COMPLETED",
        cursor: 1,
        events: options.events ?? [],
        result,
      });
    }
    if (path.endsWith("/check-application")) {
      state.checks++;
      if (options.denyApply)
        return route.fulfill({
          status: 403,
          json: { messageKey: "i18n_ai_forbidden" },
        });
      return json(result);
    }
    return json({});
  });
  return state;
}

test("a previewed formula changes only the drawer draft and keeps explicit field properties", async ({
  page,
}) => {
  const state = await backend(page, {
    text: "已生成差额。下一步核对哪个字段？\n1. 订单编号\n2. 商品编号",
  });
  await page.goto("/?dependency=1");
  await page.getByRole("button", { name: "新建计算字段", exact: true }).click();
  const drawer = page.locator(".calc-field-drawer");
  await drawer.getByPlaceholder("请输入字段名称").fill("保留我的名称");
  await drawer.getByRole("button", { name: "维度", exact: true }).click();
  await drawer
    .getByRole("button", { name: "计算字段助手", exact: true })
    .click();
  await drawer.locator("textarea").fill("逐行生成差额");
  await drawer.getByRole("button", { name: "发送", exact: true }).click();
  await expect(drawer.getByText("预览校验通过", { exact: true })).toBeVisible();
  await expect(
    drawer.getByRole("button", { name: /^2\.\s*商品编号$/ })
  ).toBeEnabled();
  expect(state.opens[0].scene).toBe("dataset-calc-field");
  expect(
    state.opens[0].calcField.dataset.allFields.map((f) => f.name)
  ).toContain("计算字段");
  await expect(drawer.locator(".cm-content")).toHaveText("");
  await drawer
    .getByRole("button", { name: "应用到当前草稿", exact: true })
    .click();
  await expect(drawer.locator(".cm-content")).toHaveText(
    "[orders_id] - [items_id]"
  );
  await expect(drawer.getByPlaceholder("请输入字段名称")).toHaveValue(
    "保留我的名称"
  );
  await expect(
    drawer.getByRole("button", { name: "维度", exact: true })
  ).toHaveClass(/is-active/);
  expect(state.checks).toBe(1);
  await drawer.getByRole("button", { name: "确认", exact: true }).click();
  expect(await page.evaluate(() => window.saved)).toBeUndefined();
  await page.getByRole("button", { name: "保存", exact: true }).click();
  await expect
    .poll(() => page.evaluate(() => window.saved?.allFields.at(-1)?.originName))
    .toBe("[orders1] - [items1]");
});

for (const scenario of ["preview failed", "apply permission revoked"]) {
  test(
    scenario + " keeps the formula in the drawer untouched",
    async ({ page }) => {
      const denied = scenario === "apply permission revoked";
      await backend(page, {
        denyApply: denied,
        validation: denied ? "DETAIL_PASS" : "PREVIEW_FAILED",
      });
      await page.goto("/");
      await page
        .getByRole("button", { name: "新建计算字段", exact: true })
        .click();
      const drawer = page.locator(".calc-field-drawer");
      await drawer.getByRole("button", { name: "计算字段助手" }).click();
      await drawer.locator("textarea").fill("生成毛利");
      await drawer.getByRole("button", { name: "发送", exact: true }).click();
      const apply = drawer.getByRole("button", {
        name: "应用到当前草稿",
        exact: true,
      });
      if (denied) {
        await apply.click();
        await expect(apply).toHaveCount(0);
      } else {
        await expect(
          drawer.getByText("预览校验失败", { exact: true })
        ).toBeVisible();
        await expect(apply).toBeDisabled();
      }
      await expect(drawer.locator(".cm-content")).toHaveText("");
      expect(await page.evaluate(() => window.saved)).toBeUndefined();
    }
  );
}

test("an aggregate placeholder explains chart verification and allows explicit application", async ({
  page,
}) => {
  const expression = "SUM([orders_id])";
  const state = await backend(page, {
    expression,
    text: "按订单求和。",
    validation: "AGGREGATE_PLACEHOLDER",
  });
  await page.goto("/");
  await page.getByRole("button", { name: "新建计算字段", exact: true }).click();
  const drawer = page.locator(".calc-field-drawer");
  await drawer.getByRole("button", { name: "计算字段助手" }).click();
  await drawer.locator("textarea").fill("合计订单");
  await drawer.getByRole("button", { name: "发送", exact: true }).click();
  await expect(
    drawer.getByText("聚合结果需在图表中验证", { exact: true })
  ).toBeVisible();
  await expect(drawer.getByText("预览校验通过", { exact: true })).toHaveCount(0);
  await expect(drawer.locator(".cm-content")).toHaveText("");
  await drawer
    .getByRole("button", { name: "应用到当前草稿", exact: true })
    .click();
  await expect(drawer.locator(".cm-content")).toHaveText(expression);
  expect(state.checks).toBe(1);
  expect(await page.evaluate(() => window.saved)).toBeUndefined();
});

test("an unverified plugin formula can be applied to the draft and manually validated", async ({
  page,
}) => {
  const expression = "MONTH([orders_id])";
  const boundExpression = "MONTH([orders1])";
  const validation = "MANUAL_VALIDATION_REQUIRED";
  const label = "公式尚未校验。应用到草稿后，请点击「校验」。";
  const state = await backend(page, {
    expression,
    boundExpression,
    validation,
    events: [
      {
        type: "TOOL",
        sequence: 1,
        tool: {
          callId: "proposal",
          name: "propose_calc_field",
          status: "SUCCEEDED",
          parameters: { expression },
          outcome: validation,
        },
      },
    ],
  });
  await page.goto("/");
  await page.getByRole("button", { name: "新建计算字段", exact: true }).click();
  const drawer = page.locator(".calc-field-drawer");
  await drawer.getByRole("button", { name: "计算字段助手" }).click();
  await ask(drawer.getByRole("complementary"), "生成月份公式");
  await expect(drawer.locator(".suggestion-heading")).toContainText(label);
  await drawer.locator(".assistant-process > button").click();
  await expect(drawer.locator(".tool-step > summary")).toContainText(label);
  await expect(drawer.getByText("预览校验通过", { exact: true })).toHaveCount(
    0
  );
  await expect(drawer.locator(".cm-content")).toHaveText("");
  await drawer.getByRole("button", { name: "应用到当前草稿" }).click();
  await expect(drawer.locator(".cm-content")).toHaveText(expression);
  expect(state.checks).toBe(1);
  const manualPreviews = () =>
    page.evaluate(() =>
      (window.previewRequests ?? []).filter((request) => request.previewFieldId)
    );
  expect(await manualPreviews()).toHaveLength(0);
  await page.evaluate(() => {
    window.manualPreviewValidation = "DETAIL_PASS";
  });
  await drawer.getByRole("button", { name: "校验", exact: true }).click();
  await expect(page.getByText("字段表达式校验成功")).toBeVisible();
  const [preview] = await manualPreviews();
  expect(
    preview.allFields.find((f) => f.id === preview.previewFieldId).originName
  ).toBe(boundExpression);
  expect(await page.evaluate(() => window.saved)).toBeUndefined();
});

test("an unsaved SQL node supplies its output fields for a formula draft", async ({
  page,
}) => {
  const query = "SELECT id FROM orders";
  const expression = "[id] + 1";
  const state = await backend(page, {
    expression,
    validation: "MANUAL_VALIDATION_REQUIRED",
  });
  const sqlPreviews = [];
  page.on("request", (request) => {
    if (new URL(request.url()).pathname.endsWith("/previewSql"))
      sqlPreviews.push(request.postDataJSON());
  });
  await page.goto("/?create=1&draftSql=1");
  const dataTransfer = await page.evaluateHandle(() => new DataTransfer());
  await page
    .locator(".table-checkbox-list .list-item_primary")
    .filter({ hasText: /^自定义SQL$/ })
    .dispatchEvent("dragstart", { dataTransfer });
  await page
    .locator(".drag-mask_dataset")
    .dispatchEvent("drop", { dataTransfer });
  const sqlDrawer = page.locator(".sql-drawer-fullscreen");
  await sqlDrawer.locator(".add-sql-name input").fill("order_sql");
  await sqlDrawer.locator(".cm-content").fill(query);
  await page.evaluate(() => {
    window.fixturePhysicalTables = {
      order_sql: [
        {
          id: "",
          name: "id",
          originName: "id",
          type: "BIGINT",
          deType: 2,
          deExtractType: 2,
          extField: 0,
          groupType: "q",
          checked: true,
        },
      ],
    };
  });
  await sqlDrawer.getByRole("button", { name: "保存", exact: true }).click();
  await expect(page.getByText("保存成功", { exact: true })).toBeVisible();
  await expect(page.locator(".node-fields .ed-table__body tr")).toContainText(
    "id"
  );
  const activity = () =>
    page.evaluate(() => ({
      fields: window.fieldRequestDetails?.length ?? 0,
      previews: window.previewRequests?.length ?? 0,
    }));
  const beforeClose = await activity();
  await page.evaluate(() => {
    const [field] = window.fixturePhysicalTables.order_sql;
    window.fixturePhysicalTables.order_sql = [
      { ...field, description: "刷新后的订单字段" },
    ];
  });
  await sqlDrawer.locator(".save-or-cancel > .hover-icon").click();
  await expect(sqlDrawer).toBeHidden();
  await expect
    .poll(async () => (await activity()).fields)
    .toBe(beforeClose.fields + 1);
  await expect(page.locator(".node-fields .field-remark")).toHaveText(
    "刷新后的订单字段"
  );
  await page.getByRole("button", { name: "下一步，数据处理" }).click();
  await expect(page.locator(".sql-result .preview-data")).toContainText(
    "order_sql:id"
  );
  const baseline = await activity();

  await page.getByRole("button", { name: "新建计算字段", exact: true }).click();
  const drawer = page.locator(".calc-field-drawer");
  await drawer.getByRole("button", { name: "计算字段助手" }).click();
  await ask(drawer.getByRole("complementary"), "订单 id 加一");
  const { dataset: draft, sqlOutputEvidence } = state.opens[0].calcField;
  expect(draft.id).toBeNull();
  const [node] = draft.union;
  expect(node.currentDs.type).toBe("sql");
  expect(
    Buffer.from(JSON.parse(node.currentDs.info).sql, "base64").toString()
  ).toBe(query);
  expect(node.currentDsFields).toMatchObject([
    {
      originName: "id",
      datasetTableId: node.currentDs.id,
      datasourceId: node.currentDs.datasourceId,
    },
  ]);
  expect(node.sqlOutputEvidence).toBeUndefined();
  expect(sqlOutputEvidence).toEqual({
    [node.currentDs.id]: {
      columns: [{ name: "id", type: "BIGINT", extractedType: 2 }],
      token: "fixture-sql-output",
    },
  });
  await expect(drawer.locator(".suggestion-heading")).toContainText(
    "公式尚未校验。应用到草稿后，请点击「校验」。"
  );
  await drawer.getByRole("button", { name: "应用到当前草稿" }).click();
  await expect(drawer.locator(".cm-content")).toHaveText(expression);
  expect(state.checks).toBe(1);
  expect(await activity()).toEqual(baseline);
  expect(sqlPreviews).toHaveLength(0);

  await page.evaluate(() => {
    window.manualPreviewValidation = "DETAIL_PASS";
  });
  await drawer.getByRole("button", { name: "校验", exact: true }).click();
  await expect(page.getByText("字段表达式校验成功")).toBeVisible();
  expect(await activity()).toEqual({
    ...baseline,
    previews: baseline.previews + 1,
  });
  const preview = await page.evaluate(() => window.previewRequests.at(-1));
  expect(preview.sqlOutputEvidence).toBeUndefined();
  expect(preview.union[0].sqlOutputEvidence).toBeUndefined();
  expect(
    preview.allFields.find((field) => field.id === preview.previewFieldId)
      .originName
  ).toBe("[" + node.currentDsFields[0].id + "] + 1");
  expect(await page.evaluate(() => window.saved)).toBeUndefined();
});

test("manual aggregate validation reports the chart check for the current field", async ({
  page,
}) => {
  const state = await backend(page);
  await page.goto("/");
  await page.evaluate(() => {
    window.manualPreviewValidation = "AGGREGATE_PLACEHOLDER";
  });
  await page.getByRole("button", { name: "新建计算字段", exact: true }).click();
  const drawer = page.locator(".calc-field-drawer");
  await drawer.getByPlaceholder("请输入字段名称").fill("订单合计");
  await drawer.locator(".cm-content").fill("SUM([orders_id])");
  await drawer.getByRole("button", { name: "校验", exact: true }).click();
  await expect(
    page.getByText("聚合结果需在图表中验证", { exact: true })
  ).toBeVisible();
  expect(
    await page.evaluate(() => {
      const last = window.previewRequests.at(-1);
      return last.allFields.find((field) => field.id === last.previewFieldId)
        ?.originName;
    })
  ).toContain("SUM(");
  expect(state.opens).toHaveLength(0);
});

for (const [language, newField, label] of [
  [
    "zh-CN",
    "新建计算字段",
    "预览查询成功，未返回数据行。请在有数据时核对计算结果。",
  ],
  [
    "tw",
    "新計算欄位",
    "預覽查詢成功，未傳回資料列。請在有資料時核對計算結果。",
  ],
  [
    "en",
    "Create a new calculated field",
    "The preview query succeeded and returned no rows. Check the formula result when data is available.",
  ],
]) {
  test("empty preview can be applied in " + language, async ({ page }) => {
    const expression = "[orders_id] - [items_id]";
    const state = await backend(page, {
      expression,
      validation: "NO_PREVIEW_ROWS",
      events: [
        {
          type: "TOOL",
          sequence: 1,
          tool: {
            callId: "proposal",
            name: "propose_calc_field",
            status: "SUCCEEDED",
            parameters: { expression },
            outcome: "NO_PREVIEW_ROWS",
          },
        },
      ],
    });
    await page.goto("/?language=" + language);
    await page.getByRole("button", { name: newField, exact: true }).click();
    await page.getByTestId("dataset-sql-assistant-toggle").click();
    await page
      .getByTestId("dataset-sql-assistant-input")
      .fill("Generate a formula");
    await page.getByTestId("dataset-sql-assistant-send").click();
    const drawer = page.locator(".calc-field-drawer");
    await expect(drawer.locator(".suggestion-heading")).toContainText(label);
    await drawer.locator(".assistant-process > button").click();
    await expect(drawer.locator(".tool-step > summary")).toContainText(label);
    await expect(drawer.locator(".assistant-failure")).toHaveCount(0);
    await drawer.locator(".suggestion-actions button").first().click();
    await expect(drawer.locator(".cm-content")).toHaveText(expression);
    expect(state.checks).toBe(1);
    if (language === "zh-CN") {
      await page.evaluate(() => {
        window.manualPreviewValidation = "NO_PREVIEW_ROWS";
      });
      await drawer.getByRole("button", { name: "校验", exact: true }).click();
      await expect(page.locator(".ed-message")).toContainText(label);
      await drawer.getByTestId("dataset-sql-assistant-reference").click();
      await ask(drawer.getByRole("complementary"), "解释这个公式");
      expect(state.opens[1].sql).toBe(expression);
      expect(state.checks).toBe(2);
    }
  });
}

test("a failed draft recheck never directs the author to a missing suggestion", async ({
  page,
  context,
}) => {
  await backend(page);
  await page.route("**/executions/e1/events?*", (route) =>
    route.fulfill({
      json: {
        sessionId: "s1",
        executionId: "e1",
        diagnosticId: "e1",
        contextVersion: "v1",
        status: "FAILED",
        recovery: { stepKind: "TOOL" },
        cursor: 1,
        events: [{ sequence: 1, type: "FAILED", error: "invalid_formula" }],
      },
    })
  );
  const panel = await openAssistant(page, "计算字段助手");
  await page.locator(".calc-field-drawer .cm-content").fill("[orders_id] +");
  await ask(panel, "复核当前公式");
  const failure = panel.getByRole("alert");
  const action = "请核对建议及校验结果后重试。";
  await expect(failure).toContainText("请检查字段引用、函数和公式语法。");
  await expect(failure).not.toContainText(action);
  await context.grantPermissions(["clipboard-read", "clipboard-write"]);
  await failure.getByText("诊断详情", { exact: true }).click();
  await failure.getByRole("button", { name: "复制诊断信息" }).click();
  const diagnostic = () => page.evaluate(() => navigator.clipboard.readText());
  await expect.poll(diagnostic).toContain("执行编号（用于查询 AI 执行审计）：e1");
  expect(await diagnostic()).not.toContain(action);
});

test("legacy empty preview failure retains its original application status", async ({
  page,
}) => {
  await backend(page, {
    validation: "PREVIEW_FAILED",
    reason: "no_preview_rows",
  });
  const panel = await openAssistant(page, "计算字段助手");
  await ask(panel, "按行计算差额");
  await expect(panel.getByRole("alert")).toContainText(
    "预览没有返回数据行，无法验证明细公式。"
  );
  await expect(
    panel.getByRole("button", { name: "应用到当前草稿" })
  ).toBeDisabled();
});

test("failed formulas support authorized copy and follow-up while manual validation uses only the editor", async ({
  page,
  context,
}) => {
  const state = await backend(page, {
    validation: "INVALID",
    reason: "invalid_formula",
    text: "公式引用无效。\n\n> 请检查字段名称。\n\n```\n[orders_id] - [items_id]\n```",
  });
  await context.grantPermissions(["clipboard-read", "clipboard-write"]);
  await page.goto("/");
  await page.getByRole("button", { name: "新建计算字段", exact: true }).click();
  const drawer = page.locator(".calc-field-drawer");
  await drawer.getByRole("button", { name: "计算字段助手" }).click();
  await drawer.locator("textarea").fill("生成公式");
  await drawer.getByRole("button", { name: "发送", exact: true }).click();
  await expect(
    drawer.getByText("请检查字段引用、函数和公式语法。")
  ).toBeVisible();
  await expect(drawer.getByRole("alert")).toContainText(
    "请核对建议及校验结果后重试。"
  );
  await expect(drawer.locator("blockquote")).toHaveText("请检查字段名称。");
  await expect(
    drawer
      .getByRole("article")
      .getByText("[orders_id] - [items_id]", { exact: true })
  ).toHaveCount(1);
  await expect(
    drawer.getByRole("button", { name: "应用到当前草稿" })
  ).toBeDisabled();
  await drawer.getByRole("button", { name: "复制公式" }).click();
  await expect
    .poll(() => page.evaluate(() => navigator.clipboard.readText()))
    .toBe("[orders_id] - [items_id]");
  await drawer.locator("textarea").fill("请修改上一轮建议");
  await drawer.getByRole("button", { name: "发送", exact: true }).click();
  await expect.poll(() => state.opens.length).toBe(2);
  expect(state.opens[1].sql).toBe("[orders_id] - [items_id]");
  expect(state.checks).toBe(0);
  await expect(drawer.locator(".cm-content")).toHaveText("");
  await drawer.getByPlaceholder("请输入字段名称").fill("手改");
  await drawer.locator(".cm-content").fill("5 + 2");
  await drawer.getByRole("button", { name: "校验", exact: true }).click();
  await expect(page.getByText("字段表达式校验成功")).toBeVisible();
  expect(state.opens).toHaveLength(2);
  await expect(drawer.locator(".cm-content")).toHaveText("5 + 2");
});

test("a clarified duplicate and calculation parameter keep their exact IDs after save and reopen", async ({
  page,
}) => {
  const first = "9210000000000000001";
  const second = "9210000000000000002";
  const param = "params_9210000000000000003";
  const literal = "9210000000000000004";
  const stored = `[${first}] * [${param}] + [${literal}]`;
  const expression = `[金额 #${first} #${first}] * [比例] + [金额 #${first} #${literal}]`;
  // The model sees one authorized Amount. The local editor also contains its namesake.
  await backend(page, {
    expression: `[金额] * [比例] + [金额 #${first} #${literal}]`,
    boundExpression: stored,
    text: "逐行使用订单金额（元），无需换算。",
  });
  await page.goto("/?dependency=1");
  await page.getByRole("button", { name: "保存", exact: true }).click();
  await expect.poll(() => page.evaluate(() => !!window.saved)).toBe(true);
  await page.evaluate(
    ({ first, second, param, literal }) => {
      const data = window.saved;
      for (const field of data.allFields) {
        if (field.id === "orders1" || field.id === "items1") {
          field.id = field.id === "orders1" ? first : second;
          field.name = "金额";
        } else if (field.id === "orders2") {
          field.id = literal;
          field.name = "金额 #" + first;
        } else if (field.id === "calc") {
          field.originName = "[" + second + "]";
          field.params = [{ id: param, name: "比例", value: 2 }];
        }
      }
      const tree = [data.union[0], data.union[0].childrenDs[0]];
      for (const node of tree)
        Object.assign(
          node.currentDsFields[0],
          data.allFields.find(
            (f) => f.datasetTableId === node.currentDs.id && f.name === "金额"
          )
        );
      sessionStorage.setItem("savedDataset", JSON.stringify(data));
    },
    { first, second, param, literal }
  );
  const open = async () => {
    await page.reload();
    await page.getByRole("tab", { name: "批量管理" }).click();
    const row = page.getByRole("row", { name: /计算字段/ });
    await row.locator("td").last().getByRole("button").last().click();
    return page.locator(".calc-field-drawer");
  };
  const drawer = await open();
  await expect(drawer.locator(".cm-content")).toHaveText(`[金额 #${second}]`);
  await drawer.locator(".cm-content").fill("[金额] * [比例]");
  await drawer.getByRole("button", { name: "确认", exact: true }).click();
  await expect(
    page.getByText("存在同名引用，请从字段列表选择具体字段或参数。")
  ).toBeVisible();
  await expect(drawer).toBeVisible();
  await drawer.getByRole("button", { name: "计算字段助手" }).click();
  await drawer.locator("textarea").fill("选订单里的金额，按元乘以比例");
  await drawer.getByRole("button", { name: "发送", exact: true }).click();
  await drawer.getByRole("button", { name: "应用到当前草稿" }).click();
  await page
    .locator(".ed-message-box:visible")
    .getByRole("button", { name: "确定" })
    .click();
  await expect(drawer.locator(".cm-content")).toHaveText(expression);
  await drawer.getByRole("button", { name: "确认", exact: true }).click();
  await page.getByRole("button", { name: "保存", exact: true }).click();
  await expect
    .poll(() =>
      page.evaluate(
        () => window.saved?.allFields.find((f) => f.id === "calc")?.originName
      )
    )
    .toBe(stored);
  await open();
  await expect(drawer.locator(".cm-content")).toHaveText(expression);
});

test("cross mode sends the editor and canvas mode and applies the Calcite formula", async ({
  page,
}) => {
  const expression = "EXTRACT(MONTH FROM [orders_id])";
  const state = await backend(page, { expression });
  await page.goto("/?cross=1");
  await page.getByRole("button", { name: "新建计算字段", exact: true }).click();
  const drawer = page.locator(".calc-field-drawer");
  await drawer.getByRole("button", { name: "计算字段助手" }).click();
  await drawer.locator("textarea").fill("提取订单月份");
  await drawer.getByRole("button", { name: "发送", exact: true }).click();
  await drawer.getByRole("button", { name: "应用到当前草稿" }).click();
  await expect(drawer.locator(".cm-content")).toHaveText(expression);
  expect(state.opens[0].isCross).toBe(true);
  expect(state.opens[0].calcField.dataset.isCross).toBe(true);
});

test("the assistant can use a saved dataset whose source is absent from the authoring tree", async ({
  page,
}) => {
  const state = await backend(page);
  await page.goto("/?readOnlySource=1");
  await page.getByRole("button", { name: "数据表关联", exact: true }).click();
  await page.locator(".table-list .ds-list").click();
  await expect(
    page.getByRole("treeitem", { name: "Warehouse B" })
  ).toBeVisible();
  await expect(
    page.getByRole("treeitem", { name: "Fixture MySQL" })
  ).toHaveCount(0);
  await page.keyboard.press("Escape");
  await page.getByRole("button", { name: "下一步，数据处理" }).click();
  await page.getByRole("button", { name: "新建计算字段", exact: true }).click();
  const drawer = page.locator(".calc-field-drawer");
  await expect(
    drawer.getByRole("button", { name: "计算字段助手" })
  ).toBeVisible();
  await drawer.getByRole("button", { name: "计算字段助手" }).click();
  await ask(drawer.getByRole("complementary"), "生成订单公式");
  await expect(drawer.getByText("预览校验通过", { exact: true })).toBeVisible();
  expect(state.opens[0]).toMatchObject({
    resourceId: "source",
    calcField: { dataset: { id: "dataset", pid: "0" } },
  });
});

async function openNewDatasetAssistant(page, query = "") {
  await page.goto("/?create=1" + query);
  const source = page
    .locator(".table-list .list-item_primary")
    .filter({ hasText: /^orders$/ });
  const dataTransfer = await page.evaluateHandle(() => new DataTransfer());
  await source.dispatchEvent("dragstart", { dataTransfer });
  await page
    .locator(".drag-mask_dataset")
    .dispatchEvent("drop", { dataTransfer });
  await source.dispatchEvent("dragend", { dataTransfer });
  await page.getByRole("button", { name: "下一步，数据处理" }).click();
  await page.getByRole("button", { name: "新建计算字段", exact: true }).click();
  const drawer = page.locator(".calc-field-drawer");
  await drawer.getByRole("button", { name: "计算字段助手" }).click();
  return drawer.getByRole("complementary");
}

for (const [query, pid] of [["", "folder"], ["&pid=0", "0"], ["&pid=42", "42"]]) {
  test(`new dataset assistant submits the correct folder for ${query || "datasource entry"}`, async ({ page }) => {
    const state = await backend(page);
    const panel = await openNewDatasetAssistant(page, query);
    await ask(panel, "生成订单公式");
    await expect(panel.getByText("预览校验通过", { exact: true })).toBeVisible();
    expect(state.opens[0]).toMatchObject({
      resourceId: "source",
      calcField: { dataset: { id: null, pid } },
    });
    expect(await page.evaluate(() => window.saved)).toBeUndefined();
  });
}

test("no writable dataset folder keeps the question without starting AI", async ({ page }) => {
  const state = await backend(page);
  const panel = await openNewDatasetAssistant(page, "&noCreationFolder=1");
  await ask(panel, "生成订单公式");
  await expect(panel.getByText(/请联系管理员授予数据集目录的管理权限/)).toBeVisible();
  await expect(panel.getByRole("textbox")).toHaveValue("生成订单公式");
  expect(state.opens).toHaveLength(0);
});

test("a saved source with revoked read permission is denied when the user asks", async ({
  page,
}) => {
  const state = await backend(page, {
    openError: {
      status: 403,
      body: {
        category: "FORBIDDEN",
        messageKey: "i18n_ai_forbidden",
        msg: "无权使用此 AI 功能或配置。",
      },
    },
  });
  await page.goto("/?readOnlySource=1");
  await page.getByRole("button", { name: "新建计算字段", exact: true }).click();
  const drawer = page.locator(".calc-field-drawer");
  await drawer.getByRole("button", { name: "计算字段助手" }).click();
  expect(state.opens).toHaveLength(0);
  await ask(drawer.getByRole("complementary"), "生成订单公式");
  await expect(drawer.getByText("无权使用此 AI 功能或配置。")).toBeVisible();
  expect(state.opens).toHaveLength(1);
  await expect(drawer.locator(".cm-content")).toHaveText("");
});

for (const [subject, messageKey, message] of [
  [
    "join",
    "i18n_ai_calc_join_invalid",
    "助手无法核实表关联。请检查关联方式和两侧的关联字段后重试。",
  ],
  [
    "custom date format",
    "i18n_ai_calc_date_format_invalid",
    "助手不支持当前字段的日期格式，请检查日期格式后重试。",
  ],
]) {
  test(
    `a rejected ${subject} restores the question without reopening the conversation`,
    async ({ page }) => {
      await page.clock.install();
      const state = await backend(page, {
        openError: {
          status: 400,
          body: {
            category: "VALIDATION",
            messageKey,
            msg: message,
            retryable: false,
          },
        },
      });
      const panel = await openAssistant(page, "计算字段助手");
      await ask(panel, "生成订单差额公式");
      await expect(panel.getByRole("alert")).toContainText(message);
      await expect(panel.getByRole("textbox")).toHaveValue("生成订单差额公式");
      await page.clock.fastForward(3000);
      expect(state.opens).toHaveLength(1);
    }
  );
}

test("AI availability controls the calculated field entry for an otherwise supported dataset", async ({
  page,
}) => {
  const state = await backend(page, { available: false });
  await page.goto("/");
  const availability = page.waitForResponse((response) =>
    response.url().endsWith("/ai/availability")
  );
  await page.getByRole("button", { name: "新建计算字段", exact: true }).click();
  await availability;
  const drawer = page.locator(".calc-field-drawer");
  await expect(
    drawer.getByRole("button", { name: "计算字段助手" })
  ).toHaveCount(0);
  await expect(drawer.locator(".cm-content")).toBeVisible();
  expect(state.opens).toHaveLength(0);
});

for (const search of ["nonMysql", "cross=1&sqlNode"]) {
  test(
    search + " retains manual formula editing and preview",
    async ({ page }) => {
      const sql = search.includes("sqlNode");
      const message = sql
        ? "请重新取得自定义 SQL 节点的输出字段或先保存节点，再使用计算字段助手。"
        : "当前执行方言暂不支持计算字段自动校验。请在计算字段编辑器中手动校验。";
      const state = await backend(page, {
        openError: {
          status: 400,
          body: {
            category: "VALIDATION",
            messageKey: sql
              ? "i18n_ai_calc_sql_manual"
              : "i18n_ai_calc_dialect_manual",
            msg: message,
          },
        },
      });
      await page.goto("/?" + search);
      await page
        .getByRole("button", { name: "新建计算字段", exact: true })
        .click();
      const drawer = page.locator(".calc-field-drawer");
      const assistant = drawer.getByRole("button", { name: "计算字段助手" });
      await expect(assistant).toBeVisible();
      await assistant.click();
      await ask(drawer.getByRole("complementary"), "生成公式");
      await expect(drawer.getByRole("alert")).toContainText(message);
      await drawer.getByPlaceholder("请输入字段名称").fill("手动计算");
      await drawer.locator(".cm-content").fill("7 + 2");
      await drawer.getByRole("button", { name: "校验", exact: true }).click();
      await expect(page.getByText("字段表达式校验成功")).toBeVisible();
      expect(
        await page.evaluate(
          () => window.previewRequests.at(-1).allFields.at(-1).originName
        )
      ).toBe("7 + 2");
      expect(state.opens).toHaveLength(1);
    }
  );
}

for (const [name, feedback, missing] of [
  [
    "field clarification after correction",
    [{ outcome: "INVALID" }, { outcome: "CLARIFY_FIELD" }],
    true,
  ],
  [
    "legacy role clarification",
    [{ result: '{"status":"CLARIFY_ROLE"}' }],
    true,
  ],
  ["validated expression", [{ outcome: "DETAIL_PASS" }], false],
  ["empty preview", [{ outcome: "NO_PREVIEW_ROWS" }], false],
  ["legacy invalid expression", [{ result: '{"status":"INVALID"}' }], false],
]) {
  test(
    "formula availability after a model failure following " + name,
    async ({ page }) => {
      await backend(page);
      const events = feedback.map((verdict, index) => ({
        sequence: index + 1,
        type: "TOOL",
        tool: {
          callId: "validation-" + index,
          name: "propose_calc_field",
          status: "SUCCEEDED",
          parameters: { expression: "[orders_id]" },
          ...verdict,
        },
      }));
      events.push({
        sequence: events.length + 1,
        type: "FAILED",
        error: "timeout",
      });
      await page.route("**/executions/e1/events?*", (route) =>
        route.fulfill({
          json: {
            sessionId: "s1",
            executionId: "e1",
            contextVersion: "v1",
            status: "FAILED",
            recovery: { stepKind: "MODEL" },
            cursor: events.length,
            events,
          },
        })
      );
      const panel = await openAssistant(page, "计算字段助手");
      await ask(panel, "生成订单公式");
      const failure = panel.getByRole("alert");
      await expect(failure).toContainText("模型调用");
      if (missing) await expect(failure).toContainText("尚未生成公式");
      else await expect(failure).not.toContainText("尚未生成公式");
    }
  );
}
