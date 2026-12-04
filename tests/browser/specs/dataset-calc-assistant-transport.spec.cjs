const { test, expect } = require("@playwright/test");
const { expectConversationRoute } = require("../fixtures/dataset-editor/conversations.cjs");

test.skip(
  !process.env.DATASET_ASSISTANT_BACKEND,
  "requires the isolated conversation-socket runner"
);

const control = (page, name) =>
  page.getByTestId("dataset-sql-assistant-" + name);
const platformSocket = /\/websocket\/.*\/websocket/;
const conversationSocket = (url) =>
  platformSocket.test(url.pathname) && url.searchParams.has("de_ai_route");

async function openEditor(page, editor) {
  if (editor.startsWith("SQL")) {
    await page.getByRole("button", { name: "数据表关联", exact: true }).click();
    const row = page.locator(".node-items .node-item").filter({
      has: page.getByRole("button", { name: "items", exact: true }),
    });
    await row.locator(".hover-icon").click();
    await page
      .locator(".menu-more_popper:visible")
      .getByRole("menuitem", { name: "编辑SQL", exact: true })
      .click();
  } else {
    await page
      .getByRole("button", { name: "新建计算字段", exact: true })
      .click();
  }
  await control(page, "toggle").click();
}
async function start(page, editor, question, intercept) {
  const frames = [],
    operations = [],
    socketUrls = [];
  page.on("websocket", (socket) => {
    if (!conversationSocket(new URL(socket.url()))) return;
    socketUrls.push(socket.url());
    socket.on("framereceived", (frame) => frames.push(String(frame.payload)));
  });
  if (intercept)
    await page.routeWebSocket(conversationSocket, (socket) => {
      socketUrls.push(socket.url());
      const upstream = socket.connectToServer();
      upstream.onMessage((message) =>
        intercept(socket, upstream, message, frames)
      );
    });
  page.on("request", (req) => {
    if (req.url().includes("/fixture-api/ai/conversations"))
      operations.push(req);
  });
  await page.route("**/fixture-api/ai/availability", (route) =>
    route.fulfill({ json: { available: true } })
  );
  await page.goto("/?sqlNode=1");
  await openEditor(page, editor);
  await control(page, "input").fill(question);
  await control(page, "send").click();
  return { panel: control(page, "panel"), frames, operations, socketUrls };
}
function expectSharedRoute(operations, socketUrls) {
  expect(socketUrls.length).toBeGreaterThan(0);
  const route = new URL(socketUrls[0]).searchParams.get("de_ai_route");
  expectConversationRoute(route);
  for (const url of [...socketUrls, ...operations.map(request => request.url())])
    expect(new URL(url).searchParams.get("de_ai_route")).toBe(route);
}
const requests = (operations, method, suffix) =>
  operations.filter(
    (r) => r.method() === method && new URL(r.url()).pathname.endsWith(suffix)
  );
const bindings = (operations, scope) =>
  requests(operations, "POST", "/subscriptions").filter((request) => {
    const execution = new URL(request.url()).pathname.includes("/executions/");
    return scope === "execution" ? execution : !execution;
  });
async function endConversation(page) {
  const closed = page.waitForResponse(
    (r) =>
      r.request().method() === "DELETE" &&
      r.url().includes("/ai/conversations/")
  );
  await page.getByRole("button", { name: "新对话", exact: true }).click();
  expect((await closed).ok()).toBe(true);
}

