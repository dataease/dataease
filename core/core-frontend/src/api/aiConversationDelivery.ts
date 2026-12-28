import {
  bindConversationSubscription,
  obsoleteAuthentication,
  bindEditorSubscription,
  checkEditorSession,
  getConversationEvents,
  type AiConversationEvents,
  type AiConversationSession
} from './aiConversation'
import { subscribeConversationSocket } from '@/websocket/conversation'
import { isRequestError } from '@/config/axios/error'
import { rejectedAdmission } from './aiService'

// A proxy 404 or a different node cannot confirm what happened to the original editor.
export function editorSessionFailure(error: unknown) {
  if (!isRequestError(error)) return
  const key = 'messageKey' in error ? error.messageKey : undefined
  const status = error.response?.status
  if (status === 401 || status === 403 || key === 'i18n_ai_scope_changed') return 'denied'
  if (status === 404 && key === 'i18n_ai_editor_ended') return 'ended'
}

export const uncertainResponse = (error: unknown) => {
  if (!isRequestError(error)) return false
  if (!error.response) {
    const code = 'transportCode' in error ? error.transportCode : error.code
    return ['ERR_NETWORK', 'ECONNABORTED', 'ETIMEDOUT', 'ECONNRESET'].includes(String(code))
  }
  // A generic server or gateway error cannot settle an earlier submission, even
  // when it carries a translated message key. Preserve explicit AI decisions.
  if ('messageKey' in error && error.messageKey?.startsWith('i18n_ai_'))
    return error.messageKey === 'i18n_ai_execution_route_unavailable'
  const status = error.response.status
  return [404, 408, 429].includes(status) || status >= 500
}

// Permission checks can conflict during a concurrent change without settling admission.
export const temporaryReadConflict = (error: unknown) =>
  isRequestError(error) &&
  error.response?.status === 409 &&
  'messageKey' in error &&
  error.messageKey === 'i18n_error_conflict'

export const lostBinding = (error: unknown) =>
  isRequestError(error) &&
  'messageKey' in error &&
  error.messageKey === 'i18n_ai_editor_disconnected'

const wait = (ms: number) => new Promise(resolve => window.setTimeout(resolve, ms))

// Only the first request may start a model run. Without the binding, the same POST
// can retrieve an accepted execution by key even while WebSocket is unavailable.
export async function submitEditorExecution<T>(
  channel: ReturnType<typeof createEditorConnection>,
  submit: (subscription?: string) => Promise<T>,
  current: () => boolean,
  uncertain: () => void,
  disabled?: (error: unknown) => boolean
): Promise<T | undefined> {
  const original = channel.subscription
  if (!original) return
  let checking = false
  let delay = 250
  while (current()) {
    const replaced = channel.subscription && channel.subscription !== original
    try {
      const run = await submit(checking ? undefined : original)
      return current() ? run : undefined
    } catch (error) {
      if (!current()) return
      if (rejectedAdmission(error)) throw error
      if (disabled?.(error)) {
        // Only a refusal of the original submission proves that nothing was accepted.
        if (!checking) return
      } else if (lostBinding(error)) {
        // A lookup can overtake the original POST. A newer authenticated binding
        // excludes that POST before we check again and return the draft as unsent.
        channel.rejected(original)
        if (!checking || replaced) return
      } else if (!uncertainResponse(error) && !(checking && temporaryReadConflict(error)))
        throw error
      if (!checking) uncertain()
      checking = true
      await wait(delay)
      delay = Math.min(2000, delay * 2)
    }
  }
}

const recoveryLimit = 5 * 60_000
const reconnectDelay = (elapsed: number) =>
  elapsed < 10_000 ? 2000 : elapsed < 30_000 ? 5000 : elapsed < 60_000 ? 10_000 : 15_000

