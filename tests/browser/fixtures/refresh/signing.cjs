const { expect } = require("@playwright/test");
const { envelope, validSignature } = require("../hmac/synthetic-gateway.cjs");

// Register after business routes. Verify the final URL and method before forwarding
// to the controlled responses. Keep only counts, never request headers.
async function monitorSigning(context, enabled) {
  let exchanges = 0,
    checks = 0,
    invalid = 0,
    info = 0;
  await context.route("**/fixture/**", async (route) => {
    const req = route.request();
    const url = new URL(req.url());
    const ok = (data) => route.fulfill({ json: { code: 0, data } });
    if (url.pathname.endsWith("/sysParameter/requestTimeOut"))
      return route.fallback();
    if (url.pathname.endsWith("/xpackModel")) return ok(true);
    if (url.pathname.endsWith("/hmac/info")) {
      info++;
      return ok({ version: 2, enabled });
    }
    if (url.pathname.endsWith("/hmac/exchange")) {
      exchanges++;
      return ok(envelope(req));
    }
    const headers = await req.allHeaders();
    checks++;
    if (
      enabled
        ? !validSignature(req, url, headers)
        : headers.authorization || headers["x-date"]
    ) {
      invalid++;
      return route.fulfill({
        status: 401,
        json: { message: "signature rejected" },
      });
    }
    return route.fallback();
  });
  return {
    verify(total, clients) {
      expect({ checks, invalid, info, exchanges }).toEqual({
        checks: total,
        invalid: 0,
        info: clients,
        exchanges: enabled ? clients : 0,
      });
    },
  };
}
module.exports = { monitorSigning };
