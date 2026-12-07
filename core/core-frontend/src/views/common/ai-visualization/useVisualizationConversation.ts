import { onScopeDispose, ref } from 'vue'
import { uuid } from 'vue-uuid'
import {
  cancelConversationOpening,
  closeConversation,
  openConversation,
  retryConversationExecution,
  startConversationExecution,
  stopConversationExecution,
  type AiConversationExecution,
  type AiConversationEvents
} from '@/api/aiConversation'
import {
  createEditorConnection,
  editorSessionFailure,
  followConversation,
  submitEditorExecution,
  uncertainResponse
} from '@/api/aiConversationDelivery'
import { checkVisualizationApplication, visualizationExecutionError } from '@/api/aiVisualization'
import type { AuthoringPlan, AuthoringProof } from '@/api/visualization/authoringTypes'
import { isRequestError } from '@/config/axios/error'
import { conversationFailureReason } from '@/views/visualized/data/dataset/form/assistantFailure'
import { useI18n } from '@/hooks/web/useI18n'

export type VisualizationContext = NonNullable<
  Parameters<typeof openConversation>[0]['visualization']
> & {
  resourceId: string
}

export function useVisualizationConversation() {
  const { t } = useI18n('ai_authoring')
  const { t: editorText } = useI18n('ai_conversation')
  const busy = ref(false)
  const dialogueEditorId = uuid.v4()
  let editorId = dialogueEditorId
  let history: { scope: string; sessionId: string } | undefined
  const sessions = new Map<string, ReturnType<typeof createEditorConnection>>()
  let request: AbortController | undefined
  let executing: { sessionId: string; executionId: string } | undefined
  function release(id: string) {
    if (history?.sessionId === id) history = undefined
    const channel = sessions.get(id)
    if (!channel) return
    sessions.delete(id)
    if (![...sessions.values()].includes(channel)) channel.close()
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
    let sessionId: string | undefined
    const checkCurrent = () => {
      if (read.signal.aborted || request !== read)
        throw new DOMException(t('stopped'), 'AbortError')
    }
    try {
      const { resourceId, ...visualization } = context
      const scope = JSON.stringify([
        resourceId,
        visualization.canvasType,
        visualization.action,
        visualization.targetId
      ])
      const previousSessionId =
        !visualization.dialogue &&
        visualization.action !== 'check' &&
        visualization.action !== 'layout' &&
        scope === history?.scope
          ? history.sessionId
          : undefined
      history = undefined
      const reads: NonNullable<VisualizationContext['nativeReads']> = [
        ...(visualization.nativeReads || [])
      ]
      if (
        visualization.nativeEdit &&
        Object.hasOwn(visualization.nativeEdit.canvas, '/outerParams') &&
        /外部参[数數]|外部參數|external\s+parameters?|outerParams/i.test(text) &&
        !reads.some(read => read.scope === 'canvasStyleData' && read.section === 'outerParams')
      ) {
        // External parameters are stored outside the canvas. Load their authorized options as
        // soon as the user names them; every other control can still be read on demand.
        reads.push({ scope: 'canvasStyleData', section: 'outerParams' })
      }
      async function ask() {
        const previous = reads.length ? undefined : previousSessionId
        const openKey = uuid.v4()
        const session = await openConversation({
          scene: 'visualization-design',
          resourceId,
          visualization: {
            ...visualization,
            purpose: visualization.purpose || text,
            ...(reads.length ? { nativeReads: reads } : {})
          },
          previousSessionId: previous,
          editorId: visualization.dialogue ? dialogueEditorId : editorId,
          sql: '',
          openKey
        }).catch(error => {
          if (uncertainResponse(error))
            void cancelConversationOpening(openKey).catch(() => undefined)
          throw error
        })
        sessionId = session.sessionId
        // Continuations share an editor activity. Independent frozen drafts retain their own
        // authenticated channel until the panel releases their preview or dialogue proof.
        const channel = (previous && sessions.get(previous)) || createEditorConnection()
        sessions.set(sessionId, channel)
        checkCurrent()
        const unsent = () => new Error(editorText('connection_failed_unsent'))
        if (!(await channel.connect())) {
          checkCurrent()
          throw unsent()
        }
        checkCurrent()
        if (!(await channel.bind(session))) {
          checkCurrent()
          throw unsent()
        }
        checkCurrent()
        async function submit(send: (subscription?: string) => Promise<AiConversationExecution>) {
          const run = await submitEditorExecution(channel, send, read.signal, () => undefined)
          if (run) return run
          checkCurrent()
          throw unsent()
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
            cursor: () => cursor,
            readFirst: true,
            modelDeadline: execution.deadline,
            recovering: () => undefined,
            terminalReadError: error => {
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
              cursor = page.cursor
              if (page.status !== 'RUNNING') terminal = page
            }
          })
          checkCurrent()
          return terminal
        }
        const submissionKey = uuid.v4()
        let execution = await submit(subscription =>
          startConversationExecution(
            session.sessionId,
            session.contextVersion,
            text,
            submissionKey,
            undefined,
            subscription
          )
        )
        let terminal = await readAttempt(execution)
        const failureCode = (page?: AiConversationEvents) =>
          page?.events
            .slice()
            .reverse()
            .find(event => !!event.error)?.error ?? page?.recovery?.reason
        if (
          terminal?.status === 'FAILED' &&
          terminal.retryEligible &&
          terminal.attemptId &&
          failureCode(terminal) === 'response_invalid'
        ) {
          // Keep the same task and user turn when the provider answered with an invalid plan.
          const retryKey = uuid.v4()
          const attemptId = terminal.attemptId
          execution = await submit(subscription =>
            retryConversationExecution(
              session.sessionId,
              execution.executionId,
              attemptId,
              retryKey,
              subscription
            )
          )
          terminal = await readAttempt(execution)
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
      throw error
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
