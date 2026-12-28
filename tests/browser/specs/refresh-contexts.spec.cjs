const { test, expect } = require("@playwright/test");
const { monitorSigning } = require("../fixtures/refresh/signing.cjs");

const ok = (route, data = true) => route.fulfill({ json: { code: 0, data } });
const reject = (route) =>
  route.fulfill({
    status: 401,
    headers: { "X-DE-Error-Reason": "UNAUTHENTICATED" },
    json: { code: 20001, category: "UNAUTHENTICATED" },
  });

async function init(target, mode) {
  await target.evaluate(async (mode) => {
    const { useEmbedded } = await import("/src/store/modules/embedded.ts");
    const { useCache } = await import("/src/hooks/web/useCache.ts");
    const cache = useCache().wsCache;
    if (mode === "div" || mode === "iframe") {
      const store = useEmbedded();
      store.setToken("fixture-embedded");
      if (mode === "div") store.setBaseUrl(location.origin);
    }
    const { default: request } = await import("/src/config/axios/index.ts");
    const { useUserStoreWithOut } = await import("/src/store/modules/user.ts");
    const user = useUserStoreWithOut();
    if (mode === "main") {
      user.setToken("fixture-original");
      user.setExp(Date.now() + 300000);
      user.setTime(Date.now());
    }
    window.subject = { request, cache, user };
  }, mode);
}
const call = (target, url) =>
  target.evaluate(async (url) => {
    try {
      return (await window.subject.request.get({ url })).code === 0;
    } catch {
      return false;
    }
  }, url);
const session = (target) =>
  target.evaluate(() => ({
    logged: !!window.subject.cache.get("user.token"),
    renewed: window.subject.cache.get("user.token") === "fixture-renewed",
    redirected: !!window.redirected,
  }));
const expire = (page) =>
  page.evaluate(() => window.subject.user.setTime(Date.now() - 95000));
const refresh = (route) =>
  ok(route, { token: "fixture-renewed", exp: Date.now() + 300000 });

async function embeddedTarget(page, mode, src = "/") {
  await page.goto("/");
  if (mode === "div") return page;
  await page.evaluate(
    (src) =>
      new Promise((resolve) => {
        const frame = document.createElement("iframe");
        frame.onload = () => resolve();
        frame.src = src;
        document.body.append(frame);
      }),
    src
  );
  return (await page.locator("iframe").elementHandle()).contentFrame();
}

function responseGate() {
  let release;
  const wait = new Promise((resolve) => {
    release = resolve;
  });
  return { wait, release };
}

const save = (page) =>
  page.evaluate(() =>
    window.subject.request.post({ url: "/save", data: { value: 1 } }).then(
      (r) => r.data,
      () => false
    )
  );

// Keep only the method, path and identity labels in test failures.
function describeRequest(req) {
  const h = req.headers();
  const identity = [];
  if (h["x-de-token"])
    identity.push(
      h["x-de-token"] === "fixture-original"
        ? "original"
        : h["x-de-token"] === "fixture-renewed"
        ? "renewed"
        : "unexpected"
    );
  if (h["x-de-link-token"])
    identity.push(
      h["x-de-link-token"] === "fixture-share" ? "share" : "unexpected"
    );
  if (h["x-embedded-token"])
    identity.push(
      h["x-embedded-token"] === "fixture-embedded" ? "embedded" : "unexpected"
    );
  if (h["x-de-admin-proxy"]) identity.push("proxy");
  return [req.method(), new URL(req.url()).pathname, ...identity];
}
const ordinaryRefresh = ["GET", "/fixture/login/refresh", "original"];

