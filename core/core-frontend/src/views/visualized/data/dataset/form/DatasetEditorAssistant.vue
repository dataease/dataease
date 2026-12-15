<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Lexer } from 'marked'
import { uuid } from 'vue-uuid'
import AssistantConversationPanel from '@/components/assistant/AssistantConversationPanel.vue'
import AssistantReference from '@/components/assistant/AssistantReference.vue'
import AssistantProcess from './AssistantProcess.vue'
import AssistantSqlEvidence from './AssistantSqlEvidence.vue'
import AssistantAnswer from '@/components/assistant/AssistantAnswer.vue'
import AssistantFailure from './AssistantFailure.vue'
import { conversationFailureReason, terminalFailure, type AnswerFailure } from './assistantFailure'
import { applyProcessEvent, hasFormulaProposal, type AnswerProcess } from './assistantProcess'
import useClipboard from 'vue-clipboard3'
import { ElMessage, ElMessageBox } from 'element-plus-secondary'
import { isRequestError } from '@/config/axios/error'
import { useCache } from '@/hooks/web/useCache'
import { useI18n } from '@/hooks/web/useI18n'
import { useUserStoreWithOut } from '@/store/modules/user'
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
import { aiFailureKey, rejectedAdmission } from '@/api/aiService'
import { getDatasetCreationFolders } from '@/api/dataset'
import {
  cancelConversationOpening,
  checkSqlApplication,
  closeConversation,
  getAiAvailability,
  getConversationEvents,
  openConversation,
  retryConversationExecution,
  startConversationExecution,
  stopConversationExecution,
  type AiAssistanceResult,
  type AiAvailabilityReason,
  type AiAnswerMetering,
  type AiCalcFieldDraft,
  type AiCalcFieldSuggestion,
  type AiConversationEvents,
  type AiSqlPreview,
  type AiConversationSession,
  type AiGenerationBasis,
  type AiSuggestionReference
} from '@/api/aiConversation'

const props = defineProps<{
  host: HTMLElement
  editorReserve?: number
  isCross: boolean
  systemVariableNames: string[]
  resourceId: string
  resourceLabel: string
  draftRevision: number
  targetRevision?: number
  preview?: AiSqlPreview & { sql: string; executedSql: string; sourceLabel: string }
  calcFieldDraft?: () => AiCalcFieldDraft
  readDraft: () => string
}>()
const emit = defineEmits<{
  (event: 'apply', query: string): void
  (event: 'apply-formula', formula: AiCalcFieldSuggestion): void
  (event: 'invalidate-preview'): void
  (event: 'resize', width: number): void
}>()
const { t } = useI18n()
const tr = (key: string) => t(`ai_conversation.${key}`)
const canApplyCalcField = (validation: AiCalcFieldSuggestion['validation']) =>
  validation === 'MANUAL_VALIDATION_REQUIRED' ||
  validation === 'DETAIL_PASS' ||
  validation === 'NO_PREVIEW_ROWS' ||
  validation === 'AGGREGATE_PLACEHOLDER'
const validationLabel = (validation: AiCalcFieldSuggestion['validation']) => {
  if (validation === 'MANUAL_VALIDATION_REQUIRED') return tr('calc_manual_validation_required')
  if (validation === 'NO_PREVIEW_ROWS') return tr('empty_preview')
  if (validation === 'AGGREGATE_PLACEHOLDER') return tr('aggregate_placeholder')
  return tr(validation === 'DETAIL_PASS' ? 'detail_pass' : 'calc_failed')
}
const elapsedLabel = (ms: number) =>
  tr('elapsed_time') + ' ' + (ms < 1000 ? ms + ' ms' : ms / 1000 + ' s')
const title = () => tr(props.calcFieldDraft ? 'calc_title' : 'editor_title')
const suggestionText = (result?: AiAssistanceResult) => result?.calcField?.expression ?? result?.sql
const failedFormula = (result?: AiAssistanceResult) =>
  result?.calcField?.validation === 'INVALID' || result?.calcField?.validation === 'PREVIEW_FAILED'
const { toClipboard } = useClipboard()
const user = useUserStoreWithOut()
let editorId = uuid.v4()
interface Turn {
  number: number
  archived?: boolean
  unsentInput?: string
  questionId: string
  basis: string
  baseSql: string
  previewSql?: string
  generationBasis: AiGenerationBasis
  preview?: Parameters<typeof openConversation>[0]['preview']
  calcScope?: string
  draftRevision: number
  targetRevision?: number
  isCross: boolean
  question: string
  answer: string
  choices?: string[]
  selectedChoice?: number
  process: AnswerProcess
  metering?: AiAnswerMetering
  modelRequests?: number
  session?: AiConversationSession
  archivedTarget?: Pick<AiConversationSession, 'resourceId' | 'resourceName' | 'isCross'>
  cursor?: number
  acceptedAt?: number
  deadline?: number
  recovering?: boolean
  executionId?: string
  attemptId?: string
  retryEligible?: boolean
  unconfirmed?: boolean
  stopRequested?: boolean
  isRetry?: boolean
  issue?: AnswerFailure
  recovery?: AiConversationEvents['recovery']
  result?: AiAssistanceResult
  suggestions?: AiAssistanceResult[]
  status: string
}
const available = ref(false)
const availabilityReason = ref<AiAvailabilityReason>()
const expanded = ref(false)
const input = ref('')
const failure = ref('')
const boundaryIssue = ref<AnswerFailure>()
// Only live turns participate in generation, references and attempt recovery.
const turns = ref<Turn[]>([])
// The server keeps the original acceptance time across receipt checks and reconnects.
const now = ref(Date.now())
watch(
  () => expanded.value && turns.value.at(-1)?.status === 'QUEUED',
  (queued, _, onCleanup) => {
    if (!queued) return
    now.value = Date.now()
    const timer = window.setInterval(() => (now.value = Date.now()), 1000)
    onCleanup(() => window.clearInterval(timer))
  }
)
const queueLabel = (acceptedAt?: number) =>
  acceptedAt == null
    ? tr('task_status_queued')
    : t('ai_conversation.waiting_seconds', {
        seconds: Math.max(0, Math.floor((now.value - acceptedAt) / 1000))
      })
const history = ref<Turn[]>([])
const displayedTurns = computed(() => [...history.value, ...turns.value])
type EndNotice =
  | 'session_ended'
  | 'session_timeout'
  | 'connection_failed_unsent'
  | 'conversation_paused'
const ended = ref<EndNotice>()
const conversationPaused = computed(() => ended.value === 'conversation_paused')
const unavailableNotice = computed(() => {
  const reason = availabilityReason.value
  const message = reason ? t(`ai_service.failure_${reason}`) : tr('availability_unavailable')
  const hint = reason && !conversationPaused.value ? 'availability_continue' : 'availability_resume'
  return `${message} ${tr(hint)}`
})
const assistantVisible = computed(
  () => available.value || conversationPaused.value || !!availabilityReason.value
)
const capacityReached = ref(false)
type SuggestionSource = number | `${number}.${number}`
type BasisSource = SuggestionSource | 'draft' | 'preview' | 'none'
const selectedBasis = ref<BasisSource | 'auto'>('auto')
const copiedSuggestion = ref<{ reference: AiSuggestionReference; afterTurn: number }>()
const busy = ref(false)
const connecting = ref(false)
const disconnected = ref(false)
const submissionUnknown = ref(false)
const openingInterrupted = ref(false)
// Block sends immediately, but avoid flashing a warning during a quick authenticated rebind.
const reconnecting = computed(
  () =>
    disconnected.value &&
    turns.value.length > 0 &&
    !submissionUnknown.value &&
    !openingInterrupted.value
)
const showReconnect = ref(false)
watch(reconnecting, (active, _, onCleanup) => {
  showReconnect.value = false
  if (!active) return
  const timer = window.setTimeout(() => (showReconnect.value = true), 800)
  onCleanup(() => window.clearTimeout(timer))
})
const sendStatus = computed(() =>
  reconnecting.value && showReconnect.value
    ? { text: tr('reconnecting_short'), detail: tr('connection_recovering') }
    : undefined
)
type PendingOpening = { key: string; owner: string; userInitiated?: boolean }
let pendingOpening: PendingOpening | undefined
let restorePendingInput: (() => void) | undefined
let recoveryTimer: number | undefined
let connection: ReturnType<typeof createEditorConnection> | undefined
const applying = ref(false)
let latestSession: AiConversationSession | undefined
const pendingRetry = ref<Turn>()
let awaitingReceipt: Turn | undefined
let latestRetryExecution: string | undefined
let request: AbortController | undefined
let availabilityRead: AbortController | undefined
let availabilityTimer: number | undefined
let version = 0
let disposed = false

