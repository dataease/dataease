import { createApp, h } from "vue";
import { setupStore } from "@/store";
import { useUserStoreWithOut } from "@/store/modules/user";
import { useCache } from "@/hooks/web/useCache";
import { service } from "@/config/axios/service";
import Desktop from "@/views/component/login/Handler.vue";
import Mobile from "@/views/component/login/MobileHandler.vue";
import ProxyExit from "@/views/component/proxy-warn/index.vue";

const user = useUserStoreWithOut();
const { wsCache } = useCache();
window.events = [];
const signalDone = () => setTimeout(() => (window.done = true), 0);
service.interceptors.response.use(
  (res) => {
    if (!Array.isArray(res.data)) signalDone();
    return res;
  },
  (error) => {
    window.cancelled = error.code === "ERR_CANCELED";
    signalDone();
    throw error;
  }
);
window.login = () => {
  user.setToken("synthetic");
  user.setUid("user");
  user.setTime(Date.now());
  user.setExp(Date.now() + 300000);
};
window.mount = (mode, block) => {
  if (block)
    window.beforeSign = (url) => {
      if (!url.endsWith("/status"))
        return new Promise((resolve) => (window.release = resolve));
    };
  if (mode === "proxy")
    user.setProxyInfo({ proxy: true, proxyOid: "org", proxySecret: "fixture" });
  const component = { desktop: Desktop, mobile: Mobile, proxy: ProxyExit }[
    mode
  ];
  // The desktop parent handles autoCallback, mobile hides the mask directly.
  const mask = document.createElement("div");
  mask.className = "platform-login-mask";
  mask.textContent = "Signing in";
  document.body.appendChild(mask);
  const app = createApp(component, {
    onAutoCallback: ({ preheat }) => {
      if (preheat === false) mask.style.display = "none";
    },
    onToMain: () => window.events.push("home"),
    onToMfa: () => window.events.push("mfa"),
    onMfaStart: () => window.events.push("mfa"),
  });
  app.component("ElButton", {
    render() {
      return h("button", this.$slots.default?.());
    },
  });
  setupStore(app);
  app.mount("#app");
};
window.state = () => ({
  callback: wsCache.get("user.token") === "callback",
  logged: !!wsCache.get("user.token"),
  proxy: !!wsCache.get("user.proxyInfo")?.proxy,
  uid: wsCache.get("user.uid"),
  epoch: wsCache.get("user.sessionEpoch"),
  events: window.events,
});
