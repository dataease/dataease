<script setup lang="ts">
import { computed, inject, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Lexer } from 'marked'
import { uuid } from 'vue-uuid'
import {
  authoringCalcQuestion,
  authoringSqlQuestion
} from '@/views/common/ai-visualization/datasetHandoff'
import iconAiFilled from '@/assets/svg/icon_ai_filled.svg'
import iconNewChatOutlined from '@/assets/svg/icon_new-chat_outlined.svg'
import iconRightOutlined12 from '@/assets/svg/icon_right_outlined_12.svg'
import iconDoneOutlinedSuggestion from '@/assets/svg/icon_done_outlined_suggestion.svg'
import iconReferenceOutlined from '@/assets/svg/icon_reference_outlined.svg'
import iconCopyOutlined from '@/assets/svg/icon_copy_outlined.svg'
import { Icon } from '@/components/icon-custom'
import AssistantConversationPanel from '@/components/assistant/AssistantConversationPanel.vue'
import AssistantReference from '@/components/assistant/AssistantReference.vue'
import AssistantProcess from './AssistantProcess.vue'
import AssistantSqlEvidence from './AssistantSqlEvidence.vue'
import AssistantAnswer from '@/components/assistant/AssistantAnswer.vue'
import AssistantFailure from './AssistantFailure.vue'
import { useAssistantDataset } from './assistantDataset'
import { conversationFailureReason, terminalFailure, type AnswerFailure } from './assistantFailure'
import {
  applyProcessEvent,
  hasFormulaProposal,
  sqlValidationKey,
  type AnswerProcess
} from './assistantProcess'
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
import { admissionReasonKey, aiFailureKey, rejectedAdmission } from '@/api/aiService'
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
import CodeLayout from './CodeLayout.vue'

const props = defineProps<{
  host: HTMLElement
  editorHost: HTMLElement
  editorReserve?: number
  isCross: boolean
  sqlVariableDetails?: string
  systemVariableNames: string[]
  systemVariableIds?: Record<string, string>
  resourceId: string
  resourceLabel: string
  dialect?: string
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
const assistantDataset = useAssistantDataset()
const tr = (key: string) => t(`ai_conversation.${key}`)
const canApplySuggestion = ({ calcField, sqlValidation }: AiAssistanceResult) => {
  if (!calcField) return sqlValidation == null || !!sqlValidationKey(sqlValidation)
  return ['DETAIL_PASS', 'NO_PREVIEW_ROWS', 'AGGREGATE_PLACEHOLDER'].includes(calcField.validation)
}
const validationLabel = ({ calcField, sqlValidation, sqlValidationReason }: AiAssistanceResult) => {
  if (!calcField) {
    if (sqlValidation == null) return tr('suggested_sql')
    return tr(sqlValidationKey(sqlValidation, sqlValidationReason) ?? 'validation_unknown')
  }
  const { validation } = calcField
  if (validation === 'DETAIL_PASS') return tr('detail_pass')
  if (validation === 'NO_PREVIEW_ROWS') return tr('empty_preview')
  if (validation === 'AGGREGATE_PLACEHOLDER') return tr('aggregate_placeholder')
  if (validation === 'INVALID' || validation === 'PREVIEW_FAILED') return tr('calc_failed')
  return tr('validation_unknown')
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
  dialect?: string
  question: string
  answer: string
  choices?: { number: number; text: string; label: string }[]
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
const handoffQuestion = inject(
  props.calcFieldDraft ? authoringCalcQuestion : authoringSqlQuestion,
  undefined
)
if (handoffQuestion) {
  watch(
    [available, handoffQuestion],
    ([ready, question]) => {
      if (ready && question && !input.value) {
        expanded.value = true
        input.value = question
        handoffQuestion.value = ''
        // The author explicitly launched the linked assistant. Suggestions still require
        // the normal receipt, field validation, confirmation and native dataset save.
        void nextTick(() => {
          if (expanded.value && input.value === question) void send()
        })
      }
    },
    { immediate: true }
  )
}
const failure = ref('')
const boundaryIssue = ref<AnswerFailure & { messageKey?: string }>()
const crossSourceNotice = computed(() =>
  boundaryIssue.value?.messageKey === 'i18n_ai_cross_unsupported' ? boundaryIssue.value.reason : ''
)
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
const panel = ref<{ focusInput: () => void }>()
const selectReference = (source: SuggestionSource | 'draft' | 'auto') => {
  selectedBasis.value = source
  panel.value?.focusInput()
}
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
  const label = admissionReasonKey(key?.replace(/^i18n_ai_/, ''))
  const reason = label ? tr(label) : publicFailureReason(error, tr('unknown_failure'))
  boundaryIssue.value = {
    step: retry ? 'retry_submission_step' : 'submission_step',
    messageKey: key,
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
    } else boundaryIssue.value = { ...issue, messageKey }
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
const generatingSuggestion = computed(() => {
  const turn = turns.value.at(-1)
  return busy.value && turn?.status === 'RUNNING' ? primarySuggestion(turn) : undefined
})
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
const applyLabel = (turn: Turn, result: AiAssistanceResult) =>
  tr(result.sql && !onCurrentTarget(turn) ? 'copy_to_draft' : 'apply')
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
const canReference = computed(() => available.value && !busy.value && !conversationPaused.value)
const hasDraft = computed(() => !!chooseBasis('draft')?.sql.trim())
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
    return { question, choices, prompt: question.slice(question.lastIndexOf('\n') + 1) }
  }
}
type Clarification = NonNullable<ReturnType<typeof clarification>>
const repeatedQuestion = (text: string, options: Clarification) => {
  const prior = clarification(text)
  if (prior?.prompt === options.prompt && prior.choices.join('\n') === options.choices.join('\n'))
    return prior
}