// Another tab can change the identity used by HTTP before this page's store updates.
const { wsCache } = useCache()
const identityScope = () => {
  const proxy = wsCache.get('user.proxyInfo')
  return JSON.stringify([
    user.uid,
    user.oid,
    user.proxyInfo?.proxy,
    user.proxyInfo?.proxyOid,
    wsCache.get('user.uid'),
    wsCache.get('user.oid'),
    proxy?.proxy,
    proxy?.proxyOid
  ])
}
const sessions = new Map<string, ReturnType<typeof identityScope>>()
async function replayOperation<T>(operation: () => Promise<T>, current: () => boolean): Promise<T> {
  for (let attempt = 0; ; attempt++) {
    try {
      return await operation()
    } catch (error) {
      if (attempt >= 2 || !current() || !uncertainResponse(error)) throw error
      await new Promise(resolve => window.setTimeout(resolve, attempt === 0 ? 200 : 800))
      if (!current()) throw error
    }
  }
}
const release = (owner: string, operation: () => Promise<unknown>) => {
  const sameOwner = () => owner === identityScope()
  if (sameOwner()) void replayOperation(operation, sameOwner).catch(() => undefined)
}
const close = (id: string, owner: string, userInitiated = false) =>
  release(owner, () => closeConversation(id, userInitiated))
const releaseConnection = () => {
  connection?.close()
  connection = undefined
  connecting.value = disconnected.value = false
}
const clearSession = () => {
  copiedSuggestion.value = undefined
  boundaryIssue.value = undefined
  pendingRetry.value = undefined
  latestSession = undefined
  latestRetryExecution = undefined
  selectedBasis.value = 'auto'
  turns.value = []
}
const endSession = (notice?: EndNotice, userInitiated = false) => {
  version++
  // A delayed open for the old editorId must never retire the new conversation on the server.
  editorId = uuid.v4()
  // A read denial only detaches this page. Keep release ownership until a real close.
  if (notice !== 'conversation_paused') {
    if (pendingOpening) {
      const { key, owner } = pendingOpening
      pendingOpening.userInitiated = userInitiated
      release(owner, () => cancelConversationOpening(key))
      pendingOpening = undefined
    }
    if (!notice) sessions.forEach((owner, id) => close(id, owner, userInitiated))
    sessions.clear()
  }
  request?.abort()
  request = undefined
  releaseConnection()
  window.clearTimeout(recoveryTimer)
  restorePendingInput = undefined
  if (notice && awaitingReceipt) awaitingReceipt.unconfirmed = true
  awaitingReceipt = undefined
  submissionUnknown.value = openingInterrupted.value = false
  if (notice) {
    const last = turns.value.at(-1)
    if (last?.unsentInput) {
      input.value = input.value ? last.unsentInput + '\n' + input.value : last.unsentInput
      turns.value.pop()
    }
    for (const turn of turns.value) {
      turn.archived = true
      turn.recovering = turn.retryEligible = false
      if (conversationActive(turn.status) || ['STOPPING', 'UNREACHABLE'].includes(turn.status)) {
        turn.issue = undefined
      }
      // Keep display data, including any already issued diagnostic in turn.issue.
      if (turn.session) {
        const { resourceId, resourceName, isCross } = turn.session
        turn.archivedTarget = { resourceId, resourceName, isCross }
      }
      turn.session = turn.executionId = turn.attemptId = undefined
      turn.cursor = turn.deadline = turn.acceptedAt = undefined
      turn.preview = turn.previewSql = turn.calcScope = undefined
      history.value.push(turn)
    }
    clearSession()
    ended.value = notice
    emit('invalidate-preview')
  } else {
    clearSession()
    history.value = []
    ended.value = undefined
    input.value = ''
  }
  capacityReached.value = false
  busy.value = applying.value = false
  failure.value = ''
}
const newConversation = () => {
  cancelAvailability()
  endSession(undefined, true)
  if (!available.value) {
    availabilityReason.value = undefined
    expanded.value = false
  }
  void refresh()
}
const pauseConversation = () => {
  if (conversationPaused.value) return
  endSession('conversation_paused')
}
const hasConversation = () =>
  expanded.value ||
  displayedTurns.value.length > 0 ||
  !!input.value ||
  sessions.size > 0 ||
  !!pendingOpening
const pauseDisplayedConversation = () => {
  if (hasConversation()) pauseConversation()
}
const disabledReason = (reason?: string | null): AiAvailabilityReason | undefined =>
  reason === 'disabled' || reason === 'organization_disabled' ? reason : undefined
const disabledResponse = (error: unknown): AiAvailabilityReason | undefined => {
  if (!isRequestError(error) || error.response?.status !== 403 || !('messageKey' in error)) return
  if (error.messageKey === 'i18n_ai_disabled') return 'disabled'
  if (error.messageKey === 'i18n_ai_organization_disabled') return 'organization_disabled'
}
const setUnavailable = (reason?: AiAvailabilityReason) => {
  if (!reason) pauseDisplayedConversation()
  // Keep an existing panel reachable even after collapse, without adding an unused entry.
  availabilityReason.value = hasConversation() || availabilityReason.value ? reason : undefined
  available.value = false
}
const refresh = async () => {
  if (disposed || document.hidden || availabilityRead) return
  window.clearTimeout(availabilityTimer)
  const read = new AbortController()
  availabilityRead = read
  const timer = window.setTimeout(() => read.abort(), 5000)
  try {
    const status = await getAiAvailability(read.signal)
    if (availabilityRead !== read) return
    if (status.available !== true)
      return setUnavailable(status.available === false ? disabledReason(status.reason) : undefined)
    availabilityReason.value = undefined
    available.value = true
  } catch (error) {
    if (
      availabilityRead === read &&
      isRequestError(error) &&
      [401, 403].includes(error.response?.status)
    ) {
      setUnavailable(disabledResponse(error))
    }
  } finally {
    window.clearTimeout(timer)
    if (availabilityRead === read) {
      availabilityRead = undefined
      availabilityTimer = window.setTimeout(refresh, 30000)
    }
  }
}
const cancelAvailability = () => {
  window.clearTimeout(availabilityTimer)
  availabilityRead?.abort()
  availabilityRead = undefined
}
const submissionDisabled = (error: unknown) => {
  const reason = disabledResponse(error)
  if (!reason) return false
  // A poll started before this refusal must not re-enable submission on a stale response.
  cancelAvailability()
  setUnavailable(reason)
  availabilityTimer = window.setTimeout(refresh, 30000)
  return true
}
let observedIdentity = identityScope()
const identityChanged = () => {
  const current = identityScope()
  if (current === observedIdentity) return
  observedIdentity = current
  cancelAvailability()
  pauseDisplayedConversation()
  if (conversationPaused.value) failure.value = t('ai_service.failure_scope_changed')
  availabilityReason.value = undefined
  available.value = false
  void refresh()
}
// Storage events may arrive after the HTTP response or the next lookup timer.
const currentEditor = (token: number) => {
  if (token !== version) return false
  identityChanged()
  return token === version
}
watch(identityScope, identityChanged, { flush: 'sync' })
const wake = () => {
  connection?.wake()
  resumeLast()
}
const visibilityChanged = () => {
  if (!document.hidden) wake()
  void refresh()
}
onMounted(() => {
  void refresh()
  window.addEventListener('storage', identityChanged)
  window.addEventListener('focus', refresh)
  window.addEventListener('online', wake)
  document.addEventListener('visibilitychange', visibilityChanged)
})
onBeforeUnmount(() => {
  disposed = true
  cancelAvailability()
  window.removeEventListener('storage', identityChanged)
  window.removeEventListener('focus', refresh)
  window.removeEventListener('online', wake)
  document.removeEventListener('visibilitychange', visibilityChanged)
  endSession()
  emit('invalidate-preview')
})

