import zh from "@/locales/zh-CN";
import { configHandler } from "@/config/axios/refresh";
import { ElMessage } from "element-plus-secondary";
export const useI18n = () => ({
  t: (key, args = []) => {
    const value =
      key.split(".").reduce((result, part) => result?.[part], zh) || key;
    return value.replace(/\{(\d+)\}/g, (_, index) => args[index]);
  },
});
export const ensureDekey = () => Promise.resolve();
export const rsaEncryp = (value) => "encrypted:" + value;
export const isLink = () => false;
export const getQueryString = (key) =>
  new URLSearchParams(location.search).get(key);
export const isLarkPlatform = () =>
  !!getQueryString("state") && !!getQueryString("code");
export const isPlatformClient = () => false;
export const checkPlatform = () => false;
export const invalidateDefaultSettings = () => {};
const call = async (method, options) => {
  const configured = await configHandler({
    url: options.url,
    headers: { ...options.headers },
  });
  const response = await fetch(options.url, {
    method,
    headers: { "Content-Type": "application/json", ...configured.headers },
    body: method === "POST" ? JSON.stringify(options.data) : undefined,
  });
  const data = await response.json();
  if (!response.ok || data.code) {
    const local = options.handleErrorLocally;
    if (!(typeof local === "function" ? local(data) : local))
      ElMessage.error(data.msg || "模拟验证失败");
    throw Object.assign(new Error(data.msg), {
      code: data.code,
      messageKey: data.messageKey,
      category: data.category,
      config: configured,
      response: { data },
    });
  }
  return data;
};
export default {
  get: (options) => call("GET", options),
  post: (options) => call("POST", options),
};

export const isMobile = () => false;
export const isInIframe = () => false;
export const useNProgress = () => ({ start() {}, done() {} });
export const usePageLoading = () => ({ loadStart() {}, loadDone() {} });
export const useLoading = () => ({ open() {} });
export const getRoleRouters = () => {
  throw new Error("Callback must not load menus");
};
export const getCachedDefaultSettings = () => ({});
export const cleanPlatformFlag = () => false;
export const Icon = { render: () => null };
export const CustomPassword = { render: () => null };
