const noop = () => {};
export const ElMessage = Object.assign(() => {}, { error: noop }),
  ElMessageBox = {},
  tryShowLoading = noop,
  tryHideLoading = noop,
  isErrorToastRecentlyShown = noop,
  markErrorToastShown = noop,
  usePermissionStoreWithOut = () => ({
    getAddRouters: [{ name: "private" }],
    $reset: () => {
      window.permissionReset = true;
    },
  }),
  interactiveStoreWithOut = () => ({ $reset: noop }),
  onI18nReady = noop,
  useI18n = () => ({ t: (x) => x }),
  clearConfigRequestCaches = noop,
  clearResourceImages = noop,
  clearBindings = noop,
  useLocaleStoreWithOut = () => ({
    getLocaleMap: [{ lang: "zh-CN" }, { lang: "en" }],
    getCurrentLocale: { lang: "zh-CN" },
    setLang: noop,
    setCurrentLocale: noop,
  }),
  i18n = { global: { locale: { value: "zh-CN" }, setLocaleMessage: noop } },
  setHtmlPageLang = (language) => {
    document.documentElement.lang = language;
  },
  loadLocaleMessages = async (locale) => {
    if (window.delayLocale) await window.delayLocale(locale);
    return { locale, messages: {} };
  },
  requireSwitchLanguage = async (language) => language;
export default {
  currentRoute: { value: { path: "/401", fullPath: "/401" } },
  removeRoute: (name) => {
    window.removedRoute = name;
  },
  push: (target) => {
    (window.redirects ||= []).push(target);
    window.redirected = true;
  },
};