const accessLost = (error: unknown) => editorSessionFailure(error) === 'denied'
const scopeChanged = (error: unknown) => error instanceof Error && error.message === 'scope_changed'
const publicFailureReason = (error: unknown, fallback: string) => {
  if (!isRequestError(error)) return fallback
  const body = error.response?.data
  const code = 'messageKey' in error ? error.messageKey?.replace(/^i18n_ai_/, '') : undefined
  const key = aiFailureKey(code || null)
  if (accessLost(error) && key === 'test_failed') return tr('access_denied')
  if (
    'category' in error &&
    error.category &&
    error.category !== 'INTERNAL' &&
    code !== 'provider_authentication' &&
    code !== 'upstream_failed' &&
    code !== 'unsupported' &&
    code !== 'session_invalidated' &&
    body &&
    typeof body === 'object' &&
    'msg' in body &&
    typeof body.msg === 'string' &&
    body.msg === error.message
  )
    return body.msg
  return key === 'test_failed' ? fallback : conversationFailureReason(code)
}
const showRefusal = (error: unknown, receipt: { diagnosticId?: string }, retry = false) => {
  const key = isRequestError(error) && 'messageKey' in error ? error.messageKey : undefined
  const disabled = submissionDisabled(error)
  if (!disabled && accessLost(error)) pauseConversation()
  let reason = publicFailureReason(error, tr('unknown_failure'))
  if (key === 'i18n_ai_forbidden') reason = tr('operation_forbidden')
  if (key === 'i18n_ai_session_capacity') reason = tr('session_capacity')
  if (key === 'i18n_ai_input_limit') reason = tr('input_limit')
  boundaryIssue.value = {
    step: retry ? 'retry_submission_step' : 'submission_step',
    reason: disabled ? unavailableNotice.value : reason,
    requestId: receipt.diagnosticId
  }
}
const fail = (error: unknown, turn?: Turn) => {
  if (editorSessionFailure(error) === 'ended') return endSession('session_ended')
  const messageKey = isRequestError(error) && 'messageKey' in error ? error.messageKey : undefined
  const calcScopeChanged =
    error instanceof Error && !isRequestError(error) && error.message === 'calc_scope_changed'
  const progress = !!turn?.executionId
  const suggestionDenied = applying.value && messageKey === 'i18n_ai_forbidden'
  if (accessLost(error) || scopeChanged(error) || calcScopeChanged) pauseConversation()
  let message = turn ? tr('unknown_failure') : tr('failed')
  if (scopeChanged(error)) message = t('ai_service.failure_scope_changed')
  if (calcScopeChanged) message = tr('calc_scope_changed')
  if (messageKey === 'i18n_ai_calc_sql_manual') message = tr('calc_sql_manual')
  let reason = publicFailureReason(error, message)
  if (progress && messageKey === 'i18n_ai_forbidden') reason = tr('progress_forbidden')
  if (suggestionDenied) reason = tr('suggestion_forbidden')
  if (turn) {
    const issue: AnswerFailure = {
      step: progress ? 'progress_step' : 'submission_step',
      reason
    }
    if (turns.value.includes(turn)) {
      turn.unsentInput = undefined
      turn.status = 'FAILED'
      turn.issue = issue
    } else boundaryIssue.value = issue
  } else failure.value = reason
  void refresh()
}
const draftLabel = () => tr(props.calcFieldDraft ? 'current_formula' : 'current_sql')
const noneLabel = () => tr(props.calcFieldDraft ? 'no_formula_reference' : 'no_sql_reference')
const suggestionNumber = (source: SuggestionSource) => tr('numbered_suggestion') + ' #' + source
const turnSuggestions = (turn: Turn) => {
  const suggestions = turn.suggestions ?? []
  if (
    turn.result &&
    suggestionText(turn.result) &&
    !suggestions.some(result => result.candidateId === turn.result?.candidateId)
  ) {
    return [...suggestions, turn.result]
  }
  return suggestions
}
const singleSqlSuggestion = (turn: Turn) => {
  const suggestions = turnSuggestions(turn)
  if (suggestions.length === 1 && suggestions[0].sql) return suggestions[0]
}
const primarySuggestion = (turn?: Turn) =>
  turn && (suggestionText(turn.result) ? turn.result : turn.suggestions?.at(-1))
const suggestionSource = (turn: Turn, result: AiAssistanceResult): SuggestionSource =>
  result === primarySuggestion(turn) ||
  (!!result.candidateId && result.candidateId === primarySuggestion(turn)?.candidateId)
    ? turn.number
    : `${turn.number}.${turnSuggestions(turn).indexOf(result) + 1}`
const segmenter = typeof Intl.Segmenter === 'function' ? new Intl.Segmenter() : undefined
const questionExcerpt = (question: string) => {
  const line = question.trim().replace(/\s+/g, ' ')
  const characters = segmenter
    ? Array.from(segmenter.segment(line), part => part.segment)
    : Array.from(line)
  return characters.length <= 20
    ? line
    : characters.slice(0, 8).join('') + '…' + characters.slice(-11).join('')
}
const suggestionLabel = (turn: Turn, result: AiAssistanceResult) => {
  const number = suggestionNumber(suggestionSource(turn, result))
  const title = result.calcField ? result.calcField.name : questionExcerpt(turn.question)
  return title ? number + ' · ' + title : number
}
const targetOf = (turn: Turn) => turn.session ?? turn.archivedTarget
const originalMode = (turn: Turn) => targetOf(turn)?.isCross ?? turn.isCross
const onCurrentTarget = (turn: Turn) =>
  targetOf(turn)?.resourceId === props.resourceId &&
  (!!props.calcFieldDraft || originalMode(turn) === props.isCross)
const sameTargetRevision = (turn: Turn) =>
  onCurrentTarget(turn) && turn.targetRevision === props.targetRevision
const targetLabel = (id: string, name: string, isCross: boolean) =>
  (name ? `${name} (${id})` : id || tr('no_resource')) +
  ' · ' +
  (isCross ? `${t('common.cross_source')} (Calcite)` : t('common.single_source'))
const sourceDescription = (turn: Turn) =>
  targetLabel(
    targetOf(turn)?.resourceId ?? '',
    targetOf(turn)?.resourceName ?? '',
    originalMode(turn)
  )
