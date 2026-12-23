import { ref } from 'vue'
import zh from '@/locales/zh-CN'
export const events = { tokens: [], routes: [], invalid: 0, mfa: 0 }
window.loginEvents = events
export const useI18n = () => ({
  t: (key, args = []) => {
    const value = key.split('.').reduce((v, k) => v?.[k], zh) || key
    return value.replace(/\{(\d+)\}/g, (_, i) => args[i])
  },
})
export const useCache = () => ({ wsCache: { delete() {} } })
export const useAppStoreWithOut = () => ({
  getXpackValid: !new URLSearchParams(location.search).has('community'),
})
export const useAppearanceStoreWithOut = () => ({})
export const useUserStoreWithOut = () => ({
  setToken: (value) => events.tokens.push(value),
  setExp() {},
  setTime() {},
})
export const ensureDekey = () => Promise.resolve()
export const rsaEncryp = (value) => value
export const cleanPlatformFlag = () => {}
export const clearLoginSession = () => {}
export const logoutHandler = () => {}
export const loginApi = async (data) =>
  (
    await fetch('/fixture-login', {
      method: 'POST',
      body: JSON.stringify(data),
    })
  ).json()
export default {
  currentRoute: ref({ query: {} }),
  push: (value) => events.routes.push(value),
}

export const revealSensitive = () => {
  throw new Error('Not available in login fixture')
}

async function post(url, data) {
  const result = await (
    await fetch(url, { method: 'POST', body: JSON.stringify(data) })
  ).json()
  if (result.code && result.code !== 0) throw new Error(result.msg)
  return result
}
export const selfModifyPwdVerifyApi = (challenge, code) =>
  post('/login/selfModifyPwd/verify', { challenge, code })
export const selfModifyPwdSaveApi = (credential, newPwd, confirmPwd) =>
  post('/login/selfModifyPwd/save', { credential, newPwd, confirmPwd })
export const selfModifyPwdCancelApi = (credential) =>
  post('/login/selfModifyPwd/cancel', { credential })