// An editor owns a private subscription independently of each answer's delivery.
export function createEditorConnection(
  changed?: (online: boolean, error?: unknown) => void,
  timedOut?: () => void,
  retainedSessions?: () => AiConversationSession[]
) {
  let session: AiConversationSession | undefined
  let socket: ReturnType<typeof subscribeConversationSocket>
  let pending: Promise<boolean> | undefined
  let finish: ((ready: boolean) => void) | undefined
  let challenge: string | undefined
  let binding: AbortController | undefined
  let subscription: string | undefined
  let timer: number | undefined
  let closed = false
  let generation = 0
  let offlineSince: number | undefined
  let checkTimer: number | undefined
  let checking: AbortController | undefined
  let lastEvents = -Infinity

  const clearRecovery = () => {
    offlineSince = undefined
    window.clearTimeout(checkTimer)
    checking?.abort()
    checking = undefined
    lastEvents = -Infinity
  }
  const detach = () => {
    generation++
    window.clearTimeout(timer)
    binding?.abort()
    subscription = challenge = undefined
    socket?.close()
    socket = undefined
    finish?.(false)
    pending = undefined
  }
  const close = () => {
    closed = true
    clearRecovery()
    detach()
  }
  // Check wall time on wake and on replies too. Browsers can suspend all timers in a hidden tab.
  const expired = () => {
    if (offlineSince === undefined || Date.now() - offlineSince < recoveryLimit) return false
    close()
    timedOut?.()
    return true
  }
  const check = (due: number) => {
    if (offlineSince === undefined || expired()) return
    const elapsed = Date.now() - offlineSince
    if (elapsed < due) {
      checkTimer = window.setTimeout(() => check(due), due - elapsed)
      return
    }
    // Schedule from the original loss, skipping missed checks after sleep. The last tick expires
    // recovery even when an HTTP request or a WebSocket handshake is still pending.
    const next = Math.min(recoveryLimit, (Math.floor(elapsed / 60_000) + 1) * 60_000)
    checkTimer = window.setTimeout(() => check(next), next - elapsed)
    checking?.abort()
    const target = retainedSessions ? retainedSessions().at(-1) : session
    if (!target || Date.now() - lastEvents < 5000) return
    const read = new AbortController()
    checking = read
    // A successful read confirms existence only. Only the editor binding can restore sending.
    void checkEditorSession(target, read.signal).catch(error => {
      const latest = retainedSessions ? retainedSessions().at(-1) : session
      if (!read.signal.aborted && latest === target && editorSessionFailure(error)) drop(error)
    })
  }
  const drop = (error?: unknown, tokenRenewed = false) => {
    if (closed) return
    if (editorSessionFailure(error)) close()
    else {
      if (expired()) return
      detach()
      if (offlineSince === undefined) {
        offlineSince = Date.now()
        checkTimer = window.setTimeout(() => check(5000), 5000)
      }
      // Let the shared socket detach all editors before any of them subscribes again.
      const delay = tokenRenewed ? 0 : reconnectDelay(Date.now() - offlineSince)
      timer = window.setTimeout(connect, delay)
    }
    changed?.(false, error)
  }
  const bind = async (target: AiConversationSession) => {
    if (closed || expired()) return false
    // Reconnection may already have authenticated the newest retained session.
    if (retainedSessions && subscription && session?.sessionId === target.sessionId) return true
    session = target
    binding?.abort()
    subscription = undefined
    if (!challenge) return false
    const read = new AbortController()
    binding = read
    try {
      await bindEditorSubscription(target, challenge, read.signal)
      if (read.signal.aborted || expired()) return false
      clearRecovery()
      subscription = challenge
      finish?.(true)
      changed?.(true)
      return true
    } catch (error) {
      if (read.signal.aborted) return false
      if (await obsoleteAuthentication(error, read.signal)) {
        drop(undefined, true)
        return false
      }
      if (read.signal.aborted) return false
      drop(error)
      throw error
    }
  }
  function connect(): Promise<boolean> {
    if (closed || expired()) return Promise.resolve(false)
    if (pending) return pending
    const current = ++generation
    const ready = new Promise<boolean>(resolve => (finish = resolve))
    pending = ready
    window.clearTimeout(timer)
    timer = window.setTimeout(drop, 10000)
    socket = subscribeConversationSocket(
      async body => {
        if (current !== generation || expired()) return
        try {
          const frame = JSON.parse(body)
          if (frame.denied) return drop()
          window.clearTimeout(timer)
          timer = window.setTimeout(drop, 12000)
          if (frame.heartbeat && challenge) return socket?.received(challenge)
          if (challenge || typeof frame.subscription !== 'string' || !frame.subscription)
            return drop()
          challenge = frame.subscription
          if (session) {
            // A temporary routing session may already have been released. Restore the latest live
            // editor first. Each older canvas receipt must independently pass the usual HTTP bind.
            const retained = retainedSessions?.()
            const target = retained?.at(-1) ?? session
            if (await bind(target)) {
              const key = subscription
              const signal = binding?.signal
              if (key && signal && retained && retained.length > 1) {
                // Expired history must neither authorize nor disable the active editor.
                await Promise.allSettled(
                  retained.slice(0, -1).map(item => bindEditorSubscription(item, key, signal))
                )
              }
            }
            return
          }
          // The first handshake has no existing conversation to restore.
          clearRecovery()
          finish?.(true)
          changed?.(true)
        } catch (error) {
          if (current === generation) drop(error)
        }
      },
      tokenRenewed => {
        if (current === generation) drop(undefined, tokenRenewed)
      },
      '/app/ai/conversation/session'
    )
    if (!socket) drop()
    return ready
  }
  return {
    connect,
    bind,
    wake() {
      if (offlineSince !== undefined) void connect()
    },
    receivedEvents(id: string) {
      if (offlineSince !== undefined && session?.sessionId === id) lastEvents = Date.now()
    },
    rejected(key?: string) {
      if (key && key === subscription) drop()
    },
    get closed() {
      return closed
    },
    get subscription() {
      return subscription
    },
    close
  }
}

