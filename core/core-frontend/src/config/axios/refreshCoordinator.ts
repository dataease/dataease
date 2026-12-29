import { useCache } from '@/hooks/web/useCache'
import {
  type Credentials,
  RevocationPending,
  revokedEpoch,
  randomId,
  renewed,
  sameIdentity,
  snapshot,
  unchanged
} from './session'

const { prefix, wsCache } = useCache()
const namespace = prefix + 'refresh:'
const candidateLimit = 1500
const retention = 3000
const publishLimit = 2000
type State = 'abandoned' | 'candidate' | 'sending' | 'failed' | 'denied'
interface Attempt {
  id: string
  group: string
  state: State
  until: number
}
const groupOf = (source: Credentials) => source.epoch + ':' + source.version
const key = (item: Attempt) => namespace + item.id
const active = (item?: Attempt) =>
  (item?.state === 'candidate' || item?.state === 'sending') && item.until > Date.now()
const fields = ['exp', 'time', 'token'] as const
const pause = (ms: number) => new Promise<void>(resolve => window.setTimeout(resolve, ms))

function read(name: string): Attempt | undefined {
  const raw = localStorage.getItem(name)
  if (!raw) return
  try {
    const item: Attempt = JSON.parse(raw)
    if (item && key(item) === name && Number.isFinite(item.until)) return item
  } catch {
    // Ignore malformed coordination records. They never provide credentials.
  }
}

// Only elections and authentication failures enumerate keys, never the normal request path.
function attempts(group: string) {
  const now = Date.now()
  const result: Attempt[] = []
  for (const name of Object.keys(localStorage)) {
    if (!name.startsWith(namespace)) continue
    const item = read(name)
    if (!item) continue
    if (item.until + retention <= now) {
      localStorage.removeItem(name)
    } else if (item.group === group && (item.until > now || item.state === 'sending')) {
      result.push(item)
    }
  }
  // A sender takes precedence. Break simultaneous candidacies by id.
  const running = result.filter(active).sort((a, b) => {
    if (a.state !== b.state) return a.state === 'sending' ? -1 : 1
    return a.id.localeCompare(b.id)
  })[0]
  return { all: result, running }
}

export async function published(source: Credentials, signal?: AbortSignal) {
  const deadline = Date.now() + publishLimit
  let current = snapshot()
  while (
    current.epoch === source.epoch &&
    current.version.startsWith('writing:') &&
    !signal?.aborted &&
    Date.now() < deadline
  ) {
    await pause(20)
    current = snapshot()
  }
  return current
}

// A crash between writes can leave a partial credential set. Never use it for a request.
export function abandonedWrite(current: Credentials) {
  if (!current.version.startsWith('writing:')) return false
  const attempt = read(namespace + current.version.slice('writing:'.length))
  return (
    !(attempt?.state === 'sending' && attempt.until > Date.now()) && unchanged(current, snapshot())
  )
}

function waitBudget() {
  const seconds = Number(window._de_get_time_out)
  return (Number.isFinite(seconds) && seconds > 0 ? seconds : 60) * 1000 + 5000
}

async function waitFor(item: Attempt, source: Credentials, signal?: AbortSignal) {
  const deadline = performance.now() + waitBudget() + candidateLimit
  let wake: () => void
  const notify = (event: StorageEvent) => {
    if (event.key === key(item) || event.key === prefix + 'user.refreshVersion') wake?.()
  }
  const resume = () => wake?.()
  window.addEventListener('storage', notify)
  window.addEventListener('pageshow', resume)
  signal?.addEventListener('abort', resume)
  try {
    while (!signal?.aborted && performance.now() < deadline) {
      const current = read(key(item))
      if (!active(current) || !unchanged(source, snapshot())) return
      await new Promise<void>(resolve => {
        const timer = window.setTimeout(resolve, Math.min(300, current.until - Date.now()))
        wake = () => {
          window.clearTimeout(timer)
          resolve()
        }
      })
    }
  } finally {
    window.removeEventListener('storage', notify)
    window.removeEventListener('pageshow', resume)
    signal?.removeEventListener('abort', resume)
  }
}

