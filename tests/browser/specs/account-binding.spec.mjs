import { test, expect } from "@playwright/test";
import { generateKeyPairSync } from "node:crypto";

const publicKey = generateKeyPairSync("rsa", { modulusLength: 2048 })
  .publicKey.export({ type: "spki", format: "der" })
  .toString("base64");

const names = {
  1: "LDAP",
  2: "OIDC",
  3: "CAS",
  4: "飞书",
  5: "钉钉",
  6: "企业微信",
  7: "国际飞书",
  9: "OAuth2",
  10: "SAML2",
};
const keys = {
  1: "ldap",
  2: "oidc",
  3: "cas",
  4: "lark",
  5: "dingtalk",
  6: "wecom",
  7: "larksuite",
  9: "oauth2",
  10: "saml2",
};
async function fixture(page, options = {}) {
  const calls = [];
  let bindings = options.bindings || [];
  let current = null;
  let staged = false;
  await page.route("**/*", async (route) => {
    const req = route.request(),
      url = new URL(req.url()),
      path = url.pathname;
    if (["/dekey", "/casbi/dekey", "/oidcbi/dekey"].includes(path))
      return route.fulfill({ json: { code: 0, data: publicKey } });
    if (
      ![
        "/platform/",
        "/setting/",
        "/login/",
        "/user/",
        "/wecom/",
        "/dingtalk/",
        "/lark/",
        "/larksuite/",
        "/sysParameter/",
      ].some((prefix) => path.startsWith(prefix))
    )
      return route.continue();
    const data = req.postDataJSON() || {};
    calls.push({ path, data, headers: req.headers() });
    let result = null;
    if (path === "/setting/authentication/status")
      result = Object.entries(keys).map(([origin, name]) => ({
        name,
        enable: !options.disabled?.includes(Number(origin)),
      }));
    else if (path === "/user/bindStatus")
      result =
        url.searchParams.get("detail") === "true"
          ? bindings
          : bindings.map((item) => item.origin);
    else if (path === "/platform/bind/verificationMethod") result = "PASSWORD";
    else if (path === "/platform/bind/prepare") {
      if (options.badPassword)
        return route.fulfill({
          status: 400,
          json: { code: 10001, msg: "密码错误" },
        });
      current = {
        state: "de_bind_" + "S".repeat(43),
        origin: data.origin,
        codeKey: data.origin === 9 ? options.codeKey : undefined,
        redirectUri: [2, 3].includes(data.origin)
          ? data.origin === 2
            ? "/oidcbi/"
            : "/casbi/"
          : "http://127.0.0.1:4203/",
        returnPath: data.returnPath,
        expiresAt: options.expiredPrepare ? 1 : Date.now() + 300000,
      };
      if (data.origin === 9)
        current.oauth2 = {
          authEndpoint: options.invalidEndpoint
            ? "file:///invalid"
            : "http://identity.example.test/authorize?tenant=demo&state=old",
          clientId: "example-client",
          scope: "openid%20profile",
          codeChallenge: "synthetic-challenge",
          codeChallengeMethod: "S256",
        };
      if (data.origin === 10)
        current.redirectUri =
          "https://identity.example.test/sso?SAMLRequest=mock&RelayState=relay";
      result = current;
    } else if (
      path === "/platform/bind/exchange" ||
      path.startsWith("/login/platformBinding/") ||
      path.endsWith("/bind")
    ) {
      if (data.origin === 1 && options.wrongLdap) {
        return route.fulfill({
          status: 401,
          json: { code: 20002, msg: "用户名或密码错误" },
        });
      }
      staged = true;
      result = {
        origin: current.origin,
        account: "external-synthetic",
        conflict: !!options.conflict,
      };
    } else if (path === "/platform/bind/preview") {
      if (!staged)
        return route.fulfill({
          status: 400,
          json: { code: 10001, msg: "身份尚未验证" },
        });
      result = {
        origin: current.origin,
        account: "external-synthetic",
        conflict: !!options.conflict,
      };
    } else if (path === "/platform/bind/confirm") {
      if (options.confirmFailed)
        return route.fulfill({
          status: 400,
          json: { code: 10001, msg: "绑定失败" },
        });
      bindings = [{ origin: current.origin, account: "external-synthetic" }];
    } else if (path.startsWith("/user/unBind/")) {
      if (options.changedBinding) {
        bindings = [{ origin: 3, account: "new-cas" }];
        return route.fulfill({
          status: 400,
          json: { code: 10001, msg: "绑定关系已变化，请刷新页面后重新操作。" },
        });
      }
      if (options.lastMethod)
        return route.fulfill({
          status: 400,
          json: { code: 10001, msg: "这是最后一种可用登录方式" },
        });
      bindings = [];
    }
    return route.fulfill({ json: { code: 0, data: result } });
  });
  return calls;
}
const row = (page, name) =>
  page.locator(".binding-row").filter({
    has: page.locator(".binding-name", {
      hasText: new RegExp("^" + name + "\\s"),
    }),
  });
