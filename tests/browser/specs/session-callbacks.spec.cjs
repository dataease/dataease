const { test, expect } = require("@playwright/test");

// Both pages have the same deployment prefix. Re-login deliberately gets the
// same synthetic credential, so only the session epoch can distinguish it.
async function setup(page, context, mode, provider = "cas") {
  const other = await context.newPage();
  const path =
    provider === "cas"
      ? mode === "mobile"
        ? "/casbi/mobile.html"
        : "/casbi/"
      : "/";
  for (const tab of [page, other]) {
    await tab.goto(path);
    await tab.waitForFunction(() => !!window.mount, null, { timeout: 5000 });
  }
  await page.evaluate((provider) => {
    window.login();
    if (provider !== "cas")
      history.replaceState(null, "", "/?code=fixture&state=" + provider);
  }, provider);
  let release;
  const response = new Promise((resolve) => (release = resolve));
  let sent = 0;
  const endpoint =
    mode === "proxy"
      ? "proxyClear"
      : {
          cas: "platformLogin/3",
          oauth2: "platformLogin/9",
          dingtalk: "dingtalk/token",
        }[provider];
  await page.route("**/" + endpoint, async (route) => {
    sent++;
    const success = await response;
    await route.fulfill({
      json: success
        ? {
            code: 0,
            data:
              success === "exchange"
                ? "fixture-ticket"
                : success === "mfa"
                ? { mfa: { enabled: true } }
                : { token: "callback", exp: Date.now() + 120000 },
          }
        : { code: 40001, msg: "fixture rejection" },
    });
  });
  return {
    async start(block = false) {
      await page.evaluate(
        ([mode, block]) => window.mount(mode, block),
        [mode, block]
      );
      if (mode === "proxy") await page.locator("button").click();
      if (block) await page.waitForFunction(() => !!window.release);
      else await expect.poll(() => sent).toBe(1);
    },
    async login() {
      return other.evaluate(() => {
        window.login();
        return window.state();
      });
    },
    release,
    async finish(success) {
      release(success);
      await page.waitForFunction(() => window.done);
    },
    sent: () => sent,
  };
}
const state = (page) => page.evaluate(() => window.state());

for (const mode of ["desktop", "mobile", "proxy"]) {
  test(
    mode + " signing cancellation preserves the replacement session",
    async ({ page, context }) => {
      const flow = await setup(page, context, mode);
      await flow.start(true);
      const fresh = await flow.login();
      await page.evaluate(() => window.release());
      await flow.finish(false);
      if (mode !== "proxy")
        await expect(page.locator(".platform-login-mask")).toHaveCSS(
          "display",
          "none"
        );
      expect(flow.sent()).toBe(0);
      expect(await page.evaluate(() => window.cancelled)).toBe(true);
      expect(await state(page)).toEqual(fresh);
    }
  );
  for (const success of [true, false]) {
    test(
      mode +
        " late " +
        (success ? "success" : "failure") +
        " leaves the new login intact",
      async ({ page, context }) => {
        const flow = await setup(page, context, mode);
        await flow.start();
        const fresh = await flow.login();
        await flow.finish(success);
        expect(await state(page)).toEqual(fresh);
      }
    );
  }
  test(
    mode + " current failure keeps the existing recovery behavior",
    async ({ page, context }) => {
      const flow = await setup(page, context, mode);
      await flow.start();
      await flow.finish(false);
      expect(await state(page)).toMatchObject({
        logged: mode === "proxy",
        proxy: mode === "proxy",
      });
      if (mode === "desktop")
        await expect
          .poll(async () => (await state(page)).events)
          .toEqual(["logout"]);
    }
  );
  if (mode !== "proxy")
    test(
      mode + " current login proceeds to the app",
      async ({ page, context }) => {
        const flow = await setup(page, context, mode);
        await flow.start();
        await flow.finish(true);
        expect(await state(page)).toMatchObject({
          logged: true,
          callback: true,
          events: ["home"],
        });
      }
    );
}
test("desktop deferred logout cannot clear a newer login", async ({
  page,
  context,
}) => {
  const flow = await setup(page, context, "desktop");
  await page.clock.install();
  await flow.start();
  await flow.finish(false);
  expect((await state(page)).logged).toBe(false);
  const fresh = await flow.login();
  await page.clock.fastForward(1800);
  expect(await state(page)).toEqual(fresh);
});

test("current proxy exit clears the proxy and reloads the original account", async ({
  page,
  context,
}) => {
  const flow = await setup(page, context, "proxy");
  await flow.start();
  const navigation = page.waitForEvent("load");
  flow.release(true);
  await navigation;
  await page.waitForFunction(() => !!window.state);
  expect(await state(page)).toMatchObject({
    logged: true,
    proxy: false,
    uid: "",
  });
});
for (const mode of ["desktop", "mobile"]) {
  for (const late of [false, true]) {
    test(
      mode +
        (late
          ? " ignores an obsolete MFA challenge"
          : " opens a current MFA challenge"),
      async ({ page, context }) => {
        const flow = await setup(page, context, mode);
        await flow.start();
        const before = late ? await flow.login() : await state(page);
        await flow.finish("mfa");
        expect(await state(page)).toEqual({
          ...before,
          events: late ? [] : ["mfa"],
        });
      }
    );
  }
}

for (const late of [false, true]) {
  test(
    "desktop temporary ticket " +
      (late ? "cannot replace a new login" : "continues to platform login"),
    async ({ page, context }) => {
      const flow = await setup(page, context, "desktop", "dingtalk");
      let logins = 0;
      await page.route("**/platformLogin/5", async (route) => {
        logins++;
        await route.fulfill({
          json: {
            code: 0,
            data: { token: "callback", exp: Date.now() + 120000 },
          },
        });
      });
      await flow.start();
      const fresh = late ? await flow.login() : null;
      await flow.finish("exchange");
      if (late) {
        expect(await state(page)).toEqual(fresh);
        expect(logins).toBe(0);
      } else {
        await expect
          .poll(async () => (await state(page)).events)
          .toEqual(["home"]);
        expect(logins).toBe(1);
        expect((await state(page)).callback).toBe(true);
      }
    }
  );
}

for (const mode of ["desktop", "mobile"]) {
  test(
    mode + " obsolete OAuth2 rejection does not navigate after login changes",
    async ({ page, context }) => {
      const flow = await setup(page, context, mode, "oauth2");
      await page.clock.install();
      await flow.start();
      await flow.finish(false);
      const fresh = await flow.login();
      await page.clock.fastForward(2200);
      await expect(page.locator(".platform-login-mask")).toHaveCSS(
        "display",
        "none"
      );
      expect(new URL(page.url()).searchParams.get("state")).toBe("oauth2");
      expect(await state(page)).toEqual(fresh);
    }
  );
}
