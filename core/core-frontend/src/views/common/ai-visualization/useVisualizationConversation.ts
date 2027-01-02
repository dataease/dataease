import { onScopeDispose, ref } from 'vue'
import { useEventListener } from '@vueuse/core'
import { uuid } from 'vue-uuid'
import {
  cancelConversationOpening,
  closeConversation,
  openConversation,
  retryConversationExecution,
  startConversationExecution,
  type AiConversationExecution,
  type AiConversationSession,
  type AiConversationEvents
} from '@/api/aiConversation'
import {
  conversationActive,
  createEditorConnection,
  editorSessionFailure,
  followConversation,
  lostBinding,
  submitEditorExecution,
  temporaryReadConflict,
  uncertainResponse
} from '@/api/aiConversationDelivery'
import {
  checkVisualizationApplication,
  visualizationAdmissionError,
  visualizationExecutionError
} from '@/api/aiVisualization'
import type { AuthoringPlan, AuthoringProof } from '@/api/visualization/authoringTypes'
import { isRequestError } from '@/config/axios/error'
import { rejectedAdmission } from '@/api/aiService'
import { conversationFailureReason } from '@/views/visualized/data/dataset/form/assistantFailure'
import { useI18n } from '@/hooks/web/useI18n'
import {
  failureCode,
  recoverableProposal,
  recoverVisualizationRequest,
  waitForRecovery,
  type VisualizationRecovery
} from './visualizationRecovery'

export type VisualizationContext = NonNullable<
  Parameters<typeof openConversation>[0]['visualization']
> & {
  resourceId: string
}