async function begin(page, name) {
  await row(page, name)
    .getByRole("button", { name: "绑定", exact: true })
    .click();
  await page
    .getByLabel("当前 DE 登录密码", { exact: true })
    .fill("synthetic-password");
  await page.getByRole("button", { name: "下一步", exact: true }).click();
}
test("LDAP requires two identity proofs and explicit confirmation, without switching login", async ({
  page,
}) => {
  const calls = await fixture(page);
  await page.goto("/");
  await begin(page, "LDAP");
  await expect(page.getByLabel("目录账号", { exact: true })).toBeVisible();
  await page
    .getByLabel("目录账号", { exact: true })
    .fill("directory-synthetic");
  await page
    .getByLabel("目录密码", { exact: true })
    .fill("synthetic-directory-password");
  await page.getByRole("button", { name: "验证目录账号", exact: true }).click();
  await expect(
    page.getByText("external-synthetic", { exact: true })
  ).toBeVisible();
  expect(
    calls.filter((c) => c.path === "/platform/bind/exchange")
  ).toHaveLength(1);
  expect(calls.some((c) => c.path === "/platform/bind/preview")).toBe(false);
  expect(calls.filter((c) => c.path === "/platform/bind/confirm")).toHaveLength(
    0
  );
  await page.getByRole("button", { name: "确认绑定", exact: true }).click();
  await expect(
    row(page, "LDAP").getByRole("button", { name: "解绑" })
  ).toBeVisible();
  expect(calls.filter((c) => c.path === "/platform/bind/confirm")).toHaveLength(
    1
  );
  expect(
    calls.some(
      (c) => c.path.includes("platformLogin") || c.path.includes("localLogin")
    )
  ).toBe(false);
});
test("LDAP exchange conflict disables confirmation without a second lookup", async ({
  page,
}) => {
  const calls = await fixture(page, { conflict: true });
  await page.goto("/");
  await begin(page, "LDAP");
  await page
    .getByLabel("目录账号", { exact: true })
    .fill("synthetic-directory");
  await page.getByLabel("目录密码", { exact: true }).fill("synthetic-password");
  await page.getByRole("button", { name: "验证目录账号", exact: true }).click();
  await expect(
    page.getByText("external-synthetic", { exact: true })
  ).toBeVisible();
  await expect(
    page.getByRole("button", { name: "确认绑定", exact: true })
  ).toBeDisabled();
  await page.getByRole("button", { name: "取消", exact: true }).click();
  await expect(page.getByRole("dialog")).not.toBeVisible();
  expect(
    calls.some(
      (c) =>
        c.path === "/platform/bind/preview" ||
        c.path === "/platform/bind/confirm"
    )
  ).toBe(false);
  expect(calls.filter((c) => c.path === "/platform/bind/cancel")).toHaveLength(
    1
  );
});
for (const origin of [2, 3])
  test(`${names[origin]} visits SSO and returns to account confirmation`, async ({
    page,
  }) => {
    const calls = await fixture(page);
    await page.goto("/");
    await begin(page, names[origin]);
    await expect(
      page.getByRole("heading", { name: "模拟企业 SSO 登录页" })
    ).toBeVisible();
    await page.getByRole("button", { name: "完成模拟认证" }).click();
    await expect(
      page.getByRole("button", { name: "确认绑定", exact: true })
    ).toBeVisible();
    expect(
      calls.some((c) => c.path === `/login/platformBinding/${origin}`)
    ).toBe(true);
    expect(calls.some((c) => c.path.includes("platformLogin"))).toBe(false);
    await page.getByRole("button", { name: "确认绑定", exact: true }).click();
    await expect(
      row(page, names[origin]).getByRole("button", { name: "解绑" })
    ).toBeVisible();
    await page.evaluate(() => window.bindingFixture.logoutHandler());
    await expect(page).toHaveURL(/#\/login\?redirect=/);
    const redirect = new URLSearchParams(
      new URL(page.url()).hash.split("?")[1]
    ).get("redirect");
    expect(redirect === "/user-center/index?tab=1").toBe(true);
  });
for (const [codeKey, param] of [
  [undefined, "code"],
  ["null", "code"],
  ["custom_code", "custom_code"],
])
  test(`OAuth2 binding callback with codeKey=${codeKey} only stages the external identity`, async ({
    page,
  }) => {
    const calls = await fixture(page, { codeKey });
    await page.route("http://identity.example.test/**", (route) =>
      route.fulfill({
        contentType: "text/html; charset=utf-8",
        body: "<h1>模拟 OAuth2 授权页</h1>",
      })
    );
    await page.goto("/");
    await begin(page, "OAuth2");
    await expect(
      page.getByRole("heading", { name: "模拟 OAuth2 授权页" })
    ).toBeVisible();
    const params = new URL(page.url()).searchParams;
    expect(params.getAll("state")).toEqual(["de_bind_" + "S".repeat(43)]);
    expect(Object.fromEntries(params)).toMatchObject({
      tenant: "demo",
      response_type: "code",
      client_id: "example-client",
      redirect_uri: "http://127.0.0.1:4203/",
      scope: "openid profile",
      code_challenge: "synthetic-challenge",
      code_challenge_method: "S256",
    });
    await page.goto(
      "http://127.0.0.1:4203/?state=de_bind_" +
        "S".repeat(43) +
        "&" +
        param +
        "=synthetic-code"
    );
    await expect(
      page.getByRole("button", { name: "确认绑定", exact: true })
    ).toBeVisible();
    expect(
      calls.some(
        (c) =>
          c.path === "/platform/bind/exchange" &&
          c.data.origin === 9 &&
          c.data.code === "synthetic-code"
      )
    ).toBe(true);
    expect(
      calls.filter((c) => c.path === "/platform/bind/confirm")
    ).toHaveLength(0);
  });
for (const conflict of [false, true])
  test(`SAML2 returns to the current DE user for confirmation, conflict=${conflict}`, async ({
    page,
  }) => {
    const calls = await fixture(page, { conflict });
    await page.route("https://identity.example.test/**", (route) =>
      route.fulfill({
        contentType: "text/html",
        body: "<h1>Mock SAML IdP</h1>",
      })
    );
    await page.goto("/");
    await begin(page, "SAML2");
    await expect(
      page.getByRole("heading", { name: "Mock SAML IdP" })
    ).toBeVisible();
    expect(new URL(page.url()).searchParams.get("RelayState")).toBe("relay");
    const state = "de_bind_" + "S".repeat(43);
    const code = "C".repeat(43);
    await page.goto("http://127.0.0.1:4203/?state=" + state + "&code=" + code);
    const confirm = page.getByRole("button", { name: "确认绑定", exact: true });
    await expect(confirm).toBeVisible();
    const exchange = calls.filter((c) => c.path === "/platform/bind/exchange");
    expect(exchange).toHaveLength(1);
    expect(exchange[0].data).toEqual({ origin: 10, state, code });
    expect(exchange[0].headers["x-de-bind-nonce"]).toBe(
      calls.find((c) => c.path === "/platform/bind/prepare").headers[
        "x-de-bind-nonce"
      ]
    );
    expect(
      calls.some(
        (c) =>
          c.path.startsWith("/login/") || c.path === "/platform/bind/confirm"
      )
    ).toBe(false);
    if (conflict) {
      await expect(confirm).toBeDisabled();
      return;
    }
    await confirm.click();
    await row(page, "SAML2").getByRole("button", { name: "解绑" }).click();
    await page.getByRole("button", { name: "确认解绑", exact: true }).click();
    await expect(
      row(page, "SAML2").getByRole("button", { name: "绑定", exact: true })
    ).toBeVisible();
    expect(calls.filter((c) => c.path === "/user/unBind/10")).toHaveLength(1);
  });

for (const name of ["企业微信", "钉钉", "飞书", "国际飞书"])
  test(`${name} uses its QR binding component and original callback`, async ({
    page,
  }) => {
    await fixture(page);
    await page.goto("/");
    await page.getByRole("tab", { name: "办公平台", exact: true }).click();
    await begin(page, name);
    await expect(
      page.getByRole("img", { name: "模拟平台二维码" })
    ).toHaveAttribute("data-state", /^de_bind_/);
    await expect(
      page.getByRole("img", { name: "模拟平台二维码" })
    ).toHaveAttribute("data-redirect", "http://127.0.0.1:4203/");
    await page.goto(
      "/?state=de_bind_" + "S".repeat(43) + "&code=synthetic-office-code"
    );
    await expect(
      page.getByRole("button", { name: "确认绑定", exact: true })
    ).toBeVisible();
    await page.getByRole("button", { name: "确认绑定", exact: true }).click();
    await expect(
      row(page, name).getByRole("button", { name: "解绑", exact: true })
    ).toBeVisible();
  });
test("wrong DE password cannot start external authentication", async ({
  page,
}) => {
  const calls = await fixture(page, { badPassword: true });
  await page.goto("/");
  await begin(page, "CAS");
  await expect(page.getByText("密码错误", { exact: true })).toBeVisible();
  await expect(
    page.getByLabel("当前 DE 登录密码", { exact: true })
  ).toBeVisible();
  expect(
    calls.some(
      (c) => c.path.includes("platformBinding") || c.path.endsWith("/exchange")
    )
  ).toBe(false);
});
test("external identity conflict disables confirmation and cancel revokes the flow", async ({
  page,
}) => {
  const calls = await fixture(page, { conflict: true });
  await page.goto("/");
  await begin(page, "LDAP");
  await page
    .getByLabel("目录账号", { exact: true })
    .fill("directory-synthetic");
  await page.getByLabel("目录密码", { exact: true }).fill("synthetic-password");
  await page.getByRole("button", { name: "验证目录账号", exact: true }).click();
  await expect(
    page.getByRole("button", { name: "确认绑定", exact: true })
  ).toBeDisabled();
  await page.getByRole("button", { name: "取消", exact: true }).click();
  await expect(page.getByRole("dialog")).not.toBeVisible();
  expect(calls.some((c) => c.path === "/platform/bind/cancel")).toBe(true);
});
test("disabled bindings remain visible and server rejects removal of the last method", async ({
  page,
}) => {
  const calls = await fixture(page, {
    bindings: [{ origin: 3, account: "old-bound" }],
    disabled: [3],
    lastMethod: true,
  });
  await page.goto("/");
  await expect(
    row(page, "CAS").getByText("已停用", { exact: true })
  ).toBeVisible();
  await row(page, "CAS").getByRole("button", { name: "解绑" }).click();
  await page
    .getByRole("dialog")
    .getByRole("button", { name: "确认解绑", exact: true })
    .click();
  await expect(
    page.getByText("这是最后一种可用登录方式", { exact: true })
  ).toBeVisible();
  await expect(
    row(page, "CAS").getByText("old-bound", { exact: true })
  ).toBeVisible();
  expect(calls.filter((c) => c.path.startsWith("/user/unBind"))).toHaveLength(
    1
  );
});
test("login settings editor saves local password scope through existing settings API", async ({
  page,
}) => {
  const calls = await fixture(page);
  await page.goto("/?settings");
  await page.getByRole("button", { name: "编辑登录设置" }).click();
  await page.getByText("仅允许内置 admin", { exact: true }).click();
  await expect(
    page.getByRole("radio", { name: "仅允许内置 admin", exact: true })
  ).toBeChecked();
  await expect(page.getByText(/普通用户下次登录须使用/)).toBeVisible();
  await page.getByRole("button", { name: "保存", exact: true }).click();
  await expect
    .poll(() =>
      calls
        .find((c) => c.path === "/sysParameter/basic/save")
        ?.data.some(
          (v) => v.pkey === "basic.localLoginScope" && v.pval === "admin"
        )
    )
    .toBe(true);
});

test("expired gateway callback never triggers normal login exchange", async ({
  page,
}) => {
  const calls = await fixture(page);
  await page.goto("/");
  await page.evaluate(() => {
    const state = "de_bind_" + "E".repeat(43);
    sessionStorage.setItem("de-platform-bind-active", state);
    sessionStorage.setItem(
      "de-platform-bind:" + state,
      JSON.stringify({
        state,
        origin: 3,
        redirectUri: "/casbi/",
        returnPath: "/",
        nonce: "N".repeat(43),
        expiresAt: 1,
      })
    );
  });
  await page.goto(
    "/casbi/?verified=1#/user-center/index?bindState=de_bind_" + "E".repeat(43)
  );
  await expect(
    page.getByText("绑定请求无效或已过期，请重新发起绑定。", { exact: true })
  ).toBeVisible();
  expect(
    calls.some(
      (c) =>
        c.path.includes("platformLogin") || c.path.includes("platformBinding")
    )
  ).toBe(false);
});

test("returning to an original CAS path does not exchange the binding twice", async ({
  page,
}) => {
  const calls = await fixture(page);
  await page.goto("/casbi/?verified=1");
  await begin(page, "CAS");
  await page.getByRole("button", { name: "完成模拟认证" }).click();
  await expect(
    page.getByRole("button", { name: "确认绑定", exact: true })
  ).toBeVisible();
  expect(
    calls.filter((c) => c.path === "/login/platformBinding/3")
  ).toHaveLength(1);
});

for (const origin of [1, 2, 3, 4, 5, 6, 7, 9, 10])
  test(`external-source user ${origin} has no binding entry`, async ({
    page,
  }) => {
    const calls = await fixture(page);
    await page.goto("/?origin=" + origin);
    await expect(page.locator("#app main")).toBeAttached();
    await expect(page.locator(".account-binding")).toHaveCount(0);
    expect(calls.some((call) => call.path.startsWith("/platform/bind/"))).toBe(
      false
    );
  });
test("historical null-origin local user retains the binding entry", async ({
  page,
}) => {
  await fixture(page);
  await page.goto("/?origin=null");
  await expect(
    row(page, "CAS").getByRole("button", { name: "绑定", exact: true })
  ).toBeVisible();
});

for (const origin of [2, 3])
  test(`${names[origin]} conflict on login route keeps the initiating session and ends loading`, async ({
    page,
  }) => {
    const calls = await fixture(page, { conflict: true });
    await page.goto("/");
    const path = origin === 2 ? "/oidcbi/" : "/casbi/";
    await begin(page, names[origin]);
    await expect(
      page.getByRole("heading", { name: "模拟企业 SSO 登录页", exact: true })
    ).toBeVisible();
    await page.goto(
      path +
        "?verified=1&state=de_bind_" +
        "S".repeat(43) +
        "#/login?redirect=%252Fuser-center%252Findex"
    );
    await expect(
      page.getByRole("button", { name: "确认绑定", exact: true })
    ).toBeDisabled();
    await expect(
      page.getByText("external-synthetic", { exact: true })
    ).toBeVisible();
    await expect(page.locator(".preheat-container")).toHaveCount(0);
    await expect(page.getByRole("status")).toHaveCount(0);
    const exchanges = calls.filter(
      (call) => call.path === `/login/platformBinding/${origin}`
    );
    expect(exchanges).toHaveLength(1);
    expect(
      calls.filter((c) => c.path === "/platform/bind/preview")
    ).toHaveLength(1);
    expect(exchanges[0].headers["x-de-bind-nonce"]).toBe(
      calls.find((call) => call.path === "/platform/bind/prepare").headers[
        "x-de-bind-nonce"
      ]
    );
    expect(exchanges[0].headers["x-de-admin-proxy"]).toBeUndefined();
    expect(exchanges[0].headers["x-de-token"]).toBe(
      "synthetic-original-session"
    );
    expect(
      await page.evaluate((path) => window.bindingFixture.read(path), path)
    ).toBeFalsy();
    expect(await page.evaluate(() => window.bindingFixture.read("/"))).toBe(
      "synthetic-original-session"
    );
    expect(
      calls.some(
        (call) =>
          call.path.includes("platformLogin") || call.path.endsWith("/confirm")
      )
    ).toBe(false);
    await expect(
      page.getByRole("button", { name: "重新选择账号", exact: true })
    ).toHaveCount(0);
    await page.getByRole("button", { name: "取消", exact: true }).click();
    await expect(page.getByRole("dialog")).not.toBeVisible();
    expect(calls.some((call) => call.path === "/platform/bind/cancel")).toBe(
      true
    );
  });

test("missing original session produces an actionable error instead of permanent loading", async ({
  page,
}) => {
  const calls = await fixture(page);
  await page.goto("/");
  await begin(page, "CAS");
  await expect(
    page.getByRole("heading", { name: "模拟企业 SSO 登录页", exact: true })
  ).toBeVisible();
  await page.evaluate(() => localStorage.removeItem("de_v3_user.token"));
  await page.goto(
    "/casbi/?verified=1&state=de_bind_" + "S".repeat(43) + "#/login"
  );
  await expect(page).toHaveURL("http://127.0.0.1:4203/#/login");
  await expect(
    page.getByText("原 DE 登录会话已失效，请重新登录后发起绑定。", {
      exact: true,
    })
  ).toBeVisible();
  await expect(
    page.getByRole("button", { name: "返回个人信息", exact: true })
  ).toHaveCount(0);
  await expect(page.locator(".preheat-container")).toHaveCount(0);
  await expect(page.getByRole("status")).toHaveCount(0);
  expect(calls.some((call) => call.path.includes("platformBinding"))).toBe(
    false
  );
});

for (const origin of [2, 3, 9, 10]) {
  test(
    names[origin] +
      " callback API failure returns to binding settings with a safe message",
    async ({ page }) => {
      await fixture(page);
      const gateway = origin === 2 || origin === 3;
      const path = gateway ? (origin === 2 ? "/oidcbi/" : "/casbi/") : "/";
      await page.route(/^https?:\/\/identity\.example\.test\//, (route) =>
        route.fulfill({
          contentType: "text/html",
          body: "<h1>Mock IdP</h1>",
        })
      );
      await page.goto("/");
      await begin(page, names[origin]);
      await page
        .getByRole("heading", {
          name: gateway ? "模拟企业 SSO 登录页" : "Mock IdP",
        })
        .waitFor();
      const endpoint = gateway
        ? "/login/platformBinding/" + origin
        : "/platform/bind/exchange";
      await page.route("**" + endpoint, (route) =>
        route.fulfill({
          status: 400,
          json: { code: 10001, msg: "合成回调验证失败" },
        })
      );
      await page.goto(
        "http://127.0.0.1:4203" +
          path +
          "?state=de_bind_" +
          "S".repeat(43) +
          (gateway ? "&verified=1#/login" : "&code=synthetic-code")
      );
      await expect(page).toHaveURL(
        "http://127.0.0.1:4203/#/user-center/index?tab=1"
      );
      await expect(
        page.getByText(names[origin] + "绑定失败，请稍后重试或联系管理员。", {
          exact: true,
        })
      ).toBeVisible();
      await expect(page.getByText("合成回调验证失败")).toHaveCount(0);
      await expect(
        page.getByRole("button", { name: "返回个人信息", exact: true })
      ).toHaveCount(0);
      await expect(page.locator(".preheat-container")).toHaveCount(0);
      await expect(page.getByRole("status")).toHaveCount(0);
    }
  );
}

test("binding dialog follows compact system spacing with inline step labels", async ({
  page,
}) => {
  await fixture(page);
  await page.goto("/");
  await row(page, "CAS")
    .getByRole("button", { name: "绑定", exact: true })
    .click();
  const dialog = page.getByRole("dialog");
  const bounds = await dialog.locator(".account-binding-dialog").boundingBox();
  expect(bounds.width).toBe(500);
  expect(bounds.height).toBeLessThan(430);
  await expect(dialog.locator(".binding-steps .current-step")).toHaveText(
    "1验证 DE 密码"
  );
  const number = await dialog.locator(".step-number").first().boundingBox();
  const label = await dialog.locator(".current-step span").last().boundingBox();
  expect(
    Math.abs(number.y + number.height / 2 - label.y - label.height / 2)
  ).toBeLessThan(2);
  await page.screenshot({ path: "output/account-binding-password.png" });
});

for (const origin of [2, 3])
  test(`${names[origin]} callback stays behind the login mask until navigation`, async ({
    page,
  }) => {
    const calls = await fixture(page, { conflict: true });
    await page.goto("/");
    await begin(page, names[origin]);
    await expect(
      page.getByRole("heading", { name: "模拟企业 SSO 登录页", exact: true })
    ).toBeVisible();
    let release;
    const delayed = new Promise((resolve) => {
      release = resolve;
    });
    const started = page.waitForRequest(`**/login/platformBinding/${origin}`);
    await page.route(`**/login/platformBinding/${origin}`, async (route) => {
      await delayed;
      await route.fallback();
    });
    const path = origin === 2 ? "/oidcbi/" : "/casbi/";
    await page.goto(
      path +
        "?verified=1&state=de_bind_" +
        "S".repeat(43) +
        "#/user-center/index"
    );
    await started;
    await expect(page).toHaveURL(/#\/login\?redirect=/);
    await expect(
      page.locator(".preheat-container .ed-loading-mask")
    ).toBeVisible();
    await expect(page.locator(".preheat-container")).toBeInViewport({
      ratio: 0.95,
    });
    await expect(page.locator(".preheat-container .ed-loading-mask")).toHaveCSS(
      "opacity",
      "1"
    );
    // The initial login-background mask fades out above the persistent preheat mask.
    await expect
      .poll(() =>
        page.locator(".login-form").evaluate((form) => {
          const rect = form.getBoundingClientRect();
          return !!document
            .elementFromPoint(rect.x + rect.width / 2, rect.y + rect.height / 2)
            ?.closest(".preheat-container");
        })
      )
      .toBe(true);
    release();
    await expect(
      page.getByRole("button", { name: "确认绑定", exact: true })
    ).toBeDisabled();
    expect(
      calls.filter((call) => call.path === `/login/platformBinding/${origin}`)
    ).toHaveLength(1);
    await expect(page.locator(".preheat-container")).toHaveCount(0);
  });

test("unrecognized binding proof cannot start login or binding", async ({
  page,
}) => {
  const calls = await fixture(page);
  await page.goto("/casbi/?verified=1&state=de_bind_" + "S".repeat(43));
  await expect(
    page.getByText("绑定请求无效或已过期，请重新发起绑定。", { exact: true })
  ).toBeVisible();
  await expect(page.locator(".preheat-container")).toHaveCount(0);
  expect(
    calls.some(
      (call) =>
        call.path.startsWith("/login/") ||
        call.path.startsWith("/platform/bind/")
    )
  ).toBe(false);
});

test("unbind dialog matches the prototype and cancel leaves the binding untouched", async ({
  page,
}) => {
  const calls = await fixture(page, {
    bindings: [{ origin: 4, account: "synthetic-lark" }],
  });
  await page.goto("/");
  await page.getByRole("tab", { name: "办公平台", exact: true }).click();
  await row(page, "飞书")
    .getByRole("button", { name: "解绑", exact: true })
    .click();
  const dialog = page.getByRole("dialog");
  await expect(dialog.getByText("解绑 飞书", { exact: true })).toBeVisible();
  await expect(
    dialog.getByText("解绑后，此外部账号将无法通过 飞书 登录当前 DE 用户。", {
      exact: true,
    })
  ).toBeVisible();
  await expect(
    dialog.getByText("synthetic-lark", { exact: true })
  ).toBeVisible();
  await expect(
    dialog.getByText("合成用户 · synthetic-local", { exact: true })
  ).toBeVisible();
  await expect(
    dialog.getByRole("button", { name: "确认解绑", exact: true })
  ).toHaveClass(/ed-button--danger/);
  await page.screenshot({
    path: "output/account-unbind.png",
    animations: "disabled",
  });
  await dialog.getByRole("button", { name: "取消", exact: true }).click();
  await expect(dialog).not.toBeVisible();
  expect(calls.some((call) => call.path.startsWith("/user/unBind/"))).toBe(
    false
  );
  await row(page, "飞书")
    .getByRole("button", { name: "解绑", exact: true })
    .click();
  await page
    .getByRole("dialog")
    .getByRole("button", { name: "确认解绑", exact: true })
    .click();
  await expect(
    row(page, "飞书").getByRole("button", { name: "绑定", exact: true })
  ).toBeVisible();
  expect(calls.find((call) => call.path === "/user/unBind/4").data).toEqual({
    origin: 4,
    account: "synthetic-lark",
  });
  expect(calls.filter((call) => call.path === "/user/unBind/4")).toHaveLength(
    1
  );
});

for (const [name, origin, endpoint] of [
  ["飞书", 4, "lark"],
  ["国际飞书", 7, "larksuite"],
  ["钉钉", 5, "dingtalk"],
  ["企业微信", 6, "wecom"],
])
  test(`${name} identity already bound elsewhere returns conflict without switching the DE user`, async ({
    page,
  }) => {
    const calls = await fixture(page, { conflict: true });
    await page.goto("/");
    await page.getByRole("tab", { name: "办公平台", exact: true }).click();
    await begin(page, name);
    await expect(
      page.getByRole("img", { name: "模拟平台二维码" })
    ).toBeVisible();
    await page.goto(
      "/?state=de_bind_" + "S".repeat(43) + "&code=synthetic-office-code"
    );
    await expect(
      page.getByRole("button", { name: "确认绑定", exact: true })
    ).toBeDisabled();
    await expect(
      page.getByText("external-synthetic", { exact: true })
    ).toBeVisible();
    await expect(
      page.getByText("合成用户 · synthetic-local", { exact: true })
    ).toBeVisible();
    await expect(page.locator(".preheat-container")).toHaveCount(0);
    await expect(page.getByRole("status")).toHaveCount(0);
    const exchanges = calls.filter((call) => call.path === `/${endpoint}/bind`);
    expect(exchanges).toHaveLength(1);
    expect(exchanges[0].headers["x-de-token"]).toBe(
      "synthetic-original-session"
    );
    expect(
      calls.some(
        (call) =>
          call.path.endsWith("/confirm") || call.path.includes("platformLogin")
      )
    ).toBe(false);
    await page.getByRole("button", { name: "取消", exact: true }).click();
    await expect(page.getByRole("dialog")).not.toBeVisible();
  });

for (const requestBeforeCallback of [false, true])
  test(`binding proof survives normal refresh during ${
    requestBeforeCallback ? "QR loading" : "callback bootstrap"
  } and confirmation`, async ({ page }) => {
    const calls = await fixture(page, { conflict: !requestBeforeCallback });
    await page.route("**/lark/bind", async (route) => {
      expect(route.request().headers()["x-de-token"]).toBe(
        "synthetic-renewed-session-1"
      );
      return route.fallback();
    });
    await page.goto("/");
    await page.getByRole("tab", { name: "办公平台", exact: true }).click();
    await begin(page, "飞书");
    await expect(
      page.getByRole("img", { name: "模拟平台二维码" })
    ).toBeVisible();
    const expiresAt = await page.evaluate(
      () =>
        JSON.parse(
          sessionStorage.getItem("de-platform-bind:de_bind_" + "S".repeat(43))
        ).expiresAt
    );
    await page.evaluate(() => window.bindingFixture.ageSession());
    if (requestBeforeCallback)
      await page.evaluate(() => window.bindingFixture.requestStatus());
    await page.goto(
      "/?code=synthetic-office-code&state=de_bind_" + "S".repeat(43)
    );
    const confirm = page.getByRole("button", { name: "确认绑定", exact: true });
    if (requestBeforeCallback) await expect(confirm).toBeEnabled();
    else await expect(confirm).toBeDisabled();
    expect(await page.evaluate(() => window.bindingFixture.read("/"))).toBe(
      "synthetic-renewed-session-1"
    );
    // The local proof remains valid while the login token refreshes again before confirmation.
    await page.evaluate(() => window.bindingFixture.ageSession());
    await page.evaluate(() => window.bindingFixture.requestStatus());
    expect(await page.evaluate(() => window.bindingFixture.read("/"))).toBe(
      "synthetic-renewed-session-2"
    );
    expect(
      await page.evaluate(
        () =>
          JSON.parse(
            sessionStorage.getItem("de-platform-bind:de_bind_" + "S".repeat(43))
          ).expiresAt
      )
    ).toBe(expiresAt);
    await expect(page).toHaveURL(/#\/user-center\/index\?tab=1$/);
    if (requestBeforeCallback) await confirm.click();
    else await page.getByRole("button", { name: "取消", exact: true }).click();
    await expect(page.getByRole("dialog")).not.toBeVisible();
    await expect(page).toHaveURL(/#\/user-center\/index\?tab=1$/);
    await page.reload();
    await expect(page.locator(".account-binding")).toBeVisible();
    await expect(page.getByRole("dialog")).not.toBeVisible();
    await page.evaluate(() => window.bindingFixture.ageSession());
    await page.evaluate(() => window.bindingFixture.requestStatus());
    expect(
      await page.evaluate(() =>
        sessionStorage.getItem("synthetic-refresh-count")
      )
    ).toBe("3");
    expect(calls.filter((call) => call.path === "/lark/bind")).toHaveLength(1);
    expect(
      calls.some(
        (call) =>
          call.path.includes("/logout") || call.path.includes("platformLogin")
      )
    ).toBe(false);
  });

test("expired binding proof does not hold normal session refresh", async ({
  page,
}) => {
  await fixture(page);
  await page.goto("/");
  await page.getByRole("tab", { name: "办公平台", exact: true }).click();
  await begin(page, "飞书");
  await expect(page.getByRole("img", { name: "模拟平台二维码" })).toBeVisible();
  await page.evaluate(() => {
    window.bindingFixture.ageSession();
    const key = "de-platform-bind:de_bind_" + "S".repeat(43);
    const pending = JSON.parse(sessionStorage.getItem(key));
    pending.expiresAt = Date.now() - 1;
    sessionStorage.setItem(key, JSON.stringify(pending));
  });
  await page.evaluate(() => window.bindingFixture.requestStatus());
  expect(await page.evaluate(() => window.bindingFixture.read("/"))).toBe(
    "synthetic-renewed-session-1"
  );
});

test("another tab can refresh the DE token before callback and again before final binding confirmation", async ({
  page,
}) => {
  const calls = await fixture(page);
  await page.goto("/");
  await page.getByRole("tab", { name: "办公平台", exact: true }).click();
  await begin(page, "飞书");
  const qr = page.getByRole("img", { name: "模拟平台二维码" });
  await expect(qr).toBeVisible();
  await page.evaluate(() => window.bindingFixture.ageSession());
  const other = await page.context().newPage();
  await other.addInitScript(() =>
    sessionStorage.setItem("allow-synthetic-refresh", "1")
  );
  await fixture(other);
  await other.goto("/");
  await expect(
    row(other, "CAS").getByRole("button", { name: "绑定", exact: true })
  ).toBeVisible();
  expect(
    await other.evaluate(() =>
      Object.keys(sessionStorage).some((key) =>
        key.startsWith("de-platform-bind:")
      )
    )
  ).toBe(false);
  expect(await page.evaluate(() => window.bindingFixture.read("/"))).toBe(
    "synthetic-renewed-session-1"
  );
  await page.goto(
    "/?state=de_bind_" + "S".repeat(43) + "&code=synthetic-office-code"
  );
  await expect(
    page.getByRole("button", { name: "确认绑定", exact: true })
  ).toBeEnabled();
  const exchange = calls.find((call) => call.path === "/lark/bind");
  const prepare = calls.find((call) => call.path === "/platform/bind/prepare");
  expect(exchange.headers["x-de-token"]).toBe("synthetic-renewed-session-1");
  expect(exchange.headers["x-de-bind-nonce"]).toBe(
    prepare.headers["x-de-bind-nonce"]
  );
  await other.evaluate(() => window.bindingFixture.ageSession());
  await other.evaluate(() => window.bindingFixture.requestStatus());
  await page.getByRole("button", { name: "确认绑定", exact: true }).click();
  await expect(
    row(page, "飞书").getByRole("button", { name: "解绑", exact: true })
  ).toBeVisible();
  const confirmed = calls.find(
    (call) => call.path === "/platform/bind/confirm"
  );
  expect(confirmed.headers["x-de-token"]).toBe("synthetic-renewed-session-2");
  expect(confirmed.headers["x-de-bind-nonce"]).toBe(
    prepare.headers["x-de-bind-nonce"]
  );
  expect(
    calls.filter((call) => call.path === "/platform/bind/confirm")
  ).toHaveLength(1);
  expect(
    calls.some(
      (call) =>
        call.path.includes("/logout") || call.path.includes("platformLogin")
    )
  ).toBe(false);
  await other.close();
});

test("confirmation itself refreshes an aged login and preserves the binding nonce", async ({
  page,
}) => {
  const calls = await fixture(page);
  await page.goto("/");
  await page.getByRole("tab", { name: "办公平台", exact: true }).click();
  await begin(page, "飞书");
  await expect(page.getByRole("img", { name: "模拟平台二维码" })).toBeVisible();
  await page.goto(
    "/?code=synthetic-office-code&state=de_bind_" + "S".repeat(43)
  );
  const confirm = page.getByRole("button", { name: "确认绑定", exact: true });
  await expect(confirm).toBeEnabled();
  await page.evaluate(() => window.bindingFixture.ageSession());
  await confirm.click();
  await expect(page.getByRole("dialog")).not.toBeVisible();
  const sent = calls.find((call) => call.path === "/platform/bind/confirm");
  expect(sent.headers["x-de-token"]).toBe("synthetic-renewed-session-1");
  expect(sent.headers["x-de-bind-nonce"]).toBe(
    calls.find((call) => call.path === "/platform/bind/prepare").headers[
      "x-de-bind-nonce"
    ]
  );
});

test("CAS callback uses the initiating login refreshed in another tab", async ({
  page,
  context,
}) => {
  const calls = await fixture(page);
  await page.goto("/");
  await begin(page, "CAS");
  await expect(
    page.getByRole("heading", { name: "模拟企业 SSO 登录页" })
  ).toBeVisible();
  const other = await context.newPage();
  await fixture(other);
  await other.goto("/");
  await other.evaluate(async () => {
    window.bindingFixture.ageSession();
    await window.bindingFixture.requestStatus();
  });
  await other.close();
  await page.goto("/casbi/?verified=1&state=de_bind_" + "S".repeat(43));
  await expect(
    page.getByRole("button", { name: "确认绑定", exact: true })
  ).toBeEnabled();
  const exchange = calls.find(
    (call) => call.path === "/login/platformBinding/3"
  );
  expect(exchange.headers["x-de-token"]).toBe("synthetic-renewed-session-1");
  expect(calls.some((call) => call.path.endsWith("/confirm"))).toBe(false);
});

for (const origin of [2, 3]) {
  test(names[origin] + " disabled SSO notice is shown once on login", async ({
    page,
  }) => {
    const calls = await fixture(page, { disabled: [origin] });
    const message = names[origin] + " 认证已停用，请使用其他登录方式重新登录。";
    await page.goto("/#/login?disabledSso=" + keys[origin]);
    await expect(page.getByText(message, { exact: true })).toHaveCount(1);
    await expect(page.getByText(message, { exact: true })).toBeVisible();
    await expect(page).toHaveURL(/#\/login$/);
    await expect(page.locator(".login-form input").first()).toBeEnabled();
    await page.reload();
    await expect(page.locator(".login-form input").first()).toBeEnabled();
    await expect(page.getByText(message, { exact: true })).toHaveCount(0);
    expect(calls.some((call) => call.path.startsWith("/login/"))).toBe(false);
  });
}

for (const platform of ["cas", "oidc", null]) {
  test("gateway failure on login with " + (platform || "no SSO notice"), async ({
    page,
  }) => {
    await fixture(page);
    await page.addInitScript(() => {
      if (sessionStorage.getItem("gateway-seeded")) return;
      sessionStorage.setItem("gateway-seeded", "1");
      localStorage.setItem("DE-GATEWAY-FLAG", "Invalid%20token");
      localStorage.setItem("de-plugin-test", "cached");
    });
    const notice = platform
      ? platform.toUpperCase() + " 认证已停用，请使用其他登录方式重新登录。"
      : "登录信息已失效，请重新登录";
    const target = "/#/login?redirect=%2Fuser-center%2Findex";
    await page.goto(target + (platform ? "&disabledSso=" + platform : ""));
    await expect(page.locator(".ed-message")).toHaveText([notice]);
    await expect(page).toHaveURL(
      /#\/login\?redirect=(%2F|\/)user-center(%2F|\/)index$/
    );
    expect(
      await page.evaluate(() => [
        localStorage.getItem("DE-GATEWAY-FLAG"),
        localStorage.getItem("de-plugin-test"),
      ])
    ).toEqual([null, null]);
    await page.reload();
    await expect(page.locator(".login-form input").first()).toBeEnabled();
    await expect(page.locator(".ed-message")).toHaveCount(0);
  });
}

test("disabled SSO notice preserves the login target and ignores unknown values", async ({
  page,
}) => {
  await fixture(page);
  await page.goto("/#/login?disabledSso=cas&redirect=%2Fworkbranch%2Findex");
  await expect(page).toHaveURL(/#\/login\?redirect=(%2F|\/)workbranch(%2F|\/)index$/);
  await page.goto("/?next=1#/login?disabledSso=unknown");
  await expect(page.locator(".login-form input").first()).toBeEnabled();
  await expect(page.locator(".ed-message")).toHaveCount(0);
});

test("ordinary login releases the mask and keeps the account form enabled", async ({
  page,
}) => {
  const calls = await fixture(page);
  await page.goto("/#/login");
  await expect(page.locator(".login-form input").first()).toBeEnabled();
  await expect(page.locator(".preheat-container")).toHaveCount(0);
  expect(
    calls.some(
      (call) =>
        call.path.includes("platformBinding") ||
        call.path.startsWith("/platform/bind/")
    )
  ).toBe(false);
});

test("external account can only unlink its additional historical channel", async ({
  page,
}) => {
  const calls = await fixture(page, {
    bindings: [
      { origin: 3, account: "native" },
      { origin: 4, account: "additional" },
    ],
  });
  await page.goto("/?origin=3");
  await expect(row(page, "飞书")).toBeVisible();
  await expect(page.locator(".binding-row")).toHaveCount(1);
  await expect(
    page.getByRole("button", { name: "绑定", exact: true })
  ).toHaveCount(0);
  await row(page, "飞书").getByRole("button", { name: "解绑" }).click();
  await page.getByRole("button", { name: "确认解绑", exact: true }).click();
  await expect(page.locator(".account-binding")).toHaveCount(0);
  expect(
    calls.filter((c) => c.path.startsWith("/user/unBind/")).map((c) => c.path)
  ).toEqual(["/user/unBind/4"]);
});
test("failed confirmation clears the consumed proof and restarts at password", async ({
  page,
}) => {
  const calls = await fixture(page, { confirmFailed: true });
  await page.goto("/");
  await begin(page, "CAS");
  await page.getByRole("button", { name: "完成模拟认证" }).click();
  await page.getByRole("button", { name: "确认绑定", exact: true }).click();
  await expect(page.getByRole("dialog")).toHaveCount(0);
  expect(
    await page.evaluate(() =>
      Object.keys(sessionStorage).filter((k) =>
        k.startsWith("de-platform-bind:")
      )
    )
  ).toEqual([]);
  await row(page, "CAS")
    .getByRole("button", { name: "绑定", exact: true })
    .click();
  await expect(
    page.getByLabel("当前 DE 登录密码", { exact: true })
  ).toHaveValue("");
  expect(calls.filter((c) => c.path.endsWith("/confirm"))).toHaveLength(1);
});
for (const origin of [2, 3]) {
  const path = origin === 2 ? "/oidcbi/" : "/casbi/";
  test(
    names[origin] + " normal login ignores an abandoned binding",
    async ({ page }) => {
      const calls = await fixture(page);
      await page.goto("/");
      await begin(page, names[origin]);
      await page
        .getByRole("heading", { name: "模拟企业 SSO 登录页" })
        .waitFor();
      await page.evaluate((returnPath) => {
        sessionStorage.setItem(
          "de-binding-failure",
          JSON.stringify({
            noticeId: "abandoned",
            key: "binding_session_missing",
            origin: 6,
            path: returnPath,
            expiresAt: Date.now() + 30000,
          })
        );
        sessionStorage.setItem(
          "de-platform-bind-active",
          new URLSearchParams(location.search).get("state")
        );
        sessionStorage.setItem("mock-normal-login", "1");
      }, path);
      await page.goto(
        path + "?verified=1#/login?redirect=%2Fworkbranch%2Findex"
      );
      await expect
        .poll(() =>
          page.evaluate(() => sessionStorage.getItem("observed-login"))
        )
        .toBe(String(origin));
      expect(calls.some((c) => c.path.includes("platformBinding"))).toBe(false);
    }
  );
  test(
    names[origin] + " gateway keeps binding intent when query is lost",
    async ({ page }) => {
      const calls = await fixture(page);
      await page.goto("/");
      await begin(page, names[origin]);
      await page
        .getByRole("heading", { name: "模拟企业 SSO 登录页" })
        .waitFor();
      await page.goto(path + "?verified=1" + new URL(page.url()).hash);
      await expect(
        page.getByRole("button", { name: "确认绑定", exact: true })
      ).toBeVisible();
      expect(
        calls.filter((c) => c.path === "/login/platformBinding/" + origin)
      ).toHaveLength(1);
    }
  );
}

test("normal OAuth2 login uses its own state and removes stale PKCE parameters", async ({
  page,
}) => {
  await fixture(page);
  const state = "fit2clouddeoauth2" + "L".repeat(43);
  let firstNonce;
  await page.route("**/oauth2/auth", (route) => {
    firstNonce = route.request().headers()["x-de-platform-nonce"];
    return route.fulfill({
      json: {
        code: 0,
        data: {
          state,
          authEndpoint:
            "https://identity.example.test/auth?code_challenge=stale&code_challenge_method=S256",
          scope: "openid%20profile",
          clientId: "login-client",
          redirectUri: "http://127.0.0.1:4203/",
        },
      },
    });
  });
  await page.goto("/");
  await expect(page.locator(".account-binding")).toBeVisible();
  const url = new URL(
    await page.evaluate(() => window.bindingFixture.prepareOauth2Login())
  );
  expect(Object.fromEntries(url.searchParams)).toEqual({
    state,
    response_type: "code",
    scope: "openid profile",
    client_id: "login-client",
    redirect_uri: "http://127.0.0.1:4203/",
  });
  expect(firstNonce).toMatch(/^[A-Za-z0-9_-]{43}$/);
  const storage = await page.evaluate(() => ({ ...localStorage }));
  const saved = JSON.parse(storage["de-oauth2-authorization:" + state]);
  expect(saved).toEqual({
    encryptedNonce: expect.stringMatching(/^v2\.[A-Za-z0-9+/]+=*$/),
    expiresAt: expect.any(Number),
  });
  expect(JSON.stringify(storage)).not.toContain(firstNonce);
  expect(
    Object.keys(storage).some((key) => key.startsWith("de-platform-login:"))
  ).toBe(false);
  expect(
    await page.evaluate(() =>
      Object.keys(sessionStorage).some((key) =>
        key.startsWith("de-platform-bind:")
      )
    )
  ).toBe(false);
});

async function oauthAuthorization(page, state, codeKey = "custom_code") {
  await page.route("**/oauth2/auth", (route) =>
    route.fulfill({
      json: {
        code: 0,
        data: {
          state,
          authEndpoint: "https://identity.example.test/auth",
          codeKey,
          clientId: "login-client",
          scope: "openid",
          redirectUri: "http://127.0.0.1:4203/",
        },
      },
    })
  );
}

test("OAuth2 rejects old, expired and cancelled transactions without exchanging them", async ({
  page,
}) => {
  await fixture(page);
  const state = "fit2clouddeoauth2" + "R".repeat(43);
  const key = "de-oauth2-authorization:" + state;
  let exchanges = 0;
  await page.route("**/oauth2/token", (route) => {
    exchanges++;
    return route.fulfill({
      json: { code: 0, data: { token: "unexpected-exchange" } },
    });
  });
  await oauthAuthorization(page, state);
  await page.goto("/");
  await expect(page.locator(".account-binding")).toBeVisible();
  const records = await page.evaluate(
    async ({ key, state }) => {
      const expiresAt = Date.now() + 60000;
      const nonce = "S".repeat(43);
      for (const origin of [9, 6])
        localStorage.setItem(
          "de-platform-login:" + origin,
          JSON.stringify({ origin, nonce, expiresAt })
        );
      localStorage.setItem(
        key,
        JSON.stringify({
          codeKey: "code",
          headers: { "X-DE-Platform-Nonce": nonce },
          expiresAt,
        })
      );
      const api = window.bindingFixture;
      const rejected = async (code) => {
        try {
          await api.exchangeOauth2Token(code, state);
          return false;
        } catch {
          return !localStorage.getItem(key);
        }
      };
      const old = await rejected("code");
      await api.prepareOauth2Login();
      const saved = JSON.parse(localStorage.getItem(key));
      localStorage.setItem(key, JSON.stringify({ ...saved, codeKey: 123 }));
      const invalidName = await rejected("code");
      localStorage.setItem(key, JSON.stringify({ ...saved, expiresAt: 1 }));
      const expired = await rejected("code");
      await api.prepareOauth2Login();
      const cancelled = await rejected("");
      return {
        old,
        invalidName,
        expired,
        cancelled,
        oauth: !!localStorage.getItem("de-platform-login:9"),
        other: !!localStorage.getItem("de-platform-login:6"),
      };
    },
    { key, state }
  );
  expect(records).toEqual({
    old: true,
    invalidName: true,
    expired: true,
    cancelled: true,
    oauth: false,
    other: true,
  });
  expect(exchanges).toBe(0);
});

test("OAuth2 refreshes a cached key and stops before authorization if the key is unavailable", async ({
  page,
}) => {
  await fixture(page);
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  await page.goto("/#/login");
  const entry = page.locator(".login-list .OAUTH");
  await expect(entry).toBeVisible();
  await expect
    .poll(() =>
      page.evaluate(() => !!localStorage.getItem("binding-fixture-public-key"))
    )
    .toBe(true);
  const auth = [];
  await page.route("**/oauth2/auth", (route) => {
    auth.push(route.request());
    return route.fulfill({ json: { code: 1 } });
  });
  await page.route("**/dekey", (route) =>
    route.fulfill({ json: { code: 0, data: null } })
  );
  const refresh = page.waitForResponse("**/dekey", { timeout: 4000 });
  await entry.dispatchEvent("click");
  await refresh;
  await expect
    .poll(() =>
      page.evaluate(() => localStorage.getItem("binding-fixture-public-key"))
    )
    .toBeNull();
  await expect(page.locator(".preheat-container")).toHaveCount(0);
  await expect(page.locator(".login-form input").first()).toBeEnabled();
  expect(auth).toHaveLength(0);
  expect(errors).toEqual([]);
});

test("mobile OAuth2 cancellation removes the pending authorization", async ({
  page,
}) => {
  await fixture(page, { disabled: [1, 2, 3] });
  const state = "fit2clouddeoauth2" + "M".repeat(43);
  await oauthAuthorization(page, state);
  await page.goto("/?mobile-login");
  await page.locator(".platform-icon-div .item").dispatchEvent("click");
  const saved = () =>
    page.evaluate(
      (state) => !!localStorage.getItem("de-oauth2-authorization:" + state),
      state
    );
  await expect.poll(saved).toBe(true);
  await page.locator(".van-dialog__cancel").click({ timeout: 2000 });
  await expect.poll(saved).toBe(false);
});

for (const [mobile, codeKey] of [
  [false, "custom_code"],
  [true, "custom_code"],
  [false, "code"],
  [true, "null"],
]) {
  test(`OAuth2 ${
    mobile ? "mobile" : "PC"
  } exchanges once with codeKey=${codeKey} and keeps the platform ticket in memory`, async ({
    page,
  }) => {
    await fixture(page);
    const state = "fit2clouddeoauth2" + "A".repeat(43);
    const key = "de-oauth2-authorization:" + state;
    await oauthAuthorization(page, state, codeKey);
    const auth = page.waitForRequest("**/oauth2/auth");
    await page.goto("/");
    await expect(page.locator(".account-binding")).toBeVisible();
    const encryptedNonce = await page.evaluate(async (key) => {
      await window.bindingFixture.prepareOauth2Login();
      localStorage.removeItem("de_v3_user.token");
      return JSON.parse(localStorage.getItem(key)).encryptedNonce;
    }, key);
    const firstNonce = (await auth).headers()["x-de-platform-nonce"];
    const exchanges = [];
    await page.route("**/oauth2/token", async (route) => {
      exchanges.push(route.request());
      await page.evaluate(() => window.bindingFixture.otherTabLogin());
      return route.fulfill({
        json: { code: 0, data: { token: "synthetic-temporary-ticket" } },
      });
    });
    await page.route("**/login/platformLogin/9", async (route) => {
      // Permit only the final session write, never an intermediate ticket.
      if (!mobile)
        await page.evaluate(() =>
          sessionStorage.setItem("allow-synthetic-refresh", "1")
        );
      const data = mobile
        ? { mfa: { enabled: true } }
        : { token: "synthetic-final-session", exp: Date.now() + 3600000 };
      return route.fulfill({ json: { code: 0, data } });
    });
    const final = page.waitForRequest("**/login/platformLogin/9", {
      timeout: 5000,
    });
    const param = codeKey === "custom_code" ? codeKey : "code";
    await page.goto(
      `/?state=${state}&${param}=mock-code${
        mobile ? "&mobile-login" : ""
      }#/login`
    );
    const login = await final;
    expect(exchanges).toHaveLength(1);
    expect(exchanges[0].postDataJSON()).toEqual({
      code: "mock-code",
      state,
      encryptedNonce,
    });
    const second = exchanges[0].headers()["x-de-platform-nonce"];
    expect(second).toMatch(/^[A-Za-z0-9_-]{43}$/);
    expect(second).not.toBe(firstNonce);
    expect(login.headers()["x-de-platform-nonce"]).toBe(second);
    expect(login.headers()["x-de-token"]).toBe("synthetic-temporary-ticket");
    if (mobile)
      await expect.poll(() => page.evaluate(() => window.mfaOrigin)).toBe(9);
    else {
      // The standard code callback navigates back before the fixture mounts again.
      if (param === "code")
        await page.waitForURL((url) => !url.searchParams.has("state"));
      await page.waitForFunction(
        () => window.bindingFixture?.read("/") === "synthetic-final-session"
      );
    }
    const storage = await page.evaluate(() =>
      JSON.stringify([localStorage, sessionStorage])
    );
    for (const value of [
      key,
      firstNonce,
      second,
      encryptedNonce,
      "synthetic-temporary-ticket",
    ])
      expect(storage).not.toContain(value);
    if (mobile) expect(storage).toContain("other-tab-session");
  });
}

test("invalid OAuth2 endpoint ends binding instead of leaving the SSO spinner", async ({
  page,
}) => {
  const calls = await fixture(page, { invalidEndpoint: true });
  await page.goto("/");
  await begin(page, "OAuth2");
  await expect(page.getByRole("dialog")).toHaveCount(0);
  expect(calls.filter((call) => call.path.endsWith("/cancel"))).toHaveLength(1);
  expect(calls.some((call) => call.path.endsWith("/exchange"))).toBe(false);
});

test("stale unbind dialog keeps the expected account and shows the server refusal", async ({
  page,
}) => {
  const calls = await fixture(page, {
    bindings: [{ origin: 3, account: "old-cas" }],
    changedBinding: true,
  });
  await page.goto("/");
  await row(page, "CAS")
    .getByRole("button", { name: "解绑", exact: true })
    .click();
  const dialog = page.getByRole("dialog");
  await expect(dialog.getByText("old-cas", { exact: true })).toBeVisible();
  await dialog.getByRole("button", { name: "确认解绑", exact: true }).click();
  await expect(
    dialog.getByText("绑定关系已变化，请刷新页面后重新操作。")
  ).toBeVisible();
  expect(calls.find((call) => call.path === "/user/unBind/3").data).toEqual({
    origin: 3,
    account: "old-cas",
  });
  await expect(row(page, "CAS").getByText("new-cas")).toBeVisible();
  await expect(dialog.getByText("old-cas", { exact: true })).toBeVisible();
  await dialog.getByRole("button", { name: "取消", exact: true }).click();
  await row(page, "CAS")
    .getByRole("button", { name: "解绑", exact: true })
    .click();
  await expect(dialog.getByText("new-cas", { exact: true })).toBeVisible();
  expect(calls.filter((call) => call.path === "/user/unBind/3")).toHaveLength(
    1
  );
});

test("expired confirmation removes only the binding parameter", async ({
  page,
}) => {
  await fixture(page);
  await page.goto("/#/user-center/index?tab=1&binding=expired&keep=ok");
  await expect(page).toHaveURL(/#\/user-center\/index\?tab=1&keep=ok$/);
  await page.reload();
  await expect(page.locator(".account-binding")).toBeVisible();
  await expect(page.getByText(/绑定请求无效或已过期/)).toHaveCount(0);
});

for (const name of ["CAS", "LDAP", "飞书"]) {
  test(
    name + " stays on the first step if the new proof is already invalid",
    async ({ page }) => {
      const options = { expiredPrepare: true };
      const calls = await fixture(page, options);
      await page.goto("/");
      if (name === "飞书")
        await page.getByRole("tab", { name: "办公平台", exact: true }).click();
      await begin(page, name);
      await expect(
        page.getByText("绑定请求无效或已过期，请重新发起绑定。")
      ).toBeVisible();
      const password = page.getByLabel("当前 DE 登录密码", { exact: true });
      await expect(password).toBeVisible();
      await expect(password).toHaveValue("");
      await expect(
        page.getByRole("button", { name: "下一步", exact: true })
      ).toBeEnabled();
      expect(calls.some((call) => call.path.endsWith("/exchange"))).toBe(false);
      if (name === "LDAP") {
        options.expiredPrepare = false;
        await password.fill("synthetic-password");
        await page.getByRole("button", { name: "下一步", exact: true }).click();
        await expect(
          page.getByLabel("目录账号", { exact: true })
        ).toBeVisible();
      }
    }
  );
}

for (const name of ["企业微信", "飞书"]) {
  test(
    name + " QR dialog supports cancellation without a refresh button",
    async ({ page }) => {
      const calls = await fixture(page);
      let release;
      const gate = new Promise((resolve) => {
        release = resolve;
      });
      await page.route("**/platform/bind/cancel", async (route) => {
        await gate;
        await route.fallback();
      });
      await page.goto("/");
      await page.getByRole("tab", { name: "办公平台", exact: true }).click();
      await begin(page, name);
      await expect(
        page.getByRole("img", { name: "模拟平台二维码" })
      ).toBeVisible();
      const dialog = page.getByRole("dialog");
      const button = (name) =>
        dialog.getByRole("button", { name, exact: true });
      await expect(button("刷新")).toHaveCount(0);
      const pending = page.waitForRequest("**/platform/bind/cancel");
      try {
        await button("取消").evaluate((el) => {
          el.click();
          el.click();
        });
        await pending;
        await expect(button("取消")).toBeDisabled();
        await page.keyboard.press("Escape");
        await expect(dialog).toBeVisible();
      } finally {
        release();
      }
      await expect(dialog).not.toBeVisible();
      expect(
        calls.filter((c) => c.path === "/platform/bind/cancel")
      ).toHaveLength(1);
      expect(
        calls.filter((c) => c.path === "/platform/bind/verificationMethod")
      ).toHaveLength(1);
    }
  );
}

test("LDAP credentials can be corrected without restarting DE verification", async ({
  page,
}) => {
  const options = { wrongLdap: true };
  const calls = await fixture(page, options);
  await page.goto("/");
  await begin(page, "LDAP");
  const name = page.getByLabel("目录账号", { exact: true });
  const password = page.getByLabel("目录密码", { exact: true });
  const verify = page.getByRole("button", {
    name: "验证目录账号",
    exact: true,
  });
  await name.fill("directory-synthetic");
  await password.fill("synthetic-wrong");
  await verify.click();
  await expect(
    page.getByText("LDAP 验证失败，请检查目录账号和密码。", { exact: true })
  ).toBeVisible();
  await expect(name).toHaveValue("directory-synthetic");
  await expect(password).toHaveValue("");
  await expect(verify).toBeEnabled();
  options.wrongLdap = false;
  await password.fill("synthetic-corrected");
  await verify.click();
  await expect(
    page.getByRole("button", { name: "确认绑定", exact: true })
  ).toBeEnabled();
  expect(calls.filter((c) => c.path.endsWith("/prepare"))).toHaveLength(1);
  expect(calls.filter((c) => c.path.endsWith("/exchange"))).toHaveLength(2);
  expect(
    calls.some((c) => c.path.endsWith("/cancel") || c.path.endsWith("/confirm"))
  ).toBe(false);
});

for (const [name, endpoint, messageKey, args, expected] of [
  [
    "企业微信",
    "wecom",
    "i18n_wecom_bind_ip",
    [],
    "可信 IP 配置。（错误码：60020）",
  ],
  ["企业微信", "wecom", "i18n_wecom_bind_code", ["41234"], "错误码：41234"],
  [
    "企业微信",
    "wecom",
    "i18n_wecom_bind_code",
    ["invalid-code"],
    "企业微信绑定失败，请稍后重试或联系管理员。",
  ],
  [
    "企业微信",
    "wecom",
    "i18n_wecom_bind_member",
    [],
    "当前账号不是该企业的成员，无法绑定。",
  ],
  [
    "企业微信",
    "wecom",
    undefined,
    [],
    "企业微信绑定失败，请稍后重试或联系管理员。",
  ],
  ["钉钉", "dingtalk", undefined, [], "钉钉绑定失败，请稍后重试或联系管理员。"],
  [
    "飞书",
    "lark",
    "i18n_bind_identity_missing",
    [],
    "未能获取飞书用户标识，请联系管理员检查应用授权。",
  ],
  [
    "国际飞书",
    "larksuite",
    "i18n_bind_identity_missing",
    [],
    "未能获取国际飞书用户标识，请联系管理员检查应用授权。",
  ],
  [
    "飞书",
    "lark",
    "i18n_platform_bind_invalid",
    [],
    "绑定请求无效或已过期，请重新发起绑定。",
  ],
]) {
  test(
    name + " callback notification " + messageKey + " " + args,
    async ({ page }) => {
      const calls = await fixture(page);
      await page.route("**/" + endpoint + "/bind", (route) =>
        route.fulfill({
          status: 502,
          json: {
            code: 60002,
            messageKey,
            args,
            msg: "private-detail https://example.invalid/debug?e=60020",
          },
        })
      );
      await page.goto("/");
      await page.getByRole("tab", { name: "办公平台", exact: true }).click();
      await begin(page, name);
      await page.getByRole("img", { name: "模拟平台二维码" }).waitFor();
      await page.goto(
        "/?state=de_bind_" + "S".repeat(43) + "&code=synthetic-office-code"
      );
      await expect(page).toHaveURL(
        "http://127.0.0.1:4203/#/user-center/index?tab=1"
      );
      await expect(page.getByText(expected)).toBeVisible();
      await expect(page.getByRole("tab", { name: "办公平台" })).toHaveAttribute(
        "aria-selected",
        "true"
      );
      await expect(page.locator(".binding-callback-error")).toHaveCount(0);
      await expect(page.getByText(/private-detail|invalid-code/)).toHaveCount(
        0
      );
      expect(
        await page.evaluate(() =>
          Object.keys(sessionStorage).filter(
            (k) =>
              k.startsWith("de-platform-bind:") || k === "de-binding-failure"
          )
        )
      ).toEqual([]);
      expect(
        calls.some(
          (c) => c.path.endsWith("/preview") || c.path.endsWith("/confirm")
        )
      ).toBe(false);
      await page.reload();
      await expect(page.locator(".account-binding")).toBeVisible();
      await expect(page.getByText(expected)).toHaveCount(0);
    }
  );
}

for (const refreshed of [false, true]) {
  test(
    "rejected CAS binding session with concurrent refresh=" + refreshed,
    async ({ page, context }) => {
      await fixture(page);
      await page.goto("/");
      await begin(page, "CAS");
      await page
        .getByRole("heading", { name: "模拟企业 SSO 登录页" })
        .waitFor();
      const other = await context.newPage();
      await fixture(other);
      await other.goto("/");
      await page.route("**/login/platformBinding/3", async (route) => {
        if (refreshed) {
          await other.evaluate(async () => {
            window.bindingFixture.ageSession();
            await window.bindingFixture.requestStatus();
          });
        }
        await route.fulfill({
          status: 401,
          json: {
            code: 20001,
            category: "UNAUTHENTICATED",
            msg: "private-detail",
          },
        });
      });
      await page.goto(
        "/casbi/?verified=1&state=de_bind_" + "S".repeat(43) + "#/login"
      );
      const target = refreshed ? "/user-center/index?tab=1" : "/login";
      await expect(page).toHaveURL("http://127.0.0.1:4203/#" + target);
      const message = refreshed
        ? "绑定请求无效或已过期，请重新发起绑定。"
        : "原 DE 登录会话已失效，请重新登录后发起绑定。";
      await expect(page.locator(".ed-message")).toHaveText([message]);
      expect(await other.evaluate(() => window.bindingFixture.read("/"))).toBe(
        refreshed ? "synthetic-renewed-session-1" : null
      );
      await other.close();
    }
  );
}