test("export and report notifications reconnect while the conversation upstream is unavailable", async ({ page }) => {
  let aiAvailable = false;
  let aiConnections = 0;
  let disconnectAi;
  const denied = [];
  const notifications = [];
  await page.route((url) => url.searchParams.has("de_ai_route"), (route) => {
    if (aiAvailable) return route.continue();
    denied.push(new URL(route.request().url()).pathname);
    return route.fulfill({ status: 503, body: "Conversation upstream unavailable" });
  });
  await page.routeWebSocket(platformSocket, (socket) => {
    const upstream = socket.connectToServer();
    const disconnect = () => {
      socket.close();
      upstream.close();
    };
    if (conversationSocket(new URL(socket.url()))) {
      aiConnections++;
      disconnectAi = disconnect;
      return;
    }
    const subscriptions = new Map();
    socket.onMessage((message) => {
      upstream.send(message);
      for (const frame of JSON.parse(String(message))) {
        if (!frame.startsWith("SUBSCRIBE\n")) continue;
        const dest = /^destination:(.+)$/m.exec(frame)[1];
        subscriptions.set(dest, /^id:(.+)$/m.exec(frame)[1]);
      }
    });
    notifications.push({
      subscriptions,
      disconnect,
      deliver(topic, body) {
        const dest = "/user/1/" + topic;
        const id = subscriptions.get(dest);
        expect(id).toBeTruthy();
        const frame = `MESSAGE\ndestination:${dest}\nsubscription:${id}\nmessage-id:${body}\n\n${body}\0`;
        socket.send("a" + JSON.stringify([frame]));
      },
    });
  });
  await page.route("**/fixture-api/ai/availability", (route) =>
    route.fulfill({ json: { available: true } })
  );
  await page.goto("/?sqlNode=1");
  await page.evaluate(async () => {
    const { useEmitt } = await import("/bridge.ts");
    window.receivedNotices = [];
    for (const name of ["task-export-topic-call", "report-notice-call"]) {
      useEmitt().emitter.on(name, (body) => window.receivedNotices.push([name, body]));
    }
  });
  await expect.poll(() => notifications[0]?.subscriptions.size).toBe(2);
  notifications[0].deliver("task-export-topic", "export-ready");
  const received = () => page.evaluate(() => window.receivedNotices);
  await expect.poll(received).toEqual([["task-export-topic-call", "export-ready"]]);
  expect(denied).toEqual([]);
  expect(aiConnections).toBe(0);

  aiAvailable = true;
  await openEditor(page, "SQL");
  await control(page, "input").fill("解释这个表达式");
  await control(page, "send").click();
  await expect(control(page, "panel")).toContainText("星河", { timeout: 8000 });
  expect(aiConnections).toBe(1);
  aiAvailable = false;
  disconnectAi();
  notifications[0].disconnect();
  await expect.poll(() => denied.length).toBeGreaterThan(0);
  await expect.poll(() => notifications[1]?.subscriptions.size, { timeout: 10000 }).toBe(2);
  notifications[1].deliver("report-notice", "report-ready");
  await expect.poll(received).toEqual([
    ["task-export-topic-call", "export-ready"],
    ["report-notice-call", "report-ready"],
  ]);
  aiAvailable = true;
  await endConversation(page);
});

for (const editor of ["SQL", "计算字段", "SQL gap"]) {
  test(
    editor +
      " editor receives the original stream and repairs only a missing batch",
    async ({ page }) => {
      let held;
      const intercept =
        editor === "SQL gap" &&
        ((socket, _upstream, message, frames) => {
          const frame = String(message);
          frames.push(frame);
          if (!held && frame.includes("星河") && frame.includes("RUNNING")) {
            held = message;
            return;
          }
          socket.send(message);
          if (held && frame.includes("COMPLETED")) {
            socket.send(held);
            socket.send(message);
          }
        });
      const { panel, frames, operations, socketUrls } = await start(
        page,
        editor,
        "解释这个表达式",
        intercept
      );
      await expect(panel).toContainText("星河", { timeout: 8000 });
      await expect(panel).not.toContainText("继续");
      await expect(panel).toContainText("星河继续", { timeout: 17000 });
      await expect(panel).not.toContainText("星河星河");
      expect(requests(operations, "POST", "/executions")).toHaveLength(1);
      expect(bindings(operations, "editor")).toHaveLength(1);
      expect(bindings(operations, "execution")).toHaveLength(1);
      expect(requests(operations, "GET", "/events")).toHaveLength(
        editor === "SQL gap" ? 1 : 0
      );
      expect(
        frames.filter(
          (f) =>
            f.includes("MESSAGE") && (f.includes("星河") || f.includes("继续"))
        ).length
      ).toBeGreaterThanOrEqual(2);
      await endConversation(page);
      expectSharedRoute(operations, socketUrls);
    }
  );
}

