import { onScopeDispose, ref } from 'vue'
import { useEventListener } from '@vueuse/core'
import { uuid } from 'vue-uuid'
import {
  cancelConversationOpening,
  closeConversation,
  openConversation,
  retryConversationExecution,
  startConversationExecution,
  stopConversationExecution,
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
import { conversationFailureReason } from '@/views/visualized/data/dataset/form/assistantFailure'
import { useI18n } from '@/hooks/web/useI18n'

export type VisualizationContext = NonNullable<
  Parameters<typeof openConversation>[0]['visualization']
> & {
  resourceId: string
}

export function useVisualizationConversation(
  onProgress?: (action: VisualizationContext['action'], page?: AiConversationEvents) => void,
  beforeExecution?: () => void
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
  let request: AbortController | undefined
  let executing: { sessionId: string; executionId: string } | undefined
  function release(id: string) {
    if (history?.sessionId === id) history = undefined
    const entry = sessions.get(id)
    if (!entry) return
    sessions.delete(id)
    if (![...sessions.values()].some(item => item.channel === entry.channel)) entry.channel.close()
    return closeConversation(id).catch(() => undefined)
  }
  function stop() {
    if (request) {
      editorId = uuid.v4()
      history = undefined
      request.abort()
    }
    request = undefined
    busy.value = false
    if (executing) {
      void stopConversationExecution(executing.sessionId, executing.executionId).catch(
        () => undefined
      )
      executing = undefined
    }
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
      const routed = visualization.action === 'route' || !!visualization.route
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
        const session = await openConversation(
          {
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
          },
          read.signal
        ).catch(error => {
          if (read.signal.aborted || uncertainResponse(error))
            void cancelConversationOpening(openKey).catch(() => undefined)
          throw error
        })
        sessionId = session.sessionId
        const channel = attach(session, visualization.canvasType)
        checkCurrent()
        const unsent = () => new Error(editorText('connection_failed_unsent'))
        // One recovery attempt before admission. Once submitted, only the shared delivery
        // protocol can decide whether a request was accepted, using its submission key.
        async function ensureBound() {
          for (let attempt = 0; attempt < 2 && !channel.closed; attempt++) {
            try {
              const connected = await channel.connect()
              checkCurrent()
              if (connected && (await channel.bind(session)) && channel.subscription) return
            } catch (error) {
              checkCurrent()
              if (attempt || channel.closed || !(lostBinding(error) || uncertainResponse(error)))
                throw error
            }
            checkCurrent()
          }
          checkCurrent()
          throw unsent()
        }
        await ensureBound()
        checkCurrent()
        async function submit(send: (subscription?: string) => Promise<AiConversationExecution>) {
          const run = await submitEditorExecution(channel, send, current, () => undefined)
          checkCurrent()
          return run
        }
        async function readAttempt(execution: AiConversationExecution) {
          if (read.signal.aborted) {
            void stopConversationExecution(session.sessionId, execution.executionId).catch(
              () => undefined
            )
            checkCurrent()
          }
          executing = { sessionId: session.sessionId, executionId: execution.executionId }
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
              if (temporaryReadConflict(error)) return false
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
        beforeExecution?.()
        const submissionKey = uuid.v4()
        let execution = await submit(subscription =>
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
        if (!execution) throw unsent()
        let terminal = await readAttempt(execution)
        const failureCode = (page?: AiConversationEvents) =>
          page?.events
            .slice()
            .reverse()
            .find(event => !!event.error)?.error ?? page?.recovery?.reason
        if (
          terminal?.status === 'FAILED' &&
          !visualization.checkLayout?.render &&
          terminal.retryEligible &&
          terminal.attemptId &&
          failureCode(terminal) === 'response_invalid'
        ) {
          // Keep the same task and user turn when the provider answered with an invalid plan.
          beforeExecution?.()
          const retryKey = uuid.v4()
          const attemptId = terminal.attemptId
          const failedExecution = execution
          const retry = await submit(subscription =>
            retryConversationExecution(
              session.sessionId,
              failedExecution.executionId,
              attemptId,
              retryKey,
              subscription,
              read.signal
            )
          )
          if (retry) {
            execution = retry
            terminal = await readAttempt(retry)
          }
        }
        if (terminal?.status !== 'COMPLETED' || !terminal.result?.visualization) {
          if (!terminal)
            void stopConversationExecution(sessionId, execution.executionId).catch(() => undefined)
          if (terminal?.status === 'CANCELLED') throw new Error(t('stopped'))
          const reason = failureCode(terminal)
          const message =
            reason === 'response_invalid'
              ? t('invalid_model_plan')
              : reason
              ? conversationFailureReason(reason)
              : t('failed')
          throw visualizationExecutionError(message, execution.executionId)
        }
        const proof: AuthoringProof = {
          sessionId,
          executionId: execution.executionId,
          contextVersion: session.contextVersion,
          draftVersion: terminal.result.draftVersion
        }
        return { plan: terminal.result.visualization, proof }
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
        executing = undefined
      }
      throw new Error(t('native_context_incomplete'))
    } catch (error) {
      if (sessionId) release(sessionId)
      throw visualizationAdmissionError(error)
    } finally {
      if (request === read) {
        busy.value = false
        executing = undefined
        request = undefined
      }
    }
  }
  function verify(context: VisualizationContext, plan: AuthoringPlan, proof: AuthoringProof) {
    return checkVisualizationApplication(proof, context, plan)
  }
  onScopeDispose(close)
  return { busy, generate, verify, stop, close, release }
}
