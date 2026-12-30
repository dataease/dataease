import axios from 'axios'
import { isOauth2LoginRequest } from '@/utils/platformLogin'
import { useCache } from '@/hooks/web/useCache'
import { refreshApi } from '@/api/login'
import { useUserStoreWithOut } from '@/store/modules/user'
import { abandonedWrite, coordinate, published } from './refreshCoordinator'
import {
  type Credentials,
  followRevocation,
  RevocationPending,
  remember,
  snapshot,
  unchanged
} from './session'
const { wsCache } = useCache()
const userStore = useUserStoreWithOut()

let pending: { source: Credentials; result: Promise<Credentials> } | undefined
function refresh(source: Credentials) {
  if (pending && unchanged(pending.source, source)) return pending.result
  const result = coordinate(source, async attempt => {
    const res = await refreshApi(Date.now(), attempt)
    const rawExp = res?.data?.exp
    const exp = typeof rawExp === 'string' ? Number(rawExp) : rawExp
    if (
      typeof res?.data?.token !== 'string' ||
      !res.data.token ||
      !Number.isSafeInteger(exp) ||
      // Only numeric zero disables automatic refresh. Keep positive numeric strings compatible.
      (rawExp !== 0 && exp <= 0)
    )
      throw new Error('Invalid refresh response')
    attempt.publish(res.data.token, exp)
  })
    .then(updated => {
      if (!unchanged(updated, snapshot())) throw new axios.CanceledError('Session changed')
      userStore.syncCredentials(updated.token, updated.exp, updated.time)
      return updated
    })
    .finally(() => {
      if (pending?.result === result) pending = undefined
    })
  pending = { source, result }
  return result
}

export const configHandler = config => {
  const current = snapshot()
  if (config.requestEpoch && config.requestEpoch !== current.epoch)
    throw new axios.CanceledError('Session changed')
  if (isOauth2LoginRequest(config.url) || wsCache.get('app.desktop')) return config
  if (config.refreshAttempt && !config.refreshAttempt.valid(current))
    throw new axios.CanceledError('Refresh expired')
  const signal = config.queryRequest?.signal || config.signal
  if (current.version.startsWith('writing:')) {
    return published(current, signal).then(latest => {
      config.cancelToken?.throwIfRequested()
      if (signal?.aborted) throw new axios.CanceledError('Canceled')
      if (
        latest.epoch === current.epoch &&
        latest.version === current.version &&
        abandonedWrite(latest)
      ) {
        userStore.clear()
        userStore.$reset()
        window.location.reload()
      }
      if (latest.epoch !== current.epoch || latest.version.startsWith('writing:'))
        throw new axios.CanceledError('Incomplete refresh')
      return configHandler(config)
    })
  }
  const apply = (credentials: Credentials) => {
    remember(config, credentials)
    if (credentials.token) config.headers['X-DE-TOKEN'] = credentials.token
    return config
  }
  const expired =
    current.exp &&
    (current.time ? Date.now() - current.time > 90000 : current.exp - Date.now() < 10000)
  if (!current.token || !expired || config.url.includes('/login/refresh')) return apply(current)

  config.cancelToken?.throwIfRequested()
  if (signal?.aborted) throw new axios.CanceledError('Canceled')
  const result = refresh(current)
  const failed = async (error: unknown) => {
    if (error instanceof RevocationPending)
      await followRevocation(current, () => !!signal?.aborted || !!config.cancelToken?.reason, true)
    throw error
  }
  if (!signal && !config.cancelToken) return result.then(apply, failed)

  // Cancel this caller only. Other requests still share the same refresh.
  let cancel: () => void
  const cancelled = new Promise<never>((_, reject) => {
    cancel = () => reject(new axios.CanceledError('Canceled'))
    signal?.addEventListener('abort', cancel, { once: true })
    config.cancelToken?.subscribe(cancel)
  })
  return Promise.race([result, cancelled])
    .finally(() => {
      signal?.removeEventListener('abort', cancel)
      config.cancelToken?.unsubscribe(cancel)
    })
    .then(apply, failed)
}