for (const mode of ["div", "iframe"]) {
  test(
    mode + " embedded 401 leaves a concurrent main login intact",
    async ({ page, context }) => {
      await page.goto("/");
      await init(page, "main");
      const panel = await embeddedTarget(await context.newPage(), mode);
      await init(panel, mode);
      const calls = [];
      const gate = responseGate();
      await context.route("**/fixture/**", async (route) => {
        const call = describeRequest(route.request());
        calls.push(call);
        if (call[1].endsWith("/login/refresh")) {
          await gate.wait;
          return refresh(route);
        }
        return call[1].endsWith("/denied") ? reject(route) : ok(route);
      });
      const signing = await monitorSigning(context, true);
      await expire(page);
      const main = call(page, "/main");
      try {
        await expect.poll(() => calls[0]).toEqual(ordinaryRefresh);
        expect(await call(panel, "/panel")).toBe(true);
      } finally {
        gate.release();
      }
      expect(await main).toBe(true);
      expect(await call(panel, "/denied")).toBe(false);
      expect(calls).toEqual([
        ordinaryRefresh,
        ["GET", "/fixture/panel", "embedded"],
        ["GET", "/fixture/main", "renewed"],
        ["GET", "/fixture/denied", "embedded"],
      ]);
      for (const target of [page, panel])
        expect(await session(target)).toEqual({
          logged: true,
          renewed: true,
          redirected: false,
        });
      signing.verify(4, 2);
    }
  );

  test(
    mode + " embedded-only requests never initiate ordinary refresh",
    async ({ page, context }) => {
      const target = await embeddedTarget(page, mode);
      await init(target, mode);
      const seen = [];
      await context.route("**/fixture/**", (route) => {
        const headers = route.request().headers();
        seen.push([!!headers["x-de-token"], !!headers["x-embedded-token"]]);
        return ok(route);
      });
      const signing = await monitorSigning(context, false);
      expect(await call(target, "/panel")).toBe(true);
      expect(seen).toEqual([[false, true]]);
      expect((await session(target)).logged).toBe(false);
      signing.verify(1, 1);
    }
  );
}

test("embedded DIV and its plugin skip an expired ordinary proxy session", async ({
  page,
  context,
}) => {
  await page.goto("/");
  await init(page, "main");
  await page.evaluate(() =>
    window.subject.user.setProxyInfo({
      proxy: true,
      proxyOid: "fixture-org",
      proxySecret: "fixture-proxy",
    })
  );
  await expire(page);
  const panel = await embeddedTarget(await context.newPage(), "div");
  await init(panel, "div");
  const seen = [];
  await context.route("**/fixture/**", (route) => {
    seen.push(describeRequest(route.request()));
    return ok(route);
  });
  const signing = await monitorSigning(context, true);
  expect(
    await panel.evaluate(async () => {
      const { pluginAxios } = await import(
        "/src/components/plugin/src/pluginAxios.ts"
      );
      return (await pluginAxios.get("/plugin", { baseURL: "./de2api" })).data
        .data;
    })
  ).toBe(true);
  expect(await call(panel, "/panel")).toBe(true);
  // A caller can also supply the embedded header without initializing the store.
  await page.evaluate(() =>
    window.subject.request
      .get({
        url: "/explicit",
        headers: { "X-EMBEDDED-TOKEN": "fixture-embedded" },
      })
      .then((response) => response.data)
  );
  expect(seen).toEqual(
    ["/fixture/plugin", "/fixture/panel", "/fixture/explicit"].map((path) => [
      "GET",
      path,
      "embedded",
    ])
  );
  expect(await session(page)).toEqual({
    logged: true,
    renewed: false,
    redirected: false,
  });
  signing.verify(3, 2);
});

for (const kind of ["embedded", "share"]) {
  test(
    "entering " +
      kind +
      " mode during ordinary refresh signing cancels only this sender",
    async ({ page, context }) => {
      await page.goto("/");
      await init(page, "main");
      const other = await context.newPage();
      await other.goto("/");
      await init(other, "ordinary");
      await expire(page);
      const sent = [];
      await context.route("**/fixture/login/refresh*", (route) => {
        sent.push(describeRequest(route.request()));
        return refresh(route);
      });
      await context.route("**/fixture/main", (route) => {
        sent.push(describeRequest(route.request()));
        return ok(route);
      });
      let switched = false;
      await page.route("**/fixture/xpackModel", async (route) => {
        await page.evaluate(async (kind) => {
          if (kind === "embedded") {
            const { useEmbedded } = await import(
              "/src/store/modules/embedded.ts"
            );
            useEmbedded().setToken("fixture-embedded");
          } else {
            const { useLinkStoreWithOut } = await import(
              "/src/store/modules/link.ts"
            );
            useLinkStoreWithOut().setLinkToken("fixture-share");
          }
        }, kind);
        switched = true;
        return ok(route, false);
      });
      expect(await call(page, "/main")).toBe(false);
      expect(switched).toBe(true);
      expect(sent).toEqual([]);
      expect(await session(page)).toEqual({
        logged: true,
        renewed: false,
        redirected: false,
      });
      expect(await call(other, "/main")).toBe(true);
      expect(sent).toEqual([
        ordinaryRefresh,
        ["GET", "/fixture/main", "renewed"],
      ]);
    }
  );
}

