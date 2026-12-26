import { createApp, h, ref } from "vue";
import ElementPlus from "element-plus-secondary";
import "element-plus-secondary/dist/index.css";
import AccountBinding from "@/views/menu/user-center/AccountBinding.vue";
import Callback from "@/views/component/menu-handler/UcenterHandler.vue";
import MobileHandler from "@/views/component/login/MobileHandler.vue";
import Login from "@/views/login/index.vue";
import "@/permission";
import router from "@/router";
import { logoutHandler } from "@/utils/logout.ts";
import { prepareOauth2Login, exchangeOauth2Token } from "@/utils/oauth2Login";
import request from "@/config/axios";
import { useCache } from "@/hooks/web/useCache";
import { bindingCallbackState } from "@/utils/platformBinding";
import BasicEdit from "@/views/system/parameter/basic/BasicEdit.vue";
const settings = new URLSearchParams(location.search).has("settings");
const cache = useCache().wsCache;
// Model the real path-scoped login cache, rather than assuming a session on every URL.
const loginEntry = location.hash.split("?")[0] === "#/login";
if (!loginEntry && !bindingCallbackState() && !cache.get("user.token")) {
  cache.set("user.token", "synthetic-original-session");
  cache.set("user.exp", Date.now() + 3600000);
  cache.set("user.time", Date.now());
}
window.bindingFixture = {
  logoutHandler,
  prepareOauth2Login,
  exchangeOauth2Token,
  otherTabLogin() {
    cache.set("user.token", "other-tab-session");
    cache.set("user.exp", Date.now() - 1);
  },
  ageSession() {
    cache.set("user.time", Date.now() - 100000);
    cache.set("user.exp", Date.now() + 3600000);
    sessionStorage.setItem("allow-synthetic-refresh", "1");
  },
  requestStatus: () => request.get({ url: "/setting/authentication/status" }),
  read(path) {
    const prefix = {
      "/": "de_v3_",
      "/casbi/": "casbi_",
      "/oidcbi/": "oidcbi_",
    };
    return cache.get(prefix[path] + "user.token");
  },
};
let loginPage = false;
if (bindingCallbackState() || loginEntry) {
  const fullPath = location.hash.slice(1);
  let path = fullPath.split("?")[0] || "/workbranch/index";
  await window.bindingGuard(
    { path, fullPath: fullPath || path, query: {} },
    {},
    (value) => {
      if (!value) return;
      const target = typeof value === "string" ? value : value.path;
      path = target.split("?")[0];
      history.replaceState(
        null,
        "",
        location.pathname + location.search + "#" + target
      );
    }
  );
  loginPage = path === "/login";
  // Model setupI18n's request before the callback component mounts.
  if (sessionStorage.getItem("allow-synthetic-refresh")) {
    await request.get({ url: "/sysParameter/i18nOptions" });
  }
}

if (loginPage || location.hash.startsWith("#/user-center/")) {
  await router.replace(location.hash.slice(1));
}
const app = createApp({
  setup() {
    const editor = ref();
    return () =>
      settings
        ? h("div", [
            h(
              "button",
              {
                onClick: () =>
                  editor.value.edit(
                    [
                      {
                        pkey: "basic.localLoginScope",
                        pval: "all",
                        type: "text",
                        sort: 10,
                      },
                      {
                        pkey: "basic.defaultLogin",
                        pval: "0",
                        type: "text",
                        sort: 9,
                      },
                    ],
                    [],
                    [],
                    [{ value: "0", label: "普通登录" }],
                    [],
                    [],
                    "登录设置",
                    ["localLoginScope", "defaultLogin"]
                  ),
              },
              "编辑登录设置"
            ),
            h(BasicEdit, { ref: editor }),
          ])
        : location.search.includes("mobile-login")
        ? h(MobileHandler, {
            onToMfa: (mfa) => (window.mfaOrigin = mfa.origin),
          })
        : loginPage
        ? h(Login)
        : bindingCallbackState()
        ? h(Callback)
        : h("main", { style: "max-width:864px;margin:24px auto" }, [
            h(Callback),
            h(AccountBinding, {
              name: "合成用户",
              account: "synthetic-local",
              origin:
                new URLSearchParams(location.search).get("origin") === "null"
                  ? null
                  : Number(
                      new URLSearchParams(location.search).get("origin") || 0
                    ),
            }),
          ]);
  },
});
app.use(ElementPlus, { namespace: "ed" }).mount("#app");
