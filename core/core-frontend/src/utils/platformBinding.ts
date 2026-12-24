import type { Authorization } from '@/utils/oauth2Login'
import { useCache } from '@/hooks/web/useCache'

const PREFIX = 'de-platform-bind:'
export const BIND_NONCE_HEADER = 'X-DE-Bind-Nonce'
const STATE = /^de_bind_[A-Za-z0-9_-]{43}$/
const GATEWAY_PATHS: Record<number, string> = { 2: '/oidcbi/', 3: '/casbi/' }
export const bindingGatewayPath = (origin: number) => GATEWAY_PATHS[origin] || null
const RETURN_PATHS = ['/', ...Object.values(GATEWAY_PATHS)]

export interface PreparedBinding {
  state: string
  origin: number
  redirectUri: string
  returnPath: string
  expiresAt: number
  oauth2?: Pick<
    Authorization,
    'authEndpoint' | 'clientId' | 'scope' | 'codeChallenge' | 'codeChallengeMethod'
  >
  codeKey?: string
}

export interface PendingBinding extends PreparedBinding {
  nonce: string
}

export const bindingNonce = () => {
  const bytes = crypto.getRandomValues(new Uint8Array(32))
  return btoa(String.fromCharCode(...bytes))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '')
}

export const bindingReturnPath = () => {
  const path = window.location.pathname
  return RETURN_PATHS.find(item => item !== '/' && path.startsWith(item)) || '/'
}

export const saveBinding = (prepared: PreparedBinding, nonce: string) => {
  sessionStorage.setItem(PREFIX + prepared.state, JSON.stringify({ ...prepared, nonce }))
}

export const clearBindings = () => {
  Object.keys(sessionStorage)
    .filter(key => key.startsWith(PREFIX))
    .forEach(key => sessionStorage.removeItem(key))
}

export const clearBinding = (state: string) => {
  sessionStorage.removeItem(PREFIX + state)
}

// Some gateways replace the query. Only an explicit binding redirect may recover the state.
export const bindingCallbackState = () => {
  const state = new URLSearchParams(window.location.search).get('state')
  if (isBindingCallback(state)) return state
  if (bindingReturnPath() === '/') return null
  const hash = window.location.hash.slice(1)
  const target = hash.startsWith('/login?')
    ? new URLSearchParams(hash.slice(7)).get('redirect')
    : hash
  const prefix = '/user-center/index?bindState='
  if (!target?.startsWith(prefix)) return null
  const marker = target.slice(prefix.length)
  return STATE.test(marker) ? marker : null
}

export const pendingBinding = (state: string | null): PendingBinding | null => {
  if (!state || !STATE.test(state)) return null
  try {
    const value = JSON.parse(
      sessionStorage.getItem(PREFIX + state) || 'null'
    ) as PendingBinding | null
    if (
      value?.state === state &&
      [1, 2, 3, 4, 5, 6, 7, 9, 10].includes(value.origin) &&
      RETURN_PATHS.includes(value.returnPath) &&
      /^[A-Za-z0-9_-]{43}$/.test(value.nonce) &&
      value.expiresAt > Date.now()
    ) {
      return value
    }
  } catch {
    // Invalid local state must never trigger an exchange.
  }
  clearBinding(state)
  return null
}

// Recognize old callbacks only to reject them; never dispatch a provider from their contents.
const isBindingCallback = (state: string | null) =>
  !!state &&
  (STATE.test(state) ||
    /^fit2cloud-(dingtalk|larksuite|wecom|lark)-qr_de_bind(?:_path_(oidcbi|casbi))?$/.test(state))

export const bindingCallbackPath = (pending: PendingBinding) =>
  window.location.origin + pending.returnPath

// Read the initiating page's session without copying it into the SSO path's login cache.
const bindingTokenKey = (pending: PendingBinding) => {
  // useCache prefixes user.* with the current path. Only gateway callbacks
  // need an explicit key for the validated initiating path.
  const path = pending.returnPath
  const prefix = path === '/' ? 'de_v3_' : path.slice(1, -1) + '_'
  return path === bindingReturnPath() ? 'user.token' : prefix + 'user.token'
}

// A different tab may already have refreshed the initiating session.
export const discardRejectedBindingToken = (pending: PendingBinding, rejected: unknown) => {
  const { wsCache } = useCache()
  const key = bindingTokenKey(pending)
  if (typeof rejected === 'string' && rejected && wsCache.get(key) === rejected) wsCache.delete(key)
}

export const bindingSessionHeaders = (pending: PendingBinding): Record<string, string> => {
  const { wsCache } = useCache()
  const token = wsCache.get(bindingTokenKey(pending))
  return {
    [BIND_NONCE_HEADER]: pending.nonce,
    ...(typeof token === 'string' && token ? { 'X-DE-TOKEN': token } : {})
  }
}
