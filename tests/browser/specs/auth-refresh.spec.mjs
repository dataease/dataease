import { test, expect } from "@playwright/test";
import { monitorSigning } from "../fixtures/refresh/signing.cjs";

const ok = (route, data = {}) => route.fulfill({ json: { code: 0, data } });
const renew = (route) =>
  ok(route, { token: "updated", exp: Date.now() + 120000 });
const denied = (route) =>
  route.fulfill({
    status: 401,
    headers: { "X-DE-Error-Reason": "UNAUTHENTICATED" },
    json: { code: 20001 },
  });
async function open(page, initialize = true, path = "/") {
  await page.goto(path);
  await page.evaluate(async (initialize) => {
    const { useUserStoreWithOut } = await import("/src/store/modules/user.ts");
    const { useCache } = await import("/src/hooks/web/useCache.ts");
    const { default: req } = await import("/src/config/axios/index.ts");
    const user = useUserStoreWithOut(),
      cache = useCache().wsCache;
    const login = (value = "original") => {
      user.setToken(value);
      user.setExp(Date.now() + 120000);
      user.setTime(Date.now());
    };
    if (initialize) login();
    window.auth = {
      user,
      cache,
      login,
      pending: 0,
      async send() {
        this.pending++;
        try {
          await req.post({ url: "/save", data: { count: 1 } });
          return true;
        } catch {
          return false;
        } finally {
          this.pending--;
        }
      },
    };
  }, initialize);
}
const expire = (page) =>
  page.evaluate(() => window.auth.user.setTime(Date.now() - 95000));
const send = (page) => page.evaluate(() => window.auth.send());
const state = (page) =>
  page.evaluate(() => ({
    pending: window.auth.pending,
    updated: window.auth.cache.get("user.token") === "updated",
    logged: !!window.auth.cache.get("user.token"),
    redirected: !!window.redirected,
  }));
test.beforeEach(async ({ context }) => {
  await context.route("**/fixture/save", (r) => ok(r));
  await context.route("**/fixture/login/refresh*", renew);
});
for (const enabled of [false, true])
  test(
    "HMAC " +
      (enabled ? "on" : "off") +
      ": two pages release their own queues once with the published credentials",
    async ({ page, context }) => {
      const tabs = [page, await context.newPage()];
      await open(page);
      await open(tabs[1], false);
      let count = 0,
        writes = 0;
      await context.route("**/fixture/login/refresh*", async (r) => {
        count++;
        await new Promise((resolve) => setTimeout(resolve, 200));
        await renew(r);
      });
      await context.route("**/fixture/save", (r) => {
        if (r.request().headers()["x-de-token"] === "updated") writes++;
        return ok(r);
      });
      const signing = await monitorSigning(context, enabled);
      await expire(page);
      const results = await Promise.all(
        tabs.map((t) =>
          t.evaluate(() =>
            Promise.all(Array.from({ length: 4 }, () => window.auth.send()))
          )
        )
      );
      expect(results.flat()).toEqual(Array(8).fill(true));
      expect([count, writes]).toEqual([1, 8]);
      signing.verify(9, 2);
      for (const tab of tabs)
        expect(await state(tab)).toEqual({
          pending: 0,
          updated: true,
          logged: true,
          redirected: false,
        });
    }
  );