function proxyInfo(route, pwdValid = true, exp = false) {
  return route.fulfill({
    headers: pwdValid && !exp ? { "X-DE-LINK-TOKEN": "fixture-share" } : {},
    json: {
      code: 0,
      data: {
        resourceId: "example",
        ticketValidVO: { ticketValid: true },
        pwdValid,
        exp,
      },
    },
  });
}

const loadShare = (page) =>
  page.evaluate(async () => {
    const { shareProxy } = await import("/src/views/share/link/ShareProxy.ts");
    const { pwdValid, exp } = await shareProxy.loadProxy();
    return { pwdValid, exp };
  });
for (const mode of ["div", "iframe", "mobile PC", "preview"]) {
  const embedded = mode === "div" || mode === "iframe";
  for (const denied of mode === "preview"
    ? [false, 401, 80001]
    : embedded
    ? [false, 401]
    : [false]) {
    const label = embedded
      ? "embedded first " + (denied ? "401" : "success")
      : "sharing " + (denied || "success");
    test(
      mode + " " + label + " keeps the ordinary save independent after expiry",
      async ({ page, context }) => {
        await page.goto("/");
        await init(page, "main");
        const host = await context.newPage();
        const target = embedded ? await embeddedTarget(host, mode) : host;
        if (!embedded)
          await target.goto(
            mode === "mobile PC"
              ? "/mobile.html#/pc/de-link/example"
              : "/#/preview?dvId=example&linkToken=fixture-share"
          );
        await init(target, mode);
        const gate = responseGate();
        const seen = [];
        await context.route("**/fixture/**", async (route) => {
          const request = describeRequest(route.request());
          seen.push(request);
          const path = request[1];
          if (path.endsWith("/share/proxyInfo")) return proxyInfo(route);
          if (path.endsWith("/login/refresh")) return refresh(route);
          if (path.endsWith("/panel")) {
            await gate.wait;
            if (denied === 80001)
              return route.fulfill({ json: { code: 80001 } });
            if (denied) return reject(route);
          }
          return ok(route);
        });
        const signing = await monitorSigning(context, true);
        if (mode === "mobile PC") {
          // The mobile guard initializes the ordinary user before mounting the share.
          expect(await call(target, "/user/info")).toBe(true);
          await loadShare(target);
          expect(seen.splice(0)).toEqual([
            ["GET", "/fixture/user/info", "original"],
            ["POST", "/fixture/share/proxyInfo"],
            ["GET", "/fixture/share/visitorPermissions/example", "share"],
          ]);
        } else if (mode === "preview") {
          await target.evaluate(async () => {
            const { useLinkStoreWithOut } = await import(
              "/src/store/modules/link.ts"
            );
            useLinkStoreWithOut().setLinkToken(
              new URLSearchParams(location.hash.split("?")[1]).get("linkToken")
            );
          });
        }
        await expire(page);
        const pending = call(target, "/panel");
        try {
          await expect
            .poll(() => seen[0])
            .toEqual([
              "GET",
              "/fixture/panel",
              embedded ? "embedded" : "share",
            ]);
          expect((await session(page)).renewed).toBe(false);
          // Ordinary saves must finish before the other identity responds.
          expect(await save(page)).toBe(true);
        } finally {
          gate.release();
        }
        expect(await pending).toBe(!denied);
        expect(seen.slice(1)).toEqual([
          ordinaryRefresh,
          ["POST", "/fixture/save", "renewed"],
        ]);
        for (const view of [page, target])
          expect(await session(view)).toEqual({
            logged: true,
            renewed: true,
            redirected: false,
          });
        signing.verify(mode === "mobile PC" ? 6 : 3, 2);
      }
    );
  }
}