const currentDescription = () => targetLabel(props.resourceId, props.resourceLabel, props.isCross)
const suggestionReference = (turn: Turn, result: AiAssistanceResult): AiSuggestionReference => ({
  sessionId: turn.session!.sessionId,
  executionId: turn.executionId!,
  candidateId: result.candidateId
})
const previewBasis = () => {
  const preview = props.preview
  if (preview && props.resourceId) {
    const revision = props.draftRevision
    const { sql, executedSql, sourceLabel, ...facts } = preview
    const label =
      tr(preview.outcome === 'SUCCESS' ? 'successful_preview' : 'failed_preview') +
      ' · ' +
      (sourceLabel || preview.resourceId) +
      ' · ' +
      (preview.isCross ? 'Calcite' : t('common.single_source')) +
      ' · ' +
      tr('draft_revision') +
      ' ' +
      preview.revision +
      (revision !== preview.revision ? ' · ' + tr('preview_draft_changed') : '')
    return {
      label,
      sql,
      previewSql: executedSql,
      preview: {
        ...facts,
        currentResourceId: props.resourceId,
        currentIsCross: props.isCross,
        currentRevision: revision
      }
    }
  }
}
interface ReferenceBasis {
  label: string
  sql: string
  previewSql?: string
  preview?: Turn['preview']
  frozenBasis?: AiGenerationBasis
  prior?: {
    turn: Turn
    result: AiAssistanceResult
    source: SuggestionSource
    number: number
    candidateNumber?: number
  }
}
const automaticDraft = (): ReferenceBasis => {
  const sql = props.readDraft()
  return { label: sql ? draftLabel() : noneLabel(), sql }
}
const chooseBasis = (selection?: BasisSource): ReferenceBasis | undefined => {
  const revision = props.draftRevision
  const last = turns.value.at(-1)
  if (selection === 'none') return { label: noneLabel(), sql: '' }
  if (selection === 'draft') return { label: draftLabel(), sql: props.readDraft() }
  if (ended.value && selection === undefined) return automaticDraft()
  if (selection === undefined && last?.isRetry && !primarySuggestion(last)) {
    if (
      last.draftRevision === revision &&
      last.targetRevision === props.targetRevision &&
      (last.preview
        ? last.preview.currentResourceId === props.resourceId &&
          last.preview.currentIsCross === props.isCross
        : onCurrentTarget(last))
    ) {
      const { number, candidateNumber } = last.generationBasis
      // Recheck the original card and its source on the next submission.
      if (number) selection = candidateNumber ? `${number}.${candidateNumber}` : number
      else
        return {
          label: last.basis,
          sql: last.baseSql,
          previewSql: last.previewSql,
          frozenBasis: last.generationBasis,
          preview: last.preview
        }
    } else return automaticDraft()
  }
  if (selection === 'preview') return previewBasis()
  const latest = turns.value.reduce(
    (number, turn) => (primarySuggestion(turn) ? turn.number : number),
    0
  )
  const [number, alternate] = String(selection ?? latest)
    .split('.')
    .map(Number)
  const index = number - 1
  const turn = turns.value[index]
  const result = alternate && turn ? turnSuggestions(turn)[alternate - 1] : primarySuggestion(turn)
  const sql = suggestionText(result)
  if (selection !== undefined && !sql) return
  if (
    result &&
    sql &&
    (selection !== undefined ||
      ((!copiedSuggestion.value || turn.number > copiedSuggestion.value.afterTurn) &&
        sameTargetRevision(turn) &&
        turn.draftRevision === revision))
  ) {
    const source = suggestionSource(turn, result)
    return {
      label: suggestionLabel(turn, result),
      sql,
      prior: {
        turn,
        result,
        source,
        number,
        candidateNumber: typeof source === 'string' ? alternate : undefined
      }
    }
  }
  const preview = props.preview
  if (
    preview &&
    props.resourceId &&
    preview.resourceId === props.resourceId &&
    preview.isCross === props.isCross &&
    preview.revision === revision &&
    preview.outcome !== 'SUCCESS'
  ) {
    return previewBasis()
  }
  return automaticDraft()
}
const automaticBasis = computed(() => chooseBasis())
const currentBasis = computed(() =>
  selectedBasis.value === 'auto' ? automaticBasis.value : chooseBasis(selectedBasis.value)
)
const referenceOrigin = computed(() => {
  const prior = currentBasis.value?.prior
  if (!prior) return
  return {
    numberLabel: suggestionNumber(prior.source),
    questionId: prior.turn.questionId
  }
})
const suggestionOptions = computed(() =>
  turns.value.flatMap(turn =>
    turnSuggestions(turn).map(result => ({
      value: suggestionSource(turn, result),
      label: suggestionLabel(turn, result)
    }))
  )
)
const referenceOptions = computed(() => [
  {
    value: 'auto' as const,
    label:
      tr('automatic_basis') + ' · ' + (automaticBasis.value?.label ?? tr('unavailable_reference'))
  },
  { value: 'draft' as const, label: draftLabel() },
  ...(props.preview && props.resourceId
    ? [
        {
          value: 'preview' as const,
          label: tr(props.preview.outcome === 'SUCCESS' ? 'successful_preview' : 'failed_preview')
        }
      ]
    : []),
  ...suggestionOptions.value,
  { value: 'none' as const, label: noneLabel() }
])
watch(
  () => props.preview,
  () => {
    if (selectedBasis.value === 'preview') selectedBasis.value = 'auto'
  }
)
// The draft formula and its proposed attributes may change after a turn. References,
// parameters, node bindings and the execution mode must still match the validated snapshot.
const calcScope = (draft?: AiCalcFieldDraft) => {
  if (!draft) return undefined
  const { allFields, ...dataset } = draft.dataset
  return JSON.stringify([
    draft.fieldId,
    dataset,
    allFields.map(field =>
      field.id === draft.fieldId
        ? { id: field.id, params: field.params, type: draft.preserveType ? field.deType : null }
        : field
    )
  ])
}
const checkedSuggestion = async (
  turn: Turn,
  result: AiAssistanceResult,
  target: string,
  targetIsCross: boolean,
  referenceOnly = false
) => {
  const session = turn.session!
  if (props.calcFieldDraft && turn.calcScope !== calcScope(props.calcFieldDraft())) {
    throw new Error('calc_scope_changed')
  }
  let checked: AiAssistanceResult
  if (referenceOnly && failedFormula(result)) {
    const page = await getConversationEvents(
      session.sessionId,
      turn.executionId!,
      turn.cursor ?? 0,
      new AbortController().signal
    )
    if (
      page.status !== 'COMPLETED' ||
      !page.result ||
      !failedFormula(page.result) ||
      page.executionId !== turn.executionId ||
      page.sessionId !== session.sessionId ||
      page.contextVersion !== session.contextVersion ||
      target !== props.resourceId ||
      session.resourceId !== target
    ) {
      throw new Error('scope_changed')
    }
    if (turn.calcScope !== calcScope(props.calcFieldDraft?.())) {
      throw new Error('calc_scope_changed')
    }
    checked = page.result
  } else {
    checked = await checkSqlApplication(
      session.sessionId,
      turn.executionId!,
      session.contextVersion,
      session.draftVersion,
      target || undefined,
      result.candidateId,
      !props.calcFieldDraft && target ? targetIsCross : undefined
    )
  }
  if (
    (result.candidateId && checked.candidateId !== result.candidateId) ||
    checked.type !== (props.calcFieldDraft ? 'CALC_FIELD_SUGGESTION' : 'SQL_SUGGESTION') ||
    !suggestionText(checked) ||
    suggestionText(checked) !== suggestionText(result) ||
    checked.editorId !== editorId ||
    checked.resourceVersion !== session.resourceVersion ||
    checked.resourceId !== session.resourceId ||
    checked.draftVersion !== session.draftVersion
  ) {
    throw new Error('scope_changed')
  }
  return checked
}
// A final numbered list needs a question or an explicit invitation to choose.
const clarification = (text: string) => {
  const lines = text.trimEnd().split(/\r?\n/)
  const choices: string[] = []
  let number = 0
  let start = lines.length
  while (start) {
    const match = /^\s*(\d+)[.)、]\s*(\S.*)$/.exec(lines[start - 1])
    if (!match || (number && Number(match[1]) !== number - 1)) break
    choices.unshift(match[2].trimEnd())
    number = Number(match[1])
    start--
  }
  if (number !== 1 || choices.length < 2) return
  const question = lines.slice(0, start).join('\n').trimEnd()
  if (!/(?:[?？؟]|(?:请选择|請選擇|\bplease (?:choose|select))\s*[:：])$/i.test(question)) return
  // Non-Markdown markers such as “1、” remain plain paragraphs. Leave code examples intact.
  const end = Lexer.lex(text.trimEnd()).at(-1)
  if (
    end?.type === 'paragraph' ||
    (end?.type === 'list' &&
      end.ordered &&
      lines.slice(start).join('\n').endsWith(end.raw.trimEnd()))
  ) {
    return { question, choices }
  }
}
const finishAnswer = (turn: Turn, finalText: string) => {
  if (turn.choices) return
  // Older results can supply the final paragraph without TEXT events.
  turn.answer ||= finalText || ''
  // A proposal tool can finish the turn after the model's last paragraph.
  const entry = turn.answer.trim()
    ? undefined
    : [...turn.process.entries].reverse().find(item => item.kind === 'text' && item.text.trim())
  const beforeTool = entry?.kind === 'text' ? entry : undefined
  const options = clarification(beforeTool?.text ?? turn.answer)
  if (!options) return
  if (beforeTool) beforeTool.text = options.question
  else turn.answer = options.question
  turn.choices = options.choices
}
const checkPageScope = (turn: Turn, page: AiConversationEvents) => {
  if (
    page.sessionId !== turn.session?.sessionId ||
    page.executionId !== turn.executionId ||
    page.contextVersion !== turn.session.contextVersion
  )
    throw new Error('scope_changed')
}
const applyPage = (turn: Turn, page: AiConversationEvents) => {
  if (turn.status !== 'FAILED' && turn.issue?.step === 'progress_step') turn.issue = undefined
  turn.attemptId = page.attemptId ?? turn.attemptId
  const diagnosticId = page.diagnosticId === turn.executionId ? page.diagnosticId : undefined
  turn.retryEligible = page.retryEligible
  turn.recovery = page.recovery ?? turn.recovery
  for (const event of page.events) {
    if (event.sequence <= (turn.cursor ?? 0)) continue
    applyProcessEvent(turn, event)
    if (event.modelRequests != null) turn.modelRequests = event.modelRequests
    turn.cursor = event.sequence
    if (event.type === 'FAILED') {
      const tool = turn.process.entries.filter(entry => entry.tool).at(-1)?.tool
      turn.issue = {
        ...terminalFailure(
          event,
          turn.recovery?.stepKind,
          tool,
          !!turn.answer.trim() ||
            !!page.suggestions?.length ||
            turn.process.entries.some(item => item.kind === 'text' && !!item.text.trim())
        ),
        executionId: diagnosticId
      }
    }
  }
  if (page.metering) turn.metering = page.metering
  turn.cursor = page.cursor
  turn.acceptedAt = page.acceptedAt ?? turn.acceptedAt
  turn.deadline = page.deadline ?? turn.deadline
  turn.status = page.status
  turn.suggestions = page.suggestions
  if (turn.isRetry && !conversationActive(page.status)) {
    latestSession = turn.session
    latestRetryExecution = turn.executionId
  }
  if (page.status === 'COMPLETED' && page.result) {
    turn.result = page.result
    const formula = turn.result.calcField
    if (formula && failedFormula(turn.result)) {
      turn.issue = {
        step: 'validation_step',
        executionId: diagnosticId,
        reason:
          formula.reason === 'unsupported_formula_function'
            ? formula.function
              ? t('ai_conversation.unsupported_formula_function', { name: formula.function })
              : tr('invalid_formula')
            : tr(formula.reason || 'unknown_failure')
      }
    }
    finishAnswer(turn, page.result.text)
  }
  if (page.status === 'CANCELLED') {
    turn.issue = {
      step: 'stopped_step',
      reason: tr('incomplete'),
      executionId: diagnosticId
    }
  }
  if (page.status === 'FAILED') {
    turn.issue ??= {
      step: 'execution_step',
      reason: tr('unknown_failure'),
      executionId: diagnosticId
    }
    void refresh()
  }
}
const unreachable = (turn: Turn) => {
  turn.status = 'UNREACHABLE'
  turn.issue = { step: 'progress_step', reason: tr('progress_unreachable') }
  // A local timeout cannot establish a terminal result. Keep checking the same cursor.
  window.clearTimeout(recoveryTimer)
  recoveryTimer = window.setTimeout(resumeLast, 5000)
}
const poll = async (
  turn: Turn,
  read: AbortController,
  readFirst = turn.status === 'UNREACHABLE'
) => {
  const token = version
  try {
    const finished = await followConversation({
      session: turn.session!,
      executionId: turn.executionId!,
      canSubscribe: () => !!connection?.subscription,
      cursor: () => turn.cursor ?? 0,
      update: page => {
        if (!currentEditor(token)) return
        checkPageScope(turn, page)
        applyPage(turn, page)
        connection?.receivedEvents(page.sessionId)
      },
      signal: read.signal,
      phaseDeadline: turn.deadline,
      readFirst,
      recovering: value => {
        turn.recovering = value
      },
      terminalReadError: error => {
        if (!isRequestError(error)) return false
        const status = error.response?.status
        if (temporaryReadConflict(error)) return false
        return (
          !!editorSessionFailure(error) ||
          Boolean(
            status && status >= 400 && status < 500 && status !== 429 && !uncertainResponse(error)
          )
        )
      }
    })
    if (!finished && !read.signal.aborted) unreachable(turn)
  } finally {
    turn.recovering = false
  }
}
const resumeLast = () => {
  const turn = turns.value.at(-1)
  if (turn?.status === 'UNREACHABLE') void resume(turn)
}
const resume = async (turn: Turn) => {
  if (busy.value || turn.status !== 'UNREACHABLE') return
  const read = new AbortController()
  request = read
  busy.value = true
  failure.value = ''
  try {
    await poll(turn, read)
  } catch (error) {
    if (!read.signal.aborted) fail(error, turn)
  } finally {
    if (!read.signal.aborted) {
      busy.value = false
      request = undefined
    }
  }
}
const editorConnection = () =>
  (connection ??= createEditorConnection(
    (online, error) => {
      disconnected.value = !online
      if (editorSessionFailure(error)) fail(error)
      else if (!online) restorePendingInput?.()
      else resumeLast()
    },
    () => endSession(latestSession ? 'session_timeout' : ended.value ?? 'connection_failed_unsent')
  ))