for (const scenario of ["late 401", "legacy 80001", "401 before success"]) {
  test(
    scenario + " never clears the session or replays a save",
    async ({ page, context }) => {
      await open(page);
      const second = await context.newPage();
      await open(second, false);
      let save,
        refresh,
        writes = 0;
      await page.route("**/fixture/save", (r) => {
        writes++;
        save = r;
      });
      await second.route("**/fixture/login/refresh*", (r) => {
        refresh = r;
      });
      let settled = false;
      const old = send(page).finally(() => {
        settled = true;
      });
      await expect.poll(() => !!save).toBe(true);
      await expire(second);
      const next = send(second);
      await expect.poll(() => !!refresh).toBe(true);
      if (scenario === "401 before success") {
        await denied(save);
        await new Promise((resolve) => setTimeout(resolve, 100));
        expect(settled).toBe(false);
        await renew(refresh);
      } else {
        await renew(refresh);
        await next;
        if (scenario === "legacy 80001")
          await save.fulfill({ json: { code: 80001 } });
        else await denied(save);
      }
      expect(await next).toBe(true);
      expect(await old).toBe(false);
      expect(writes).toBe(1);
      expect(await state(page)).toMatchObject({
        updated: true,
        redirected: false,
        pending: 0,
      });
    }
  );
}
for (const scenario of [
  "logout",
  "same login",
  "proxy",
  "new login after failure",
]) {
  test("late refresh cannot cross " + scenario, async ({ page, context }) => {
    await open(page);
    const other = await context.newPage();
    await open(other, false);
    let refresh,
      writes = 0;
    await page.route("**/fixture/login/refresh*", (r) => {
      refresh = r;
    });
    await page.route("**/fixture/save", (r) => {
      writes++;
      return ok(r);
    });
    await expire(page);
    const pending = send(page);
    await expect.poll(() => !!refresh).toBe(true);
    await other.evaluate((s) => {
      const { user, login } = window.auth;
      if (s === "logout") user.clear();
      else if (s === "proxy")
        user.setProxyInfo({
          proxy: true,
          proxyOid: "2",
          proxySecret: "fixture",
        });
      else login();
    }, scenario);
    if (scenario === "new login after failure") await denied(refresh);
    else await renew(refresh);
    expect(await pending).toBe(false);
    expect(writes).toBe(0);
    expect(await state(page)).toEqual({
      updated: false,
      logged: scenario !== "logout",
      redirected: false,
      pending: 0,
    });
  });
}
test("current revocation rejects every queued request and redirects", async ({
  page,
}) => {
  await open(page);
  await page.route("**/fixture/login/refresh*", denied);
  await expire(page);
  expect(await Promise.all([send(page), send(page)])).toEqual([false, false]);
  expect(await state(page)).toMatchObject({
    logged: false,
    redirected: true,
    pending: 0,
  });
});
for (const outcome of ["401", "80001", "PC profile", "new login", "logout"]) {
  test("ordered two-page revocation: " + outcome, async ({ page, context }) => {
    const other = await context.newPage();
    const profile = outcome === "PC profile";
    const follow = outcome !== "new login" && outcome !== "logout";
    await open(page);
    await open(
      other,
      false,
      profile ? "/mobile.html#/pc/de-link/example" : "/"
    );
    await other.evaluate(() => {
      window.auth.user.$patch({ uid: "previous" });
    });
    const requests = [];
    await context.route("**/fixture/{save,user/info}", (route) => {
      requests.push(route);
    });
    const first = send(page);
    await expect.poll(() => requests.length).toBe(1);
    const late = profile
      ? other.evaluate(async () => {
          const { default: req } = await import("/src/config/axios/index.ts");
          return req.get({ url: "/user/info" }).then(
            () => true,
            () => false
          );
        })
      : send(other);
    await expect.poll(() => requests.length).toBe(2);
    const reject = (route) =>
      outcome === "80001"
        ? route.fulfill({ json: { code: 80001 } })
        : denied(route);
    if (outcome === "logout")
      await page.evaluate(() => window.auth.user.clear());
    await reject(requests[0]);
    expect(await first).toBe(false);
    expect(await state(page)).toMatchObject({
      logged: false,
      redirected: outcome !== "logout",
    });
    // The first tab's login page runs an additional cleanup after a gateway denial.
    if (outcome === "401") await page.evaluate(() => window.auth.user.clear());
    if (outcome === "new login") await page.evaluate(() => window.auth.login());
    const generation = () =>
      page.evaluate(() => window.auth.cache.get("user.sessionEpoch"));
    const cleared = await generation();
    await reject(requests[1]);
    expect(await late).toBe(false);
    expect(await state(other)).toMatchObject({
      logged: outcome === "new login",
      redirected: follow,
      pending: 0,
    });
    expect(await generation()).toBe(cleared);
    if (follow) {
      expect(
        await other.evaluate(() => ({
          redirects: window.redirects,
          uid: window.auth.user.getUid,
          reset: window.permissionReset,
          removed: window.removedRoute,
          gateway: Object.keys(sessionStorage).some((k) =>
            k.includes("DE-GATEWAY-FLAG")
          ),
        }))
      ).toEqual({
        redirects: ["/login?redirect=%2F401"],
        uid: null,
        reset: true,
        removed: "private",
        gateway: false,
      });
    }
    expect(requests).toHaveLength(2);
  });
}
for (const outcome of ["401", "delayed cleanup", "network"]) {
  test("shared refresh revocation: " + outcome, async ({ page, context }) => {
    const other = await context.newPage();
    await open(page);
    await open(other, false);
    await expire(page);
    const requests = [];
    let writes = 0;
    await context.route("**/fixture/login/refresh*", (route) => {
      requests.push(route);
    });
    await context.route("**/fixture/save", (route) => {
      writes++;
      return ok(route);
    });
    const first = send(page);
    await expect.poll(() => requests.length).toBe(1);
    await other.evaluate((delay) => {
      const read = Storage.prototype.getItem;
      const oldEpoch = localStorage.getItem("de_v3_user.sessionEpoch");
      const oldToken = localStorage.getItem("de_v3_user.token");
      window.phase = delay ? 0 : 2;
      window.observed = [0, 0];
      Storage.prototype.getItem = function (key) {
        const value = read.call(this, key);
        if (
          window.phase === 0 &&
          key === "de_v3_user.sessionEpoch" &&
          value !== oldEpoch
        ) {
          window.observed[0]++;
          return oldEpoch;
        }
        if (window.phase < 2 && key === "de_v3_user.token" && !value) {
          window.observed[window.phase]++;
          return oldToken;
        }
        if (
          key.startsWith("de_v3_refresh:") &&
          value &&
          JSON.parse(value).state === "sending"
        )
          window.sawSender = true;
        return value;
      };
    }, outcome === "delayed cleanup");
    const waiting = Promise.all([send(other), send(other)]);
    await other.waitForFunction(() => window.sawSender);
    if (outcome === "network") await requests[0].abort();
    else await denied(requests[0]);
    if (outcome === "delayed cleanup") {
      // First only the denial is visible, then the revoked generation, finally the removal.
      for (const phase of [0, 1]) {
        await other.waitForFunction((i) => window.observed[i] >= 3, phase, {
          timeout: 1500,
        });
        expect(await state(other)).toMatchObject({
          redirected: false,
          pending: 2,
        });
        await other.evaluate(() => {
          window.phase++;
        });
      }
    }
    expect(await Promise.all([first, waiting])).toEqual([
      false,
      [false, false],
    ]);
    expect(await other.evaluate(() => window.redirects?.length || 0)).toBe(
      outcome === "network" ? 0 : 1
    );
    for (const tab of [page, other])
      expect(await state(tab)).toMatchObject({
        logged: outcome === "network",
        redirected: outcome !== "network",
        pending: 0,
      });
    expect(requests).toHaveLength(1);
    expect(writes).toBe(0);
  });
}
test("a closed sender can be replaced once", async ({ page, context }) => {
  await open(page);
  const other = await context.newPage();
  await open(other, false);
  let first,
    count = 0;
  await context.route("**/fixture/login/refresh*", (r) => {
    if (++count === 1) {
      first = r;
      return;
    }
    return renew(r);
  });
  await expire(page);
  const pending = send(page).catch(() => false);
  await expect.poll(() => !!first).toBe(true);
  const waiter = send(other);
  await expect.poll(async () => (await state(other)).pending).toBe(1);
  await page.close();
  await pending;
  expect(await waiter).toBe(true);
  expect(count).toBe(2);
});