for (const failure of [0, 401, 80001]) {
  test(
    failure
      ? "share permission failure " + failure + " does not start a reload loop"
      : "anonymous link without a cached login obtains only the share credential",
    async ({ page, context }) => {
      const pc = failure === 80001;
      await page.goto(
        pc ? "/mobile.html#/pc/de-link/example" : "/#/de-link/example"
      );
      await init(page, failure ? "main" : "share");
      const seen = [];
      let navigations = 0;
      page.on("request", (req) => {
        if (req.isNavigationRequest()) navigations++;
      });
      await context.route("**/fixture/share/**", (route) => {
        const req = route.request();
        seen.push(describeRequest(req));
        if (req.url().endsWith("/proxyInfo")) return proxyInfo(route);
        if (failure === 401) return reject(route);
        if (failure) return route.fulfill({ json: { code: failure } });
        return ok(route, 1);
      });
      const signing = await monitorSigning(context, false);
      const result = await page.evaluate(async () => {
        const { shareProxy } = await import(
          "/src/views/share/link/ShareProxy.ts"
        );
        return shareProxy.loadProxy().then(
          (info) => info.pwdValid && !info.exp,
          () => false
        );
      });
      expect(result).toBe(!failure);
      expect(seen).toEqual([
        ["POST", "/fixture/share/proxyInfo"],
        ["GET", "/fixture/share/visitorPermissions/example", "share"],
      ]);
      expect(await session(page)).toEqual({
        logged: !!failure,
        renewed: false,
        redirected: false,
      });
      expect(navigations).toBe(0);
      signing.verify(2, 1);
    }
  );
}

for (const [password, legacy, pc = false] of [
  [false, false],
  [true, false],
  [true, true],
  [false, false, true],
  [true, true, true],
]) {
  test(
    (pc ? "mobile PC" : password ? "password" : "anonymous") +
      " sharing isolates login during renewal and revalidates an expired link " +
      (legacy ? "80001" : "401"),
    async ({ page, context }) => {
      await page.goto("/");
      await init(page, "main");
      const share = await context.newPage();
      const path = pc
        ? "/mobile.html#/pc/de-link/example"
        : "/#/de-link/example";
      await share.goto(path);
      await init(share, "share");
      let expired = false,
        refreshes = 0,
        permissions = 0,
        validations = 0;
      const seen = [];
      await context.route("**/fixture/**", async (route) => {
        const req = route.request();
        const path = new URL(req.url()).pathname;
        if (path.endsWith("/sysParameter/requestTimeOut"))
          return route.fallback();
        if (path.endsWith("/login/refresh")) {
          refreshes++;
          return refresh(route);
        }
        if (path.endsWith("/main")) return ok(route);
        const h = req.headers();
        seen.push({
          path,
          user: !!h["x-de-token"],
          link: h["x-de-link-token"] === "fixture-share",
        });
        if (path.endsWith("/share/proxyInfo")) {
          const valid =
            !password || req.postDataJSON().ciphertext === "synthetic-receipt";
          return proxyInfo(route, valid, expired);
        }
        if (path.endsWith("/share/validate")) {
          validations++;
          return ok(
            route,
            req.postDataJSON().ciphertext === "synthetic-receipt"
          );
        }
        if (path.includes("/visitorPermissions/")) {
          permissions++;
          return ok(route, 1);
        }
        if (expired && legacy) return route.fulfill({ json: { code: 80001 } });
        return expired ? reject(route) : ok(route);
      });
      const signing = await monitorSigning(context, true);
      await expire(page);
      if (password) {
        expect(await loadShare(share)).toEqual({ pwdValid: false, exp: false });
        expect(permissions).toBe(0);
        // Simulate the password dialog's encrypted receipt; no password is used.
        await share.evaluate(async () => {
          const { request, cache } = window.subject;
          const ciphertext = "synthetic-receipt";
          const res = await request.post({
            url: "/share/validate",
            data: { ciphertext },
          });
          if (res.data) cache.set("link-v2-example", ciphertext);
        });
        await share.reload();
        await init(share, "share");
      }
      expect(await loadShare(share)).toEqual({ pwdValid: true, exp: false });
      expect(validations).toBe(password ? 1 : 0);
      expect(permissions).toBe(1);
      expect(refreshes).toBe(0);
      expect(
        await Promise.all([call(page, "/main"), call(share, "/chart")])
      ).toEqual([true, true]);
      expired = true;
      const reload = share.waitForEvent("load", { timeout: 5000 });
      await share.evaluate(() => {
        void window.subject.request
          .get({ url: "/chart" })
          .catch(() => undefined);
      });
      await reload;
      expect(new URL(share.url()).hash).toBe(new URL(path, page.url()).hash);
      await init(share, "share");
      expect(await loadShare(share)).toEqual({ pwdValid: true, exp: true });
      expect(permissions).toBe(1);
      expect(seen.every((c) => !c.user)).toBe(true);
      expect(
        seen.filter((c) => c.path.endsWith("/chart")).map((c) => c.link)
      ).toEqual([true, true]);
      expect(refreshes).toBe(1);
      signing.verify(password ? 9 : 7, password ? 4 : 3);
      expect(await session(page)).toEqual({
        logged: true,
        renewed: true,
        redirected: false,
      });
    }
  );
}

