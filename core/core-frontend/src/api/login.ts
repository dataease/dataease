import type { RefreshAttempt } from '@/config/axios/refreshCoordinator'
import request from '@/config/axios'
import { beginPlatformLogin, clearPlatformLogin, platformLoginHeaders } from '@/utils/platformLogin'

export const loginApi = data => request.post({ url: '/login/localLogin', data })

export const queryDekey = () => request.get({ url: 'dekey' })

export const modelApi = () => request.get({ url: 'model' })

export interface Oauth2Exchange {
  token: string
  nonce: string
}

export const platformLoginApi = (origin: number, token = '', exchange?: Oauth2Exchange) => {
  if (origin === 9) {
    if (!exchange) return Promise.reject(new Error('Missing OAuth2 exchange'))
    return request.post({
      url: '/login/platformLogin/9',
      headers: { 'X-DE-TOKEN': exchange.token, 'X-DE-Platform-Nonce': exchange.nonce }
    })
  }
  const headers = platformLoginHeaders(token, origin)
  return request.post({ url: '/login/platformLogin/' + origin, headers }).finally(() => {
    clearPlatformLogin(headers)
  })
}

const platformPaths: Record<number, string> = {
  4: 'lark',
  5: 'dingtalk',
  6: 'wecom',
  7: 'larksuite',
  9: 'oauth2'
}

export const platformTokenApi = (
  origin: number,
  data: { code: string; state: string; encryptedNonce?: string },
  headers: Record<string, string> = beginPlatformLogin(origin)
) => {
  return request.post({ url: `/${platformPaths[origin]}/token`, data, headers }).catch(error => {
    if (origin !== 9) clearPlatformLogin(headers)
    throw error
  })
}

export const samlLoginApi = () => {
  const headers = beginPlatformLogin(10)
  return request.post({ url: '/saml/login', headers }).catch(error => {
    clearPlatformLogin(headers)
    throw error
  })
}

export const logoutApi = () => request.get({ url: '/logout' })

export const refreshApi = (time?: number, refreshAttempt?: RefreshAttempt) =>
  request.get({ url: '/login/refresh', params: { time }, refreshAttempt })

export const uiLoadApi = () => request.get({ url: '/sysParameter/ui' })

export const loginCategoryApi = () => request.get({ url: '/sysParameter/defaultLogin' })

export interface MfaData {
  enabled: boolean
  ready: boolean
  uid: string
  origin?: number
  challenge?: string
}

export const mfaQrApi = (mfa: MfaData) =>
  request.post({
    url: `/mfa/qr/${mfa.uid}`,
    headers: { 'X-DE-MFA-Challenge': mfa.challenge }
  })

export const mfaLoginApi = (mfa: MfaData, code: string) =>
  request.post({ url: '/mfa/login', data: { id: mfa.uid, code, challenge: mfa.challenge } })

export const mfaBindQrApi = () => request.get({ url: '/user/mfaQr' })

export const mfaBindApi = (code: string) => request.post({ url: '/user/mfaBind', data: { code } })

export interface SelfModifyPwdCredential {
  credential: string
  expiresAt: number
}

export const selfModifyPwdVerifyApi = (challenge: string, code: string) =>
  request.post<{ data: SelfModifyPwdCredential }>({
    url: '/login/selfModifyPwd/verify',
    data: { challenge, code }
  })

export const selfModifyPwdSaveApi = (credential: string, newPwd: string, confirmPwd: string) =>
  request.post({ url: '/login/selfModifyPwd/save', data: { credential, newPwd, confirmPwd } })

export const selfModifyPwdCancelApi = (credential: string) =>
  request.post({
    url: '/login/selfModifyPwd/cancel',
    data: { credential },
    handleErrorLocally: true
  })
