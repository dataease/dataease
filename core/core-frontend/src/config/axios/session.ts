import axios from 'axios'
import { useCache } from '@/hooks/web/useCache'

const { wsCache, prefix } = useCache()
export const randomId = () =>
  Array.from(crypto.getRandomValues(new Uint8Array(16)), b => b.toString(16).padStart(2, '0')).join(
    ''
  )

// Only a confirmed authentication failure identifies the generation that was revoked.
// Logging out or starting another login always creates an unrelated generation.
export const revokedEpoch = (source: Credentials) =>
  'revoked:' + source.epoch + ':' + source.version
let handled: string
export const changeSession = (revoked?: Credentials) => {
  const next = revoked?.token ? revokedEpoch(revoked) : randomId()
  if (revoked?.token) handled = next
  wsCache.set('user.sessionEpoch', next)
  wsCache.delete('user.refreshVersion')
}

// Existing installations have no epoch until the first login or identity change.
export const epoch = (): string => wsCache.get('user.sessionEpoch') || 'legacy'
export const gatewayMessageKey = () => prefix + 'DE-GATEWAY-FLAG-' + epoch()

export function snapshot() {
  const proxy = wsCache.get('user.proxyInfo')
  return {
    epoch: epoch(),
    uid: wsCache.get('user.uid'),
    oid: wsCache.get('user.oid'),
    proxy: proxy?.proxy ? proxy.proxySecret : null,
    proxyOid: proxy?.proxyOid,
    token: wsCache.get('user.token'),
    version: wsCache.get('user.refreshVersion') || '',
    time: wsCache.get('user.time'),
    exp: wsCache.get('user.exp')
  }
}
export type Credentials = ReturnType<typeof snapshot>
export const sameIdentity = (a: Credentials, b: Credentials) =>
  a.epoch === b.epoch &&
  (!a.uid || a.uid === b.uid) &&
  (!a.oid || a.oid === b.oid) &&
  a.proxy === b.proxy &&
  a.proxyOid === b.proxyOid
export const unchanged = (a: Credentials, b: Credentials) =>
  sameIdentity(a, b) && a.token === b.token && a.version === b.version
export const renewed = (a: Credentials, b: Credentials) =>
  sameIdentity(a, b) &&
  !!b.token &&
  !!b.version &&
  !b.version.startsWith('writing:') &&
  a.version !== b.version

// The mobile PC route still loads the signed-in user's profile before opening the share.
export const sharePage = () => /^#\/(?:pc\/)?de-link\//.test(window.location.hash)
export const shareBootstrap = (url: string) =>
  window.location.hash.startsWith('#/de-link/') ||
  (sharePage() && /^\/?share\/(proxyInfo|validate)(?:\?|$)/.test(url))

export class RevocationPending extends Error {}

export async function followRevocation(
  source: Credentials,
  cancelled: () => boolean,
  waitForOwner = false
) {
  if (!source?.token) return
  const expected = revokedEpoch(source)
  // The sender reports denial before confirming it, then changes the epoch before removing the token.
  // Neither intermediate state alone authorizes a redirect.
  const deadline = performance.now() + 2000
  while (handled !== expected && !cancelled()) {
    const current = snapshot()
    if (current.epoch === expected && !current.token) {
      const { redirectRevokedPage } = await import('@/utils/logout')
      if (
        handled !== expected &&
        !cancelled() &&
        epoch() === expected &&
        !wsCache.get('user.token') &&
        redirectRevokedPage()
      )
        handled = expected
      return
    }
    if (
      performance.now() >= deadline ||
      current.token !== source.token ||
      (current.epoch !== expected && !(waitForOwner && unchanged(source, current)))
    )
      return
    await new Promise(resolve => window.setTimeout(resolve, 20))
  }
}

// Request metadata stays local to Axios. Never send it as headers or URL parameters.
const sent = new WeakMap<object, Credentials>()
export const remember = (config: object, current: Credentials) => sent.set(config, current)
export const original = (config?: object) => config && sent.get(config)
// Read the proxy from the same snapshot as X-DE-TOKEN, including an explicit absence.
export function requestProxy(config: object) {
  const credentials = original(config)
  if (credentials) return credentials.proxy
  const proxy = wsCache.get('user.proxyInfo')
  return proxy?.proxy ? proxy.proxySecret : null
}
export function assertCurrent(config: object) {
  const before = original(config)
  if (before && !unchanged(before, snapshot())) throw new axios.CanceledError('Session changed')
}
