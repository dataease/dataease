const { test, expect } = require("@playwright/test");

// The isolated auth fixture runs the real Axios, refresh and AI delivery modules.
// Only the HTTP server and the STOMP transport are simulated.
const ok = (route, data) => route.fulfill({ json: { code: 0, data } });
const denied = (route, status = 401) => {
  const category = status === 401 ? "UNAUTHENTICATED" : "FORBIDDEN";
  return route.fulfill({
    status,
    headers: { "X-DE-Error-Reason": category },
    json: { code: status === 401 ? 20001 : 30001, category, msg: category },
  });
};

async function open(page, initialize = true) {
  await page.goto("/");
  await page.evaluate(async (initialize) => {
    const { useUserStoreWithOut } = await import("/src/store/modules/user.ts");
    const { useCache } = await import("/src/hooks/web/useCache.ts");
    const { default: request } = await import("/src/config/axios/index.ts");
    const api = await import("/src/api/aiConversation.ts");
    const delivery = await import("/src/api/aiConversationDelivery.ts");
    const { installConversationSocket } = await import(
      "/src/websocket/conversation.ts"
    );
    const user = useUserStoreWithOut();
    const { wsCache } = useCache();
    if (initialize) {
      user.setToken("fixture-before");
      user.setExp(Date.now() + 300000);
      user.setTime(Date.now());
      wsCache.set("user.uid", "1");
    }
    window.ai = {
      user,
      wsCache,
      request,
      api,
      delivery,
      installConversationSocket,
    };
  }, initialize);
}

async function renew(page, ...others) {
  await page.evaluate(() => window.ai.user.setTime(Date.now() - 95000));
  await Promise.all(
    [page, ...others].map((tab) =>
      tab.evaluate(async () => {
        await window.ai.request.get({ url: "/ai/availability" });
      })
    )
  );
}

test.beforeEach(async ({ context }) => {
  await context.route("**/ai/availability*", (route) =>
    ok(route, { available: true })
  );
  await context.route("**/login/refresh*", (route) =>
    ok(route, { token: "fixture-after", exp: Date.now() + 300000 })
  );
});

const { monitorSigning } = require("../fixtures/refresh/signing.cjs");
for (const enabled of [false, true])
  test(
    "HMAC " +
      (enabled ? "on" : "off") +
      ": two streams recover the original cursor after late authentication failures without resubmitting",
    async ({ page, context }) => {
      const tabs = [page, await context.newPage()];
      const pending = [];
      const reads = [];
      const submissions = [];
      const refreshes = [];
      context.on("request", (req) => {
        if (req.url().includes("/login/refresh")) refreshes.push(req.method());
      });
      await context.route("**/ai/conversations/**", async (route) => {
        const req = route.request();
        const url = new URL(req.url());
        const id = url.pathname.split("/conversations/")[1].split("/")[0];
        const executionId = "run-" + id;
        if (url.pathname.endsWith("/executions") && req.method() === "POST") {
          submissions.push(id);
          return ok(route, { executionId });
        }
        if (!url.pathname.endsWith("/" + executionId + "/events"))
          return route.abort();
        const renewed = req.headers()["x-de-token"] === "fixture-after";
        reads.push([id, url.searchParams.get("after"), renewed]);
        if (!renewed) {
          pending.push(route);
          return;
        }
        return ok(route, {
          sessionId: id,
          executionId,
          contextVersion: "1",
          status: "COMPLETED",
          cursor: 2,
          events: [{ sequence: 2, text: id + "-end" }],
        });
      });
      const signing = await monitorSigning(context, enabled);
      await open(tabs[0]);
      await open(tabs[1], false);
      const answers = tabs.map((tab, index) =>
        tab.evaluate(
          async (id) => {
            const { api, delivery, installConversationSocket } = window.ai;
            const session = {
              sessionId: id,
              contextVersion: "1",
              editorId: id,
            };
            const { executionId } = await api.startConversationExecution(
              id,
              "1",
              id,
              "submit-" + id
            );
            let cursor = 0;
            const parts = [];
            installConversationSocket(({ connected, needed }) => {
              const client = {
                connected: true,
                subscribe(_topic, receive) {
                  const emit = (event) =>
                    receive({
                      body: JSON.stringify({
                        ...session,
                        executionId,
                        ...event,
                      }),
                    });
                  queueMicrotask(() => {
                    emit({
                      status: "RUNNING",
                      cursor: 1,
                      events: [{ sequence: 1, text: id + "-start" }],
                    });
                    emit({ read: true });
                  });
                  return { unsubscribe() {} };
                },
              };
              return () => {
                if (!needed()) return false;
                queueMicrotask(() => connected(client, "1"));
                return true;
              };
            });
            try {
              const finished = await delivery.followConversation({
                session,
                executionId,
                cursor: () => cursor,
                signal: new AbortController().signal,
                readFirst: false,
                canSubscribe: () => true,
                recovering() {},
                terminalReadError: (error) =>
                  !!delivery.editorSessionFailure(error),
                update(batch) {
                  parts.push(...batch.events.map((event) => event.text));
                  cursor = batch.cursor;
                },
              });
              return { finished, parts, cursor };
            } catch (error) {
              return {
                failure: delivery.editorSessionFailure(error),
                parts,
                cursor,
              };
            }
          },
          index ? "calc" : "sql"
        )
      );
      await expect.poll(() => pending.length).toBe(2);
      await renew(...tabs);
      await Promise.all(pending.map((route) => denied(route)));
      expect(await Promise.all(answers)).toEqual(
        ["sql", "calc"].map((id) => ({
          finished: true,
          parts: [id + "-start", id + "-end"],
          cursor: 2,
        }))
      );
      expect(submissions.sort()).toEqual(["calc", "sql"]);
      expect(refreshes).toHaveLength(1);
      signing.verify(9, 2); // 2 submissions, 4 event reads, 2 availability reads, 1 refresh
      for (const id of submissions) {
        expect(reads.filter(([name]) => name === id)).toEqual([
          [id, "1", false],
          [id, "1", true],
        ]);
      }
    }
  );