for (const failure of ["initialization", "refresh", "business"]) {
  test(
    "HMAC " + failure + " failure does not clear login or replay a write",
    async ({ page, context }) => {
      await page.goto("/");
      await init(page, "main");
      await expire(page);
      let writes = 0,
        refreshes = 0;
      const rejected = (route) =>
        route.fulfill({ status: 401, json: { code: "HMAC_AUTH_FAILED" } });
      await context.route("**/fixture/login/refresh*", (route) => {
        refreshes++;
        return failure === "refresh" ? rejected(route) : refresh(route);
      });
      await context.route("**/fixture/save", (route) => {
        writes++;
        return rejected(route);
      });
      const signing = await monitorSigning(context, true);
      if (failure === "initialization") {
        await context.route("**/perSetting/hmac/exchange", (route) =>
          route.fulfill({ status: 503, json: {} })
        );
      }
      expect(await save(page)).toBe(false);
      expect(refreshes).toBe(failure === "initialization" ? 0 : 1);
      expect(writes).toBe(failure === "business" ? 1 : 0);
      if (failure !== "initialization") signing.verify(refreshes + writes, 1);
      expect(await session(page)).toEqual({
        logged: true,
        renewed: failure === "business",
        redirected: false,
      });
    }
  );
}

test("cross-site iframe keeps its embedded identity separate from the host login", async ({
  page,
  context,
  baseURL,
}) => {
  await page.goto("/");
  await init(page, "main");
  const origin = new URL(baseURL);
  origin.hostname = "localhost";
  // Use the same loopback server under two different sites.
  const frame = await embeddedTarget(
    await context.newPage(),
    "iframe",
    origin.href
  );
  await init(frame, "iframe");
  const seen = [];
  await context.route("**/fixture/panel", (route) => {
    const headers = route.request().headers();
    seen.push([!!headers["x-de-token"], !!headers["x-embedded-token"]]);
    return reject(route);
  });
  await context.route("**/fixture/main", (route) => ok(route));
  await context.route("**/fixture/login/refresh*", refresh);
  const signing = await monitorSigning(context, true);
  await expire(page);
  expect(
    await Promise.all([call(page, "/main"), call(frame, "/panel")])
  ).toEqual([true, false]);
  expect(seen).toEqual([[false, true]]);
  expect(await session(frame)).toEqual({
    logged: false,
    renewed: false,
    redirected: false,
  });
  expect(await session(page)).toEqual({
    logged: true,
    renewed: true,
    redirected: false,
  });
  signing.verify(3, 2);
});

test("@known-embedded embedded legacy 80001 leaves the ordinary login intact", async ({
  page,
  context,
}) => {
  await page.goto("/");
  await init(page, "main");
  const host = await context.newPage();
  await host.goto("/");
  await init(host, "div");
  let embeddedHeader = false;
  await context.route("**/fixture/panel", (r) => {
    embeddedHeader = !!r.request().headers()["x-embedded-token"];
    return r.fulfill({ json: { code: 80001 } });
  });
  expect(await call(host, "/panel")).toBe(false);
  expect(embeddedHeader).toBe(true);
  const main = await session(page);
  const panel = await session(host);
  // Keep setup, transport errors and missing context outside the expected failure.
  test.fail(
    process.env.STRICT_EMBEDDED !== "1",
    "Unclassified 80001 also clears the ordinary login on a6a65fe5b5"
  );
  expect({ logged: main.logged, redirected: panel.redirected }).toEqual({
    logged: true,
    redirected: false,
  });
});