export function useVisualizationConversation(
  onProgress?: (
    action: VisualizationContext['action'],
    page?: AiConversationEvents,
    recovery?: VisualizationRecovery
  ) => void,
  beforeExecution?: (context: VisualizationContext) => void
) {
  const { t } = useI18n('ai_authoring')
  const { t: editorText } = useI18n('ai_conversation')
  const busy = ref(false)
  const dialogueEditorId = uuid.v4()
  let editorId = dialogueEditorId
  let history: { scope: string; sessionId: string } | undefined
  type Connection = ReturnType<typeof createEditorConnection>
  const sessions = new Map<
    string,
    { session: AiConversationSession; channel: Connection; scope: string }
  >()
  function attach(session: AiConversationSession, canvasType: VisualizationContext['canvasType']) {
    // Per editor instance, never shared across tabs. A proof outlives its temporary route or
    // layout session but must not reserve another editor socket for the next six turns.
    const scope = JSON.stringify([session.editorId, session.resourceId, canvasType])
    const retained = () => Array.from(sessions.values()).filter(entry => entry.scope === scope)
    const active = retained().find(entry => !entry.channel.closed)
    const channel =
      active?.channel ??
      createEditorConnection(undefined, undefined, () => retained().map(entry => entry.session))
    sessions.set(session.sessionId, { session, channel, scope })
    return channel
  }
  const wake = () => {
    for (const channel of new Set(Array.from(sessions.values(), entry => entry.channel)))
      channel.wake()
  }
  useEventListener(window, 'online', wake)
  useEventListener(document, 'visibilitychange', () => {
    if (!document.hidden) wake()
  })
  const checks = new Map<AbortController, string>()
  let request: AbortController | undefined
  let activeSession: string | undefined
  function release(id: string, exiting = false, cancelled = false) {
    if (activeSession === id) activeSession = undefined
    for (const [check, owner] of checks) if (id === owner) check.abort()
    if (history?.sessionId === id) history = undefined
    const entry = sessions.get(id)
    if (!entry) return
    sessions.delete(id)
    if (![...sessions.values()].some(item => item.channel === entry.channel)) entry.channel.close()
    return closeConversation(id, cancelled, exiting).catch(() => undefined)
  }
  function cancel(exiting: boolean) {
    for (const check of checks.keys()) check.abort()
    if (request) {
      editorId = uuid.v4()
      history = undefined
      request.abort()
    }
    request = undefined
    busy.value = false
    // Closing a one-shot session terminates its active run atomically.
    // Sending a separate stop in parallel raced the close on fast replies.
    if (activeSession) void release(activeSession, exiting, true)
  }
  function stop() {
    cancel(false)
  }
  function close() {
    stop()
    for (const id of sessions.keys()) release(id)
  }
  async function generate(context: VisualizationContext, text: string) {
    stop()
    const read = new AbortController()
    request = read
    busy.value = true
    onProgress?.(context.action)
    let sessionId: string | undefined
    const current = () => !read.signal.aborted && request === read
    const recovering = (stage: VisualizationRecovery) => {
      if (current()) onProgress?.(context.action, undefined, stage)
    }
    const reconnect = () => recovering('reconnect')
    const checkCurrent = () => {
      if (!current()) throw new DOMException(t('stopped'), 'AbortError')
    }
    try {
      const { resourceId, ...visualization } = context
      const scope = JSON.stringify([
        resourceId,
        visualization.canvasType,
        visualization.action,
        visualization.targetId
      ])
      const routed =
        visualization.action === 'guide' ||
        visualization.action === 'route' ||
        visualization.action === 'illustrate' ||
        !!visualization.route
      const previousSessionId =
        !routed &&
        !visualization.dialogue &&
        visualization.action !== 'check' &&
        visualization.action !== 'layout' &&
        visualization.action !== 'arrange' &&
        scope === history?.scope
          ? history.sessionId
          : undefined
      history = undefined
      const reads: NonNullable<VisualizationContext['nativeReads']> = [
        ...(visualization.nativeReads || [])
      ]
      async function ask() {
        const previous = reads.length ? undefined : previousSessionId
        const openKey = uuid.v4()
        const opening: Parameters<typeof openConversation>[0] = {
          scene: 'visualization-design',
          resourceId,
          visualization: {
            ...visualization,
            purpose: visualization.purpose || text,
            ...(reads.length ? { nativeReads: reads } : {})
          },
          previousSessionId: previous,
          editorId: routed || visualization.dialogue ? dialogueEditorId : editorId,
          sql: '',
          openKey
        }
        const session = await recoverVisualizationRequest(
          () => openConversation(opening, read.signal),
          read.signal,
          reconnect,
          visualization.creative?.reference ? 'referenceOpen' : 'read'
        ).catch(error => {
          if (read.signal.aborted || uncertainResponse(error))
            void cancelConversationOpening(openKey).catch(() => undefined)
          throw error
        })
        sessionId = session.sessionId
        const channel = attach(session, visualization.canvasType)
        checkCurrent()
        activeSession = sessionId
        const unsent = () => new Error(editorText('connection_failed_unsent'))
        // Before admission a lost binding can be rebuilt without starting a model run.
        async function ensureBound() {
          for (let attempt = 0; attempt < 3 && !channel.closed; attempt++) {
            if (attempt) {
              reconnect()
              await waitForRecovery(attempt * 500, read.signal)
            }
            try {
              const connected = await channel.connect()
              checkCurrent()
              if (connected && (await channel.bind(session)) && channel.subscription) return
            } catch (error) {
              checkCurrent()
              if (
                attempt === 2 ||
                channel.closed ||
                editorSessionFailure(error) ||
                !(lostBinding(error) || uncertainResponse(error))
              )
                throw error
            }
            checkCurrent()
          }
          checkCurrent()
          throw unsent()
        }
        await ensureBound()
        checkCurrent()
        async function submit(
          send: (key: string, subscription?: string) => Promise<AiConversationExecution>
        ) {
          let key = uuid.v4()
          let until = Infinity
          for (let attempt = 0; attempt < 3; attempt++) {
            if (attempt) {
              reconnect()
              await waitForRecovery(attempt * 500, read.signal)
              await ensureBound()
            }
            checkCurrent()
            if (Date.now() >= until) throw new Error(t('unconfirmed_submission'))
            const original = channel.subscription
            try {
              // On a lost receipt the shared transport only checks the same key, without
              // a subscription. Never admit a second run while the first is uncertain.
              const run = await submitEditorExecution(
                channel,
                subscription => send(key, subscription),
                () => current() && Date.now() < until,
                () => {
                  until = Math.min(until, Date.now() + 30000)
                  reconnect()
                }
              )
              checkCurrent()
              if (run) return run
              if (Date.now() >= until) throw new Error(t('unconfirmed_submission'))
              // A replaced binding excluded the old submission. Keep its idempotency key.
            } catch (error) {
              checkCurrent()
              // The server records refusals by key. Only an explicit refusal due to a
              // disconnected editor permits a new one. Never retry permissions or quotas.
              if (
                editorSessionFailure(error) ||
                !lostBinding(error) ||
                !rejectedAdmission(error) ||
                attempt === 2
              )
                throw error
              channel.rejected(original)
              key = uuid.v4()
            }
          }
          throw unsent()
        }
        async function readAttempt(execution: AiConversationExecution) {
          checkCurrent()
          let cursor = 0
          let terminal: AiConversationEvents | undefined
          await followConversation({
            session,
            executionId: execution.executionId,
            signal: read.signal,
            canSubscribe: () => !!channel.subscription,
            cursor: () => cursor,
            readFirst: true,
            phaseDeadline: execution.deadline,
            recovering: () => undefined,
            terminalReadError: error => {
              if (
                !editorSessionFailure(error) &&
                (temporaryReadConflict(error) || uncertainResponse(error))
              ) {
                reconnect()
                return false
              }
              const status = isRequestError(error) && error.response?.status
              return (
                !!editorSessionFailure(error) ||
                Boolean(
                  status &&
                    status >= 400 &&
                    status < 500 &&
                    status !== 429 &&
                    !uncertainResponse(error)
                )
              )
            },
            update: page => {
              if (
                page.sessionId !== sessionId ||
                page.executionId !== execution.executionId ||
                page.contextVersion !== session.contextVersion
              )
                return
              if (current()) onProgress?.(context.action, page)
              channel.receivedEvents(page.sessionId)
              cursor = page.cursor
              if (!conversationActive(page.status)) terminal = page
            }
          })
          checkCurrent()
          return terminal
        }
        // A transport reconnect reuses the submission key. Count only a new model execution.
        beforeExecution?.(context)
        let execution = await submit((submissionKey, subscription) =>
          startConversationExecution(
            session.sessionId,
            session.contextVersion,
            text,
            submissionKey,
            undefined,
            subscription,
            read.signal
          )
        )
        let terminal = await readAttempt(execution)
        for (
          let retries = 0;
          // An image grant is single-use. The caller can restage the original
          // after checking access, but this execution must not replay its id.
          terminal?.attemptId &&
          !visualization.checkLayout?.render &&
          !visualization.creative?.previewId;
          retries++
        ) {
          const recovery = recoverableProposal(terminal, retries)
          if (!recovery) break
          beforeExecution?.(context)
          recovering(recovery)
          if (recovery === 'serviceRetry') await waitForRecovery(1000, read.signal)
          await ensureBound()
          checkCurrent()
          const attemptId = terminal.attemptId
          const failedExecution = execution
          execution = await submit((retryKey, subscription) =>
            retryConversationExecution(
              session.sessionId,
              failedExecution.executionId,
              attemptId,
              retryKey,
              subscription,
              read.signal
            )
          )
          terminal = await readAttempt(execution)
        }
        if (terminal?.status !== 'COMPLETED' || !terminal.result?.visualization) {
          if (terminal?.status === 'CANCELLED') throw new Error(t('stopped'))
          const reason = failureCode(terminal)
          const specialist = visualization.route?.specialist
          const stage =
            visualization.action === 'layout' &&
            specialist &&
            ['compose', 'filters', 'interactions', 'style'].includes(specialist)
              ? specialist
              : visualization.action
          const message = !terminal
            ? t('unconfirmed_submission')
            : reason === 'response_invalid'
            ? t('invalid_stage', { stage: t('chat.steps.' + stage) })
            : reason
            ? conversationFailureReason(reason)
            : t('failed')
          throw visualizationExecutionError(message, execution.executionId, reason)
        }
        // The capability probe gets a new foreground window. Derive the
        // duration from server times only, independent of client clock skew.
        const start = terminal.startedAt ?? execution.startedAt
        const end = terminal.deadline ?? execution.deadline
        const proof: AuthoringProof = {
          reviewTimeoutMs: start && end > start ? end - start : undefined,
          sessionId,
          executionId: execution.executionId,
          contextVersion: session.contextVersion,
          draftVersion: terminal.result.draftVersion
        }
        return { plan: terminal.result.visualization, proof, analysis: terminal.result.analysis }
      }
      const requested = new Set(
        reads.map(item => JSON.stringify([item.scope, item.id ?? null, item.section]))
      )
      for (let round = 0; round < 4; round++) {
        checkCurrent()
        const reply = await ask()
        checkCurrent()
        const more = reply.plan.contextReads
        if (!more?.length) {
          history = { scope, sessionId: reply.proof.sessionId }
          return reply
        }
        if (!visualization.nativeEdit) break
        const count = reads.length
        for (const item of more) {
          const key = JSON.stringify([item.scope, item.id ?? null, item.section])
          if (!requested.has(key)) {
            requested.add(key)
            reads.push(item)
          }
        }
        if (reads.length === count) break
        // Reopen against the same frozen editor state. Only the authorized field groups grow.
        await release(reply.proof.sessionId)
        checkCurrent()
      }
      throw new Error(t('native_context_incomplete'))
    } catch (error) {
      if (sessionId) release(sessionId, false, read.signal.aborted)
      if (uncertainResponse(error) && !editorSessionFailure(error) && !rejectedAdmission(error))
        throw new Error(t('connection_exhausted'))
      throw visualizationAdmissionError(error)
    } finally {
      if (request === read) {
        busy.value = false
        activeSession = undefined
        request = undefined
      }
    }
  }
  async function verify(context: VisualizationContext, plan: AuthoringPlan, proof: AuthoringProof) {
    // This endpoint only validates the proof. The editor still applies the preview once.
    const check = new AbortController()
    checks.set(check, proof.sessionId)
    try {
      return await recoverVisualizationRequest(
        () => checkVisualizationApplication(proof, context, plan, check.signal),
        check.signal,
        () => onProgress?.(context.action, undefined, 'reconnect')
      )
    } catch (error) {
      if (uncertainResponse(error) && !editorSessionFailure(error))
        throw new Error(t('connection_exhausted'))
      throw error
    } finally {
      checks.delete(check)
    }
  }
  onScopeDispose(close)
  // A closed tab does not dispose Vue. Leave a page in the browser back/forward
  // cache alone so it can resume the same editor activity.
  useEventListener(window, 'pagehide', event => {
    if (event.persisted) return
    cancel(true)
    for (const id of sessions.keys()) void release(id, true)
  })
  return { busy, generate, verify, stop, close, release }
}