const send = async (choice?: number) => {
  identityChanged()
  const question = input.value
  if (
    !question.trim() ||
    connecting.value ||
    disconnected.value ||
    pendingRetry.value ||
    busy.value ||
    applying.value ||
    conversationPaused.value ||
    !available.value ||
    turns.value.at(-1)?.status === 'UNREACHABLE'
  )
    return
  const basis = currentBasis.value
  if (!basis) {
    failure.value = tr('unavailable_reference')
    return
  }
  const draft = props.readDraft()
  const source = props.resourceId
  const isCross = props.isCross
  const targetRevision = props.targetRevision
  const draftRevision = props.draftRevision
  const unchanged = () =>
    source === props.resourceId &&
    isCross === props.isCross &&
    targetRevision === props.targetRevision &&
    draftRevision === props.draftRevision &&
    draft === props.readDraft()
  const token = version
  const channel = editorConnection()
  connecting.value = true
  const ready = await channel.connect()
  if (!currentEditor(token) || connection !== channel) return
  connecting.value = false
  if (!ready || !available.value || input.value !== question) return
  if (basis !== currentBasis.value || !unchanged()) {
    failure.value = tr('stale_draft')
    return
  }
  const generationBasis: AiGenerationBasis = basis.frozenBasis ?? {
    kind: basis.prior
      ? 'SUGGESTION'
      : basis.preview
      ? 'MANUAL_PREVIEW'
      : basis.sql || selectedBasis.value === 'draft'
      ? 'DRAFT'
      : 'NONE',
    number: basis.prior?.number,
    candidateNumber: basis.prior?.candidateNumber,
    matchesDraft: draft === basis.sql
  }
  const read = new AbortController()
  request = read
  const current = () => !read.signal.aborted && currentEditor(token)
  const selection = selectedBasis.value
  selectedBasis.value = 'auto'
  const calcField = props.calcFieldDraft?.()
  const origin =
    !calcField && basis.prior
      ? suggestionReference(basis.prior.turn, basis.prior.result)
      : !calcField && generationBasis.kind === 'DRAFT'
      ? copiedSuggestion.value?.reference
      : undefined
  const previous = turns.value.at(-1)
  if (previous?.choices) {
    previous.selectedChoice = choice
  }
  const index =
    turns.value.push({
      number: turns.value.length + 1,
      questionId: uuid.v4(),
      unsentInput: question,
      question,
      basis: basis.label,
      baseSql: basis.sql,
      previewSql: basis.previewSql,
      generationBasis,
      preview: basis.preview,
      calcScope: calcScope(calcField),
      draftRevision,
      targetRevision,
      isCross: basis.preview?.isCross ?? isCross,
      process: { entries: [] },
      answer: '',
      status: 'SUBMITTING'
    }) - 1
  const turn = turns.value[index]
  busy.value = true
  boundaryIssue.value = undefined
  capacityReached.value = false
  failure.value = input.value = ''
  const unsent = () => {
    if (token !== version || turns.value.at(-1) !== turn) return
    turns.value.pop()
    if (previous) previous.selectedChoice = undefined
    selectedBasis.value = selection
    input.value = input.value ? question + '\n' + input.value : question
  }
  restorePendingInput = () => {
    openingInterrupted.value = true
    unsent()
  }
  try {
    // A new dataset can have no destination yet. Bind only this request to a
    // writable folder and leave the editor's save destination unchanged.
    if (calcField && calcField.dataset.id === null && calcField.dataset.pid === '') {
      const [folder] = await getDatasetCreationFolders()
      if (!current() || openingInterrupted.value) return
      if (!folder) {
        failure.value = tr('calc_no_creation_folder')
        return unsent()
      }
      calcField.dataset.pid = String(folder.id)
    }
    const sql = basis.prior
      ? suggestionText(
          await checkedSuggestion(basis.prior.turn, basis.prior.result, source, isCross, true)
        )!
      : basis.previewSql ?? basis.sql
    if (!current() || openingInterrupted.value) return
    if (!available.value) return unsent()
    if (!unchanged()) {
      failure.value = tr('stale_draft')
      return unsent()
    }
    const opening = {
      scene: calcField ? ('dataset-calc-field' as const) : ('dataset-sql' as const),
      calcField:
        calcField && draft !== sql ? { ...calcField, currentExpression: draft } : calcField,
      resourceId: basis.preview?.resourceId ?? source,
      isCross: basis.preview?.isCross ?? isCross,
      preview: basis.preview,
      systemVariableNames: calcField
        ? undefined
        : [...new Set(props.systemVariableNames)]
            .sort(
              (a, b) =>
                Number(question.includes(b) || sql.includes(b)) -
                Number(question.includes(a) || sql.includes(a))
            )
            .slice(0, 64),
      editorId,
      sql,
      openKey: uuid.v4(),
      previousSessionId: latestSession?.sessionId,
      previousExecutionId: latestRetryExecution,
      suggestionReference: origin
    }
    const owner = identityScope()
    const submissionKey = uuid.v4()
    const active = () => current() && channel === connection
    // Opening may already have advanced the editor context. Recover that context
    // by openKey, but let the author send the restored draft explicitly.
    const pending: PendingOpening = { key: opening.openKey, owner }
    pendingOpening = pending
    let session: AiConversationSession
    let checkingOpening = false
    try {
      for (;;) {
        try {
          session = await openConversation(
            checkingOpening ? { ...opening, lookupOnly: true } : opening,
            read.signal
          )
          break
        } catch (error) {
          if (!active() || rejectedAdmission(error)) throw error
          // A disabled lookup can overtake the question open. Keep checking that key.
          const disabled = checkingOpening && submissionDisabled(error)
          if (
            !disabled &&
            !uncertainResponse(error) &&
            !(checkingOpening && (temporaryReadConflict(error) || lostBinding(error)))
          )
            throw error
          checkingOpening = true
          restorePendingInput?.()
          await new Promise(resolve => window.setTimeout(resolve, 1500))
          if (!active()) throw error
        }
      }
    } catch (error) {
      if (!active()) return
      if (rejectedAdmission(error)) {
        pendingOpening = undefined
        throw error
      }
      if (!(checkingOpening && accessLost(error))) pendingOpening = undefined
      if (submissionDisabled(error)) return unsent()
      if (
        isRequestError(error) &&
        'messageKey' in error &&
        error.messageKey === 'i18n_ai_session_capacity'
      ) {
        capacityReached.value = true
        if (!latestSession) releaseConnection()
        return unsent()
      }
      throw error
    }
    if (!active()) {
      if (pendingOpening === pending) {
        // The open completed during a pause. Defer release with the other contexts.
        sessions.set(session.sessionId, owner)
        pendingOpening = undefined
      } else if (pending.userInitiated !== undefined) {
        close(session.sessionId, owner, pending.userInitiated)
      }
      return
    }
    pendingOpening = undefined
    ended.value = undefined
    turn.session = latestSession = session
    latestRetryExecution = undefined
    sessions.set(session.sessionId, owner)
    try {
      if (!(await channel.bind(session))) return unsent()
    } catch (error) {
      if (lostBinding(error) || uncertainResponse(error)) return unsent()
      throw error
    }
    if (!active() || openingInterrupted.value) return
    restorePendingInput = undefined
    if (!available.value || turn.stopRequested) return unsent()
    turn.unsentInput = undefined
    const { sessionId, contextVersion } = session
    awaitingReceipt = turn
    const run = await submitEditorExecution(
      channel,
      subscription =>
        startConversationExecution(
          sessionId,
          contextVersion,
          question,
          submissionKey,
          generationBasis,
          subscription,
          read.signal,
          choice !== undefined && previous?.choices
            ? {
                answerNumber: previous.number,
                optionNumber: choice + 1,
                text: previous.choices[choice]
              }
            : undefined
        ),
      current,
      () => {
        submissionUnknown.value = true
      },
      submissionDisabled
    )
    if (!active()) return
    awaitingReceipt = undefined
    if (!run) return unsent()
    const recovered = submissionUnknown.value
    turn.status = run.status
    turn.acceptedAt = run.acceptedAt ?? undefined
    submissionUnknown.value = false
    turn.executionId = run.executionId
    turn.attemptId = run.attemptId
    turn.deadline = run.deadline
    if (turn.stopRequested) {
      turn.stopRequested = false
      await stopRun(turn, token)
    } else await poll(turn, read, recovered || !conversationActive(run.status))
  } catch (error) {
    if (!current()) return
    const refusal = !turn.executionId && rejectedAdmission(error)
    if (refusal) {
      awaitingReceipt = undefined
      unsent()
      if (!latestSession) releaseConnection()
      return showRefusal(error, refusal)
    }
    if (openingInterrupted.value || (submissionUnknown.value && editorSessionFailure(error)))
      return fail(error)
    awaitingReceipt = undefined
    // A rejected submission has no answer number. A lost receipt may still belong to a run.
    if (!turn.executionId && !submissionUnknown.value) unsent()
    fail(error, turn)
  } finally {
    if (current() || (token === version && request === read && !turn.executionId)) {
      restorePendingInput = undefined
      openingInterrupted.value = submissionUnknown.value = false
      busy.value = false
      request = undefined
    }
  }
}
const retryAnswer = async (source: Turn) => {
  identityChanged()
  const session = source.session
  if (
    !available.value ||
    busy.value ||
    applying.value ||
    turns.value.at(-1)?.status === 'UNREACHABLE' ||
    connecting.value ||
    disconnected.value ||
    !connection ||
    source.archived ||
    !source.retryEligible ||
    !source.attemptId ||
    !source.executionId ||
    !session
  )
    return
  const token = version
  const read = new AbortController()
  busy.value = true
  request = read
  const current = () => !read.signal.aborted && currentEditor(token)
  const key = uuid.v4()
  let next: Turn | undefined
  try {
    boundaryIssue.value = undefined
    pendingRetry.value = source
    awaitingReceipt = source
    if (source.issue) source.issue.retryMessage = undefined
    const run = await submitEditorExecution(
      connection,
      subscription =>
        retryConversationExecution(
          session.sessionId,
          source.executionId!,
          source.attemptId!,
          key,
          subscription,
          read.signal
        ),
      current,
      () => {
        submissionUnknown.value = true
      },
      submissionDisabled
    )
    if (!current()) return
    awaitingReceipt = undefined
    if (!run) return
    const recovered = submissionUnknown.value
    submissionUnknown.value = false
    pendingRetry.value = undefined
    source.retryEligible = false
    const index =
      turns.value.push({
        isRetry: true,
        number: turns.value.length + 1,
        questionId: source.questionId,
        question: source.question,
        basis: source.basis,
        baseSql: source.baseSql,
        previewSql: source.previewSql,
        generationBasis: source.generationBasis,
        preview: source.preview,
        draftRevision: source.draftRevision,
        targetRevision: source.targetRevision,
        isCross: source.isCross,
        calcScope: source.calcScope,
        session,
        executionId: run.executionId,
        attemptId: run.attemptId,
        acceptedAt: run.acceptedAt ?? undefined,
        deadline: run.deadline,
        process: { entries: [] },
        answer: '',
        status: run.status
      }) - 1
    next = turns.value[index]
    if (source.stopRequested) await stopRun(next, token)
    else await poll(next, read, recovered || !conversationActive(run.status))
  } catch (error) {
    if (!current()) return
    if (next) return fail(error, next)
    const refusal = rejectedAdmission(error)
    if (refusal) {
      awaitingReceipt = undefined
      return showRefusal(error, refusal, true)
    }
    if (submissionUnknown.value && editorSessionFailure(error)) return fail(error)
    awaitingReceipt = undefined
    if (source.issue) {
      const reason = publicFailureReason(error, tr('failed'))
      if (editorSessionFailure(error) === 'ended') return endSession('session_ended')
      if (accessLost(error)) {
        fail(error)
        failure.value = ''
        boundaryIssue.value = {
          step: 'retry_submission_step',
          reason
        }
      } else {
        source.issue.retryMessage = reason
      }
    } else fail(error)
  } finally {
    if (pendingRetry.value === source) {
      pendingRetry.value = undefined
      submissionUnknown.value = false
      source.stopRequested = false
    }
    if (token === version && request === read && !read.signal.aborted) {
      busy.value = false
      request = undefined
    }
  }
}
const answerChoice = (turn: Turn, index: number) => {
  if (
    !available.value ||
    turn !== turns.value.at(-1) ||
    busy.value ||
    applying.value ||
    disconnected.value
  )
    return
  input.value = t('ai_conversation.answer_choice', {
    answer: turn.number,
    option: index + 1,
    text: turn.choices?.[index]
  })
  void send(index)
}
const stopRun = async (turn: Turn, token: number) => {
  turn.status = 'STOPPING'
  try {
    let page = await stopConversationExecution(turn.session!.sessionId, turn.executionId!)
    if (!currentEditor(token)) return
    checkPageScope(turn, page)
    if (conversationActive(page.status)) throw new Error('response_invalid')
    const after = turn.cursor ?? 0
    if (page.cursor > after && page.events[0]?.sequence !== after + 1) {
      page = await getConversationEvents(
        turn.session!.sessionId,
        turn.executionId!,
        after,
        new AbortController().signal
      )
      if (!currentEditor(token)) return
      checkPageScope(turn, page)
    }
    failure.value = ''
    applyPage(turn, page)
  } catch (error) {
    if (currentEditor(token)) {
      if (editorSessionFailure(error) || scopeChanged(error)) fail(error)
      else unreachable(turn)
    }
  } finally {
    if (token === version) {
      busy.value = false
      request = undefined
    }
  }
}
const stop = async () => {
  identityChanged()
  const turn = turns.value.at(-1)
  if (
    !turn ||
    turn.status === 'STOPPING' ||
    (!busy.value && !pendingRetry.value && turn.status !== 'UNREACHABLE')
  )
    return
  if (pendingRetry.value) {
    pendingRetry.value.stopRequested = true
    return
  }
  if (!turn.executionId) {
    turn.stopRequested = true
    return
  }
  request?.abort()
  if (!turn.session || !turn.executionId) {
    turn.status = 'CANCELLED'
    return
  }
  busy.value = true
  await stopRun(turn, version)
}
const suggestionTarget = (turn: Turn) => {
  const { resourceId, isCross, targetRevision } = props
  return {
    resourceId,
    isCross,
    unchanged: () =>
      resourceId === props.resourceId &&
      isCross === props.isCross &&
      targetRevision === props.targetRevision &&
      (!props.calcFieldDraft || turn.calcScope === calcScope(props.calcFieldDraft()))
  }
}
const copySuggestion = async (turn: Turn, result: AiAssistanceResult) => {
  identityChanged()
  if (turn.archived || busy.value || applying.value) return
  const token = version
  const target = suggestionTarget(turn)
  applying.value = true
  failure.value = ''
  try {
    const checked = await checkedSuggestion(turn, result, target.resourceId, target.isCross, true)
    const text = suggestionText(checked)
    if (!currentEditor(token) || !text) return
    if (!target.unchanged()) {
      failure.value = tr('stale_draft')
      return
    }
    await toClipboard(text)
    if (currentEditor(token)) ElMessage.success(t('data_set.copied_successfully'))
  } catch (error) {
    if (currentEditor(token)) fail(error)
  } finally {
    if (token === version) applying.value = false
  }
}
const apply = async (turn: Turn, result: AiAssistanceResult) => {
  identityChanged()
  const { session, executionId } = turn
  if (
    turn.archived ||
    busy.value ||
    applying.value ||
    !session ||
    !executionId ||
    (result.sql && !props.resourceId) ||
    !suggestionText(result)
  )
    return
  const token = version
  const draft = props.readDraft()
  const target = suggestionTarget(turn)
  const revision = props.draftRevision
  const historical = !!result.sql && !onCurrentTarget(turn)
  const unchanged = () =>
    draft === props.readDraft() && revision === props.draftRevision && target.unchanged()
  applying.value = true
  failure.value = ''
  try {
    const warnings = []
    if (historical)
      warnings.push(
        t('ai_conversation.source_copy', {
          source: sourceDescription(turn),
          target: currentDescription()
        })
      )
    if (revision !== turn.draftRevision) warnings.push(tr('overwrite_edits'))
    else if (!historical && draft.trim() && draft !== suggestionText(result))
      warnings.push(tr(props.calcFieldDraft ? 'replace_formula' : 'replace_draft'))
    if (warnings.length) {
      try {
        await ElMessageBox.confirm(warnings.join(' '), title(), {
          confirmButtonText: t('common.sure'),
          cancelButtonText: t('common.cancel'),
          type: 'warning'
        })
      } catch {
        return
      }
    }
    if (!currentEditor(token)) return
    if (!unchanged()) {
      failure.value = tr('stale_draft')
      return
    }
    const checked = await checkedSuggestion(turn, result, target.resourceId, target.isCross)
    if (!currentEditor(token)) return
    if (!unchanged()) {
      failure.value = tr('stale_draft')
      return
    }
    if (checked.calcField) emit('apply-formula', checked.calcField)
    else if (checked.sql) {
      copiedSuggestion.value = historical
        ? { reference: suggestionReference(turn, result), afterTurn: turns.value.length }
        : undefined
      emit('apply', checked.sql)
    }
  } catch (error) {
    if (currentEditor(token)) fail(error)
  } finally {
    if (token === version) applying.value = false
  }
}
</script>