// Some replies explain each option in a list just before repeating the short labels.
// Move those descriptions to the buttons only when every label matches in order.
const listedChoices = (options: Clarification) => {
  const intro = options.question.slice(0, -options.prompt.length).trimEnd()
  if (!intro) return
  const repeated = repeatedQuestion(intro, options)
  if (repeated) {
    options.question = repeated.question
    return
  }
  const list = Lexer.lex(intro).at(-1)
  if (
    list?.type !== 'list' ||
    (list.ordered && list.start !== 1) ||
    list.items.length !== options.choices.length ||
    !intro.endsWith(list.raw)
  )
    return
  const labels = list.items.map(item => item.text.trim())
  for (const [i, label] of labels.entries()) {
    const text = options.choices[i]
    if (
      label.includes('\n') ||
      (label !== text && !label.startsWith(text + '：') && !label.startsWith(text + ':'))
    )
      return
  }
  const before = intro.slice(0, -list.raw.length).trimEnd()
  if (before && !before.endsWith(options.prompt) && !/[:：]$/.test(before)) return
  options.question = before.endsWith(options.prompt)
    ? before
    : [before, options.prompt].filter(Boolean).join('\n\n')
  return labels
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
  const labels = props.calcFieldDraft ? undefined : listedChoices(options)
  if (!props.calcFieldDraft) {
    // The model can repeat its question after a tool. Keep the preceding explanation.
    for (const item of turn.process.entries) {
      if (item.kind !== 'text' || item === beforeTool) continue
      const prior = repeatedQuestion(item.text, options)
      if (prior) item.text = prior.question.slice(0, -prior.prompt.length).trimEnd()
    }
  }
  if (beforeTool) beforeTool.text = options.question
  else turn.answer = options.question
  // Keep the original number and text for both button clicks and typed replies.
  const seen = new Set<string>()
  turn.choices = options.choices.flatMap((text, i) => {
    const label = labels?.[i] ?? text
    const key = text + '\n' + label
    if (!props.calcFieldDraft && seen.has(key)) return []
    seen.add(key)
    return [{ number: i + 1, text, label }]
  })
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
  const sqlVariableDetails = props.sqlVariableDetails
  const targetRevision = props.targetRevision
  const draftRevision = props.draftRevision
  const unchanged = () =>
    source === props.resourceId &&
    isCross === props.isCross &&
    sqlVariableDetails === props.sqlVariableDetails &&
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
      dialect: props.dialect,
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
      const [folder] = await getDatasetCreationFolders(true)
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
    // Older previews can refer to a different target or parameter snapshot.
    const useDraftParameters =
      !calcField &&
      source &&
      (!basis.prior || onCurrentTarget(basis.prior.turn)) &&
      (!basis.preview ||
        (basis.preview.resourceId === source &&
          basis.preview.isCross === isCross &&
          basis.preview.revision === draftRevision))
    const systemVariableNames = calcField
      ? undefined
      : [...new Set(props.systemVariableNames)]
          .sort(
            (a, b) =>
              Number(question.includes(b) || sql.includes(b)) -
              Number(question.includes(a) || sql.includes(a))
          )
          .slice(0, 64)
    const opening = {
      scene: calcField ? ('dataset-calc-field' as const) : ('dataset-sql' as const),
      ...(calcField?.dataset.id ? undefined : assistantDataset?.forConversation()),
      calcField:
        calcField && draft !== sql ? { ...calcField, currentExpression: draft } : calcField,
      resourceId: basis.preview?.resourceId ?? source,
      isCross: basis.preview?.isCross ?? isCross,
      preview: basis.preview,
      sqlVariableDetails: useDraftParameters ? sqlVariableDetails : undefined,
      systemVariableNames,
      systemVariableIds:
        systemVariableNames?.length && props.systemVariableIds
          ? Object.fromEntries(
              Object.entries(props.systemVariableIds).filter(([name]) =>
                systemVariableNames.includes(name)
              )
            )
          : undefined,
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
                optionNumber: previous.choices[choice].number,
                text: previous.choices[choice].text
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
        dialect: source.dialect,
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
    option: turn.choices?.[index].number,
    text: turn.choices?.[index].text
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
  <el-tooltip v-if="assistantVisible" :content="title()" placement="bottom" effect="dark">
    <el-button
      text
      class="assistant-toggle"
      data-testid="dataset-sql-assistant-toggle"
      :aria-label="title()"
      :aria-expanded="expanded"
      @click="expanded = !expanded"
    >
      <el-icon>
        <Icon name="icon_ai_filled"><iconAiFilled class="svg-icon" /></Icon>
      </el-icon>
    </el-button>
  </el-tooltip>
  <Teleport
    v-if="expanded && canReference && selectedBasis !== 'draft' && hasDraft"
    :to="editorHost"
  >
    <div class="editor-actions">
      <button type="button" class="reference-draft" @click="selectReference('draft')">
        <el-icon>
          <Icon name="icon_reference_outlined"><iconReferenceOutlined class="svg-icon" /></Icon>
        </el-icon>
        <span>{{ tr('reference_to_assistant') }}</span>
      </button>
    </div>
  </Teleport>
  <Teleport :to="host">
    <AssistantConversationPanel
      v-if="assistantVisible && expanded"
      ref="panel"
      class="dataset-sql-assistant"
      :class="{ 'has-cross-source-notice': crossSourceNotice }"
      data-testid="dataset-sql-assistant-panel"
      input-test-id="dataset-sql-assistant-input"
      send-test-id="dataset-sql-assistant-send"
      stop-test-id="dataset-sql-assistant-stop"
      :stoppable="!openingInterrupted && (busy || turns.at(-1)?.status === 'UNREACHABLE')"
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
      @stop="stop"
    >
      <template #header-actions>
        <el-tooltip :content="tr('new_conversation')" placement="top" effect="dark">
          <el-button
            text
            class="new-chat-toggle"
            :aria-label="tr('new_conversation')"
            @click="newConversation"
          >
            <el-icon>
              <Icon name="icon_new-chat_outlined"><iconNewChatOutlined class="svg-icon" /></Icon>
            </el-icon>
          </el-button>
        </el-tooltip>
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
            <summary :title="turn.basis">
              <span>{{ tr('generated_from') }} · {{ turn.basis }}</span>
              <el-icon class="expand-icon">
                <Icon name="icon_right_outlined_12"><iconRightOutlined12 class="svg-icon" /></Icon>
              </el-icon>
            </summary>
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
            :key="choice.number"
            :aria-pressed="turn.selectedChoice === i"
            :type="turn.selectedChoice === i ? 'primary' : undefined"
            :disabled="!available || turn !== turns.at(-1) || busy || applying || disconnected"
            @click="answerChoice(turn, i)"
          >
            <span class="choice-number">{{ choice.number }}.</span>
            <span>{{ choice.label }}</span>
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
              <strong class="suggestion-title" :title="suggestionLabel(turn, result)">{{
                suggestionLabel(turn, result)
              }}</strong>
              <el-tooltip
                v-if="!turn.archived"
                :content="tr(result.calcField ? 'copy_formula' : 'copy_sql')"
                placement="top"
                effect="dark"
              >
                <el-button
                  text
                  class="suggestion-copy"
                  :aria-label="tr(result.calcField ? 'copy_formula' : 'copy_sql')"
                  :disabled="busy || applying"
                  @click="copySuggestion(turn, result)"
                >
                  <el-icon>
                    <Icon name="icon_copy_outlined"><iconCopyOutlined class="svg-icon" /></Icon>
                  </el-icon>
                </el-button>
              </el-tooltip>
            </div>
            <small class="suggestion-meta">{{ validationLabel(result) }}</small>
            <CodeLayout
              suggestion
              :source="suggestionText(result)"
              :kind="result.calcField ? 'formula' : 'sql'"
              :dialect="turn.dialect"
            />
          </div>
          <div v-if="!turn.archived" class="suggestion-actions">
            <el-button
              secondary
              :data-testid="result.sql ? 'dataset-sql-assistant-apply' : undefined"
              :loading="result === generatingSuggestion"
              :disabled="
                busy || applying || (!!result.sql && !resourceId) || !canApplySuggestion(result)
              "
              @click="apply(turn, result)"
            >
              <template #icon>
                <el-icon>
                  <Icon name="icon_done_outlined_suggestion"
                    ><iconDoneOutlinedSuggestion class="svg-icon"
                  /></Icon>
                </el-icon>
              </template>
              <span
                v-if="result === generatingSuggestion"
                class="generating-label"
                :data-action="applyLabel(turn, result)"
                >{{ tr('generating_answer') }}</span
              >
              <template v-else>{{ applyLabel(turn, result) }}</template>
            </el-button>
            <el-button
              secondary
              :disabled="!available || busy || applying"
              data-testid="dataset-sql-assistant-reference"
              @click="!turn.archived && selectReference(suggestionSource(turn, result))"
            >
              <template #icon>
                <el-icon>
                  <Icon name="icon_reference_outlined"
                    ><iconReferenceOutlined class="svg-icon"
                  /></Icon>
                </el-icon>
              </template>
              {{ tr('refer_to_suggestion') }}
            </el-button>
          </div>
        </div>
        <AssistantFailure
          v-if="turn.issue"
          class="answer-failure"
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
        <p v-if="crossSourceNotice" class="cross-source-notice" role="status">
          {{ crossSourceNotice }}
        </p>
        <AssistantFailure
          v-else-if="boundaryIssue"
          :assistant="title()"
          :issue="boundaryIssue"
          :disabled="false"
          :no-formula="
            !!calcFieldDraft && boundaryIssue.step === 'submission_step' && !conversationPaused
          "
        />
        <p v-if="failure" role="alert">{{ failure }}</p>
      </template>
      <template #status>
        <p v-if="!available && !boundaryIssue" role="status">{{ unavailableNotice }}</p>
        <p v-if="submissionUnknown" role="status">{{ tr('submission_unknown') }}</p>
        <p v-else-if="openingInterrupted || (disconnected && !turns.length)" role="alert">
          {{
            tr(openingInterrupted && turns.length ? 'opening_unsent' : 'connection_failed_unsent')
          }}
        </p>
        <p v-else-if="capacityReached" role="alert">{{ tr('session_capacity') }}</p>
        <p v-else-if="ended && (available || !conversationPaused)" role="status">{{ tr(ended) }}</p>
      </template>
      <template #reference="{ locateQuestion }">
        <AssistantReference
          v-if="canReference && selectedBasis !== 'auto'"
          :key="selectedBasis"
          :text="currentBasis?.sql"
          :origin="referenceOrigin"
          @locate="locateQuestion"
          @cancel="selectReference('auto')"
          :caption="currentBasis?.label ?? tr('unavailable_reference')"
          :show-label="tr(calcFieldDraft ? 'view_formula' : 'view_sql')"
          :hide-label="tr(calcFieldDraft ? 'hide_formula' : 'hide_sql')"
        />
      </template>
      <template
        v-if="!openingInterrupted && !busy && turns.at(-1)?.status === 'UNREACHABLE'"
        #actions
      >
        <el-button data-testid="dataset-sql-assistant-resume" @click="resumeLast">{{
          tr('resume_progress')
        }}</el-button>
      </template>
    </AssistantConversationPanel>
  </Teleport>
</template>

<style scoped lang="less">
.editor-actions {
  display: flex;
  flex: 0 0 36px;
  align-items: flex-start;
  justify-content: flex-end;
  padding: 0 8px;
}
.reference-draft {
  display: flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
  padding: 2px 10px;
  border: 1px solid var(--ed-border-color);
  border-radius: 6px;
  background: var(--ed-bg-color);
  box-shadow: 0 2px 4px rgb(31 35 41 / 8%);
  color: var(--ed-text-color-regular);
  font-size: 14px;
  line-height: 22px;
  cursor: pointer;

  &:hover,
  &:focus-visible {
    border-color: var(--ed-color-primary);
    color: var(--ed-color-primary);
  }
  span {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}
.assistant-toggle {
  width: 28px;
  height: 28px;
  padding: 0;
  margin-right: 16px;
  border-radius: 6px;
  color: #1f2329;

  .ed-icon {
    font-size: 20px;
  }

  &:hover,
  &[aria-expanded='true'] {
    background: rgba(31, 35, 41, 0.1);
  }

  &:active {
    background: rgba(31, 35, 41, 0.2);
  }
}
.new-chat-toggle {
  width: 26px;
  height: 26px;
  padding: 0;
  border-radius: 6px;
  color: #1f2329;

  .ed-icon {
    font-size: 18px;
  }

  &.is-text:not(.is-disabled):hover {
    background: #1f23291a;
  }

  &.is-text:not(.is-disabled):active {
    background: #1f232933;
  }
}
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
div.answer-failure {
  margin: 0;
}
.answer-details {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 12px;
  color: #8f959e;
  font-weight: 400;
  font-size: 14px;
  line-height: 22px;

  :deep(> details > summary),
  :deep(> .assistant-process > button) {
    color: #8f959e;
    font-weight: 400;
    font-size: 14px;
    line-height: 22px;
  }
}
.generation-basis {
  min-width: 0;
  summary {
    display: flex;
    align-items: center;
    list-style: none;
    span {
      min-width: 0;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    &::-webkit-details-marker {
      display: none;
    }
  }
  .expand-icon {
    flex: none;
    margin-left: 8px;
    font-size: 12px;
    transition: transform 0.2s;
  }
  &[open] > summary .expand-icon {
    transform: rotate(90deg);
  }
}
.basis-snapshot {
  padding: 12px 16px;
  margin: 4px 0;
  border-radius: 12px;
  background: #f5f6f7;
  color: #1f2329;
  pre {
    width: 100%;
    max-height: 400px;
    box-sizing: border-box;
    margin: 0;
    padding: 0;
    background: transparent;
    overflow-y: auto;
    white-space: pre;
    &:focus-visible {
      outline: 2px solid var(--ed-color-primary);
      outline-offset: -2px;
    }
  }
  code {
    font-weight: 400;
    font-size: 14px;
    line-height: 22px;
  }
}
.basis-heading {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 2px 8px;
  margin-bottom: 8px;
  font-weight: 500;
  font-size: 14px;
  line-height: 22px;
  strong {
    font-weight: 500;
  }
}
.suggestion,
.suggestion-code {
  min-width: 0;
}
.answer-target {
  margin: 0;
  color: #646a73;
  font-weight: 400;
  font-size: 14px;
  line-height: 22px;
}
.suggestion-code {
  width: 100%;
  box-sizing: border-box;
  padding: 16px;
  border: 1px solid #dee0e3;
  border-radius: 12px;
  background: var(--ed-bg-color);
  overflow: hidden;
}
.suggestion-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  .suggestion-title {
    max-width: 80%;
    overflow: hidden;
    color: var(--ed-text-color-primary);
    font-weight: 500;
    font-size: 16px;
    line-height: 24px;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}
.suggestion-copy.is-text {
  flex: none;
  width: 21.33px;
  height: 21.33px;
  padding: 0;
  border-radius: 6px;

  .ed-icon {
    font-size: 16px;
  }

  &:not(.is-disabled):hover {
    background: rgba(31, 35, 41, 0.1);
  }
}
.suggestion-meta {
  display: block;
  margin: 4px 0 8px;
  font-weight: 400;
  font-size: 14px;
  line-height: 22px;
}
.suggestion-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
  margin-top: 12px;

  .ed-button + .ed-button {
    margin-left: 0;
  }

  .generating-label {
    display: inline-grid;
    color: var(--ed-text-color-primary);

    // Reserve the localized action's width while the answer is streaming.
    &::before {
      height: 0;
      visibility: hidden;
      content: attr(data-action);
    }
  }
}
.has-cross-source-notice :deep(.assistant-empty) {
  display: none;
}
.cross-source-notice {
  margin: 8px 0;
  padding: 12px 16px;
  border-radius: 6px;
  background: var(--ed-color-primary-light-9);
  color: var(--ed-text-color-primary);
  line-height: 22px;
  overflow-wrap: anywhere;
}
.answer-status {
  margin: 0;
  color: var(--ed-text-color-secondary);
}
.answer-metering {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  height: 22px;
  gap: 4px 12px;
  color: #646a73;
  font-weight: 400;
  font-style: normal;
  font-size: 14px;
  line-height: 22px;
  letter-spacing: 0;
}
</style>
