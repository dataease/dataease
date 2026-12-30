import { useCache } from "@/hooks/web/useCache";
const writes = (key) => (value) => {
  if (!sessionStorage.getItem("allow-synthetic-refresh"))
    throw new Error("Binding must not switch users");
  useCache().wsCache.set("user." + key, value);
};
export function useUserStoreWithOut() {
  return {
    clear() {},
    $reset() {},
    getUid: 101,
    syncCredentials() {},
    setToken: writes("token"),
    setExp: writes("exp"),
    setTime: writes("time"),
  };
}

export const useAppStoreWithOut = () => ({
  getDekey: "binding-fixture-public-key",
  getXpackValid: true,
  setAppModel() {},
  setXpackValid() {},
});
export const usePermissionStoreWithOut = () => ({
  getAddRouters: [],
  clear() {},
  $reset() {},
  getIsAddRouters: true,
  setCurrentPath() {},
});
export const interactiveStoreWithOut = () => ({ clear() {}, $reset() {} });
export const useAppearanceStoreWithOut = () => ({
  setAppearance() {},
  setFontList() {},
});
export const useEmbedded = () => ({});
export const pathValid = () => true;
export const getFirstAuthMenu = () => null;