<template>
  <el-button
    v-if="assistantVisible"
    text
    data-testid="dataset-sql-assistant-toggle"
    :aria-expanded="expanded"
    @click="expanded = !expanded"
  >
    {{ title() }}
  </el-button>
  <Teleport :to="host">
    <AssistantConversationPanel
      v-if="assistantVisible && expanded"
      class="dataset-sql-assistant"
      data-testid="dataset-sql-assistant-panel"
      input-test-id="dataset-sql-assistant-input"
      send-test-id="dataset-sql-assistant-send"
      v-model="input"
      :readonly="conversationPaused"
      :title="title()"
      :turns="displayedTurns"
      :disabled="
        !available ||
        conversationPaused ||
        connecting ||
        disconnected ||
        busy ||
        applying ||
        !!pendingRetry ||
        turns.at(-1)?.status === 'UNREACHABLE'
      "
      :workspace="calcFieldDraft ? host : host.parentElement"
      :editor-reserve="editorReserve"
      :send-status="sendStatus"
      @resize="emit('resize', $event)"
      @send="send()"
      @send-blocked="showReconnect = reconnecting"
    >
      <template #header-actions>
        <el-button text @click="newConversation">{{ tr('new_conversation') }}</el-button>
      </template>
      <template #previous="{ turn }">
        · {{ turn.issue ? tr(turn.issue.step) : tr('incomplete') }}</template
      >
      <template #attempt="{ turn }">
        <small v-if="turn.archived">{{ tr('readonly_history') }}</small>
        <p v-if="turn.unconfirmed" role="status">{{ tr('submission_unconfirmed') }}</p>
        <p v-if="turn.recovering" class="answer-status" role="status">
          {{ tr('editor_recovering') }}
        </p>
        <p
          v-else-if="!turn.archived && turn.status === 'SUBMITTING' && !submissionUnknown"
          class="answer-status"
          role="status"
        >
          {{ tr('submitting_question') }}
        </p>
        <p v-if="!turn.archived && turn.status === 'QUEUED'" class="answer-status" role="timer">
          {{ queueLabel(turn.acceptedAt) }}
        </p>
        <p
          v-else-if="
            !turn.archived && !turn.recovering && turn.status === 'RUNNING' && !submissionUnknown
          "
          class="answer-status"
          role="status"
        >
          {{ tr('running') }}
        </p>
        <p v-if="turn.recovery?.technicalRetries || turn.recovery?.corrections">
          {{ tr('technical_retries') }} {{ turn.recovery.technicalRetries }} ·
          {{ tr('corrections') }} {{ turn.recovery.corrections }}
        </p>
        <p v-if="!calcFieldDraft && targetOf(turn)" class="answer-target">
          {{ tr('original_target') }} · {{ sourceDescription(turn) }}
        </p>
        <p v-if="!calcFieldDraft && targetOf(turn) && !onCurrentTarget(turn)" class="answer-target">
          {{ tr('current_target') }} · {{ currentDescription() }}
        </p>
        <div
          v-if="turn.baseSql.trim() || turn.process.entries.length || singleSqlSuggestion(turn)"
          class="answer-details"
        >
          <details v-if="turn.baseSql.trim()" class="generation-basis">
            <summary :title="turn.basis">{{ tr('generated_from') }} · {{ turn.basis }}</summary>
            <div class="basis-snapshot">
              <div class="basis-heading">
                <strong>{{ tr(calcFieldDraft ? 'referenced_formula' : 'referenced_sql') }}</strong>
                <small
                  v-if="
                    calcFieldDraft && (targetOf(turn)?.resourceName || targetOf(turn)?.resourceId)
                  "
                >
                  {{ tr('resource') }} · {{ targetOf(turn)?.resourceName }}
                  <span v-if="targetOf(turn)?.resourceId">({{ targetOf(turn)?.resourceId }})</span>
                </small>
              </div>
              <pre
                tabindex="0"
                role="region"
                :aria-label="tr(calcFieldDraft ? 'referenced_formula' : 'referenced_sql')"
              ><code>{{ turn.baseSql }}</code></pre>
            </div>
          </details>
          <AssistantProcess
            :process="turn.process"
            :readonly="turn.archived"
            :elapsed="turn.metering && elapsedLabel(turn.metering.elapsedMillis)"
            :status="turn.status"
            :session-id="turn.session?.sessionId"
            :execution-id="turn.executionId"
            @update:open="turn.process.open = $event"
            @detail-error="error => !turn.archived && editorSessionFailure(error) && fail(error)"
          />
          <AssistantSqlEvidence
            v-if="singleSqlSuggestion(turn)"
            :tables="singleSqlSuggestion(turn)?.evidence"
          />
        </div>
        <AssistantAnswer v-if="turn.answer" :text="turn.answer" :readonly="turn.archived" />
        <div v-if="turn.choices" class="clarification-choices">
          <el-button
            v-for="(choice, i) in turn.choices"
            :key="i"
            :aria-pressed="turn.selectedChoice === i"
            :type="turn.selectedChoice === i ? 'primary' : undefined"
            :disabled="!available || turn !== turns.at(-1) || busy || applying || disconnected"
            @click="answerChoice(turn, i)"
          >
            <span class="choice-number">{{ i + 1 }}.</span>
            <span>{{ choice }}</span>
          </el-button>
        </div>
        <div
          v-for="result in turnSuggestions(turn)"
          :key="result.candidateId ?? 'final'"
          class="suggestion"
        >
          <AssistantSqlEvidence
            v-if="result.sql && turnSuggestions(turn).length > 1"
            :tables="result.evidence"
          />
          <div class="suggestion-code">
            <div class="suggestion-heading">
              <strong class="suggestion-title">{{ suggestionLabel(turn, result) }}</strong>
              <small>{{
                result.calcField
                  ? validationLabel(result.calcField.validation)
                  : tr('suggested_sql')
              }}</small>
              <el-button
                v-if="!turn.archived"
                text
                :disabled="busy || applying"
                @click="copySuggestion(turn, result)"
              >
                {{ tr(result.calcField ? 'copy_formula' : 'copy_sql') }}
              </el-button>
            </div>
            <pre
              :class="{ 'formula-preview': result.calcField }"
            ><code>{{ suggestionText(result) }}</code></pre>
          </div>
          <div v-if="!turn.archived" class="suggestion-actions">
            <el-button
              type="primary"
              :data-testid="result.sql ? 'dataset-sql-assistant-apply' : undefined"
              :disabled="
                busy ||
                applying ||
                (!!result.sql && !resourceId) ||
                (!!result.calcField && !canApplyCalcField(result.calcField.validation))
              "
              @click="apply(turn, result)"
              >{{ tr(result.sql && !onCurrentTarget(turn) ? 'copy_to_draft' : 'apply') }}</el-button
            >
            <el-button
              text
              :disabled="!available || busy || applying"
              data-testid="dataset-sql-assistant-reference"
              @click="!turn.archived && (selectedBasis = suggestionSource(turn, result))"
              >{{ tr('refer_to_suggestion') }}</el-button
            >
          </div>
        </div>
        <AssistantFailure
          v-if="turn.issue"
          :assistant="title()"
          :issue="turn.issue"
          :can-retry="turn.retryEligible && !!turn.attemptId"
          :has-failed-proposal="failedFormula(turn.result) && !!suggestionText(turn.result)"
          :disabled="!available || busy || applying || connecting || disconnected"
          :no-formula="
            !!calcFieldDraft &&
            turn.status === 'FAILED' &&
            !turn.result?.calcField &&
            !turn.suggestions?.length &&
            !hasFormulaProposal(turn.process)
          "
          @retry="retryAnswer(turn)"
        />
        <footer v-if="turn.metering" class="answer-metering">
          <span v-if="!turn.process.entries.length">{{
            elapsedLabel(turn.metering.elapsedMillis)
          }}</span>
          <span v-if="turn.modelRequests === 0">{{ tr('no_model_request') }}</span>
          <span v-else-if="turn.metering.usageStatus === 'MISSING'">{{ tr('usage_missing') }}</span>
          <template v-else>
            <span>{{ tr('input_tokens') }} {{ turn.metering.inputTokens ?? '—' }}</span>
            <span>{{ tr('output_tokens') }} {{ turn.metering.outputTokens ?? '—' }}</span>
            <span v-if="turn.metering.usageStatus === 'PARTIAL'">{{ tr('usage_partial') }}</span>
          </template>
        </footer>
      </template>
      <template #notice>
        <AssistantFailure
          v-if="boundaryIssue"
          :assistant="title()"
          :issue="boundaryIssue"
          :disabled="false"
          :no-formula="
            !!calcFieldDraft && boundaryIssue.step === 'submission_step' && !conversationPaused
          "
        />
        <p v-if="failure" role="alert">{{ failure }}</p>
      </template>
      <template #reference="{ locateQuestion }">
        <p v-if="!available && !boundaryIssue" role="status">{{ unavailableNotice }}</p>
        <p v-if="submissionUnknown" role="status">{{ tr('submission_unknown') }}</p>
        <p v-else-if="openingInterrupted || (disconnected && !turns.length)" role="alert">
          {{
            tr(openingInterrupted && turns.length ? 'opening_unsent' : 'connection_failed_unsent')
          }}
        </p>
        <p v-else-if="capacityReached" role="alert">{{ tr('session_capacity') }}</p>
        <p v-else-if="ended && (available || !conversationPaused)" role="status">{{ tr(ended) }}</p>
        <AssistantReference
          v-if="available && !busy && !conversationPaused"
          :model-value="selectedBasis"
          @update:model-value="selectedBasis = $event"
          :options="referenceOptions"
          :text="currentBasis?.sql"
          :origin="referenceOrigin"
          @locate="locateQuestion"
          :caption="currentBasis?.label ?? ''"
          :show-label="tr(calcFieldDraft ? 'view_formula' : 'view_sql')"
          :hide-label="tr(calcFieldDraft ? 'hide_formula' : 'hide_sql')"
          :hint="currentBasis?.preview ? tr('preview_reference_hint') : undefined"
        />
      </template>
      <template
        v-if="!openingInterrupted && (busy || turns.at(-1)?.status === 'UNREACHABLE')"
        #actions
      >
        <el-button v-if="!busy" data-testid="dataset-sql-assistant-resume" @click="resumeLast">{{
          tr('resume_progress')
        }}</el-button>
        <el-button data-testid="dataset-sql-assistant-stop" @click="stop">{{
          tr('stop')
        }}</el-button>
      </template>
    </AssistantConversationPanel>
  </Teleport>