type Notice = { subscription: string } | { read: true; executionId: string } | { denied: true }
type Frame = Notice | AiConversationEvents

export const conversationActive = (status: string) => status === 'QUEUED' || status === 'RUNNING'

export interface ConversationDelivery {
  session: AiConversationSession
  executionId: string
  cursor: () => number
  update: (page: AiConversationEvents) => void
  signal: AbortSignal
}

// The callback is private to the STOMP session/subscription. HTTP binds it to one verified execution.
export function followConversationSocket(options: ConversationDelivery): Promise<boolean> {
  const { session, executionId, signal, update, cursor } = options
  return new Promise((resolve, reject) => {
    if (signal.aborted) return resolve(true)
    let closed = false
    let binding: string | undefined
    let lastReceipt = 0
    let timer: number
    const read = new AbortController()
    const finish = (done: boolean, error?: unknown) => {
      if (closed) return
      closed = true
      read.abort()
      signal.removeEventListener('abort', abort)
      window.clearTimeout(timer)
      subscription?.close()
      if (error !== undefined) reject(error)
      else resolve(done)
    }
    const abort = () => finish(true)
    const deadline = (ms: number) => {
      window.clearTimeout(timer)
      timer = window.setTimeout(() => finish(false), ms)
    }
    const catchUp = () =>
      getConversationEvents(session.sessionId, executionId, cursor(), read.signal)
    const receive = async (frame: Frame) => {
      if (closed) return
      if ('subscription' in frame) {
        binding = frame.subscription
        await bindConversationSubscription(
          session,
          executionId,
          frame.subscription,
          cursor(),
          read.signal
        )
        return
      }
      let page: AiConversationEvents
      if ('denied' in frame) {
        // An authenticated read distinguishes loss of permission from loss of this socket route.
        page = await catchUp()
      } else {
        if (frame.executionId !== executionId) return
        if ('read' in frame) page = await catchUp()
        else {
          if (
            frame.sessionId !== session.sessionId ||
            frame.contextVersion !== session.contextVersion
          )
            return
          if (frame.cursor < cursor()) return
          const events: AiConversationEvents['events'] = []
          let last = cursor()
          for (const event of [...frame.events].sort((a, b) => a.sequence - b.sequence)) {
            if (event.sequence <= last) continue
            if (event.sequence !== last + 1) break
            events.push(event)
            last = event.sequence
          }
          page = last !== frame.cursor ? await catchUp() : { ...frame, events }
        }
      }
      if (closed || page.cursor < cursor()) return
      try {
        update(page)
      } catch (error) {
        // The editor rejected this page. A transport fallback would read the same context again.
        return finish(false, error)
      }
      if (!conversationActive(page.status)) finish(true)
      else if ('denied' in frame) finish(false)
      else if (binding && Date.now() - lastReceipt >= 3000) {
        lastReceipt = Date.now()
        subscription?.received(binding)
      }
    }
    // Serialize initial catch-up, push batches and gap reads so a late response cannot rewind a turn.
    let handling = Promise.resolve()
    const subscription = subscribeConversationSocket(
      body => {
        if (closed) return
        deadline(8500)
        handling = handling
          .then(() => receive(JSON.parse(body)))
          .catch(async error => {
            if (await obsoleteAuthentication(error, read.signal)) return finish(false)
            finish(false, editorSessionFailure(error) ? error : undefined)
          })
      },
      () => finish(false)
    )
    if (!subscription) return finish(false)
    signal.addEventListener('abort', abort, { once: true })
    deadline(2500)
  })
}

