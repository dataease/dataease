import { reactive } from 'vue'
import type { VisualizationRecovery } from '@/views/common/ai-visualization/visualizationRecovery'
import type {
  DesignFeedback,
  AuthoringImageFinding,
  AuthoringRenderOption,
  ReferenceMode
} from '@/api/visualization/authoringTypes'
import type { AiAnswerMetering, AiConversationEvents } from '@/api/aiConversation'
import type { VisualizationContext } from '@/views/common/ai-visualization/useVisualizationConversation'

type ModelAction = VisualizationContext['action']
type SpecialistAction = 'compose' | 'filters' | 'interactions' | 'style'
const delegateStages = {
  VISUALIZATION_ANALYSIS_PLAN: 'analysisPlan',
  VISUALIZATION_PROFILING: 'profiling',
  VISUALIZATION_METRIC_GROUPS: 'metricGroups',
  VISUALIZATION_SECTIONS: 'reviewSections',
  VISUALIZATION_REPLAN: 'replan',
  VISUALIZATION_CONFIRM_INDICATORS: 'confirmIndicators',
  VISUALIZATION_CONTRIBUTION: 'contribution',
  VISUALIZATION_CONTENT: 'content',
  VISUALIZATION_COMPACT_CONTENT: 'compactContent',
  VISUALIZATION_INTENT_REVIEW: 'intentReview',
  VISUALIZATION_DATA_REVIEW: 'dataReview',
  VISUALIZATION_LAYOUT: 'design',
  VISUALIZATION_ARTWORK: 'artwork',
  VISUALIZATION_REDRAW: 'redraw',
  VISUALIZATION_ART_REVIEW: 'artReview',
  VISUALIZATION_DEFAULT_LAYOUT: 'fallback',
  VISUALIZATION_VERIFIED_LAYOUT: 'verifiedLayout'
} as const

type ReviewStage = 'visualReview' | 'proposeDesign' | 'compareDesign'
type Stage =
  | ModelAction
  | SpecialistAction
  | (typeof delegateStages)[keyof typeof delegateStages]
  | 'matchTemplate'
  | 'readTemplate'
  | 'organizeReference'
  | 'applyReference'
  | 'reflowReference'
  | 'compareReference'
  | 'tryComposition'
  | 'catalog'
  | 'build'
  | 'query'
  | 'measure'
  | 'vision'
  | 'mask'
  | 'captureOriginal'
  | ReviewStage
  | 'reviseDesign'
  | 'keepDesign'
  | 'recheck'
  | 'restore'
  | 'verify'
  | 'rules'
  | 'queue'
  | VisualizationRecovery

export interface AuthoringProgress {
  started: number
  templateName?: string
  templateSummary?: import('./templateDesign').TemplateComposition['summary']
  templateAuto?: boolean
  imageReference?: { source: 'file' | 'material'; mode: ReferenceMode }
  referenceFallback?: boolean
  referenceAdapted?: boolean
  checkedGeometry?: boolean
  referenceUnavailable?: boolean
  referenceUnplaced?: boolean
  referenceArtUnavailable?: boolean
  referenceRestored?: boolean
  calibratedReference?: boolean
  referenceGap?: import('./referenceCoverage').EmptySide
  spaceRepairs?: {
    side: import('./referenceCoverage').EmptySide
    count: number
    space?: { axis: 'x' | 'y'; before: number; after: number }
  }[]
  comparedReference?: boolean
  ended?: number
  steps: {
    stage: Stage
    started: number
    round?: number
    detail?: DesignFeedback | 'after' | 'before'
  }[]
  reviewStage?: ReviewStage
  reviewRound?: number
  reviewStop?: 'satisfied' | 'measured' | 'retained' | 'stable' | 'limit' | 'unavailable'
  empty?: number
  measured?: number
  choices?: number
  reviewMode?: 'image' | 'text' | 'fallback'
  visionStatus?: 'disabled' | 'unconfirmed' | 'verified' | 'unavailable'
  imageFindings?: (AuthoringImageFinding & { title: string })[]
  adjustments?: (AuthoringRenderOption['action'] | 'designStyle' | 'designLayout')[]
  outcome?: 'unmeasured' | 'unchanged' | 'improved' | 'discarded' | 'unavailable'
  queried: number
  total: number
  usage: Map<string, AiAnswerMetering | null>
}

export function startProgress(): AuthoringProgress {
  return reactive({
    started: Date.now(),
    steps: [],
    queried: 0,
    total: 0,
    usage: new Map<string, AiAnswerMetering | null>()
  })
}

export function advance(progress: AuthoringProgress, stage: Stage, detail?: DesignFeedback) {
  if (progress.ended || progress.steps.at(-1)?.stage === stage) return
  const round = [
    'visualReview',
    'proposeDesign',
    'compareDesign',
    'reviseDesign',
    'keepDesign',
    'recheck',
    'restore'
  ].includes(stage)
    ? progress.reviewRound
    : undefined
  progress.steps.push({
    stage,
    started: Date.now(),
    ...(round && { round }),
    ...(detail && { detail })
  })
}

// Exclude the time the author spent deciding whether to retry. The original model work
// is still part of this turn, so keep the steps and metering that preceded the failure.
export function resumeProgress(progress: AuthoringProgress) {
  const delay = progress.ended ? Math.max(0, Date.now() - progress.ended) : 0
  progress.started += delay
  for (const step of progress.steps) step.started += delay
  progress.ended = undefined
  if (progress.steps.at(-1)?.stage === 'query') progress.steps.pop()
}

// A turn can involve routing, a specialist, retries and more than one delivery of a page.
// Count each execution once. The runtime already meters its delegates in that execution.
export function recordProgress(
  progress: AuthoringProgress,
  action: ModelAction | SpecialistAction | ReviewStage | 'matchTemplate',
  page?: AiConversationEvents,
  recovery?: VisualizationRecovery
) {
  if (progress.ended) return
  if (!page) {
    advance(progress, recovery || action)
    return
  }
  const previous = progress.usage.get(page.executionId)
  if (!previous || page.metering)
    progress.usage.set(page.executionId, page.metering || previous || null)
  if (page.status === 'QUEUED') advance(progress, 'queue')
  else if (['queue', 'reconnect'].includes(progress.steps.at(-1)?.stage ?? ''))
    advance(progress, action)
  if (page.recovery?.technicalRetries && page.recovery.reason) advance(progress, 'serviceRetry')
  for (const event of page.events) {
    if (Object.hasOwn(delegateStages, event.type))
      advance(progress, delegateStages[event.type as keyof typeof delegateStages])
  }
}

export function turnUsage(progress: AuthoringProgress) {
  let input: number | undefined
  let output: number | undefined
  let partial = false
  for (const usage of progress.usage.values()) {
    if (usage?.usageStatus !== 'COMPLETE') partial = true
    if (!usage || usage.usageStatus === 'MISSING') continue
    if (usage.inputTokens == null || usage.outputTokens == null) partial = true
    if (usage.inputTokens != null) input = (input ?? 0) + usage.inputTokens
    if (usage.outputTokens != null) output = (output ?? 0) + usage.outputTokens
  }
  if (input == null && output == null) return
  return { input: input ?? '—', output: output ?? '—', partial }
}