for (const scenario of [
  "current 401",
  "403 after renewal",
  "403 with an unclassified 80001",
  "changed scope after renewal",
  "same user signs in again",
  "renewed credential rejected",
]) {
  test("event recovery stops on " + scenario, async ({ page }) => {
    await open(page);
    let reads = 0;
    let first;
    await page.route("**/executions/run/events?*", (route) => {
      if (++reads === 1) {
        first = route;
        return;
      }
      return denied(route);
    });
    const result = page.evaluate(async () => {
      const { delivery } = window.ai;
      try {
        await delivery.followConversation({
          session: { sessionId: "editor", editorId: "sql" },
          executionId: "run",
          cursor: () => 4,
          update() {},
          recovering() {},
          canSubscribe: () => false,
          readFirst: true,
          signal: new AbortController().signal,
          terminalReadError: () => true,
        });
        return "unexpected completion";
      } catch (error) {
        return delivery.editorSessionFailure(error);
      }
    });
    await expect.poll(() => reads).toBe(1);
    if (scenario === "same user signs in again") {
      await page.evaluate(() => {
        const { user } = window.ai;
        user.setToken("fixture-before");
        user.setExp(Date.now() + 300000);
        user.setTime(Date.now());
      });
    } else if (scenario !== "current 401") {
      await renew(page);
    }
    if (scenario === "403 with an unclassified 80001") {
      await first.fulfill({ status: 403, json: { code: 80001 } });
    } else if (scenario === "changed scope after renewal") {
      await first.fulfill({
        status: 401,
        headers: { "X-DE-Error-Reason": "UNAUTHENTICATED" },
        json: { code: 20001, messageKey: "i18n_ai_scope_changed" },
      });
    } else {
      await denied(first, scenario === "403 after renewal" ? 403 : 401);
    }
    expect(await result).toBe("denied");
    expect(reads).toBe(scenario === "renewed credential rejected" ? 2 : 1);
  });
}

test("late editor binding failure gets a new subscription instead of replaying the old challenge", async ({
  page,
}) => {
  await open(page);
  const bindings = [];
  let original;
  await page.route("**/ai/conversations/editor/subscriptions*", (route) => {
    bindings.push(route.request().postDataJSON().subscription);
    if (bindings.length === 1) {
      original = route;
      return;
    }
    return ok(route, {});
  });
  const result = page.evaluate(async () => {
    const { delivery, installConversationSocket } = window.ai;
    let number = 0;
    installConversationSocket(({ connected, needed }) => () => {
      if (!needed()) return false;
      const client = {
        connected: true,
        subscribe(_topic, receive) {
          const subscription = "sub-" + ++number;
          queueMicrotask(() =>
            receive({ body: JSON.stringify({ subscription }) })
          );
          return { unsubscribe() {} };
        },
      };
      queueMicrotask(() => connected(client, "1"));
      return true;
    });
    const editor = delivery.createEditorConnection();
    window.ai.editor = editor;
    await editor.connect();
    try {
      await editor.bind({ sessionId: "editor", editorId: "sql" });
      return editor.closed ? "closed" : "active";
    } catch (error) {
      return delivery.editorSessionFailure(error) || "error";
    }
  });
  await expect.poll(() => bindings.length).toBe(1);
  await renew(page);
  await denied(original);
  expect(await result).toBe("active");
  await expect
    .poll(() => page.evaluate(() => window.ai.editor.subscription))
    .toBe("sub-2");
  expect(bindings).toEqual(["sub-1", "sub-2"]);
  await page.evaluate(() => window.ai.editor.close());
});

