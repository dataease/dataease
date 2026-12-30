import request from '@/config/axios'
import { platformTokenApi } from '@/api/login'
import { newPlatformNonce, prunePlatformLogins } from '@/utils/platformLogin'
import { ensureDekey, rsaEncryp } from '@/utils/encryption'

const PREFIX = 'de-oauth2-authorization:'
const STATE = /^fit2clouddeoauth2[A-Za-z0-9_-]{43}$/
const TTL = 5 * 60 * 1000

interface PendingAuthorization {
  encryptedNonce: string
  codeKey?: string
  expiresAt: number
}

export interface Authorization {
  state: string
  authEndpoint: string
  clientId: string
  scope: string
  redirectUri: string
  codeKey?: string
  codeChallenge?: string
  codeChallengeMethod?: string
}

export const normalizeOauth2CodeKey = (key?: string) => (key && key !== 'null' ? key : 'code')

export const oauth2AuthorizationUrl = (data: Authorization) => {
  const url = new URL(data.authEndpoint)
  if (!['https:', 'http:'].includes(url.protocol)) throw new Error('Invalid OAuth2 endpoint')
  url.searchParams.set('response_type', 'code')
  url.searchParams.set('client_id', data.clientId)
  // Accept legacy encoded separators without double-encoding them in URLSearchParams.
  url.searchParams.set('scope', data.scope.replace(/%20/g, ' '))
  url.searchParams.set('state', data.state)
  url.searchParams.set('redirect_uri', data.redirectUri)
  if (data.codeChallenge) {
    if (data.codeChallengeMethod !== 'S256') throw new Error('Invalid PKCE method')
    url.searchParams.set('code_challenge', data.codeChallenge)
    url.searchParams.set('code_challenge_method', 'S256')
  } else {
    url.searchParams.delete('code_challenge')
    url.searchParams.delete('code_challenge_method')
  }
  return url.toString()
}

const pending = (state: string): PendingAuthorization | null => {
  if (!STATE.test(state)) return null
  try {
    const value = JSON.parse(localStorage.getItem(PREFIX + state) || 'null')
    if (
      value?.expiresAt > Date.now() &&
      (value.codeKey === undefined || typeof value.codeKey === 'string') &&
      typeof value.encryptedNonce === 'string' &&
      /^v2\.[A-Za-z0-9+/]+=*$/.test(value.encryptedNonce) &&
      !value.headers
    )
      return value
  } catch {
    // Invalid local transactions must never start an exchange.
  }
  localStorage.removeItem(PREFIX + state)
  return null
}

export const prepareOauth2Login = async (): Promise<string> => {
  Object.keys(localStorage)
    .filter(key => key.startsWith(PREFIX))
    .forEach(key => {
      pending(key.slice(PREFIX.length))
    })
  prunePlatformLogins()
  // A cached public key can outlive a deployment key rotation.
  await ensureDekey(true)
  const nonce = newPlatformNonce()
  const encryptedNonce = rsaEncryp(nonce)
  const res = await request.get({
    url: '/oauth2/auth',
    headers: { 'X-DE-Platform-Nonce': nonce }
  })
  const data = res.data as Authorization
  if (!data || !STATE.test(data.state)) throw new Error('Invalid OAuth2 authorization')
  const url = oauth2AuthorizationUrl(data)
  // Only a custom callback parameter name needs to survive the redirect.
  const name = data.codeKey
  if (name != null && typeof name !== 'string') throw new Error('Invalid OAuth2 callback parameter')
  localStorage.setItem(
    PREFIX + data.state,
    JSON.stringify({
      encryptedNonce,
      codeKey: name && name !== 'code' && name !== 'null' ? name : undefined,
      expiresAt: Date.now() + TTL
    } satisfies PendingAuthorization)
  )
  return url
}

export const cancelOauth2Login = (state: string) => {
  if (STATE.test(state)) localStorage.removeItem(PREFIX + state)
}

export const oauth2CodeKey = (state: string): string =>
  normalizeOauth2CodeKey(pending(state)?.codeKey)

export const exchangeOauth2Token = async (code: string, state: string) => {
  prunePlatformLogins()
  const transaction = pending(state)
  cancelOauth2Login(state)
  if (!code || !transaction) throw new Error('Invalid or expired OAuth2 authorization')
  // This second nonce and the platform token live only until the final login request.
  const nonce = newPlatformNonce()
  const res = await platformTokenApi(
    9,
    { code, state, encryptedNonce: transaction.encryptedNonce },
    { 'X-DE-Platform-Nonce': nonce }
  )
  const token = res.data?.token
  if (typeof token !== 'string' || !token) throw new Error('Invalid OAuth2 platform token')
  return { token, nonce }
}