for (const scenario of ["reconnect", "completed offline", "grace expired"]) {
  test(
    scenario +
      " retains the original editor answer and only reads its execution",
    async ({ page }) => {
      test.setTimeout(65000);
      let dropped = false,
        recovered = false;
      await page.route("**/executions/*/events?*", (route) =>
        recovered ? route.continue() : route.abort("internetdisconnected")
      );
      const expired = scenario === "grace expired";
      const { panel, operations, socketUrls } = await start(
        page,
        scenario === "reconnect" ? "计算字段" : "SQL",
        expired ? "hold beyond grace" : "解释这个表达式",
        (socket, upstream, message) => {
          socket.send(message);
          if (!dropped && String(message).includes("星河")) {
            dropped = true;
            setTimeout(() => {
              socket.close();
              upstream.close();
            }, 150);
          }
        }
      );
      await expect(panel).toContainText("连接中断，正在恢复");
      await expect(panel).toContainText("星河");
      if (scenario === "completed offline") {
        await control(page, "toggle").click();
        await page.waitForTimeout(10500);
        await control(page, "toggle").click();
      }
      if (expired) {
        await expect(control(page, "resume")).toBeVisible({ timeout: 36000 });
        // Unavailable transport cannot confirm an interruption or authorize a new attempt.
        await expect(
          panel.getByRole("button", { name: "重新回答", exact: true })
        ).toHaveCount(0);
      }
      recovered = true;
      if (expired) {
        // Allow automatic recovery to observe the original terminal state.
        const retry = panel.getByRole("button", {
          name: "重新回答",
          exact: true,
        });
        await expect(panel).toContainText("本次回答因断线中断，已保留收到的部分。", {
          timeout: 12000,
        });
        await expect(retry).toBeVisible();
        await expect(panel).toContainText("星河");
        expect(requests(operations, "POST", "/retry")).toHaveLength(0);
        await retry.click();
        await expect
          .poll(() => requests(operations, "POST", "/retry").length)
          .toBe(1);
        await expect(panel.locator("article > div").last()).toContainText(
          "星河"
        );
        await control(page, "stop").click();
      } else {
        await expect(panel).toContainText("星河继续", { timeout: 17000 });
        await expect(panel).not.toContainText("星河星河");
        if (scenario === "reconnect") {
          expect(bindings(operations, "editor").length).toBeGreaterThanOrEqual(2);
          expect(bindings(operations, "execution").length).toBeGreaterThanOrEqual(2);
        }
      }
      expect(requests(operations, "POST", "/executions")).toHaveLength(1);
      expect(requests(operations, "GET", "/events").length).toBeGreaterThan(0);
      await endConversation(page);
      expectSharedRoute(operations, socketUrls);
    }
  );
}

for (const action of ["stop", "new conversation", "close drawer"]) {
  test(
    action +
      " isolates late original frames and retains only authorized content",
    async ({ page }) => {
      let replay;
      const { panel, operations } = await start(
        page,
        action === "close drawer" ? "计算字段" : "SQL",
        "断线停止",
        (socket, upstream, message) => {
          if (String(message).includes("途中")) {
            replay = () => socket.send(message);
            return;
          }
          socket.send(message);
        }
      );
      await expect(panel).toContainText("星河");
      await expect.poll(() => !!replay).toBe(true);
      if (action === "stop") {
        await control(page, "stop").click();
        await expect(panel).toContainText("星河途中");
        await expect(panel).toContainText("未完成");
        expect(requests(operations, "GET", "/events")).toHaveLength(1);
        await endConversation(page);
      } else {
        if (action === "close drawer") {
          const closed = page.waitForResponse(
            (r) =>
              r.request().method() === "DELETE" &&
              r.url().includes("/ai/conversations/")
          );
          await page
            .getByRole("button", { name: "取消", exact: true })
            .last()
            .click();
          expect((await closed).ok()).toBe(true);
          await openEditor(page, "计算字段");
        } else await endConversation(page);
        replay();
        await expect(panel.getByRole("article")).toHaveCount(0);
        await expect(panel).not.toContainText("途中");
      }
      expect(requests(operations, "POST", "/executions")).toHaveLength(1);
    }
  );
}