// Only a successful authenticated read confirms the state of a disconnected execution.
interface ConversationRecovery extends ConversationDelivery {
  canSubscribe: () => boolean
  phaseDeadline?: number
  readFirst: boolean
  recovering: (value: boolean) => void
  terminalReadError: (error: unknown) => boolean
}

export async function followConversation(options: ConversationRecovery): Promise<boolean> {
  const { readFirst, recovering, terminalReadError } = options
  const { session, executionId, cursor, signal } = options
  let deadline = options.phaseDeadline
  const update = (page: AiConversationEvents) => {
    options.update(page)
    deadline = page.deadline ?? deadline
  }
  const socket = () =>
    followConversationSocket({
      ...options,
      update: page => {
        recovering(false)
        update(page)
      }
    })
  if (!readFirst && options.canSubscribe() && (await socket())) return true
  let disconnectedAt = Date.now()
  let nextSocket = disconnectedAt + 4000
  let delay = 500
  recovering(true)
  while (!signal.aborted) {
    const read = new AbortController()
    const abort = () => read.abort()
    signal.addEventListener('abort', abort, { once: true })
    const timer = window.setTimeout(abort, 2500)
    const after = cursor()
    let page: AiConversationEvents
    try {
      page = await getConversationEvents(session.sessionId, executionId, after, read.signal)
    } catch (error) {
      if (signal.aborted) return true
      if (terminalReadError(error)) throw error
      recovering(true)
      const remaining = Math.min(disconnectedAt + 30000, deadline || Infinity) - Date.now()
      if (remaining <= 0) return false
      delay = Math.min(2000, delay * 2)
      await wait(Math.min(delay, remaining))
      continue
    } finally {
      window.clearTimeout(timer)
      signal.removeEventListener('abort', abort)
    }
    if (signal.aborted) return true
    recovering(false)
    update(page)
    if (!conversationActive(page.status)) return true
    disconnectedAt = Date.now()
    delay = page.cursor > after ? 500 : Math.min(2000, delay * 2)
    if (Date.now() >= nextSocket && options.canSubscribe()) {
      if (await socket()) return true
      disconnectedAt = Date.now()
      nextSocket = disconnectedAt + 4000
      recovering(true)
      continue
    }
    await wait(delay)
  }
  return true
}
