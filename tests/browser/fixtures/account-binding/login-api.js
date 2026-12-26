import * as login from "@/api/login.ts";
export { queryDekey } from "@/api/login.ts";
export const refreshApi = () => {
  if (!sessionStorage.getItem("allow-synthetic-refresh"))
    throw new Error("Binding must retain its initiating session");
  const count = Number(sessionStorage.getItem("synthetic-refresh-count") || 0);
  sessionStorage.setItem("synthetic-refresh-count", String(count + 1));
  return Promise.resolve({
    data: {
      token: "synthetic-renewed-session-" + (count + 1),
      exp: Date.now() + 3600000,
    },
  });
};
export const logoutHandler = () => {};
export const loadClient = () => false;
export const LoginCategory = {};
export const platformLoginApi = (origin, ...args) => {
  if (origin === 9) return login.platformLoginApi(origin, ...args);
  if (sessionStorage.getItem("mock-normal-login")) {
    sessionStorage.setItem("observed-login", String(origin));
    return new Promise(() => {});
  }
  throw new Error("Binding must not perform normal SSO login");
};
export const platformTokenApi = (origin, ...args) =>
  origin === 9
    ? login.platformTokenApi(origin, ...args)
    : platformLoginApi(origin);
export const loginCategoryApi = () => Promise.resolve({ data: 0 });

export const loginApi = platformLoginApi;