for (const editor of ["SQL", "计算字段"]) {
  test(
    editor +
      " keeps the editor binding across turns and releases it on close or reset",
    async ({ page }) => {
      test.setTimeout(90000);
      const sockets = [],
        operations = [];
      page.on("websocket", (socket) => {
        if (conversationSocket(new URL(socket.url()))) sockets.push(socket);
      });
      page.on("request", (request) => {
        if (request.url().includes("/fixture-api/ai/conversations"))
          operations.push(request);
      });
      await page.route("**/fixture-api/ai/availability", (route) =>
        route.fulfill({ json: { available: true } })
      );
      await page.goto("/?sqlNode=1");
      const panel = control(page, "panel");
      const input = control(page, "input");
      const draft = page.locator(
        editor === "SQL"
          ? ".sql-drawer-fullscreen:visible .cm-content"
          : ".calc-field-drawer .cm-content"
      );
      const opens = () =>
        requests(operations, "POST", "/conversations").map((r) =>
          r.postDataJSON()
        );
      const starts = () => requests(operations, "POST", "/executions");
      async function ask(question) {
        const count = starts().length;
        await input.fill(question);
        await control(page, "send").click();
        await expect.poll(() => starts().length).toBe(count + 1);
        await expect(panel.getByRole("article").last()).toContainText("星河", {
          timeout: 10000,
        });
        expect(starts()).toHaveLength(count + 1);
      }
      async function reopen() {
        if (editor === "SQL") {
          await page
            .locator(".node-items .node-item")
            .filter({
              has: page.getByRole("button", { name: "items", exact: true }),
            })
            .locator(".hover-icon")
            .click();
          await page
            .getByRole("menuitem", { name: "编辑SQL", exact: true })
            .click();
        } else {
          await page
            .getByRole("button", { name: "新建计算字段", exact: true })
            .click();
        }
        await control(page, "toggle").click();
        await expect(panel.getByRole("article")).toHaveCount(0);
      }
      async function closeDrawer() {
        const socket = sockets.at(-1);
        const closed = page.waitForResponse(
          (r) =>
            r.request().method() === "DELETE" &&
            r.url().includes("/ai/conversations/")
        );
        if (editor === "SQL") {
          await page
            .locator(
              ".sql-drawer-fullscreen:visible .save-or-cancel > .hover-icon"
            )
            .click();
          const dialog = page.locator(".ed-message-box:visible");
          await dialog.getByRole("button", { name: /^(OK|确定)$/ }).click();
        } else {
          await page
            .getByRole("button", { name: "取消", exact: true })
            .last()
            .click();
        }
        expect((await closed).ok()).toBe(true);
        await expect.poll(() => socket.isClosed()).toBe(true);
        await expect(draft).toBeHidden();
      }

      await openEditor(page, editor);
      expect(sockets).toHaveLength(0);
      await ask("先解释这一段");
      await control(page, "stop").click();
      await expect(control(page, "stop")).toBeHidden();
      await expect(panel).toContainText("星河");
      expect(sockets[0].isClosed()).toBe(false);
      await ask("接着解释");
      expect(opens()[1].previousSessionId).toBe(
        new URL(starts()[0].url()).pathname.split("/").at(-2)
      );
      const completed = sockets[0].waitForEvent("framereceived", {
        predicate: (frame) => String(frame.payload).includes("COMPLETED"),
        timeout: 17000,
      });
      await control(page, "toggle").click();
      await expect(panel).toBeHidden();
      await completed;
      await control(page, "toggle").click();
      await expect(panel.getByRole("article").last()).toContainText(
        "星河继续",
        { timeout: 17000 }
      );
      expect(sockets).toHaveLength(1);
      expect(sockets[0].isClosed()).toBe(false);
      await closeDrawer();
      await reopen();
      await ask("生成中关闭");
      expect(opens()[2].previousSessionId).toBeFalsy();
      await closeDrawer();
      await reopen();
      await ask("新对话前");
      await control(page, "stop").click();
      await expect(control(page, "stop")).toBeHidden();
      const value = editor === "SQL" ? "select 7" : "7";
      await draft.fill(value);
      await input.fill("尚未发送");
      await endConversation(page);
      await expect.poll(() => sockets[2].isClosed()).toBe(true);
      await expect(input).toHaveValue("");
      await expect(draft).toHaveText(value);
      await expect(panel.getByRole("article")).toHaveCount(0);
      await ask("新对话后");
      expect(opens()[4].previousSessionId).toBeFalsy();
      expect(sockets).toHaveLength(4);
      await endConversation(page);
      await expect.poll(() => sockets[3].isClosed()).toBe(true);
    }
  );
}