for (const categorized of [false, true]) {
  test(
    "ordinary 80001 " +
      (categorized ? "quota preserves login" : "session failure clears login"),
    async ({ page, context }) => {
      await page.goto("/");
      await init(page, "main");
      await context.route("**/fixture/data", (route) =>
        route.fulfill({
          json: {
            code: 80001,
            ...(categorized ? { category: "CONFLICT" } : {}),
          },
        })
      );
      expect(await call(page, "/data")).toBe(false);
      expect(await session(page)).toEqual({
        logged: categorized,
        renewed: false,
        redirected: !categorized,
      });
    }
  );
}

test("DIV profile loading cannot invalidate an ordinary refresh or its queued save", async ({
  page,
  context,
}) => {
  await page.goto("/");
  await init(page, "main");
  const panel = await embeddedTarget(await context.newPage(), "div");
  await init(panel, "div");
  const gate = responseGate();
  let refreshes = 0;
  const writes = [];
  const profiles = [];
  await context.route("**/fixture/user/info", (route) => {
    const h = route.request().headers();
    const id = h["x-embedded-token"] ? "panel" : "main";
    profiles.push([id, !!h["x-de-token"]]);
    return ok(route, {
      id,
      oid: id + "-org",
      name: id + "-name",
      language: id === "panel" ? "en" : "zh-CN",
    });
  });
  await context.route("**/fixture/login/refresh*", async (route) => {
    refreshes++;
    await gate.wait;
    return refresh(route);
  });
  await context.route("**/fixture/save", (route) => {
    writes.push(route.request().headers()["x-de-token"] === "fixture-renewed");
    return ok(route);
  });
  const signing = await monitorSigning(context, true);
  await page.evaluate(() => window.subject.user.setUser());
  await expire(page);
  const saving = save(page);
  let profile;
  try {
    await expect.poll(() => refreshes).toBe(1);
    profile = await panel.evaluate(async () => {
      window.DataEaseBi = {};
      const { user, cache } = window.subject;
      await user.setUser();
      return {
        local: [user.uid, user.oid, user.name, user.language],
        ordinary: !!user.token,
        shared: ["uid", "oid", "name", "language"].map((key) =>
          cache.get("user." + key)
        ),
      };
    });
  } finally {
    gate.release();
  }
  const saved = await saving;
  expect(profiles).toEqual([
    ["main", true],
    ["panel", false],
  ]);
  expect({ ...profile, saved, writes }).toEqual({
    local: ["panel", "panel-org", "panel-name", "en"],
    ordinary: false,
    shared: ["main", "main-org", "main-name", "zh-CN"],
    saved: true,
    writes: [true],
  });
  expect(refreshes).toBe(1);
  expect(await session(page)).toEqual({
    logged: true,
    renewed: true,
    redirected: false,
  });
  signing.verify(4, 2);
});

test("a late DIV profile cannot replace the next embedded identity or import the host proxy", async ({
  page,
  context,
}) => {
  await page.goto("/");
  await init(page, "main");
  await page.evaluate(() => {
    const { user } = window.subject;
    user.setUid("main");
    user.setOid("main-org");
    user.setProxyInfo({
      proxy: true,
      proxyOid: "main-proxy",
      proxySecret: "fixture-proxy",
    });
  });
  const panel = await embeddedTarget(await context.newPage(), "div");
  await init(panel, "div");
  const gate = responseGate();
  const seen = [];
  await context.route("**/fixture/user/info", async (route) => {
    const headers = route.request().headers();
    const id =
      headers["x-embedded-token"] === "fixture-embedded" ? "first" : "second";
    seen.push([id, !!headers["x-de-admin-proxy"], !!headers["x-de-token"]]);
    if (id === "first") await gate.wait;
    return ok(route, { id, oid: id + "-org", name: id, language: "zh-CN" });
  });
  const signing = await monitorSigning(context, true);
  const previous = panel.evaluate(() => window.subject.user.setUser());
  try {
    await expect.poll(() => seen.length).toBe(1);
    await panel.evaluate(async () => {
      const { useEmbedded } = await import("/src/store/modules/embedded.ts");
      useEmbedded().setToken("fixture-second");
      await window.subject.user.setUser();
    });
  } finally {
    gate.release();
  }
  await previous;
  expect(seen).toEqual([
    ["first", false, false],
    ["second", false, false],
  ]);
  expect(
    await panel.evaluate(() => {
      const { user, cache } = window.subject;
      return {
        local: [user.uid, user.oid],
        proxy: !!user.proxyInfo?.proxy,
        ordinary: !!user.token,
        shared: [
          cache.get("user.uid"),
          cache.get("user.oid"),
          cache.get("user.proxyInfo")?.proxy,
        ],
      };
    })
  ).toEqual({
    local: ["second", "second-org"],
    proxy: false,
    ordinary: false,
    shared: ["main", "main-org", true],
  });
  signing.verify(2, 1);
});