for (const result of [
  "slow success",
  "both rejected",
  "two successes",
  "unknown",
]) {
  test("duplicate senders: " + result, async ({ page, context }) => {
    const second = await context.newPage();
    await open(page);
    await open(second, false);
    const routes = [];
    await context.route("**/fixture/login/refresh*", (r) => {
      routes.push(r);
    });
    await expire(page);
    const a = send(page);
    await expect.poll(() => routes.length).toBe(1);
    // Simulate a lagging storage view only during the second election.
    await second.evaluate(() => {
      const hidden = new Set(
        Object.keys(localStorage).filter((k) => k.startsWith("de_v3_refresh:"))
      );
      const original = Storage.prototype.getItem;
      Storage.prototype.getItem = function (k) {
        return hidden.has(k) ? null : original.call(this, k);
      };
      window.restoreView = () => {
        Storage.prototype.getItem = original;
      };
    });
    const b = send(second);
    await expect.poll(() => routes.length).toBe(2);
    await second.evaluate(() => window.restoreView());
    if (result === "two successes") {
      await renew(routes[1]);
      expect(await b).toBe(true);
      await ok(routes[0], { token: "superseded", exp: Date.now() + 120000 });
    } else {
      await denied(routes[1]);
      await expect
        .poll(() =>
          second.evaluate(() =>
            Object.keys(localStorage).some(
              (k) =>
                k.startsWith("de_v3_refresh:") &&
                JSON.parse(localStorage[k]).state === "denied"
            )
          )
        )
        .toBe(true);
      expect((await state(second)).redirected).toBe(false);
      if (result === "slow success") await renew(routes[0]);
      if (result === "both rejected") await denied(routes[0]);
      if (result === "unknown") await routes[0].abort();
    }
    const success = result.includes("success");
    expect(await Promise.all([a, b])).toEqual([success, success]);
    for (const tab of [page, second])
      expect(await state(tab)).toMatchObject({
        pending: 0,
        logged: result !== "both rejected",
        updated: success,
      });
  });
}
for (const failure of ["registration", "partial write", "network"]) {
  test("storage and network handling: " + failure, async ({ page }) => {
    await open(page);
    await expire(page);
    let refreshes = 0;
    await page.route("**/fixture/login/refresh*", (r) => {
      refreshes++;
      return failure === "network" ? r.abort() : renew(r);
    });
    await page.evaluate((failure) => {
      const original = Storage.prototype.setItem;
      Storage.prototype.setItem = function (k, v) {
        if (
          (failure === "registration" && k.startsWith("de_v3_refresh:")) ||
          (failure === "partial write" && k === "de_v3_user.token")
        )
          throw new Error("unavailable");
        return original.call(this, k, v);
      };
    }, failure);
    const success = failure === "registration";
    expect(await send(page)).toBe(success);
    expect(refreshes).toBe(1);
    expect(await state(page)).toEqual({
      updated: success,
      pending: 0,
      logged: true,
      redirected: false,
    });
    expect(
      await page.evaluate(
        () =>
          window.auth.cache
            .get("user.refreshVersion")
            ?.startsWith("writing:") || false
      )
    ).toBe(false);
  });
}
test("a cancelled chart read cannot clear login during a partial write", async ({
  page,
}) => {
  await open(page);
  let sends = 0;
  await page.route("**/fixture/chart", (r) => {
    sends++;
    return ok(r);
  });
  const result = await page.evaluate(async () => {
    const { createQueryScope } = await import(
      "/src/config/axios/queryScope.ts"
    );
    const { default: request } = await import("/src/config/axios/index.ts");
    const scope = createQueryScope();
    const query = scope.createQuery("chart");
    window.auth.cache.set("user.refreshVersion", "writing:gone");
    const read = request.get({ url: "/chart", queryRequest: query.start() });
    setTimeout(() => query.invalidate(), 30);
    const code = await read.then(
      () => null,
      (e) => e.code
    );
    return [code, scope.pendingCount, !!window.auth.cache.get("user.token")];
  });
  expect(result).toEqual(["ERR_CANCELED", 0, true]);
  expect(sends).toBe(0);
});
test("a crashed partial write cannot block a new login or send a queued write", async ({
  page,
}) => {
  await open(page);
  let writes = 0;
  await page.route("**/fixture/save", (r) => {
    writes++;
    return ok(r);
  });
  const reload = page.waitForEvent("load");
  await page.evaluate(() => {
    window.auth.cache.set("user.refreshVersion", "writing:gone");
    void window.auth.send();
  });
  await reload;
  await open(page, false);
  expect((await state(page)).logged).toBe(false);
  expect(writes).toBe(0);
  await page.evaluate(() => window.auth.login());
  expect(await send(page)).toBe(true);
});
test("deployments refresh independently", async ({ page, context }) => {
  const second = await context.newPage();
  await open(page);
  await open(second, true, "/second/");
  let refreshes = 0;
  await context.route("**/fixture/login/refresh*", (r) => {
    refreshes++;
    return renew(r);
  });
  await expire(page);
  await expire(second);
  expect(await Promise.all([send(page), send(second)])).toEqual([true, true]);
  expect(refreshes).toBe(2);
});
for (const mode of [
  "unlicensed",
  "desktop",
  "desktop with cached login",
  "licensed after login",
  "license expires during refresh",
]) {
  test("license modes: " + mode, async ({ page, context }) => {
    const desktop = mode.startsWith("desktop");
    const expires = mode === "license expires during refresh";
    const tabs = [page, await context.newPage()];
    await open(page, false);
    await open(tabs[1], false);
    let refreshes = 0;
    const saves = [];
    await context.route("**/fixture/model", (route) => ok(route, desktop));
    await context.route("**/fixture/login/refresh*", async (route) => {
      refreshes++;
      if (expires) return ok(route, { token: "updated", exp: 0 });
      if (mode === "licensed after login")
        return ok(route, {
          token: "updated",
          exp: String(Date.now() + 120000),
        });
      return renew(route);
    });
    await context.route("**/fixture/save", (route) => {
      const token = route.request().headers()["x-de-token"];
      saves.push(
        !token
          ? "none"
          : token === "original"
          ? "initial"
          : token === "updated"
          ? "renewed"
          : "unexpected"
      );
      return ok(route);
    });
    await page.evaluate(async (mode) => {
      const { useAppStoreWithOut } = await import("/src/store/modules/app.ts");
      const app = useAppStoreWithOut();
      if (mode === "desktop with cached login") window.auth.login();
      await app.setAppModel();
      if (!mode.startsWith("desktop")) {
        window.auth.login();
        if (mode !== "license expires during refresh")
          window.auth.user.setExp(0);
      }
    }, mode);
    const batch = async (identity, count) => {
      await expire(page);
      const results = await Promise.all(tabs.map(send));
      expect({ refreshes, saves: saves.splice(0), results }).toEqual({
        refreshes: count,
        saves: [identity, identity],
        results: [true, true],
      });
      for (const tab of tabs)
        expect(await state(tab)).toMatchObject({
          pending: 0,
          redirected: false,
        });
    };
    if (expires) {
      await batch("renewed", 1);
      expect(await page.evaluate(() => window.auth.cache.get("user.exp"))).toBe(
        0
      );
      await batch("renewed", 1);
    } else {
      await batch(desktop ? "none" : "initial", 0);
      if (mode === "licensed after login") {
        await page.evaluate(() => window.auth.login("licensed"));
        await batch("renewed", 1);
        expect(
          await page.evaluate(() =>
            Number.isSafeInteger(window.auth.cache.get("user.exp"))
          )
        ).toBe(true);
      }
    }
  });
}
for (const exp of [
  undefined,
  null,
  "",
  " ",
  "0",
  false,
  true,
  [],
  [1],
  -1,
  1.5,
  "invalid",
  Number.MAX_SAFE_INTEGER + 1,
]) {
  test("invalid refresh expiry: " + JSON.stringify(exp), async ({ page }) => {
    await open(page);
    await expire(page);
    const before = await page.evaluate(() => window.auth.cache.get("user.exp"));
    let refreshes = 0,
      writes = 0;
    await page.route("**/fixture/login/refresh*", (route) => {
      refreshes++;
      return ok(route, { token: "updated", exp });
    });
    await page.route("**/fixture/save", (route) => {
      writes++;
      return ok(route);
    });
    expect(await send(page)).toBe(false);
    expect([refreshes, writes]).toEqual([1, 0]);
    expect(await state(page)).toEqual({
      pending: 0,
      logged: true,
      updated: false,
      redirected: false,
    });
    expect(await page.evaluate(() => window.auth.cache.get("user.exp"))).toBe(
      before
    );
  });
}
test("identity change during signing cancels the outgoing write", async ({
  page,
}) => {
  await open(page);
  let writes = 0;
  await page.route("**/fixture/save", (r) => {
    writes++;
    return ok(r);
  });
  await page.route("**/fixture/xpackModel", async (route) => {
    await page.evaluate(() => window.auth.login());
    await ok(route, false);
  });
  expect(await send(page)).toBe(false);
  expect(writes).toBe(0);
});
test("a conflicting completed credential is not rolled back on a late publish", async ({
  page,
}) => {
  await open(page);
  await expire(page);
  await page.evaluate(() => {
    const original = Storage.prototype.setItem;
    Storage.prototype.setItem = function (k, v) {
      if (k === "de_v3_user.refreshVersion" && v.includes("writing:")) {
        Storage.prototype.setItem = original;
        const { cache } = window.auth;
        cache.set("user.exp", Date.now() + 160000);
        cache.set("user.time", Date.now());
        cache.set("user.token", "other-result");
        cache.set("user.refreshVersion", "other");
      }
      return original.call(this, k, v);
    };
  });
  expect(await send(page)).toBe(false);
  expect(
    await page.evaluate(
      () => window.auth.cache.get("user.token") === "other-result"
    )
  ).toBe(true);
  expect(await state(page)).toMatchObject({ pending: 0, redirected: false });
});