for (const editor of ["SQL", "计算字段"]) {
  test(
    editor +
      " distinguishes unsent input, uncertain admission and HTTP recovery",
    async ({ page }) => {
      test.setTimeout(60000);
      const keys = [],
        reads = [];
      let offline = true,
        acknowledge = false,
        disconnect;
      await page.routeWebSocket(conversationSocket, (socket) => {
        if (offline) return socket.close();
        const upstream = socket.connectToServer();
        disconnect = () => {
          offline = true;
          socket.close();
          upstream.close();
        };
      });
      await page.route("**/fixture-api/ai/availability", (route) =>
        route.fulfill({ json: { available: true } })
      );
      await page.route(/\/executions(?:\?|$)/, async (route) => {
        keys.push(route.request().postDataJSON().submissionKey);
        if (keys.length === 1) {
          // Let the real server accept the question, then lose only its acknowledgement.
          expect((await route.fetch()).ok()).toBe(true);
          return route.abort("connectionreset");
        }
        if (!acknowledge) return route.abort("internetdisconnected");
        await route.continue();
      });
      page.on("request", (request) => {
        const url = new URL(request.url());
        if (url.pathname.endsWith("/events"))
          reads.push(url.searchParams.get("after"));
      });
      await page.goto("/?sqlNode=1");
      await openEditor(page, editor);
      const input = control(page, "input"),
        send = control(page, "send"),
        panel = control(page, "panel");
      await input.fill("解释当前草稿");
      await send.click();
      await expect(panel).toContainText(
        "暂时无法连接助手，消息尚未发送。连接恢复后可发送。",
        { timeout: 15000 }
      );
      await expect(input).toHaveValue("解释当前草稿");
      offline = false;
      await expect(send).toBeEnabled({ timeout: 15000 });
      expect(keys).toHaveLength(0);
      await send.click();
      await expect(panel).toContainText(
        "这条消息的发送结果尚未确认。连接恢复后将核对。"
      );
      acknowledge = true;
      await expect(panel).toContainText("星河", { timeout: 9000 });
      disconnect();
      await expect(panel).toContainText(
        "连接已中断，正在尝试恢复原对话。暂时无法发送新消息。"
      );
      await input.fill("只保存在本页");
      await expect(panel).toContainText("星河继续", { timeout: 17000 });
      await expect(send).toBeDisabled();
      expect(reads.some((after) => Number(after) > 0)).toBe(true);
      offline = false;
      await expect(send).toBeEnabled({ timeout: 15000 });
      await expect(input).toHaveValue("只保存在本页");
      await expect(panel.getByRole("article")).toHaveCount(1);
      expect(keys.length).toBeGreaterThan(1);
      expect(keys[0]).toBeTruthy();
      expect(new Set(keys).size).toBe(1);
      await endConversation(page);
    }
  );
}