</template>

<style scoped lang="less">
.clarification-choices {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 6px;

  .ed-button {
    min-width: 0;
    min-height: 32px;
    height: auto;
    margin: 0;
    padding: 6px 10px;
    white-space: normal;
    overflow-wrap: anywhere;
    text-align: start;
    line-height: 20px;
    --ed-button-disabled-text-color: var(--ed-text-color-regular);

    :deep(> span) {
      display: grid;
      grid-template-columns: 3ch minmax(0, 1fr);
      width: 100%;
      align-items: baseline;
    }

    &[aria-pressed='true'] {
      --ed-button-disabled-text-color: var(--ed-text-color-primary);
      --ed-button-disabled-bg-color: var(--ed-color-primary-light-9);
      --ed-button-disabled-border-color: var(--ed-color-primary);
    }
  }

  .choice-number {
    font-variant-numeric: tabular-nums;
  }
}
.answer-details {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 2px;

  :deep(> details > summary) {
    color: var(--ed-text-color-regular);
    font-size: 13px;
    line-height: 22px;
  }
}
.generation-basis {
  min-width: 0;
  summary {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}
.basis-snapshot {
  margin: 4px 0;
  border: 1px solid var(--ed-border-color);
  border-radius: 6px;
  overflow: hidden;
  pre {
    max-height: min(160px, 24vh);
    box-sizing: border-box;
    padding: 8px 10px;
    overflow: auto;
    white-space: pre;
    &:focus-visible {
      outline: 2px solid var(--ed-color-primary);
      outline-offset: -2px;
    }
  }
}
.basis-heading {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 2px 8px;
  padding: 4px 10px;
  background: var(--ed-fill-color-light);
  border-bottom: 1px solid var(--ed-border-color);
  font-size: 12px;
  line-height: 18px;
  strong {
    font-weight: 600;
  }
}
.suggestion,
.suggestion-code {
  min-width: 0;
}
.answer-target {
  margin: 4px 0 0;
  font-size: 12px;
}
.suggestion-code {
  border: 1px solid var(--ed-border-color);
  border-radius: 6px;
  background: var(--ed-fill-color-light);
  overflow: hidden;
  pre {
    padding: 10px 12px;
    white-space: pre;
  }
  .formula-preview {
    white-space: pre-wrap;
    overflow-wrap: anywhere;
  }
}
.suggestion-heading {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 2px 8px;
  align-items: center;
  padding: 8px 12px;
  border-bottom: 1px solid var(--ed-border-color);
  background: var(--ed-bg-color);
  .suggestion-title {
    grid-column: 1 / -1;
    font-size: 13px;
    line-height: 20px;
    color: var(--ed-text-color-primary);
  }
}
.suggestion-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  margin-top: 8px;
  .ed-button + .ed-button {
    margin-left: 0;
  }
}
.answer-status {
  margin: 0;
  color: var(--ed-text-color-secondary);
}
.answer-metering {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  font-size: 12px;
}
</style>