test("cancelling a queued event read does not wait for or cancel the shared refresh", async ({
  page,
}) => {
  await open(page);
  let pending;
  let reads = 0;
  await page.route("**/login/refresh*", (route) => {
    pending = route;
  });
  await page.route("**/executions/run/events?*", (route) => {
    reads++;
    return ok(route, {});
  });
  const refresh = renew(page);
  await expect.poll(() => !!pending).toBe(true);
  try {
    await page.evaluate(async () => {
      const { api } = window.ai;
      const controller = new AbortController();
      window.ai.read = api
        .getConversationEvents("editor", "run", 1, controller.signal)
        .then(
          () => "sent",
          (error) => error?.code ?? error?.transportCode
        );
      window.ai.cancel = () => controller.abort();
      window.ai.read.then((result) => {
        window.ai.readResult = result;
      });
    });
    // Cancellation must settle the read before the shared refresh is released.
    await page.evaluate(() => window.ai.cancel());
    await expect
      .poll(() => page.evaluate(() => window.ai.readResult), { timeout: 1500 })
      .toBe("ERR_CANCELED");
  } finally {
    await ok(pending, { token: "fixture-after", exp: Date.now() + 300000 });
    await refresh;
  }
  expect(reads).toBe(0);
});

test("an old status 401 arriving while refresh is pending is rechecked without submitting work", async ({
  page,
}) => {
  await open(page);
  let status, refresh;
  const reads = [];
  await page.route("**/login/refresh*", (route) => {
    refresh = route;
  });
  await page.route("**/ai/conversations/**", (route) => {
    const req = route.request();
    const url = new URL(req.url());
    reads.push([
      req.method(),
      url.pathname.endsWith("/status"),
      url.searchParams.get("editorId"),
      req.headers()["x-de-token"] === "fixture-after",
    ]);
    if (reads.length === 1) {
      status = route;
      return;
    }
    return ok(route, {});
  });
  await page.evaluate(() => {
    const { delivery } = window.ai;
    const session = { sessionId: "editor", editorId: "sql" };
    // No STOMP transport: the editor checks the retained session after five seconds offline.
    const editor = delivery.createEditorConnection(undefined, undefined, () => [
      session,
    ]);
    window.ai.editor = editor;
    void editor.connect();
  });
  await expect.poll(() => !!status, { timeout: 8000 }).toBe(true);
  const renewal = renew(page);
  await expect.poll(() => !!refresh).toBe(true);
  await denied(status);
  await ok(refresh, { token: "fixture-after", exp: Date.now() + 300000 });
  await renewal;
  await expect.poll(() => reads.length).toBe(2);
  expect(reads).toEqual([
    ["GET", true, "sql", false],
    ["GET", true, "sql", true],
  ]);
  expect(await page.evaluate(() => window.ai.editor.closed)).toBe(false);
  await page.evaluate(() => window.ai.editor.close());
});

test("slow renewal outlives one read budget and the next poll resumes at the same cursor", async ({
  page,
}) => {
  await open(page);
  let refresh, old;
  const reads = [];
  await page.route("**/login/refresh*", (route) => {
    refresh = route;
  });
  await page.route("**/executions/run/events?*", (route) => {
    const req = route.request();
    reads.push([
      new URL(req.url()).searchParams.get("after"),
      req.headers()["x-de-token"] === "fixture-after",
    ]);
    if (reads.length === 1) {
      old = route;
      return;
    }
    return ok(route, {
      status: "COMPLETED",
      cursor: 5,
      events: [{ sequence: 5, text: "end" }],
    });
  });
  const result = page.evaluate(async () => {
    const { delivery } = window.ai;
    let last = 4;
    let attempts = 0;
    try {
      const finished = await delivery.followConversation({
        session: { sessionId: "editor", editorId: "sql" },
        executionId: "run",
        cursor: () => {
          window.ai.attempts = ++attempts;
          return last;
        },
        update(batch) {
          last = batch.cursor;
        },
        recovering() {},
        canSubscribe: () => false,
        readFirst: true,
        signal: new AbortController().signal,
        terminalReadError: (error) => !!delivery.editorSessionFailure(error),
      });
      return { finished, last };
    } catch (error) {
      return { failure: delivery.editorSessionFailure(error) };
    }
  });
  await expect.poll(() => !!old).toBe(true);
  const renewal = renew(page);
  await expect.poll(() => !!refresh).toBe(true);
  await denied(old);
  try {
    await expect
      .poll(() => page.evaluate(() => window.ai.attempts), {
        timeout: 5200,
        intervals: [100],
      })
      .toBe(2);
  } finally {
    await ok(refresh, { token: "fixture-after", exp: Date.now() + 300000 });
    await renewal;
  }
  expect(await result).toEqual({ finished: true, last: 5 });
  expect(reads).toEqual([
    ["4", false],
    ["4", true],
  ]);
});