// Each contender owns only its own record. A suspended tab cannot overwrite another sender.
export class RefreshAttempt {
  private item: Attempt
  private shared: boolean
  #source: Credentials
  constructor(source: Credentials, shared = true) {
    this.shared = shared
    this.#source = source
    this.item = {
      id: randomId(),
      group: groupOf(source),
      state: 'candidate',
      until: 0
    }
  }
  private write(state: State, ttl: number) {
    this.item = { ...this.item, state, until: Date.now() + ttl }
    if (this.shared) localStorage.setItem(key(this.item), JSON.stringify(this.item))
  }
  private owns(state: State) {
    const item = this.shared ? read(key(this.item)) : this.item
    return item?.state === state && item.until > Date.now()
  }
  valid(current = snapshot()) {
    return this.owns('sending') && unchanged(this.#source, current)
  }
  finish(state: 'abandoned' | 'failed' | 'denied') {
    if (!this.owns('sending')) return false
    this.write(state, retention)
    return true
  }
  async elect(timeout: number) {
    try {
      this.write('candidate', candidateLimit)
    } catch {
      // Only the first registration may fall back to a page-local election.
      this.shared = false
    }
    if (this.shared) {
      await pause(10 + Math.random() * 50)
      const { running } = attempts(this.item.group)
      if (
        running?.id !== this.item.id ||
        !this.owns('candidate') ||
        !unchanged(this.#source, snapshot())
      ) {
        localStorage.removeItem(key(this.item))
        return false
      }
    }
    this.write('sending', timeout)
    return true
  }
  publish(token: string, exp: number) {
    if (!this.valid()) return
    const source = this.#source
    const next = { ...source, token, exp, time: Date.now(), version: this.item.id }
    const marker = 'writing:' + next.version
    const writing = (value: Credentials) => value.version === marker && sameIdentity(source, value)
    // web-storage-cache can silently fail. Publish a version only after a complete readback.
    const commit = (before: Credentials, target: Credentials) => {
      for (const field of fields) {
        if (before[field] !== target[field]) wsCache.set('user.' + field, target[field])
      }
      const actual = snapshot()
      if (!writing(actual) || fields.some(k => actual[k] !== target[k]))
        throw new Error('Incomplete refresh')
      wsCache.set('user.refreshVersion', target.version)
      if (wsCache.get('user.refreshVersion') !== target.version)
        throw new Error('Refresh storage unavailable')
    }
    this.write('sending', publishLimit)
    if (!this.valid()) return
    wsCache.set('user.refreshVersion', marker)
    try {
      const current = snapshot()
      if (!writing(current) || current.token !== source.token) throw new Error('Session changed')
      commit(current, next)
    } catch (error) {
      const current = snapshot()
      if (writing(current)) {
        // Never roll back another sender's observable result.
        if (fields.every(k => current[k] === source[k] || current[k] === next[k]))
          commit(current, source)
        else wsCache.delete('user.refreshVersion')
      }
      throw error
    }
    // The published version is the success signal.
    if (this.shared) localStorage.removeItem(key(this.item))
  }
}

export async function coordinate(
  source: Credentials,
  send: (attempt: RefreshAttempt) => Promise<void>
) {
  const timeout = waitBudget()
  const group = groupOf(source)
  let failure: unknown
  let denied = false
  const senders = new Set<string>()
  const deadline = performance.now() + (timeout + candidateLimit) * 2
  for (let round = 0; round < 8 && performance.now() < deadline; round++) {
    const current = await published(source)
    if (renewed(source, current)) return current
    if (!unchanged(source, current)) break
    let contenders: ReturnType<typeof attempts>
    try {
      contenders = attempts(group)
    } catch (error) {
      if (round !== 0) throw error
    }
    const { all = [], running } = contenders ?? {}
    if (running) {
      if (running.state === 'sending') senders.add(running.id)
      if (senders.size > 2) break
      await waitFor(running, source)
      continue
    }
    denied = all.length > 0 && all.every(item => item.state === 'denied')
    if (
      senders.size >= 2 ||
      all.some(a => a.state === 'failed' || a.state === 'denied') ||
      all.length > 1
    )
      break
    const attempt = new RefreshAttempt(source, !!contenders)
    if (!(await attempt.elect(timeout))) continue
    const close = () => attempt.finish('abandoned')
    window.addEventListener('pagehide', close)
    try {
      await send(attempt)
    } catch (error) {
      failure = error
    } finally {
      window.removeEventListener('pagehide', close)
      attempt.finish('failed')
    }
    break
  }
  // The sender may have published between our snapshot and the terminal record read.
  const latest = await published(source)
  if (renewed(source, latest)) return latest
  if (!failure && (denied || latest.epoch === revokedEpoch(source)))
    throw new RevocationPending('Session ended')
  throw failure ?? new Error('Token refresh did not complete')
}

// End our own attempt first so that two rejected refreshes never wait for one another.
export async function settleFailure(
  source: Credentials,
  attempt?: RefreshAttempt,
  signal?: AbortSignal
) {
  if (attempt && !attempt.finish('denied')) return false
  for (let i = 0; i < 4; i++) {
    const current = await published(source, signal)
    if (signal?.aborted || !unchanged(source, current)) return false
    const { all, running } = attempts(groupOf(source))
    if (!running) return all.every(a => a.state === 'denied')
    await waitFor(running, source, signal)
  }
  return false
}