test("a delayed DIV language pack cannot change the new embedded profile", async ({
  page,
  context,
}) => {
  await page.goto("/");
  await init(page, "div");
  await context.route("**/fixture/user/info", (route) => {
    const first =
      route.request().headers()["x-embedded-token"] === "fixture-embedded";
    return ok(route, {
      id: first ? "first" : "second",
      language: first ? "en" : "zh-CN",
    });
  });
  const signing = await monitorSigning(context, true);
  const result = await page.evaluate(async () => {
    const { useEmbedded } = await import("/src/store/modules/embedded.ts");
    const { user, cache } = window.subject;
    let release;
    let started;
    const waiting = new Promise((resolve) => {
      started = resolve;
    });
    window.delayLocale = (lang) => {
      if (lang === "en")
        return new Promise((resolve) => {
          release = resolve;
          started();
        });
    };
    const previous = user.setUser();
    await waiting;
    useEmbedded().setToken("fixture-second");
    await user.setUser();
    release();
    await previous;
    return [
      user.uid,
      user.language,
      document.documentElement.lang,
      !!cache.get("user.language"),
    ];
  });
  expect(result).toEqual(["second", "zh-CN", "zh-CN", false]);
  signing.verify(2, 1);
});

test("an obsolete ordinary profile rejects initialization after a new login", async ({
  page,
  context,
}) => {
  await page.goto("/");
  await init(page, "main");
  const other = await context.newPage();
  await other.goto("/");
  const gate = responseGate();
  let pending = false;
  await page.route("**/fixture/user/info", async (route) => {
    pending = true;
    await gate.wait;
    return ok(route, { id: "old", oid: "old-org", language: "zh-CN" });
  });
  const loading = page.evaluate(() =>
    window.subject.user.setUser().then(
      () => true,
      () => false
    )
  );
  try {
    await expect.poll(() => pending).toBe(true);
    await init(other, "main");
    await other.evaluate(() => {
      window.subject.user.setUid("fresh");
      window.subject.user.setOid("fresh-org");
    });
  } finally {
    gate.release();
  }
  expect(await loading).toBe(false);
  expect(
    await page.evaluate(() =>
      ["uid", "oid"].map((key) => window.subject.cache.get("user." + key))
    )
  ).toEqual(["fresh", "fresh-org"]);
});

test("only the ordinary entry resets a legacy proxy session", async ({
  page,
  context,
}) => {
  await page.goto("/");
  await init(page, "main");
  await page.evaluate(() =>
    window.subject.user.setProxyInfo({
      proxy: true,
      proxyOid: "main-proxy",
      proxySecret: "A".repeat(172),
    })
  );
  const panel = await embeddedTarget(await context.newPage(), "div");
  await init(panel, "div");
  await panel.evaluate(() => window.subject.user.resetLegacyProxySession());
  expect((await session(page)).logged).toBe(true);
  expect(
    await page.evaluate(() => window.subject.cache.get("user.proxyInfo")?.proxy)
  ).toBe(true);
  await page.evaluate(() => window.subject.user.resetLegacyProxySession());
  expect((await session(page)).logged).toBe(false);
  expect(
    await page.evaluate(() => !!window.subject.cache.get("user.proxyInfo"))
  ).toBe(false);
});
