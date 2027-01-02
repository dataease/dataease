<script setup lang="ts">
import { computed, nextTick, onScopeDispose, ref, shallowRef, watch } from 'vue'
import type { Tree } from '@/views/visualized/data/dataset/form/CreatDsGroup.vue'
import AiChatComposer from './AiChatComposer.vue'
import { authoringDatasets } from './authoringDatasets'
import AiContextChip from './AiContextChip.vue'
import AiPageStage from './AiPageStage.vue'
import { registerMaterialPreviews } from '@/utils/resourceImages'
import { composeReadouts } from './autonomousDesign'
import { prepareSections } from './referenceComposition'
import {
  pinTemplate,
  sameReference,
  resolveReference,
  type PageReference,
  type ReferenceSelection
} from './referenceSelection'
import AiGenerationTrace from './AiGenerationTrace.vue'
import AiCreationAnalysis from './AiCreationAnalysis.vue'
import AiPageReceipt from './AiPageReceipt.vue'
import type { ArtRegion } from '@/api/visualization/authoringTypes'
import AiArtControls from './AiArtControls.vue'
import AiPageDirections from './AiPageDirections.vue'
import AiPageGoal from './AiPageGoal.vue'
import { usePageGuidance } from './usePageGuidance'
import { useArtPreference } from './artPreference'
import AiIllustrationCard from './AiIllustrationCard.vue'
import {
  canvasArt,
  illustrationCard,
  illustrationContext,
  illustrationItems,
  offeredArt,
  imageReference,
  prepareIllustration,
  sameArtwork,
  type ArtCard,
  type IllustrationUse
} from './illustration'
import {
  advance,
  recordProgress,
  startProgress,
  turnUsage,
  resumeProgress,
  type AuthoringProgress
} from './authoringProgress'
import { canStyleReadings, mergeTaskChange, startTasks, type TaskRun } from './authoringTasks'
import { reviewGeneratedPage } from './reviewGeneratedPage'
import { fitTemplateReadings } from './templateAppearance'
import { applyChartReadings, sameAnalysisBindings, type ChartReading } from './creationReading'
import type { CapturePreview } from './nativePreviewScene'
import { usePageGeneration } from './usePageGeneration'
import { DEFAULT_CANVAS_STYLE_DATA_SCREEN_DARK } from '@/views/chart/components/editor/util/dataVisualization'
import AssistantMark from '@/assets/svg/icon_ai_filled.svg'
import NewChatIcon from '@/assets/svg/icon_new-chat_outlined.svg'
import MoreIcon from '@/assets/svg/icon_more_outlined.svg'
import { ElMessageBox } from 'element-plus-secondary'
import { cloneDeep, isEqual, isEqualWith, omit, pick } from 'lodash-es'
import { useI18n } from '@/hooks/web/useI18n'
import { useEmitt } from '@/hooks/web/useEmitt'
import eventBus from '@/utils/eventBus'
import { normalizeCanvasStyle } from '@/utils/normalizeCanvasStyle'
import { preserveReboundConfiguration } from './nativeRebinding'
import { createReboundCopy } from './reboundCopy'
import { rememberGridBeforeUndo, rememberVerifiedGrid } from '@/utils/dashboardGridPosition'
import { authoringReadout } from './authoringReadout'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { snapshotStoreWithOut } from '@/store/modules/data-visualization/snapshot'
import type { VisualizationDialogueTurn } from '@/api/aiVisualization'
import { inspectionDatasets, proposalDatasets, useAuthoringCatalog } from './useAuthoringCatalog'
import type {
  AuthoringCanvasType,
  CreativeContext,
  PageDirection,
  AuthoringAnalysis,
  AuthoringChart,
  AuthoringChartType,
  AuthoringDataset,
  AuthoringDataPreparation,
  AuthoringFilterChoice,
  AuthoringFilterField,
  AuthoringPlan,
  AuthoringProof,
  AuthoringRenderBox,
  AuthoringRenderOption,
  AuthoringRoute
} from '@/api/visualization/authoringTypes'
import AiThinkingIndicator from '@/views/common/ai-visualization/AiThinkingIndicator.vue'
import {
  useVisualizationConversation,
  type VisualizationContext
} from '@/views/common/ai-visualization/useVisualizationConversation'
import {
  authoringNativeType,
  authoringUnit,
  canvasDesignBounds,
  canvasItems,
  describeDashboardGrid,
  dashboardLayerItems,
  hydrateAuthoringCatalog,
  isAuthoringDataChart,
  prepareEditorChange,
  prepareEditorPage,
  previewScreenPalette,
  type ScreenPalette,
  type NativeCanvasSnapshot
} from './nativeCanvas'
import {
  hydrateNativeEditFields,
  nativeDifferences,
  nativeEditContext,
  nativeEditable
} from './nativeEdit'
import { filterConditionReceipt, findQueryField } from './authoringQueryEdits'
import { canApplyCreation, describeCreatedComponents } from './directAuthoringResult'
import {
  composeBatchArrangement,
  describeBatchArrangement,
  matchesCreationGrid
} from './batchArrangement'
import { authoringRouteDirectory, queryReviewRoute, routedTargetName } from './authoringRoute'
import {
  changedQueryBindings,
  describeArrangement,
  describeComponents,
  inspectCanvas,
  inspectableComponents,
  fixSelectedIssues,
  type EditorAction,
  type Issue
} from './editorAuthoring'
import { chartTypes } from '@/views/common/ai-visualization/creationPlan'
import { preparedDatasetAvailable } from '@/views/common/ai-visualization/datasetHandoff'
import DatasetPreparationDialog from '@/views/common/ai-visualization/DatasetPreparationDialog.vue'
import {
  requiresInteractionPreview,
  nativeJumps,
  applyJumpPreview,
  jumpDifferences,
  type JumpPreview
} from './nativeJumps'
import { hasNativeLinkages, installNativeLinkages, saveNativeLinkages } from './nativeLinkages'
import { stageCanvasLinkages } from '@/utils/canvasLinkageDraft'
import AiInteractionSummary from './AiInteractionSummary.vue'
import { interactionSummary, type InteractionRow } from './interactionSummary'
import {
  hasOuterParams,
  outerParameters,
  outerParamDifferences,
  type OuterParamPreview
} from './nativeOuterParams'
import { nativeExternalRemovalTargets } from './nativeRemoval'
import { embeddedTargetNames } from './authoringCanvasTargets'
import { hasDesktopEdit, hasMobileEdit, mobilePreviewSnapshot } from './nativeMobile'
import {
  authoringThemeTemplateStillAvailable,
  previewDashboardTheme,
  type DashboardThemeOption,
  type AuthoringThemeTemplate
} from './authoringThemeTemplate'
import AiChartPreview from './AiChartPreview.vue'
import AiSingleChartProposal from './AiSingleChartProposal.vue'
import { singleChartChoice, singleChartTypes, type SingleChartChoice } from './singleChartChoice'
import AiNativeInsertionPreview from './AiNativeInsertionPreview.vue'
import {
  loadNativeInsertionCatalog,
  hydrateNativeInsertions,
  insertionDatasetFields,
  nativeInsertionsStillAvailable
} from './nativeInsertions'
import { nativeChartFilterFields } from './nativeChartFilterTree'
import { captureGridContents, type GridPreviewContent } from './dashboardPreviewContents'
import AiDashboardLayoutPreview from './AiDashboardLayoutPreview.vue'
import AiPageCheckResults from './AiPageCheckResults.vue'
import { captureInspectionLayout } from './inspectionLayoutReview'
import { reviewedLayoutIssues, withReviewedTitles } from './authoringInspection'
import { hasInspectionTitle } from './inspectionChartRepairs'
import { alternativeInspectionFixes } from './inspectionFinding'
import AiPageCheckExample from './AiPageCheckExample.vue'
import {
  commitInspection,
  sameInspectionComponents,
  inspectionViewConfig,
  inspectionKey,
  inspectionDisplayTitles,
  inspectionPreviews,
  locateInspection
} from './pageInspection'
import { chartPreviewCell, chartPreviewGrid } from './nativeChartPreview'
import AiLayoutThemePicker from './AiLayoutThemePicker.vue'
import { commitLayoutStylePreview, type LayoutStylePreview } from './layoutStylePreview'
import addIcon from '@/assets/svg/icon_add_outlined.svg'
import editIcon from '@/assets/svg/icon_edit_outlined.svg'
import layoutIcon from '@/assets/svg/icon_style-set_outlined.svg'
import reviewIcon from '@/assets/svg/icon_search-outline_outlined.svg'
import closeIcon from '@/assets/svg/icon_close_outlined.svg'

const props = defineProps<{
  canvasType: AuthoringCanvasType
  resourceId: string
  visible: boolean
  pageStage?: HTMLElement
  datasetTree?: Tree[]
}>()
const emit = defineEmits<{ close: [] }>()
const store = dvMainStoreWithOut()
const history = snapshotStoreWithOut()
const { emitter } = useEmitt()
const { t } = useI18n('ai_authoring')
const { t: translate } = useI18n()
const actions = [
  { id: 'add', label: 'new_chart', icon: addIcon },
  { id: 'modify', label: 'modify_chart', icon: editIcon },
  { id: 'layout', label: 'layout_style', icon: layoutIcon },
  { id: 'check', label: 'page_check', icon: reviewIcon }
] as const
const dashboard = computed(() => props.canvasType === 'dashboard')
const artStyle = useArtPreference(computed(() => props.canvasType))
const artContext = ref(0)
function clearReference() {
  artContext.value++
  artStyle.reference.value = undefined
}
const popperClass = computed(() => (dashboard.value ? undefined : 'authoring-dark-popper'))
const generation = usePageGeneration()
const requesting = shallowRef<Turn>()
const conversation = useVisualizationConversation(
  (operation, page, recovery) => {
    const turn = requesting.value
    if (turn)
      recordProgress(
        turn.progress,
        operation === 'guide'
          ? 'matchTemplate'
          : operation === 'layout' && turn.tasks?.active
          ? turn.tasks.active
          : operation === 'check' && turn.ctx.action === 'create' && !turn.route?.review
          ? turn.progress.reviewStage ?? 'visualReview'
          : operation,
        page,
        recovery
      )
  },
  context => {
    // A full-page design iteration has its own render and comparison budget.
    if (context.checkLayout?.render?.designer || context.action === 'guide') return
    const tasks = requesting.value?.tasks
    if (!tasks) return
    if (tasks.remaining <= 0) throw Error(t('editor.task_limit'))
    tasks.remaining--
  }
)
const adjustingChart = shallowRef<Turn>()
const afterFieldCheck = shallowRef<() => void>()
const busy = computed(
  () =>
    !!afterFieldCheck.value ||
    !!requesting.value ||
    conversation.busy.value ||
    !!adjustingChart.value
)
let run = 0
let active = true
onScopeDispose(() => {
  active = false
  run++
})
const action = ref<EditorAction>('add')
const explicitAction = ref<EditorAction>()
const selectBeforeSending = ref(false)
const showOptions = ref(false)
const input = ref('')
const layoutCheckPrompt = ref<string>()
watch(
  input,
  text => {
    if (text !== layoutCheckPrompt.value) layoutCheckPrompt.value = undefined
  },
  { flush: 'sync' }
)
const layout = ref('keep')
const arranging = computed(() => explicitAction.value === 'layout' && action.value === 'layout')
const {
  datasetIds,
  catalog,
  catalogReady,
  loadError,
  choices,
  unavailable,
  selecting,
  selectDatasets,
  refreshCatalog,
  loadDataset
} = useAuthoringCatalog({
  action: 'add',
  canvasType: props.canvasType,
  resourceId: props.resourceId
})
const panelBody = ref<HTMLElement>()
const directory = computed(() =>
  authoringDatasets(catalog.value, props.datasetTree, unavailable.value)
)
function selectedSources() {
  return datasetIds.value.length ? { datasetIds: [...datasetIds.value] } : {}
}
const composer = ref<InstanceType<typeof AiChatComposer>>()
const applying = ref(false)
const pendingTheme = shallowRef<DashboardThemeOption>()
const screenPalette = ref<ScreenPalette | 'keep'>('keep')
const preparedPage = shallowRef<LayoutStylePreview & { turn?: Turn }>()
const pageError = ref('')
const previewHeading = ref<HTMLElement>()
const checkExampleOpen = ref(false)
const revision = ref(0)
const selection = computed(() => String(store.curComponent?.id ?? ''))
const canvasId = computed(() => {
  const selected = store.curComponent
  if (selected?.component === 'DeTabs' && store.curTabName)
    return selected.id + '--' + store.curTabName
  return selected?.canvasId || 'canvas-main'
})
const resourceSettings = () => {
  const info = store.dvInfo.watermarkInfo as {
    settingContent?: { enable?: boolean; enablePanelCustom?: boolean }
  } | null
  const watermark = info?.settingContent
  return {
    name: store.dvInfo.name,
    ...(props.canvasType === 'dashboard' && { mobileLayout: !!store.dvInfo.mobileLayout }),
    ...(watermark?.enable &&
      watermark.enablePanelCustom && {
        selfWatermarkStatus: Boolean(store.dvInfo.selfWatermarkStatus)
      })
  }
}
const removalTargets = computed(() =>
  nativeExternalRemovalTargets(
    store.nowPanelJumpInfoTargetPanel,
    store.nowPanelOuterParamsInfoV2[store.dvInfo.id]
  )
)
const snapshot = (): NativeCanvasSnapshot => ({
  savedResource: /^[1-9]\d*$/.test(String(props.resourceId)) && !!store.dvInfo.id,
  resource: resourceSettings(),
  jumps: store.dvInfo.id ? store.nowPanelJumpInfo : undefined,
  removalTargets: removalTargets.value,
  linkage:
    store.dvInfo.id || Object.keys(store.canvasLinkageBaseline).length
      ? store.nowPanelTrackInfo
      : undefined,
  componentData: store.componentData,
  canvasViewInfo: store.canvasViewInfo,
  canvasStyleData: store.canvasStyleData
})
const scopedItems = () => canvasItems(store.componentData, canvasId.value) || []
const isDataChart = (component?: NativeCanvasSnapshot['componentData'][number] | null) =>
  isAuthoringDataChart(component, component ? store.canvasViewInfo[component.id] : undefined)
const editingSelectedChart = computed(
  () => explicitAction.value === 'modify' && action.value === 'modify'
)
function chartOnActiveLayer(id: string) {
  const item = scopedItems().find(item => String(item.id) === id)
  if (
    item &&
    item.category !== 'hidden' &&
    item.isShow !== false &&
    !(props.canvasType === 'dashboard' && item.dashboardHidden) &&
    isDataChart(item) &&
    store.canvasViewInfo[item.id] &&
    !['rich-text', 'picture-group'].includes(store.canvasViewInfo[item.id].type)
  )
    return item
}
const editTarget = computed(() =>
  store.curBatchOptComponents.length > 1 ? undefined : chartOnActiveLayer(selection.value)
)
const selectedTitle = computed(() => {
  const item = editTarget.value
  return item ? store.canvasViewInfo[item.id]?.title || item.name : undefined
})
function chartEditBlock(item: typeof editTarget.value) {
  if (!item) return undefined
  if (!nativeEditable(item)) return 'editor.modify_locked'
  if (!/^[1-9]\d*$/.test(String(store.canvasViewInfo[item.id]?.tableId)))
    return 'editor.modify_no_dataset'
}
const editBlocked = computed(() => chartEditBlock(editTarget.value))
const editPrompt = computed(() => {
  const item = editTarget.value
  if (!item)
    return t(selectBeforeSending.value ? 'editor.modify_pick_before_send' : 'editor.modify_pick')
  if (editBlocked.value) return t(editBlocked.value)
  return t('editor.modify_target', { name: item.name || store.canvasViewInfo[item.id]?.title })
})
const pageStarters = [
  { key: 'overview', action: 'create' },
  { key: 'trend', action: 'add' },
  { key: 'detail', action: 'add' }
] as const
type PageStarter =
  | (typeof pageStarters)[number]
  | { key: 'auto'; action: 'create'; direction?: PageDirection }

type Change = ReturnType<typeof prepareEditorChange>
type TaskReceipt = { ctx: VisualizationContext; plan: AuthoringPlan; proof: AuthoringProof }
interface Submission {
  sources: string[]
  preferred?: EditorAction
  art: ReturnType<typeof artStyle.request>
}
interface Turn {
  readout?: Awaited<ReturnType<typeof authoringReadout>>
  submitted?: Submission
  art?: ArtCard
  otherArt?: ArtCard
  artBackdrop?: boolean
  artError?: string
  artOrigin?: Turn
  artChanges?: AuthoringPlan['changes']
  input: string
  progress: AuthoringProgress
  starter?: PageStarter
  displayPrompt?: string
  creative?: CreativeContext
  reference?: PageReference
  referenceChoice?: ReferenceSelection
  templateTask?: AbortController
  sourceNames?: string[]
  selectedTitle?: string
  directPage?: boolean
  visualRepairs?: AuthoringRenderOption[]
  queryFailed?: boolean
  stopped?: boolean
  automatic?: boolean
  route?: AuthoringRoute
  tasks?: TaskRun
  taskSteps?: TaskReceipt[]
  needsScreenLayout?: boolean
  action: EditorAction
  scope: string
  ctx: VisualizationContext
  epoch: number
  version: NativeCanvasSnapshot
  selected: string
  canvasId: string
  contentId: string | null
  originCanvasId: string
  catalog: AuthoringDataset[]
  plan?: AuthoringPlan
  analysis?: AuthoringAnalysis
  proof?: AuthoringProof
  jumps?: JumpPreview
  outerParameters?: OuterParamPreview
  subjectTemplate?: AuthoringThemeTemplate
  targetNames?: Map<string, string>
  mobilePreview?: NativeCanvasSnapshot
  previewDesktop?: boolean
  previewContents?: Record<string, GridPreviewContent>
  previewGrid?: VisualizationContext['dashboardGrid']
  gridCell?: { width: number; height: number }
  insertions?: Awaited<ReturnType<typeof hydrateNativeInsertions>>
  change?: Change
  arrangingBatch?: boolean
  batchLayoutSummary?: string
  batchRendered?: Change
  batchArrangement?: TaskReceipt
  originalChart?: ChartProposalState
  chartDatasetSelection?: string
  chartError?: string
  queryBindings?: ReturnType<typeof changedQueryBindings>
  interactionRows?: InteractionRow[]
  draftReview?: NonNullable<Awaited<ReturnType<typeof reviewDraft>>> & {
    ctx: VisualizationContext
    base: Change
    selected: Issue[]
    titles: Record<string, string>
    rendered?: Change
  }
  checkPhase?: 'model' | 'rules'
  issues?: Issue[]
  includeGridChecks?: boolean
  selectionError?: string
  selectedFixes?: Issue[]
  error?: string
  applied?: boolean
  copied?: boolean
  appliedQuery?: { id: string; version: NativeCanvasSnapshot; epoch: number }
  resultDetails?: ReturnType<typeof describeCreatedComponents>
  filterQuestion?: Turn
  filterFields?: { confirmed: AuthoringFilterChoice[]; selected: AuthoringFilterChoice[] }
}
type ChartProposalState = Required<Pick<Turn, 'proof' | 'plan' | 'change'>> &
  Pick<Turn, 'ctx' | 'catalog' | 'insertions'>

// MobileConfigPanel opens the native phone designer at 375 CSS pixels.
const mobileGrid = { columns: 72, items: [] }
const mobileCell = {
  width: (375 - 4) / mobileGrid.columns,
  height: ((375 - 4) / mobileGrid.columns) * 1.6
}
const turns = shallowRef<Turn[]>([])
// Older messages remain readable, without retaining their full editable
// canvases, authorization proofs, chart rows or generated images.
const historyText = shallowRef<{ input: string; answer: string; names: string[] }[]>([])
function archiveEarlierTurns() {
  const end = turns.value.length - 7
  if (end <= 0) return
  const prior = turns.value.slice(0, end)
  const history = prior
    .filter(turn => !turn.automatic)
    .map(turn => {
      const summary =
        pendingQuestions(turn.plan).join('\n') ||
        turn.plan?.advice?.join('\n') ||
        turn.plan?.charts?.map(c => c.title).join(t('editor.list_separator')) ||
        turn.plan?.name
      return {
        input: turn.displayPrompt || turn.input,
        names: turn.sourceNames || [],
        answer:
          turn.error ||
          [turn.applied ? t('editor.done') : undefined, summary].filter(Boolean).join(' · ') ||
          t('outdated')
      }
    })
  historyText.value = [...historyText.value, ...history]
  turns.value = turns.value.slice(end)
  for (const turn of turns.value) {
    if (turn.filterQuestion && prior.includes(turn.filterQuestion) && !turn.filterQuestion.proof)
      turn.filterQuestion = undefined
    if (turn.artOrigin && prior.includes(turn.artOrigin) && !turn.artOrigin.proof)
      turn.artOrigin = undefined
  }
}
const latest = computed(() => turns.value.at(-1))
// A receipt describes the exact native snapshot that was committed. Undo or a subsequent
// manual edit must not display live figures as if they belonged to the original result.
const appliedPages = new WeakMap<object, string>()
function arrangementScope(draft: NativeCanvasSnapshot, id: string) {
  const layer = canvasItems(draft.componentData, id) || []
  const items = props.canvasType === 'dashboard' ? dashboardLayerItems(layer, id) : layer
  return describeArrangement(items, draft, props.canvasType, id, store.pcMatrixCount.x)
}
const arrangementTurn = computed(() => {
  const turn = turns.value.at(-1)
  return turn?.ctx.action === 'arrange' &&
    turn.originCanvasId === canvasId.value &&
    turn.ctx.resourceId === props.resourceId
    ? turn
    : undefined
})
const arrangementContext = computed(() =>
  arrangementScope(snapshot(), arrangementTurn.value?.canvasId ?? canvasId.value)
)
const generatingLayout = computed(
  () => !!requesting.value && arranging.value && arrangementTurn.value === requesting.value
)
const layoutPreview = computed(() => {
  const page = preparedPage.value
  return page &&
    arranging.value &&
    page.epoch === revision.value &&
    (!page.turn || fresh(page.turn))
    ? page
    : undefined
})
const layoutStatus = computed(() => {
  const page = layoutPreview.value
  if (!page) return t('editor.arrange_wait')
  return t(page.theme || page.moved.length ? 'editor.pending' : 'editor.arrange_current')
})
const hasMovableItems = computed(() =>
  arrangementContext.value.components.some(item => !item.locked)
)
const fixIds = ref<string[]>([])
const keyFor = (task: EditorAction) => actions.find(a => a.id === task)!.label
const currentTask = computed(() => (explicitAction.value || latest.value ? action.value : 'home'))
const emptyRoot = computed(() => canvasId.value === 'canvas-main' && !store.componentData.length)
const guidanceActive = computed(
  () =>
    props.visible &&
    emptyRoot.value &&
    currentTask.value === 'home' &&
    !busy.value &&
    !applying.value
)
// A failed or not-yet-applied page is still an empty canvas. Keep the
// full reference picker available without restarting home recommendations.
const referenceActive = computed(
  () =>
    guidanceActive.value ||
    (props.visible &&
      emptyRoot.value &&
      !explicitAction.value &&
      !busy.value &&
      !applying.value &&
      (latest.value?.ctx.action === 'create' ||
        latest.value?.route?.action === 'create' ||
        (latest.value?.ctx.action === 'route' && !!latest.value.error)))
)
const guidance = usePageGuidance({
  active: guidanceActive,
  referenceActive,
  revision: computed(() => String(store.dvInfo.contentId ?? '') + '-' + revision.value),
  canvas: computed(() => props.canvasType),
  resource: computed(() => props.resourceId),
  datasets: datasetIds,
  selecting,
  draft: input,
  art: artStyle
})
const { pending: guidanceTask, error: guidanceError, revisionText } = guidance

const greeting = computed(() => {
  if (!emptyRoot.value) return t('chat.editGreeting')
  return t(dashboard.value ? 'chat.greeting' : 'chat.screenGreeting')
})
const activePage = computed(() => {
  // Turns are shallow to keep the frozen canvas out of Vue proxies. Read the versioned list
  // directly so a new plan on the same turn also refreshes the stage.
  const turn = turns.value.at(-1)
  return turn && turn === requesting.value && turn.directPage && !turn.error && props.visible
    ? {
        progress: turn.progress,
        change: turn.change,
        centerScreen: !turn.version.savedResource,
        gridCell: turn.gridCell,
        previewGrid: turn.previewGrid
      }
    : undefined
})
const preparingReference = computed(() => guidanceTask.value === 'reference')
const canSend = computed(
  () => !!input.value.trim() && !busy.value && !applying.value && !preparingReference.value
)
// A field check can finish after Enter. Drop the pending intent synchronously if a
// failed check removes a dataset, so we can never silently send with a wider scope.
watch(
  [datasetIds, input, selection, revision, canvasId, () => props.visible, () => props.resourceId],
  () => {
    afterFieldCheck.value = undefined
  },
  { flush: 'sync' }
)
watch(selecting, pending => {
  if (pending || !afterFieldCheck.value) return
  const resume = afterFieldCheck.value
  afterFieldCheck.value = undefined
  if (active && props.visible) resume()
})
function update() {
  turns.value = [...turns.value]
}
// Follow the in-flight step inside the assistant only. Leave the canvas and
// users reading an older turn alone.
watch(
  () => requesting.value?.progress.steps.length,
  () => {
    const body = panelBody.value
    const step = body?.querySelector<HTMLElement>('.trace-steps .current')
    if (!body || !step) return
    const bounds = body.getBoundingClientRect(),
      row = step.getBoundingClientRect()
    const over = row.bottom - bounds.bottom + 12
    if (over > 0 && over < row.height + 80) body.scrollTop += over
  },
  { flush: 'post' }
)

function scrollToActive(selector = '[data-active]') {
  void nextTick(() => {
    const body = panelBody.value
    const target = body?.querySelector<HTMLElement>(selector)
    if (body && target)
      body.scrollTop += target.getBoundingClientRect().top - body.getBoundingClientRect().top - 16
  })
}
function sendOnEnter(event: KeyboardEvent) {
  if (event.shiftKey || event.isComposing || event.keyCode === 229) return
  event.preventDefault()
  if (canSend.value) void generate()
}
function matchesSelectedSource(turn: Turn) {
  const usesSelection = turn.action === 'add' || turn.route?.taskPlan?.operations.includes('add')
  return !usesSelection || isEqual(turn.ctx.datasetIds ?? [], datasetIds.value)
}
function matchesEditor(turn: Turn) {
  return (
    active &&
    turn.epoch === revision.value &&
    (turn.action === 'check' || turn.originCanvasId === canvasId.value) &&
    (turn.ctx.action === 'arrange' ||
      (turn.action !== 'modify' && !turn.ctx.nativeEdit) ||
      turn.selected === selection.value) &&
    matchesSelectedSource(turn) &&
    (turn.action !== 'layout' || turn.ctx.layout === layout.value) &&
    turn.ctx.resourceId === props.resourceId &&
    (!store.dvInfo.id || turn.ctx.resourceId === String(store.dvInfo.id)) &&
    turn.action === action.value
  )
}
function fresh(turn: Turn) {
  return latest.value === (turn.artOrigin ?? turn) && matchesEditor(turn)
}
function matchesFilterSource(turn: Turn) {
  if (!turn.applied) return matchesEditor(turn)
  const after = turn.appliedQuery
  return (
    !!after &&
    active &&
    after.epoch === revision.value &&
    turn.originCanvasId === canvasId.value &&
    turn.ctx.resourceId === props.resourceId &&
    turn.ctx.canvasType === props.canvasType &&
    turn.action === action.value &&
    (!store.dvInfo.id || String(store.dvInfo.id) === props.resourceId) &&
    matchesSelectedSource(turn) &&
    (turn.action !== 'layout' || turn.ctx.layout === layout.value)
  )
}
type DeliveredTurn = Turn & { proof: AuthoringProof; plan: AuthoringPlan }
function recentDialogue(): DeliveredTurn[] {
  const recent = turns.value
    .slice(-7)
    .filter(
      (turn): turn is DeliveredTurn =>
        !!turn.proof &&
        !!turn.plan &&
        !turn.error &&
        (turn.originCanvasId === canvasId.value ||
          (action.value === 'check' && turn.ctx.action === 'check')) &&
        turn.ctx.resourceId === props.resourceId &&
        turn.ctx.canvasType === props.canvasType
    )
    .slice(-6)
  // A failed preflight has a verified model plan. Keep only its retry handle, without
  // treating it as delivered dialogue or re-running the model for a data error.
  const keep = new Set<Turn>(recent)
  const retryable = turns.value.at(-1)
  if (retryable?.queryFailed && matchesEditor(retryable)) keep.add(retryable)
  for (const turn of turns.value) {
    if (!keep.has(turn) || turn.applied || turn !== latest.value) releaseTaskSteps(turn)
    if (!keep.has(turn) && turn !== latest.value) {
      turn.referenceChoice = undefined
      turn.reference = undefined
    }
    if (turn.proof && !keep.has(turn)) {
      void conversation.release(turn.proof.sessionId)
      if (turn.originalChart && turn.originalChart.proof.sessionId !== turn.proof.sessionId)
        void conversation.release(turn.originalChart.proof.sessionId)
      if (turn.batchArrangement) void conversation.release(turn.batchArrangement.proof.sessionId)
      turn.batchArrangement = undefined
      if (turn.draftReview) void conversation.release(turn.draftReview.proof.sessionId)
      turn.draftReview = undefined
      turn.originalChart = undefined
      turn.proof = undefined
      turn.previewContents = undefined
    }
  }
  return recent
}
function attachDialogue(ctx: VisualizationContext, answered?: Turn, targetCanvas?: string) {
  const history = recentDialogue()
  if (ctx.presetOnly) return
  if (ctx.action === 'check') {
    ctx.dialogue = history
      .filter(turn => turn.ctx.action === 'check' && turn.epoch === revision.value)
      .map(turn => ({ proof: turn.proof, state: 'previous' }))
    if (!ctx.dialogue.length) delete ctx.dialogue
    return
  }
  const recent = history.filter(turn =>
    ctx.action === 'arrange'
      ? turn.ctx.action === 'arrange' && turn.canvasId === targetCanvas
      : ctx.action !== 'modify' ||
        (turn.ctx.action === 'modify' &&
          turn.ctx.targetId === ctx.targetId &&
          turn.canvasId === targetCanvas)
  )
  if (!recent.length) return
  let pending: DeliveredTurn | undefined
  for (const turn of recent) {
    if (
      turn === answered ||
      (targetCanvas && targetCanvas !== turn.canvasId) ||
      turn.applied ||
      !matchesEditor(turn) ||
      (turn.change && filterFieldsPending(turn))
    )
      pending = undefined
    else if (turn.ctx.action === 'create' && ctx.action !== 'route') pending = undefined
    else if (turn.change || (!ctx.nativeEdit && turn.plan.charts.length)) pending = turn
    else if (!turn.plan.questions.length) pending = undefined
  }
  const ids = new Set(ctx.components?.map(c => c.id))
  ctx.dialogue = recent.map((turn): VisualizationDialogueTurn => {
    const art = ctx.action === 'illustrate' && turn.applied ? currentArt(turn) : undefined
    const targets = art
      ? art.targetId
        ? [art.targetId]
        : []
      : turn.change?.affectedIds.filter(id => ids.has(id))
    return {
      proof: turn.proof,
      ...(art && { illustrationChoice: art.index + 1 }),
      ...(art && turn.artBackdrop && { illustrationBackdrop: true }),
      state: turn.applied ? 'applied' : turn === pending ? 'pending' : 'previous',
      ...(targets?.length && { targetIds: targets }),
      ...(turn.applied && matchesAnalysisSnapshot(turn) && { currentSnapshot: true })
    }
  })
  if (pending) ctx.plan = pending.plan
}
// Renderers may initialize empty parameters or replace the cached query result while a
// style suggestion is pending. Neither changes the saved chart configuration.
const dashboardPixels = ['left', 'top', 'width', 'height'] as const
function sameConfig(
  current: NativeCanvasSnapshot,
  before: NativeCanvasSnapshot,
  context?: Pick<VisualizationContext, 'action' | 'canvasType' | 'routeContext' | 'targetId'>
) {
  // Opening the native inspector resizes the viewport. Dashboard grid units remain authoritative.
  const sameComponents =
    context?.action === 'check'
      ? sameInspectionComponents(current.componentData, before.componentData, context.canvasType)
      : (context?.action === 'modify' ||
          context?.action === 'arrange' ||
          context?.action === 'illustrate') &&
        context.canvasType === 'dashboard'
      ? isEqualWith(current.componentData, before.componentData, (a, b, key, parent) => {
          if (key === 'style' && parent?.component && 'sizeX' in parent && 'sizeY' in parent)
            return isEqual(omit(a, dashboardPixels), omit(b, dashboardPixels))
          return undefined
        })
      : isEqual(current.componentData, before.componentData)
  if (
    !isEqual(current.jumps, before.jumps) ||
    !isEqual(current.removalTargets, before.removalTargets) ||
    !isEqual(current.linkage, before.linkage) ||
    !isEqual(current.resource, before.resource) ||
    !sameComponents ||
    !isEqual(current.canvasStyleData, before.canvasStyleData)
  )
    return false
  // The native label panel can finish initializing after submission. Its generated
  // formatter belongs to the editor selection, even when the author names another chart.
  const selectedChartId =
    context?.action === 'route'
      ? context.routeContext?.layers
          .find(layer => layer.key === context.routeContext?.activeLayer)
          ?.components.find(item => item.selected)?.id
      : context?.action === 'modify' || context?.action === 'layout'
      ? selection.value || context.targetId
      : undefined
  const views = (v: NativeCanvasSnapshot) =>
    Object.fromEntries(
      Object.entries(v.canvasViewInfo).map(([id, view]) => {
        const compared =
          v === current && (context?.action === 'check' || id === selectedChartId)
            ? inspectionViewConfig(
                view,
                before.canvasViewInfo[id],
                v.canvasStyleData.dashboard?.themeColor === 'dark'
              )
            : view
        const { data, ...config } = compared
        // Native chart refresh initializes absent link and jump switches to their disabled value.
        return [
          id,
          {
            ...config,
            jumpActive: config.jumpActive ?? false,
            linkageActive: config.linkageActive ?? false,
            calParams: config.calParams?.length ? config.calParams : null
          }
        ]
      })
    )
  return isEqual(views(current), views(before))
}
watch(
  [
    () => store.componentData,
    () => store.canvasViewInfo,
    () => store.canvasStyleData,
    () => store.nowPanelTrackInfo,
    removalTargets,
    resourceSettings
  ],
  () => {
    const pending = latest.value
    const baseline = preparedPage.value ?? pending?.appliedQuery ?? pending
    if (
      baseline &&
      baseline.epoch === revision.value &&
      !sameConfig(
        snapshot(),
        baseline.version,
        preparedPage.value ? { action: 'arrange', canvasType: props.canvasType } : pending?.ctx
      )
    )
      revision.value++
  },
  { deep: true }
)
watch(
  () => store.dvInfo.contentId,
  () => revision.value++
)
watch(
  [layout, pendingTheme, screenPalette, arranging, canvasId, () => props.resourceId],
  () => {
    preparedPage.value = undefined
    pageError.value = ''
  },
  { flush: 'sync' }
)
watch(
  [arranging, canvasId, () => props.resourceId, () => props.visible],
  () => {
    preparedPage.value = undefined
    pendingTheme.value = undefined
    screenPalette.value = 'keep'
    if (!props.visible) checkExampleOpen.value = false
    pageError.value = ''
  },
  { flush: 'sync' }
)
watch([canvasId, () => props.resourceId], () => {
  clearReference()
  recentDialogue()
})
watch(selection, () => {
  selectBeforeSending.value = false
  if (editingSelectedChart.value) showOptions.value = true
  if (
    !latest.value?.appliedQuery &&
    latest.value?.ctx.action !== 'arrange' &&
    (latest.value?.action === 'modify' || latest.value?.ctx.nativeEdit)
  )
    revision.value++
})
function scope(
  task: EditorAction,
  id = canvasId.value,
  target?: NonNullable<typeof editTarget.value>,
  draft = snapshot(),
  detachQueryTargets = false
): VisualizationContext {
  const native = task === 'layout' || task === 'modify'
  const dashboardLayout = !target && (native || task === 'add') && props.canvasType === 'dashboard'
  const layer = canvasItems(draft.componentData, id) || []
  const items =
    task === 'check'
      ? inspectableComponents(draft, props.canvasType)
          .slice(0, 128)
          .map(({ item }) => item)
      : target
      ? [target]
      : dashboardLayout
      ? dashboardLayerItems(layer, id)
      : layer
  const components = describeComponents(
    items,
    draft.canvasViewInfo,
    native,
    draft,
    props.canvasType,
    id,
    detachQueryTargets
  )
  if (task === 'add') {
    for (const component of components) {
      if (!component.hasFixedFilters) continue
      const fields = nativeChartFilterFields(draft.canvasViewInfo[component.id]?.customFilter)
      const refs = new Set([...component.fieldIds, ...(fields || [])])
      if (fields && refs.size <= 64) component.fieldIds = [...refs]
      else delete component.hasFixedFilters
    }
  }
  return {
    resourceId: props.resourceId,
    canvasType: props.canvasType,
    action: target ? 'modify' : native ? 'layout' : task,
    draftRevision: String(store.dvInfo.contentId ?? '') + '-' + revision.value,
    components:
      task === 'check'
        ? components.map((entry, index) => {
            const item = items[index]
            const view = draft.canvasViewInfo[item.id]
            const titleEditable = !!view && hasInspectionTitle(view, item)
            return {
              ...entry,
              titleEditable,
              ...(titleEditable && { title: (view.title || '').slice(0, 100) })
            }
          })
        : components,
    ...(dashboardLayout && {
      dashboardGrid: describeDashboardGrid(items, draft.canvasViewInfo, store.pcMatrixCount.x, true)
    }),
    ...(task === 'add' && selectedSources()),
    ...(task === 'add' && { theme: draft.canvasStyleData.dashboard?.themeColor }),
    ...(target &&
      draft.canvasViewInfo[target.id]?.tableId && {
        datasetIds: [String(draft.canvasViewInfo[target.id].tableId)]
      }),
    ...(native && {
      layout: task === 'layout' ? layout.value : 'keep',
      theme: 'keep',
      targetId: target
        ? String(target.id)
        : items.some(item => String(item.id) === selection.value)
        ? selection.value
        : undefined,
      nativeEdit: nativeEditContext(
        draft,
        props.canvasType,
        items,
        canvasDesignBounds(draft, id),
        !target && id === 'canvas-main'
      )
    })
  }
}
function addsNative(plan?: AuthoringPlan) {
  return plan?.changes?.some(change => change.op === 'addQuery' || change.op === 'addComponent')
}
function removedIds(plan?: AuthoringPlan) {
  return (plan?.changes || []).flatMap(change => (change.op === 'delete' ? [change.id] : []))
}
function insertedComponents(turn: Turn) {
  if (!turn.change || !nativeInsertionPreview(turn)) return []
  const previous = new Set(
    (canvasItems(turn.version.componentData, turn.canvasId) || []).map(item => item.id)
  )
  return (canvasItems(turn.change.componentData, turn.canvasId) || []).filter(
    item => !previous.has(item.id)
  )
}
function proposalLabel(turn: Turn) {
  if (turn.ctx.action === 'illustrate') return t('art.propose')
  if (turn.ctx.action === 'create')
    return t(props.canvasType === 'dashboard' ? 'create_dashboard' : 'create_screen')
  if (turn.route?.taskPlan) return t('editor.task_preview')
  if (turn.route?.specialist) return t('editor.specialist_' + turn.route.specialist)
  if (turn.ctx.presetOnly && turn.ctx.layout) return t(turn.ctx.layout)
  if (turn.ctx.filterChoice?.componentId) return t('editor.refined_filter')
  if (removedIds(turn.plan).length) return t('editor.edit_components')
  const added = insertedComponents(turn)
  if (added.length > 1) return t('editor.new_chart')
  const item = added[0]
  return item?.component === 'VQuery'
    ? t('editor.add_query')
    : item?.name || t('editor.' + keyFor(turn.action))
}
function nativeInsertionPreview(turn: Turn) {
  return (
    turn.artChanges?.some(change => change.op === 'addComponent') ||
    addsNative(turn.plan) ||
    removedIds(turn.plan).length > 0 ||
    (turn.action === 'add' && !!turn.plan?.charts.length)
  )
}
// Both model plan formats end in the same native chart. Mixed changes keep their canvas preview.
function singleAddedChart(turn: Turn) {
  const { plan, change } = turn
  if (
    !plan ||
    !change ||
    turn.ctx.action === 'create' ||
    turn.route?.action === 'create' ||
    turn.route?.taskPlan ||
    turn.route?.rearrange ||
    turn.route?.review ||
    plan.queries.length ||
    plan.placements?.length
  )
    return
  const ops = plan.changes || []
  if (
    !(ops.length === 1 && ops[0].op === 'addComponent' && !plan.charts.length) &&
    !(plan.charts.length === 1 && !ops.length && turn.action === 'add')
  )
    return
  const items = insertedComponents(turn)
  if (items.length !== 1) return
  const item = items[0]
  const view = change.canvasViewInfo[item.id]
  return view &&
    isAuthoringDataChart(item, view) &&
    !['picture-group', 'rich-text'].includes(view.type)
    ? view
    : undefined
}
function chartTargetId(turn: Turn) {
  return turn.ctx.action === 'modify' ? turn.ctx.targetId ?? turn.selected : turn.selected
}
function proposalChart(turn: Turn) {
  if (turn.route?.rearrange || turn.route?.review) return
  if (turn.ctx.action !== 'modify') return singleAddedChart(turn)
  const id = turn.ctx.targetId
  if (id && turn.change && turn.version.canvasViewInfo[id] && turn.plan?.changes?.length)
    return turn.change.canvasViewInfo[id]
}
const previewChart = computed(() => {
  const turn = turns.value.at(-1)
  return turn && proposalChart(turn)
})
const chartChoice = computed(() => {
  const turn = turns.value.at(-1)
  return turn?.plan && previewChart.value
    ? singleChartChoice(turn.plan, previewChart.value, turn.ctx.action === 'modify')
    : undefined
})
function dashboardCell(id: string, style = store.canvasStyleData) {
  // DeCanvas sizes both the main dashboard and each Tab against its own viewport.
  const viewport = document.getElementById('edit-' + id)
  const width = ((viewport?.clientWidth || style.width) - 4) / store.pcMatrixCount.x
  const height =
    style.dashboardAdaptor === 'withWidth'
      ? width * 1.6
      : (viewport?.clientHeight || style.height) / store.pcMatrixCount.y
  return { width, height }
}
// The native screen toolbar scales only the editor viewport. Fit the first AI page
// between the rulers and the assistant without changing any design coordinates.
function fitNewScreen(style: NativeCanvasSnapshot['canvasStyleData']) {
  if (style.tScale !== DEFAULT_CANVAS_STYLE_DATA_SCREEN_DARK.tScale) return
  const center = document.getElementById('dv-main-center')
  const viewport = center?.querySelector<HTMLElement>(':scope > .content')
  const ruler = center?.querySelector<HTMLElement>('.de-ruler-icon-outer')
  if (!viewport?.clientWidth || !viewport.clientHeight || !ruler) return
  const margin = Math.max(ruler.offsetWidth, ruler.offsetHeight) + 10
  const fit = Math.min(
    (viewport.clientWidth - 2 * margin) / style.width,
    (viewport.clientHeight - 2 * margin) / style.height
  )
  if (fit > 0 && fit < style.tScale) style.tScale = Math.max(10, Math.floor(fit * 100)) / 100
}

// After native ruler initialization, align the newly created screen with the
// preview. The scroll surface can be wider than the scaled design on portrait screens.
function centerNewScreen() {
  const viewport = props.pageStage?.querySelector<HTMLElement>(
    ':scope > .content .ed-scrollbar__wrap'
  )
  const editor = viewport?.querySelector('.editor-main')?.getBoundingClientRect()
  if (!viewport || !editor) return
  const visible = viewport.getBoundingClientRect()
  viewport.scrollBy(
    editor.left + editor.width / 2 - (visible.left + visible.width / 2),
    editor.top + editor.height / 2 - (visible.top + visible.height / 2)
  )
}

const preparation = shallowRef<{
  task: AuthoringDataPreparation
  before: AuthoringDataset[]
  ticket: number
  question: string
  turn?: Turn
}>()
const preparationError = ref('')
async function prepareDataset(turn?: Turn) {
  if (busy.value || applying.value || (turn && !fresh(turn))) return
  const question = turn?.input || input.value.trim()
  const task: AuthoringDataPreparation = turn?.plan?.dataPreparation || {
    kind: 'sql',
    purpose: question
  }
  const ticket = run
  preparationError.value = ''
  try {
    const before = task.datasetId ? await loadDataset(task.datasetId) : undefined
    if (!active || ticket !== run || (turn && !fresh(turn))) return
    if (task.kind === 'calculation' && !before) {
      preparationError.value = t('editor.data_missing')
      return
    }
    preparation.value = { task, before: before ? [before] : [], ticket, question, turn }
  } catch {
    if (active && ticket === run) preparationError.value = t('editor.retry_access')
  }
}
async function resumeDataset(id: string) {
  const job = preparation.value
  preparation.value = undefined
  if (!job) return
  const current = () => active && run === job.ticket && (!job.turn || fresh(job.turn))
  if (!current()) return
  try {
    const item = await loadDataset(id)
    if (!current()) return
    const existing = catalog.value.some(entry => entry.id === id)
    if (
      !item ||
      (job.task.kind === 'sql' && existing) ||
      !preparedDatasetAvailable(job.before, [item], id)
    ) {
      preparationError.value = t('editor.data_missing')
      return
    }
    if (!existing) catalog.value = [...catalog.value, { id, name: item.name }]
    unavailable.value.delete(id)
    // Receipts for the previous dataset revision cannot be replayed as dialogue.
    if (job.task.kind === 'calculation') {
      conversation.close()
      for (const turn of turns.value) turn.proof = undefined
      update()
    }
    datasetIds.value = datasetIds.value.length > 1 ? [...new Set([...datasetIds.value, id])] : [id]
    if (job.question) {
      if (input.value.trim() === job.question) input.value = ''
      await generate(job.question)
    }
  } catch {
    if (current()) preparationError.value = t('editor.retry_access')
  }
}
function selectTask(value: EditorAction) {
  if (applying.value) return
  if (busy.value && value !== action.value) stop()
  if (value !== 'check') checkExampleOpen.value = false
  action.value = value
  explicitAction.value = value
  selectBeforeSending.value = false
  showOptions.value = true
  if (value === 'check' && !busy.value && !applying.value && latest.value?.action !== 'check') {
    void generate(t('editor.run_check'), true)
  } else {
    scrollToActive()
  }
}
function stop() {
  afterFieldCheck.value = undefined
  run++
  generation.cancel()
  const turn = requesting.value
  turn?.templateTask?.abort()
  requesting.value = undefined
  adjustingChart.value = undefined
  conversation.stop()
  if (
    turn &&
    (!turn.change ||
      turn.ctx.action === 'create' ||
      turn.tasks ||
      turn.route?.rearrange ||
      turn.route?.review) &&
    !turn.error
  ) {
    turn.stopped = true
    if (turn.tasks) {
      turn.change = undefined
      releaseTaskSteps(turn)
    }
    turn.progress.ended = Date.now()
    turn.error = t('stopped')
    update()
  }
}

// Closing during routing must also cancel a plan that has not been returned yet.
watch([() => props.visible, revision, canvasId], () => {
  const turn = requesting.value
  if (!turn || applying.value) return
  if (!turn.tasks && turn.ctx.action !== 'route' && turn.ctx.action !== 'create') return
  const changed = turn.epoch !== revision.value || turn.originCanvasId !== canvasId.value
  if (!props.visible || changed) {
    stop()
    if (changed) {
      turn.stopped = false
      turn.error = t('outdated')
      update()
    }
  }
})

async function previewGeneratedPage(turn: Turn, current: () => boolean) {
  const base = turn.change
  const grid =
    turn.gridCell && turn.previewGrid
      ? { columns: turn.previewGrid.columns, cell: turn.gridCell }
      : undefined
  const activePage = () =>
    props.visible &&
    fresh(turn) &&
    emptyRoot.value &&
    sameConfig(snapshot(), turn.version, turn.ctx)
  if (!base || (dashboard.value && !grid) || (turn.directPage && !props.pageStage) || !activePage())
    throw Error(t('outdated'))
  let capture: CapturePreview | undefined
  let readings: ChartReading[] | undefined
  async function render(page: Change, stage: 'query' | 'recheck' | 'restore') {
    if (!current()) return
    if (!activePage()) throw Error(t('outdated'))
    turn.change = page
    turn.batchRendered = undefined
    update()
    const measured = await generation.render(page, turn.progress, stage)
    const boxes = measured?.boxes
    capture = measured?.capture
    readings = measured?.readings
    if (!current()) return
    if (!activePage() || turn.change !== page) throw Error(t('outdated'))
    if (!boxes && stage !== 'recheck') {
      turn.queryFailed = true
      throw Error(t('chat.queryFailed'))
    }
    if (boxes) turn.batchRendered = page
    return boxes
  }
  const boxes = await render(base, 'query')
  if (!boxes || !current()) return
  const pinned =
    turn.reference?.placed ||
    turn.plan?.charts.some(chart => chart.slot?.fixedRow || chart.slot?.anchor)
  const referenceCharts =
    !!turn.reference?.placed &&
    turn.reference.design.features.includes('charts') &&
    !turn.plan?.fontSize
  function styleReadings(page: Change, measured: AuthoringRenderBox[]) {
    if (turn.reference?.native)
      return fitTemplateReadings(page, turn.reference.native, readings || [])
    if (turn.ctx.plan || !canStyleReadings(turn.route)) return
    // The native frame measures tables and labels at the current size.
    // An interrupted dataset exploration still permits sizing a complete table.
    const hints = turn.analysis?.sources.length
      ? readings
      : referenceCharts
      ? readings?.filter(hint => hint.table).map(({ id, table }) => ({ id, table }))
      : readings?.filter(hint => hint.rankCount).map(({ id, rankCount }) => ({ id, rankCount }))
    return applyChartReadings(
      page,
      hints,
      measured,
      pinned ? undefined : grid,
      referenceCharts,
      !turn.plan?.fontSize
    )
  }
  advance(turn.progress, 'measure')
  turn.visualRepairs = await reviewGeneratedPage({
    styleReadings,
    allowReadingFit: canStyleReadings(turn.route),
    get readings() {
      return readings
    },
    base,
    boxes,
    proof: turn.proof,
    get capture() {
      return capture
    },
    tasks: turn.tasks,
    get signal() {
      return generation.signal()
    },
    previous: turn.visualRepairs,
    reference: turn.reference,
    context: turn.ctx,
    goal: turn.analysis?.goal,
    input: turn.input,
    conversation,
    current: () => current() && activePage(),
    progress: turn.progress,
    grid,
    fixedFont: turn.plan?.fontSize != null,
    // Dashboard columns and author-fixed rows stay pinned. The screen planner also
    // uses anchors for automatic composition, so allow resizing in that region.
    anchors: dashboard.value
      ? undefined
      : new Map(
          turn.plan?.charts.flatMap(chart =>
            chart.slot?.anchor &&
            !chart.slot.fixedRow &&
            !turn.reference?.limits?.has(base.componentIds[chart.key])
              ? [[base.componentIds[chart.key], chart.slot.anchor] as const]
              : []
          )
        ),
    fixedLayoutIds: new Set(
      turn.plan?.charts
        .filter(
          chart =>
            chart.slot?.fixedRow ||
            (chart.slot?.anchor &&
              (dashboard.value || !turn.reference?.limits?.has(base.componentIds[chart.key])))
        )
        .map(chart => base.componentIds[chart.key])
    ),
    render
  })
  if (!current()) return
  if (turn.progress.referenceGap) {
    turn.directPage = false
    update()
  }
  if (!turn.directPage) return
  advance(turn.progress, 'verify')
  await apply(turn)
  if (!turn.applied) {
    generation.cancel()
    if (current()) throw Error(t('outdated'))
  }
}

async function retryPagePreview(turn: Turn) {
  if (busy.value || applying.value || !turn.queryFailed || !turn.proof || !fresh(turn)) return
  turn.error = undefined
  turn.queryFailed = false
  resumeProgress(turn.progress)
  const seq = ++run
  requesting.value = turn
  try {
    await previewGeneratedPage(turn, () => seq === run && !turn.error)
  } catch (error) {
    if (seq === run) turn.error = error instanceof Error ? error.message : t('failed')
  } finally {
    turn.progress.ended ??= Date.now()
    if (seq === run) requesting.value = undefined
    recentDialogue()
    update()
  }
}

function newChat() {
  if (applying.value) return
  guidance.reset()
  clearReference()
  stop()
  conversation.close()
  turns.value = []
  historyText.value = []
  input.value = ''
  datasetIds.value = []
  explicitAction.value = undefined
  action.value = 'add'
  layout.value = 'keep'
  screenPalette.value = 'keep'
  preparedPage.value = undefined
  pendingTheme.value = undefined
  showOptions.value = false
  selectBeforeSending.value = false
  checkExampleOpen.value = false
  preparation.value = undefined
  preparationError.value = ''
  fixIds.value = []
  if (loadError.value || unavailable.value.size) refreshCatalog()
  nextTick(() => composer.value?.focus())
}

function clearChart() {
  if (busy.value || applying.value) return
  store.setCurComponent({ component: null, index: null })
}
function clearTask() {
  if (busy.value || applying.value) return
  explicitAction.value = undefined
  showOptions.value = false
  if (!latest.value) action.value = 'add'
  composer.value?.focus()
}
function pendingQuestions(plan?: AuthoringPlan) {
  return plan ? [...plan.questions, ...plan.charts.flatMap(c => c.questions || [])] : []
}
function sourcesFor(turn: Turn) {
  const plan = turn.plan
  if (!plan || turn.error || pendingQuestions(plan).length) return []
  const ids = new Set([...plan.charts, ...plan.queries].map(item => item.datasetId))
  for (const id of turn.change?.affectedIds || []) {
    const view = turn.change?.canvasViewInfo[id]
    if (view?.tableId) ids.add(String(view.tableId))
  }
  // Show the actual bindings of this receipt, even after the composer selection is cleared.
  const page = turn.ctx.action === 'create'
  const selected = page ? turn.ctx.datasetIds ?? [] : []
  const sources = []
  for (const id of new Set([...selected, ...ids])) {
    const index = selected.indexOf(id)
    const name =
      turn.sourceNames?.[index] ||
      turn.catalog.find(item => item.id === id)?.name ||
      directory.value.labels.get(id)
    if (!name) continue
    const charts = page ? plan.charts.filter(c => c.datasetId === id).map(c => c.title) : []
    sources.push({ name, charts, unused: page && !ids.has(id) })
  }
  return sources
}
function tokens(turn: Turn) {
  if (!turn.progress.ended) return ''
  const usage = turnUsage(turn.progress)
  if (!usage) return ''
  return t('chat.tokens', usage) + (usage.partial ? t('chat.partial') : '')
}

// A pending whole page is not in the live editor yet. Follow-ups must refer to its
// verified plan, rather than asking the router to edit an empty component list.
async function generatePage(turn: Turn, isCurrent: () => boolean, revisePage: boolean) {
  const history = revisePage
    ? recentDialogue().filter(
        item => item.ctx.action === 'create' && !item.applied && matchesEditor(item)
      )
    : []
  const previous = history.filter(item => item.change).at(-1)
  const cell = dashboard.value ? dashboardCell(turn.canvasId) : undefined
  const design = turn.version.canvasStyleData
  const ctx: VisualizationContext = {
    action: 'create',
    canvasType: props.canvasType,
    illustration: turn.submitted?.art,
    creative:
      turn.creative || previous?.ctx.creative
        ? { ...previous?.ctx.creative, ...turn.creative }
        : undefined,
    creationFrame: cell
      ? {
          widthPx: Math.round(cell.width * store.pcMatrixCount.x),
          heightPx: Math.round(cell.height * store.pcMatrixCount.y),
          gridColumns: store.pcMatrixCount.x
        }
      : { widthPx: Math.round(design.width), heightPx: Math.round(design.height) },
    resourceId: props.resourceId,
    draftRevision: turn.ctx.draftRevision,
    components: [],
    ...(turn.submitted?.sources.length && { datasetIds: [...turn.submitted.sources] }),
    dialogue: history.map(item => ({
      proof: item.proof,
      state: item === previous ? 'pending' : 'previous'
    })),
    plan: previous?.plan
  }
  turn.ctx = ctx
  turn.scope = t('editor.page')
  update()
  if (turn.referenceChoice?.choice === 'off' && turn.route?.templateQuote) {
    turn.referenceChoice = { ...turn.referenceChoice, choice: 'match' }
  }
  const sameDesign = sameReference(previous?.referenceChoice, turn.referenceChoice)
  if (previous?.reference && sameDesign) {
    // The immutable template can be shared, but bindings, illustration and
    // application summary are properties of a single authoring turn.
    const { native } = previous.reference
    turn.reference = { ...previous.reference, native: native && { ...native } }
    turn.referenceChoice = previous.referenceChoice
  } else if (turn.referenceChoice) {
    // Only the data plan and conversation carry over to a changed design.
    if (previous?.reference && ctx.creative) {
      delete ctx.creative.reference
      if (!turn.creative?.style) delete ctx.creative.style
    }
    const task = new AbortController()
    turn.templateTask = task
    try {
      turn.reference = await resolveReference(
        ctx,
        turn.referenceChoice,
        turn.input,
        turn.progress,
        conversation,
        task.signal
      )
    } finally {
      turn.templateTask = undefined
    }
    if (!isCurrent()) return
    // Retry must fetch the same authorised design. Do not re-run automatic
    // matching or switch a failed explicit selection to free generation.
    if (turn.reference?.template)
      turn.referenceChoice = pinTemplate(turn.referenceChoice, turn.reference.template)
    if (!turn.reference && turn.progress.referenceUnavailable)
      throw Error(t('reference.templateUnavailable'))
  }
  if (turn.reference) {
    const { design, profile, name, automatic } = turn.reference
    ctx.creative = { ...ctx.creative, reference: design, style: profile }
    turn.progress.templateName = name
    turn.progress.templateAuto = automatic
    if (design.source === 'file' || design.source === 'material')
      turn.progress.imageReference = { source: design.source, mode: design.mode }
    turn.progress.referenceFallback = turn.reference.fallback
    if (!design.features.includes('colors') && ctx.illustration)
      ctx.illustration = { ...ctx.illustration, referenceColors: undefined }
  }
  advance(turn.progress, 'catalog')
  const { plan, proof, analysis } = await conversation.generate(ctx, turn.input)
  if (!isCurrent()) {
    void conversation.release(proof.sessionId)
    return
  }
  turn.plan = plan
  turn.proof = proof
  turn.analysis = analysis
  if (pendingQuestions(plan).length || !plan.charts.length) return
  advance(turn.progress, 'build')
  const approved = await proposalDatasets(ctx, plan)
  if (!isCurrent()) return
  turn.catalog = await hydrateAuthoringCatalog(plan, approved)
  if (!isCurrent()) return
  if (!fresh(turn) || !sameConfig(snapshot(), turn.version, ctx)) throw Error(t('outdated'))
  if (props.canvasType === 'dashboard') {
    turn.previewGrid = describeDashboardGrid([], {}, store.pcMatrixCount.x, true)
    turn.gridCell = dashboardCell(turn.canvasId)
  }
  if (turn.reference) {
    const task = new AbortController()
    turn.templateTask = task
    try {
      await prepareSections(
        turn.reference,
        ctx,
        plan,
        conversation,
        turn.progress,
        task.signal,
        turn.input,
        turn.catalog
      )
    } finally {
      turn.templateTask = undefined
    }
    if (!isCurrent()) return
    advance(turn.progress, 'applyReference')
  }
  turn.change = prepareEditorPage(
    plan,
    turn.catalog,
    props.canvasType,
    turn.version,
    { canvasId: turn.canvasId, dashboardGrid: turn.previewGrid, gridCell: turn.gridCell },
    previous?.change?.componentIds,
    turn.reference
  )
  if (!turn.reference && !ctx.plan && !previous) {
    const task = new AbortController()
    turn.templateTask = task
    try {
      await composeReadouts(turn.change, plan, ctx, task.signal, turn.gridCell)
    } finally {
      turn.templateTask = undefined
    }
    if (!isCurrent()) return
  }
  if (turn.reference) {
    const missing = turn.reference.design.mode === 'layout' && !turn.reference.placed?.size
    turn.progress.referenceAdapted = !missing && turn.reference.adapted
    turn.progress.referenceUnplaced = missing
    turn.progress.templateSummary = turn.reference.native?.summary
    if (missing) turn.progress.referenceFallback = false
    if (
      missing ||
      turn.progress.referenceArtUnavailable ||
      turn.progress.templateSummary?.updated ||
      turn.progress.templateSummary?.omittedImages
    )
      turn.directPage = false
  }
  if (!dashboard.value && !turn.version.savedResource) fitNewScreen(turn.change.canvasStyleData)
  // The content receipt predates the measured repairs. Re-test the last accepted
  // adjustments when only the name or theme changed, without editing that receipt.
  const last = previous?.plan
  if (
    last &&
    (sameDesign || (!previous.reference && !turn.reference)) &&
    previous.visualRepairs &&
    (plan.name !== last.name || plan.theme !== last.theme) &&
    plan.layout === last.layout &&
    plan.fontSize === last.fontSize &&
    isEqual(plan.charts, last.charts) &&
    isEqual(plan.queries, last.queries) &&
    !turn.progress.steps.some(step => step.stage === 'design' || step.stage === 'fallback')
  )
    turn.visualRepairs = previous.visualRepairs
  if (
    !turn.version.savedResource &&
    turn.version.resource?.name ===
      translate(dashboard.value ? 'visualization.new_dashboard' : 'visualization.new_screen') &&
    plan.name.trim()
  ) {
    turn.change.resource = { ...turn.version.resource, name: plan.name.trim() }
  }
  turn.queryBindings = changedQueryBindings([], turn.change.componentData)
}

async function resolveRoute(
  turn: Turn,
  previous: Turn | undefined,
  requestedAction: EditorAction | undefined,
  isCurrent: () => boolean
) {
  const initial = turn.ctx
  const selectedIds = store.curBatchOptComponents.map(String)
  const directory = authoringRouteDirectory(
    turn.version,
    props.canvasType,
    store.dvInfo.name,
    turn.originCanvasId,
    turn.selected,
    previous?.canvasId,
    requestedAction,
    selectedIds
  )
  if (!directory) throw Error(t('outdated'))
  let route: AuthoringRoute | undefined
  let routeSession: string | undefined
  if (turn.starter) {
    // A button has an explicit task. Free-form messages always use the model router.
    const action = turn.starter.action
    route = {
      layer: directory.routeContext.activeLayer,
      action,
      delivery: action === 'create' ? 'apply' : 'preview'
    }
  } else {
    initial.routeContext = directory.routeContext
    initial.components = directory.components
    attachDialogue(initial)
    delete initial.plan
    const routed = await conversation.generate(initial, turn.input)
    if (
      !isCurrent() ||
      turn.epoch !== revision.value ||
      turn.originCanvasId !== canvasId.value ||
      turn.selected !== selection.value ||
      !isEqual(selectedIds, store.curBatchOptComponents.map(String)) ||
      initial.resourceId !== props.resourceId ||
      !sameConfig(snapshot(), turn.version, turn.ctx)
    ) {
      void conversation.release(routed.proof.sessionId)
      if (isCurrent()) throw Error(t('outdated'))
      return
    }
    if (routed.plan.questions.length) {
      turn.plan = routed.plan
      turn.proof = routed.proof
      return
    }
    route = routed.plan.route
    // Keep the editor connection alive until the actual task has bound its own session.
    routeSession = routed.proof.sessionId
  }
  const targetLayer = route && directory.ids.get(route.layer)
  const layer = directory.routeContext.layers.find(layer => layer.key === route?.layer)
  if (!route || !targetLayer || !layer) {
    if (routeSession) void conversation.release(routeSession)
    throw Error(t('failed'))
  }
  return { route, layer, targetLayer, routeSession }
}

const artTargets = computed(() => {
  const turn = latest.value
  if (!turn?.art || !turn.applied || turn.canvasId !== canvasId.value) return []
  return illustrationItems(snapshot(), props.canvasType, turn.canvasId)
    .filter(item => item.commonBackground && item.component !== 'Picture')
    .map(item => ({
      id: String(item.id),
      label: item.name || store.canvasViewInfo[item.id]?.title || item.component
    }))
})
// The two offers belong to one immutable whole-page receipt. Switching tabs selects
// the editing target only. No picture or snapshot is changed until the author picks one.
function selectArtSlot(turn: Turn, backdrop: boolean) {
  if (!turn.otherArt || !!turn.artBackdrop === backdrop || busy.value || applying.value) return
  const old = turn.art
  turn.art = turn.otherArt
  turn.otherArt = old
  turn.artBackdrop = backdrop
  turn.artError = undefined
  update()
}
function historySnapshot() {
  return history.snapshotData[history.snapshotIndex]
}

function matchesAnalysisSnapshot(turn: Turn) {
  const saved = historySnapshot()
  return (
    !!saved &&
    !!turn.proof &&
    !!turn.change &&
    appliedPages.get(saved) === turn.proof.executionId &&
    sameAnalysisBindings(turn.change.affectedIds, saved.canvasViewInfo, store.canvasViewInfo)
  )
}

function currentPage(turn: Turn) {
  return latest.value === turn && !emptyRoot.value && matchesAnalysisSnapshot(turn)
}

// Undo, redo and manual selection can restore any image from this offer. Resolve
// the visible asset without modifying the signed proposal or following another target.
function currentArt(turn: Turn): ArtCard | undefined {
  const card = turn.art
  const offer = offeredArt(turn.plan, turn.artBackdrop)
  if (!card || !offer || turn.canvasId !== canvasId.value) return
  const target = illustrationItems(snapshot(), props.canvasType, turn.canvasId).find(
    item => String(item.id) === card.targetId
  )
  const reference =
    card.placement === 'canvas'
      ? canvasArt(snapshot())
      : target && imageReference(target, card.placement)
  const index = offer.choices.findIndex(asset => asset.reference === reference)
  if (index >= 0) return index === card.index ? card : { ...card, index }
}
const activeArt = computed(() => {
  const turn = turns.value.at(-1)
  return turn?.applied ? currentArt(turn) : undefined
})
async function prepareArt(turn: Turn, use: IllustrationUse, index: number) {
  if (!turn.plan?.illustration) throw Error(t('outdated'))
  if (dashboard.value) turn.gridCell = dashboardCell(turn.canvasId)
  const prepared = await prepareIllustration(
    turn.version,
    props.canvasType,
    turn.canvasId,
    store.pcMatrixCount.x,
    turn.gridCell,
    turn.plan,
    use,
    index,
    turn.artBackdrop
  )
  turn.change = prepared.change
  turn.art = prepared.card
  turn.previewGrid = prepared.grid
  turn.insertions = prepared.insertions
  turn.artChanges = prepared.changes
  turn.scope = prepared.card.label
}
async function illustrate(
  turn: Turn,
  current: () => boolean,
  redraw?: Turn,
  region?: ArtRegion,
  retried = false
): Promise<void> {
  explicitAction.value = undefined
  action.value = turn.action = 'layout'
  const previous = offeredArt(redraw?.plan, redraw?.artBackdrop)
  const ctx: VisualizationContext = {
    resourceId: turn.ctx.resourceId,
    canvasType: props.canvasType,
    draftRevision: turn.ctx.draftRevision,
    action: 'illustrate',
    layout: layout.value,
    ...illustrationContext(
      turn.version,
      props.canvasType,
      turn.canvasId,
      turn.selected,
      previous && redraw?.art
        ? { ...redraw.art, scene: previous.scene, dark: previous.dark }
        : undefined
    )
  }
  const style = turn.submitted?.art
  if (ctx.illustration) ctx.illustration = { ...style, ...ctx.illustration, region }
  else if (style) ctx.illustration = style
  turn.ctx = ctx
  attachDialogue(ctx, undefined, turn.canvasId)
  delete ctx.plan
  if (ctx.dialogue)
    ctx.dialogue = ctx.dialogue.map(item =>
      item.state === 'pending' ? { ...item, state: 'previous' } : item
    )
  update()
  const { plan, proof } = await conversation.generate({ ...ctx, purpose: turn.input }, turn.input)
  if (!current()) {
    void conversation.release(proof.sessionId)
    return
  }
  turn.plan = plan
  turn.proof = proof
  if (plan.questions.length) return
  if (!plan.illustration) throw Error(t('outdated'))
  const offer = plan.illustration
  const target = illustrationItems(turn.version, props.canvasType, turn.canvasId).find(
    item => String(item.id) === offer.targetId
  )
  // A request to change the artwork must not just re-apply the first library hit.
  const prior =
    offer.placement === 'canvas'
      ? canvasArt(turn.version)
      : target && imageReference(target, offer.placement)
  const index =
    offer.choice == null
      ? offer.choices.findIndex(asset => asset.reference !== prior)
      : offer.choice - 1
  // Retry a hidden layer edit once. Never mark a no-op as applied or
  // record a new undo step for an unchanged image.
  const replacing =
    redraw ||
    (offer.choice == null && offer.generated && offer.choices.some(a => a.reference === prior))
  if (replacing && (await sameArtwork(prior, offer.choices[index]?.reference))) {
    void conversation.release(proof.sessionId)
    turn.proof = undefined
    turn.plan = undefined
    if (!current() || !fresh(turn)) throw Error(t('outdated'))
    if (retried) throw Error(t('art.unchanged'))
    return illustrate(turn, current, redraw, region, true)
  }
  if (index < 0 || offer.choices[index]?.reference === prior) {
    const verified = await conversation.verify(ctx, plan, proof)
    if (
      !current() ||
      (!target && offer.placement !== 'canvas') ||
      !fresh(turn) ||
      !isEqual(verified.illustration, offer)
    )
      throw Error(t('outdated'))
    turn.art = {
      targetId: offer.targetId,
      placement: offer.placement,
      index: Math.max(0, index),
      label: target?.name || t('art.canvas')
    }
    turn.applied = true
    if (turn.ctx.illustration?.referenceColors) clearReference()
    return
  }
  await prepareArt(turn, offer, index)
  if (!current() || !fresh(turn)) throw Error(t('outdated'))
  if (turn.route?.delivery !== 'preview') await apply(turn)
}
function redrawArt(turn: Turn, region?: ArtRegion, text?: string) {
  if (turn !== latest.value || !currentArt(turn) || busy.value || applying.value) return
  const name = turn.art.label
  const instruction = region
    ? t('art.changePart', { name, part: t('art.' + region) }) + (text || '')
    : t('art.regenerate', { name })
  void generate(instruction, false, undefined, turn, region)
}

// Reuse the immutable offer. The action is local and has no new assistant message or model cost.
// Verify its original receipt again and run the same snapshot/undo path as the first application.
async function chooseArt(owner: Turn, index: number, placement?: IllustrationUse) {
  if (
    !owner.plan?.illustration ||
    !owner.applied ||
    !owner.proof ||
    owner !== latest.value ||
    busy.value ||
    applying.value ||
    !owner.art ||
    owner.canvasId !== canvasId.value ||
    owner.ctx.resourceId !== props.resourceId
  )
    return
  const use = placement ?? currentArt(owner)
  if (!use) return
  const turn: Turn = {
    input: owner.input,
    progress: startProgress(),
    action: action.value,
    scope: '',
    version: cloneDeep(snapshot()),
    selected: selection.value,
    epoch: revision.value,
    originCanvasId: canvasId.value,
    canvasId: owner.canvasId,
    contentId: store.dvInfo.contentId ?? null,
    ctx: {
      action: 'illustrate',
      canvasType: props.canvasType,
      resourceId: props.resourceId,
      layout: layout.value
    },
    plan: owner.plan,
    proof: owner.proof,
    artOrigin: owner,
    artBackdrop: owner.artBackdrop,
    catalog: []
  }
  owner.artError = undefined
  applying.value = true
  try {
    await prepareArt(turn, use, index)
    if (!fresh(turn)) throw Error(t('outdated'))
    applying.value = false
    await apply(turn)
    if (!turn.applied) throw Error(turn.error || t('outdated'))
    owner.art = turn.art
  } catch (error) {
    owner.artError = error instanceof Error ? error.message : t('outdated')
  } finally {
    applying.value = false
    update()
  }
}

async function generate(
  preset?: string | PageStarter,
  automatic = false,
  answer?: { question: Turn; fields: AuthoringFilterField[] },
  redraw?: Turn,
  region?: ArtRegion,
  replay?: Turn
) {
  preparationError.value = ''
  if (preparingReference.value) return
  const choice = replay?.starter ?? (typeof preset === 'object' ? preset : undefined)
  if (choice && !emptyRoot.value) return
  const direction = choice?.key === 'auto' ? choice.direction : undefined
  // A typed request can include preview-only or chart-only intent. Always
  // route the actual request and keep any chosen direction as optional context.
  if (!replay && choice && input.value.trim()) preset = undefined
  const starter = replay ? replay.starter : preset ? choice : undefined
  // Keep model-suggested presentation separate from the author's filter and delivery evidence.
  const refined = !replay && preset === undefined ? revisionText.value : undefined
  const text =
    replay?.input ??
    (typeof preset === 'object'
      ? preset.key === 'auto'
        ? t(dashboard.value ? 'planning.autoDashboard' : 'planning.autoScreen')
        : t('chat.starter.' + preset.key)
      : preset || (refined?.before ?? input.value).trim())
  if (!text || busy.value || applying.value) return
  if (selecting.value) {
    afterFieldCheck.value = () => void generate(preset, automatic, answer, redraw, region, replay)
    return
  }
  let arrange = arranging.value && automatic && !answer
  if (arrange) {
    preparedPage.value = undefined
    pageError.value = ''
    if (!hasMovableItems.value) {
      preparePagePreview()
      return
    }
  }
  const edit = editingSelectedChart.value && !answer && !redraw
  let target = edit ? editTarget.value : undefined
  if (edit && (!target || editBlocked.value)) {
    if (preset && !replay) input.value = text
    selectBeforeSending.value = true
    showOptions.value = true
    scrollToActive()
    return
  }
  const last = latest.value
  const previous =
    last && last.originCanvasId === canvasId.value && last.ctx.resourceId === props.resourceId
      ? last
      : undefined
  const question = answer?.question
  const refinedQueryId = question?.appliedQuery?.id
  if (
    question &&
    (!question.proof ||
      !matchesFilterSource(question) ||
      !sameConfig(snapshot(), question.appliedQuery?.version ?? question.version))
  )
    return
  const submitted: Submission = replay?.submitted ?? {
    sources: [...datasetIds.value],
    preferred: explicitAction.value,
    art: cloneDeep(artStyle.request())
  }
  const requestedAction = submitted.preferred
  const revisePage =
    emptyRoot.value &&
    !requestedAction &&
    !question &&
    !starter &&
    previous?.ctx.action === 'create' &&
    !!previous.proof &&
    !previous.error &&
    !previous.applied &&
    matchesEditor(previous)
  const initial: VisualizationContext = {
    resourceId: props.resourceId,
    canvasType: props.canvasType,
    action: 'route',
    ...selectedSources(),
    draftRevision: String(store.dvInfo.contentId ?? '') + '-' + revision.value
  }
  if (latest.value) latest.value.previewContents = undefined
  const turn: Turn = {
    input: text,
    submitted,
    displayPrompt: replay
      ? replay.displayPrompt
      : refined?.after ?? (starter ? direction?.title : undefined),
    referenceChoice:
      replay?.referenceChoice ?? (emptyRoot.value ? guidance.selection() : undefined),
    creative: replay
      ? cloneDeep(replay.creative)
      : emptyRoot.value
      ? cloneDeep(guidance.creation(direction, starter?.key === 'auto'))
      : undefined,
    progress: startProgress(),
    starter,
    sourceNames: datasetIds.value.map(
      id => directory.value.labels.get(id) || t('chat.unavailableDataset')
    ),
    selectedTitle: selectedTitle.value,
    automatic,
    includeGridChecks:
      replay?.includeGridChecks ?? (automatic || (!preset && layoutCheckPrompt.value === text)),
    action: question?.action ?? action.value,
    scope: question?.scope ?? '',
    ctx: initial,
    canvasId: question?.canvasId ?? canvasId.value,
    contentId: store.dvInfo.contentId ?? null,
    originCanvasId: canvasId.value,
    version: cloneDeep(snapshot()),
    epoch: revision.value,
    selected: selection.value,
    catalog: []
  }
  if (question) turn.filterQuestion = question
  turns.value = [...turns.value, turn]
  fixIds.value = []
  showOptions.value = false
  if (!preset && !replay) input.value = ''
  scrollToActive()
  const seq = ++run
  requesting.value = turn
  let routeSession: string | undefined
  try {
    const isCurrent = () => seq === run && latest.value === turn && !turn.error
    if (redraw) {
      turn.canvasId = redraw.canvasId
      await illustrate(turn, isCurrent, redraw, region)
      return
    }
    if (question) {
      turn.route = question.route
    } else if (!target && !arrange && !(requestedAction === 'check' && preset)) {
      const resolved = await resolveRoute(turn, previous, requestedAction, isCurrent)
      routeSession = resolved?.routeSession
      if (!resolved || !isCurrent()) return
      const { route, layer, targetLayer } = resolved
      if (route.action === 'inspect') {
        const ids = route.inspectionIds || []
        if (!ids.length || ids.some(id => !layer.components.some(item => item.id === id)))
          throw Error(t('outdated'))
        const rows = await authoringReadout(turn.ctx, turn.version, ids, store.canvasViewDataInfo)
        if (!isCurrent()) return
        if (
          !sameConfig(snapshot(), turn.version, turn.ctx) ||
          turn.originCanvasId !== canvasId.value ||
          turn.ctx.resourceId !== props.resourceId ||
          turn.epoch !== revision.value
        )
          throw Error(t('outdated'))
        turn.readout = rows
        return
      }
      // Resolve the model's authorized chart ref once. The editor selection is a
      // separate stale-state check and may refer to another chart.
      const { chartId, ...operation } = route
      turn.route = { ...operation, layerName: layer.name }
      if (route.action === 'illustrate') {
        turn.canvasId = targetLayer
        await illustrate(turn, isCurrent)
        return
      }
      turn.tasks = startTasks(turn.route, () => {
        throw Error(t('outdated'))
      })
      arrange = route.action === 'arrange'
      turn.action =
        route.action === 'create' || route.action === 'arrange' ? 'layout' : route.action
      if (arrange) explicitAction.value = 'layout'
      // Native component edits also use 'layout'. Only an arrangement owns the layout pane.
      else if (explicitAction.value === 'layout' || explicitAction.value !== turn.action)
        explicitAction.value = undefined
      turn.canvasId = targetLayer
      if (
        route.action === 'modify' &&
        targetLayer === turn.originCanvasId &&
        !route.rearrange &&
        !route.review
      ) {
        target = chartId
          ? chartOnActiveLayer(chartId)
          : layer.components.length === 1
          ? editTarget.value
          : undefined
        const blocked = chartEditBlock(target)
        if (blocked) throw Error(t(blocked))
      }
    }
    if (emptyRoot.value && !question && turn.route?.action === 'create') {
      // Only an empty root can accept a complete page. A requested preview or review remains pending.
      turn.directPage =
        !!props.pageStage &&
        !turn.route?.review &&
        turn.route?.delivery === 'apply' &&
        replay?.directPage !== false
      explicitAction.value = undefined
      action.value = turn.action = 'add'
      await generatePage(turn, isCurrent, revisePage)
      if (turn.tasks && turn.change && !(await followTaskSteps(turn, isCurrent))) return
      if (turn.route?.review && turn.change && isCurrent())
        await reviewPendingChange(turn, turn.change, isCurrent)
      else if (turn.change && isCurrent()) {
        if (routeSession) {
          void conversation.release(routeSession)
          routeSession = undefined
        }
        await previewGeneratedPage(turn, isCurrent)
      }
      return
    }
    const task = turn.action
    if (task === 'check') turn.canvasId = 'canvas-main'
    action.value = task
    let ctx: VisualizationContext = arrange
      ? {
          resourceId: initial.resourceId,
          canvasType: initial.canvasType,
          draftRevision: initial.draftRevision,
          action: 'arrange',
          layout: layout.value,
          ...(automatic && { presetOnly: true }),
          theme: 'keep',
          ...arrangementScope(turn.version, turn.canvasId)
        }
      : scope(
          task,
          turn.canvasId,
          target,
          turn.version,
          turn.route?.taskPlan?.operations.includes('remove')
        )
    // A bound chart has the same narrow scope as manual Modify, with no routing envelope.
    if (turn.route && !target) ctx.route = turn.route
    if (datasetIds.value.length && turn.route?.taskPlan?.operations.includes('add'))
      ctx.datasetIds = [...datasetIds.value]
    attachDialogue(ctx, question, turn.canvasId)
    if (answer) {
      const existing =
        refinedQueryId &&
        (canvasItems(turn.version.componentData, turn.canvasId) || []).find(
          c => String(c.id) === refinedQueryId
        )
      if (
        refinedQueryId &&
        (existing?.component !== 'VQuery' || !Array.isArray(existing.propValue))
      )
        throw Error(t('outdated'))
      ctx.filterChoice = {
        proof: answer.question.proof!,
        fields: answer.fields.map(({ datasetId, fieldId }) => ({ datasetId, fieldId })),
        ...(refinedQueryId && {
          componentId: refinedQueryId,
          conditions: existing.propValue.map(filterConditionReceipt)
        })
      }
    }
    turn.ctx = ctx
    turn.scope =
      arrange || task === 'check' ? t('editor.page') : target?.name || turn.route?.layerName || ''
    turn.previewGrid = ctx.dashboardGrid
    if (ctx.dashboardGrid || (task === 'add' && props.canvasType === 'dashboard'))
      turn.gridCell = dashboardCell(turn.canvasId)
    if (task === 'check') {
      await runPageCheck(turn, isCurrent)
      return
    }
    update()
    const insertMenu = arrange ? undefined : await loadNativeInsertionCatalog(props.canvasType)
    if (insertMenu) ctx.addableComponents = insertMenu.entries
    if (seq !== run || latest.value !== turn || turn.error) return
    let result = await conversation.generate({ ...ctx, purpose: text }, text)
    const review = queryReviewRoute(ctx, result.plan)
    if (review && isCurrent()) {
      // Do not stage, display or remember the intermediate insertion. Re-open
      // only this step with native condition references on the same revision.
      const insertion = result.proof
      try {
        if (!fresh(turn) || turn.selected !== selection.value) throw Error(t('outdated'))
        ctx = scope('layout', turn.canvasId, undefined, turn.version)
        ctx.route = turn.route = review
        ctx.addableComponents = insertMenu?.entries
        attachDialogue(ctx, undefined, turn.canvasId)
        turn.ctx = ctx
        turn.action = action.value = 'layout'
        explicitAction.value = undefined
        update()
        result = await conversation.generate({ ...ctx, purpose: text }, text)
      } finally {
        void conversation.release(insertion.sessionId)
      }
    }
    const { plan, proof } = result
    if (seq !== run || latest.value !== turn || turn.error) {
      void conversation.release(proof.sessionId)
      return
    }
    turn.plan = plan
    turn.proof = proof
    turn.analysis = result.analysis
    if (!target && !arrange) turn.scope = routedTargetName(turn.scope, plan, ctx.components)
    if (refinedQueryId) {
      const change = plan.changes?.[0]
      if (
        plan.changes?.length !== 1 ||
        change?.op !== 'set' ||
        change.scope !== 'componentData' ||
        change.id !== refinedQueryId ||
        Object.keys(change.values).length !== 1 ||
        !Array.isArray(change.values['/conditions']) ||
        !change.values['/conditions'].length
      )
        throw Error(t('outdated'))
    }
    if (!plan.changes?.length && plan.filterChoices?.length && !plan.charts.length) return
    if (
      (!ctx.nativeEdit || plan.changes?.length || (arrange && Array.isArray(plan.changes))) &&
      !pendingQuestions(plan).length
    ) {
      await prepareProposal(turn, plan, proof, insertMenu, refinedQueryId, isCurrent)
      if (turn.tasks && !(await followTaskSteps(turn, isCurrent))) return
      if (turn.route?.rearrange && isCurrent()) {
        turn.arrangingBatch = true
        update()
        try {
          await arrangeBatch(turn, isCurrent)
        } catch (error) {
          throw Error(
            t('editor.arrange_failed', {
              reason: error instanceof Error ? error.message : t('failed')
            })
          )
        } finally {
          turn.arrangingBatch = false
        }
      }
      const change = turn.change
      if (!change || !isCurrent()) return
      if (turn.route?.review) {
        await reviewPendingChange(turn, change, isCurrent)
        return
      }
      if (arrange) {
        preparePagePreview(turn)
        return
      }
      const creations = insertedComponents(turn)
      const before = canvasItems(turn.version.componentData, turn.canvasId) || []
      const after = canvasItems(change.componentData, turn.canvasId) || []
      const selectedQuery =
        refinedQueryId &&
        (canvasItems(change.componentData, turn.canvasId) || []).find(
          c => String(c.id) === refinedQueryId
        )
      const delivery = turn.route?.delivery
      const direct =
        selectedQuery ||
        ((delivery === 'apply' || (delivery === 'chooseFields' && !!answer)) &&
          canApplyCreation(
            plan,
            creations,
            change,
            turn.version,
            before,
            after,
            props.canvasType === 'dashboard' && addsNative(plan)
              ? { canvasId: turn.canvasId, items: dashboardLayerItems(after, turn.canvasId) }
              : undefined
          ))
      if (
        direct &&
        !turn.tasks &&
        !turn.route?.rearrange &&
        !turn.route?.review &&
        !singleAddedChart(turn)
      ) {
        turn.resultDetails = describeCreatedComponents(
          selectedQuery ? [selectedQuery] : creations,
          change,
          [...turn.catalog, ...catalog.value]
        )
        if (seq === run && fresh(turn)) await apply(turn)
      }
    }
  } catch (error) {
    if (seq === run) {
      if (turn.tasks && !turn.queryFailed) turn.change = undefined
      turn.error = error instanceof Error ? error.message : t('failed')
    }
  } finally {
    if (routeSession) void conversation.release(routeSession)
    if (seq === run && turn.plan?.filterChoices?.length && !turn.error) {
      // An unanswered clarification can carry provisional changes but has no applicable preview.
      const confirmed: AuthoringFilterChoice[] = []
      for (const change of (turn.change &&
        (turn.route?.delivery !== 'chooseFields' || turn.filterQuestion) &&
        turn.plan.changes) ||
        []) {
        if (
          change.op !== 'addQuery' &&
          !(refinedQueryId && change.op === 'set' && change.id === refinedQueryId)
        )
          continue
        const actual =
          refinedQueryId &&
          (canvasItems(turn.change!.componentData, turn.canvasId) || []).find(
            c => String(c.id) === refinedQueryId
          )
        const rows = actual
          ? actual.propValue.map(filterConditionReceipt)
          : change.values['/conditions']
        for (const row of Array.isArray(rows) ? rows : []) {
          if (!row || typeof row !== 'object' || !('datasetId' in row) || !('fieldId' in row))
            continue
          const field = turn.plan.filterChoices.find(
            c => c.datasetId === row.datasetId && c.fieldId === row.fieldId
          )
          if (field && !confirmed.includes(field)) confirmed.push(field)
        }
      }
      turn.filterFields = { confirmed, selected: [...confirmed] }
    }
    turn.progress.ended ??= Date.now()
    if (seq === run) requesting.value = undefined
    recentDialogue()
    if (seq === run) archiveEarlierTurns()
    update()
    if (seq === run && !arranging.value && turn.action !== 'check') {
      if (turn.directPage && turn.applied) scrollToActive('[data-active] .chat-message.assistant')
      else if (
        (turn.ctx.action === 'create' || turn.tasks) &&
        turn.change &&
        !turn.applied &&
        !turn.error &&
        fresh(turn)
      )
        scrollToActive('article[data-active] :is(.proposal-card, .draft-review)')
      else scrollToActive()
    }
  }
}
function pageCheckIssues(
  ctx: VisualizationContext,
  draft: NativeCanvasSnapshot,
  plan: AuthoringPlan,
  includeGridChecks: boolean,
  datasets?: AuthoringDataset[]
): Issue[] {
  const type = ctx.canvasType
  const issues = inspectCanvas(draft.componentData, draft, type, datasets, plan.stylePeerGroups)
  const layouts = reviewedLayoutIssues(draft, type, plan, includeGridChecks, ctx.checkLayout)
  const modelLayouts = layouts.filter(issue => issue.layout?.suggestion?.placements?.length)
  const remaining = issues.filter(
    issue =>
      !issue.peer?.position ||
      !modelLayouts.some(layout => alternativeInspectionFixes(layout, issue))
  )
  return [...layouts, ...withReviewedTitles(draft, type, remaining, plan.readingSuggestions)]
}

// Standalone checks and compound proposals review the same frozen native draft in both stages.
async function reviewDraft(
  draft: NativeCanvasSnapshot,
  ctx: VisualizationContext,
  question: string,
  isCurrent: () => boolean,
  onPhase?: (phase: 'model' | 'rules') => void,
  includeGridChecks = false
) {
  if (!isCurrent()) return
  onPhase?.('model')
  const { x: columns, y: rows } = store.pcMatrixCount
  const viewportRows =
    draft.canvasStyleData.dashboardAdaptor === 'withWidth'
      ? Math.floor((columns * 9) / (16 * 1.6))
      : rows
  ctx.checkLayout = captureInspectionLayout(
    draft,
    ctx.canvasType,
    new Set(ctx.components?.map(c => c.id)),
    ctx.canvasType === 'dashboard' ? { columns, rows: viewportRows } : undefined
  )
  const { plan, proof } = await conversation.generate({ ...ctx, purpose: question }, question)
  let delivered = false
  try {
    if (!isCurrent()) return
    onPhase?.('rules')
    const datasets = await inspectionDatasets(ctx, draft).catch(() => undefined)
    if (!isCurrent()) return
    const issues = pageCheckIssues(ctx, draft, plan, includeGridChecks, datasets)
    delivered = true
    return { plan, proof, issues, catalog: datasets ?? [] }
  } finally {
    if (!delivered) void conversation.release(proof.sessionId)
  }
}

async function runPageCheck(turn: Turn, isCurrent: () => boolean) {
  const currentDraft = () => {
    if (!isCurrent()) return false
    if (!fresh(turn) || !sameConfig(snapshot(), turn.version, turn.ctx)) throw Error(t('outdated'))
    return true
  }
  const result = await reviewDraft(
    turn.version,
    turn.ctx,
    turn.input,
    currentDraft,
    phase => {
      turn.checkPhase = phase
      if (phase === 'rules') advance(turn.progress, 'rules')
      update()
    },
    !!turn.includeGridChecks
  )
  if (result) Object.assign(turn, result)
}

function releaseTaskSteps(turn: Turn) {
  for (const step of turn.taskSteps || []) void conversation.release(step.proof.sessionId)
  turn.taskSteps = undefined
}

// The primary content proposal, each specialist and the final arrangement have independent
// receipts. Do not combine their signed plans or change the live canvas between specialists.
async function followTaskSteps(turn: Turn, isCurrent: () => boolean) {
  const tasks = turn.tasks
  const route = turn.route
  if (!tasks || !route?.taskPlan || !turn.plan || !turn.proof || !turn.change) return false
  const current = () => {
    if (!isCurrent()) return false
    if (!fresh(turn) || !sameConfig(snapshot(), turn.version, turn.ctx)) throw Error(t('outdated'))
    return true
  }
  turn.taskSteps = []
  for (const specialist of tasks.followUps) {
    if (!current()) return false
    tasks.active = specialist
    const base =
      specialist === 'interactions' &&
      route.taskPlan.operations.includes('link') &&
      !turn.change.linkage
        ? { ...turn.change, linkage: {} }
        : turn.change
    const ctx = scope('layout', turn.canvasId, undefined, base)
    ctx.route = {
      action: 'layout',
      layer: route.layer,
      layerName: route.layerName,
      delivery: 'preview',
      taskPlan: route.taskPlan,
      specialist
    }
    const menu =
      specialist === 'filters' ? await loadNativeInsertionCatalog(props.canvasType) : undefined
    if (!current()) return false
    if (menu) ctx.addableComponents = menu.entries
    if (specialist === 'filters' && ctx.nativeEdit && route.taskPlan.operations.includes('add')) {
      // Mark only views staged by this turn. Do not add metadata to native canvas objects.
      const added = new Set(insertedComponents(turn).map(item => String(item.id)))
      for (const item of ctx.nativeEdit.items) {
        if (item.kind === 'UserView' && added.has(item.id))
          item.view = { ...item.view, addedInBatch: true }
      }
    }
    const { plan, proof } = await conversation.generate({ ...ctx, purpose: turn.input }, turn.input)
    let retained = false
    try {
      if (!current()) return false
      if (plan.questions.length) {
        // Preserve the actual clarification as dialogue. Intermediate drafts aren't applicable.
        releaseTaskSteps(turn)
        void conversation.release(turn.proof.sessionId)
        turn.plan = plan
        turn.proof = proof
        turn.change = undefined
        retained = true
        return false
      }
      if (!plan.changes?.length || plan.filterChoices?.length)
        throw Error(t('editor.task_incomplete'))
      const step: Turn = {
        action: 'layout',
        version: base,
        ctx,
        route: ctx.route,
        progress: turn.progress,
        input: turn.input,
        scope: turn.scope,
        selected: turn.selected,
        canvasId: turn.canvasId,
        originCanvasId: turn.originCanvasId,
        epoch: turn.epoch,
        contentId: turn.contentId,
        catalog: turn.catalog,
        previewGrid: ctx.dashboardGrid,
        gridCell: turn.gridCell,
        plan,
        proof
      }
      await prepareProposal(step, plan, proof, menu, undefined, current)
      if (!current()) return false
      if (!step.change || step.jumps || step.outerParameters)
        throw Error(t('editor.task_incomplete'))
      turn.change = mergeTaskChange(base, step.change)
      if (step.needsScreenLayout) {
        turn.needsScreenLayout = true
        turn.route = { ...turn.route!, rearrange: true, delivery: 'preview' }
      }
      if (step.subjectTemplate) turn.subjectTemplate = step.subjectTemplate
      if (step.interactionRows?.length)
        turn.interactionRows = [...(turn.interactionRows || []), ...step.interactionRows]
      turn.taskSteps.push({ ctx, plan, proof })
      retained = true
    } finally {
      if (!retained) void conversation.release(proof.sessionId)
    }
  }
  tasks.active = undefined
  turn.queryBindings = changedQueryBindings(
    canvasItems(turn.version.componentData, turn.canvasId) || [],
    canvasItems(turn.change.componentData, turn.canvasId) || []
  )
  return current()
}

async function prepareProposal(
  turn: Turn,
  plan: AuthoringPlan,
  proof: AuthoringProof,
  insertMenu: Awaited<ReturnType<typeof loadNativeInsertionCatalog>> | undefined,
  refinedQueryId: string | undefined,
  isCurrent: () => boolean
) {
  const task = turn.action
  if (task === 'check') return
  const ctx = turn.ctx
  const target =
    ctx.action === 'modify' && ctx.targetId
      ? turn.version.canvasViewInfo[ctx.targetId]?.tableId
      : undefined
  const approved = await proposalDatasets(ctx, plan, target ? String(target) : undefined)
  if (!isCurrent()) return
  turn.catalog = await hydrateAuthoringCatalog(plan, approved)
  if (!isCurrent()) return
  let editContext = ctx.nativeEdit
  if (!editContext && (refinedQueryId || addsNative(plan) || removedIds(plan).length)) {
    const layer = canvasItems(turn.version.componentData, turn.canvasId) || []
    const items =
      props.canvasType === 'dashboard' ? dashboardLayerItems(layer, turn.canvasId) : layer
    editContext = nativeEditContext(
      turn.version,
      props.canvasType,
      items,
      canvasDesignBounds(turn.version, turn.canvasId),
      turn.canvasId === 'canvas-main'
    )
    if (props.canvasType === 'dashboard' && !turn.previewGrid)
      turn.previewGrid = describeDashboardGrid(
        items,
        turn.version.canvasViewInfo,
        store.pcMatrixCount.x,
        true
      )
  }
  if (insertMenu && plan.changes?.some(change => change.op === 'addComponent')) {
    const peers =
      turn.route?.specialist === 'compose'
        ? canvasItems(turn.version.componentData, turn.canvasId)
        : undefined
    turn.insertions = await hydrateNativeInsertions(insertMenu, plan.changes, peers)
  }
  if (task === 'add' && props.canvasType === 'dashboard' && !turn.previewGrid) {
    const items = canvasItems(turn.version.componentData, turn.canvasId) || []
    turn.previewGrid = describeDashboardGrid(
      dashboardLayerItems(items, turn.canvasId),
      turn.version.canvasViewInfo,
      store.pcMatrixCount.x,
      true
    )
  }
  const nativeFields =
    editContext && ctx.action !== 'arrange'
      ? await hydrateNativeEditFields(turn.version, plan.changes || [])
      : undefined
  if (!isCurrent()) return
  if (!turn.route?.taskPlan && requiresInteractionPreview(plan, turn.route?.specialist)) {
    turn.jumps = await nativeJumps(proof, ctx, plan, turn.contentId)
    if (!isCurrent()) return
  }
  if (hasOuterParams(plan)) {
    turn.outerParameters = await outerParameters(proof, ctx, plan, turn.contentId, false)
    if (!isCurrent()) return
  }
  turn.subjectTemplate = nativeFields?.subjectTemplate
  turn.targetNames = await embeddedTargetNames(plan.changes || [], props.canvasType)
  if (!isCurrent()) return
  const moveOnly = turn.route?.rearrange ? turn.route.moveOnly : undefined
  const grid = turn.previewGrid
  const structuralGrid =
    grid && moveOnly
      ? {
          ...grid,
          items: grid.items.map(item => ({
            ...item,
            movable: item.movable && moveOnly.includes(item.id)
          }))
        }
      : grid
  const change = prepareEditorChange(plan, turn.catalog, props.canvasType, turn.version, {
    detachQueryTargets: turn.route?.taskPlan?.operations.includes('remove'),
    inheritChartStyles: turn.route?.specialist === 'compose',
    action: task,
    selectedId: chartTargetId(turn),
    chartEditTarget: ctx.action === 'modify' && ctx.nativeEdit ? ctx.targetId : undefined,
    canvasId: turn.canvasId,
    dashboardGrid: structuralGrid,
    nativeEdit: editContext,
    deferScreenLayout:
      turn.route && !ctx.chartChoice
        ? () => {
            turn.needsScreenLayout = true
          }
        : undefined,
    nativeFields,
    refinedQueryId,
    insertions: turn.insertions,
    gridCell: turn.gridCell
  })
  if (turn.needsScreenLayout && turn.route) {
    // Keep the signed content request intact. Show only a validated full-page proposal.
    turn.route = { ...turn.route, rearrange: true, delivery: 'preview' }
  }
  if (turn.route?.specialist === 'rebind') {
    preserveReboundConfiguration(turn.version, change, plan.changes || [])
  }
  if (turn.route?.specialist === 'style') {
    // Native canvas normalization merges arrays by index. Fill the palette before merging
    // so trailing defaults cannot put unrelated colors back into a shorter model palette.
    const colors = change.canvasStyleData.component.chartColor.basicStyle.colors
    const normalized = normalizeCanvasStyle(cloneDeep(change.canvasStyleData), props.canvasType)
    if (
      colors?.length &&
      plan.changes?.some(
        c =>
          c.op === 'set' &&
          c.scope === 'canvasStyleData' &&
          '/component/chartColor/basicStyle/colors' in c.values
      )
    ) {
      normalized.component.chartColor.basicStyle.colors =
        normalized.component.chartColor.basicStyle.colors.map((_, i) => colors[i % colors.length])
    }
    change.canvasStyleData = normalized
  }
  if (ctx.dashboardGrid && hasMobileEdit(plan.changes)) {
    turn.mobilePreview = mobilePreviewSnapshot(
      change,
      canvasItems(change.componentData, turn.canvasId) || [],
      turn.canvasId === 'canvas-main'
    )
    turn.previewDesktop = hasDesktopEdit(plan.changes)
  }
  if (
    editContext &&
    ctx.action !== 'modify' &&
    ctx.action !== 'arrange' &&
    !nativeInsertionPreview(turn) &&
    !requiresPagePreview(turn) &&
    (!turn.mobilePreview || turn.previewDesktop)
  ) {
    turn.previewContents = await captureGridContents(
      turn.canvasId,
      canvasItems(change.componentData, turn.canvasId) || [],
      turn.version.canvasViewInfo,
      change.canvasViewInfo,
      canvasItems(turn.version.componentData, turn.canvasId) || []
    )
    if (!isCurrent()) return
  }
  if (nativeFields && ['filters', 'interactions'].includes(turn.route?.specialist || '')) {
    turn.interactionRows = interactionSummary(
      plan.changes || [],
      ctx,
      change,
      nativeFields,
      turn.targetNames
    )
  }
  turn.change = change
  turn.queryBindings = changedQueryBindings(
    canvasItems(turn.version.componentData, turn.canvasId) || [],
    canvasItems(change.componentData, turn.canvasId) || []
  )
}
const previewTypes = computed(() => {
  const turn = turns.value.at(-1)
  const current = previewChart.value
  if (!turn || !current || !chartChoice.value) return []
  const initial = turn.originalChart && proposalChart({ ...turn, ...turn.originalChart })
  const edited =
    turn.ctx.action === 'modify' ? turn.version.canvasViewInfo[chartTargetId(turn)] : undefined
  return singleChartTypes(
    chartChoice.value,
    turn.ctx.addableComponents || [],
    turn.plan,
    initial || edited ? { initial: initial || current, current, edited } : undefined
  )
})
const resetChartChoice = computed(() => {
  const turn = turns.value.at(-1)
  const original = turn?.originalChart
  const current = chartChoice.value
  if (!turn || !original || !current) return
  const edited = turn.ctx.action === 'modify'
  const originalView = proposalChart({ ...turn, ...original })
  const initial = singleChartChoice(original.plan, originalView, edited)
  if (!initial) return
  const choice = { ...initial, type: current.type }
  if (!turn.chartDatasetSelection && isEqual(choice, current)) return
  if (
    current.type !== initial.type &&
    !singleChartTypes(
      initial,
      original.ctx.addableComponents || [],
      original.plan,
      edited && originalView
        ? {
            initial: originalView,
            current: originalView,
            edited: turn.version.canvasViewInfo[chartTargetId(turn)]
          }
        : undefined
    ).some(option => option.value === current.type)
  )
    return
  return { choice, reuseOriginal: current.type === initial.type }
})
function restoreChartMatch(turn: Turn) {
  const initial = turn.originalChart
  const reset = resetChartChoice.value
  if (!initial || !reset || busy.value || applying.value || !fresh(turn) || turn.applied) return
  if (!reset.reuseOriginal) {
    void adjustChart(turn, reset.choice, initial)
    return
  }
  const replaced = turn.proof
  Object.assign(turn, initial, {
    originalChart: undefined,
    chartDatasetSelection: undefined,
    chartError: undefined
  })
  if (replaced && replaced.sessionId !== initial.proof.sessionId)
    void conversation.release(replaced.sessionId)
  update()
}
async function adjustChart(
  turn: Turn,
  choice: SingleChartChoice,
  restoreFrom?: ChartProposalState
) {
  if (
    !turn.proof ||
    !turn.plan ||
    !turn.change ||
    !fresh(turn) ||
    turn.applied ||
    busy.value ||
    applying.value
  )
    return
  const current = chartChoice.value
  if (!current || (!restoreFrom && isEqual(choice, current))) return
  const previous = {
    plan: turn.plan,
    proof: turn.proof,
    ctx: turn.ctx,
    change: turn.change,
    catalog: turn.catalog,
    insertions: turn.insertions
  }
  // Restoring a match also restores the original source filters and metric formats.
  const source = restoreFrom || previous
  const ctx: VisualizationContext = {
    ...source.ctx,
    plan: undefined,
    filterChoice: undefined,
    dialogue: [{ proof: source.proof, state: 'previous' }],
    chartChoice: { ...choice, proof: source.proof }
  }
  // The first receipt authorizes the return type only. The current receipt supplies the bindings.
  if (!restoreFrom && choice.type !== current.type) {
    const option = previewTypes.value.find(item => item.value === choice.type)
    if (!option || (option.requiresOriginal && !turn.originalChart)) return
    if (option.requiresOriginal && turn.originalChart) {
      ctx.dialogue.unshift({ proof: turn.originalChart.proof, state: 'previous' })
    }
  }
  turn.chartError = undefined
  adjustingChart.value = turn
  const seq = ++run
  const isCurrent = () =>
    run === seq && fresh(turn) && !turn.applied && sameConfig(snapshot(), turn.version, turn.ctx)
  let revisedProof: AuthoringProof | undefined
  try {
    const label = t(
      choice.type === chartChoice.value?.type
        ? 'editor.chart_match_adjusted'
        : 'editor.chart_type_adjusted'
    )
    const { plan, proof } = await conversation.generate(ctx, label)
    revisedProof = proof
    if (!isCurrent()) return
    const revised: Turn = { ...turn, ctx, plan, proof, change: undefined }
    const menu = plan.changes?.length
      ? previous.insertions?.catalog ?? (await loadNativeInsertionCatalog(props.canvasType))
      : undefined
    await prepareProposal(revised, plan, proof, menu, undefined, isCurrent)
    if (!isCurrent()) return
    if (!proposalChart(revised) || !revised.change) throw Error(t('invalid_model_plan'))
    const originalChart = turn.originalChart || previous
    let datasetSelection = turn.chartDatasetSelection
    if (restoreFrom) datasetSelection = undefined
    else if (choice.datasetId !== current.datasetId) datasetSelection = choice.datasetId
    Object.assign(turn, {
      plan,
      proof,
      ctx,
      change: revised.change,
      analysis: isEqual({ ...current, type: choice.type }, choice) ? turn.analysis : undefined,
      catalog: revised.catalog,
      insertions: revised.insertions,
      originalChart,
      chartDatasetSelection: datasetSelection
    })
    revisedProof = undefined
    if (previous.proof.sessionId !== originalChart.proof.sessionId)
      void conversation.release(previous.proof.sessionId)
  } catch (error) {
    if (isCurrent()) turn.chartError = error instanceof Error ? error.message : t('failed')
  } finally {
    if (revisedProof) void conversation.release(revisedProof.sessionId)
    if (seq === run) adjustingChart.value = undefined
    update()
  }
}
function changeSingleChartType(turn: Turn, type: string) {
  if (chartChoice.value) void adjustChart(turn, { ...chartChoice.value, type })
}
function compatibleTypes(chart: AuthoringChart) {
  return chartTypes.filter(type => {
    try {
      return !!authoringNativeType({ ...chart, type })
    } catch {
      return false
    }
  })
}
function selectType(turn: Turn, type: AuthoringChartType) {
  if (
    !turn.plan ||
    !fresh(turn) ||
    turn.applied ||
    applying.value ||
    (turn.action !== 'add' && turn.action !== 'modify')
  )
    return
  const plan = { ...turn.plan, charts: turn.plan.charts.map(c => ({ ...c, type })) }
  try {
    const change = prepareEditorChange(plan, turn.catalog, props.canvasType, turn.version, {
      action: turn.action,
      selectedId: chartTargetId(turn),
      canvasId: turn.canvasId
    })
    turn.change = change
    turn.plan = plan
  } catch (error) {
    turn.error = error instanceof Error ? error.message : t('failed')
  }
  update()
}
function pageStyle(source: NativeCanvasSnapshot, layerId: string) {
  const dashboard = props.canvasType === 'dashboard'
  const palette = screenPalette.value
  const screen =
    !dashboard && palette !== 'keep' ? previewScreenPalette(source, layerId, palette) : undefined
  const theme =
    screen?.changed && palette !== 'keep'
      ? { palette, name: 'ai_authoring.' + palette, ids: screen.ids }
      : pendingTheme.value
  const canvas =
    screen?.canvas ??
    (pendingTheme.value ? previewDashboardTheme(source, pendingTheme.value) : source)
  return { canvas, theme }
}
function preparePagePreview(turn?: Turn) {
  if (!props.visible || !arranging.value) return
  try {
    if (turn && (!turn.change || !fresh(turn))) throw Error(t('outdated'))
    const version = turn?.version ?? cloneDeep(snapshot())
    const source = turn?.change ?? version
    const layerId = turn?.canvasId ?? canvasId.value
    const dashboard = props.canvasType === 'dashboard'
    const { canvas, theme } = pageStyle(source, layerId)
    preparedPage.value = {
      turn,
      canvas,
      version,
      canvasId: layerId,
      epoch: revision.value,
      moved: turn?.change?.affectedIds ?? [],
      theme,
      grid: dashboard
        ? describeDashboardGrid(
            dashboardLayerItems(canvasItems(canvas.componentData, layerId) || [], layerId),
            canvas.canvasViewInfo,
            store.pcMatrixCount.x,
            true
          )
        : undefined,
      cell: dashboard ? dashboardCell(layerId, canvas.canvasStyleData) : undefined
    }
    pageError.value = ''
    void nextTick(() => {
      const body = panelBody.value
      if (body && previewHeading.value)
        body.scrollTop +=
          previewHeading.value.getBoundingClientRect().top - body.getBoundingClientRect().top - 12
    })
  } catch (error) {
    preparedPage.value = undefined
    pageError.value = error instanceof Error ? error.message : t('failed')
  }
}
function chooseLayout(next: string) {
  if (next === layout.value || busy.value || applying.value) return
  const refresh = !!layoutPreview.value
  layout.value = next
  // An open preview follows the dropdown without submitting unsent text from the composer.
  if (refresh) previewPreset()
}
function previewPreset() {
  if (layout.value === 'keep' || !hasMovableItems.value) {
    preparePagePreview()
    return
  }
  void generate(t('editor.arrange_request', { layout: t(layout.value) }), true)
}
function previewLayout() {
  if (busy.value || applying.value) return
  if (input.value.trim() && hasMovableItems.value) {
    void generate()
    return
  }
  const prior = arrangementTurn.value
  if (prior?.change && !prior.applied && !prior.error && fresh(prior)) {
    preparePagePreview(prior)
  } else {
    previewPreset()
  }
}
async function applyPagePreview() {
  const page = layoutPreview.value
  if (!page || (!page.moved.length && !page.theme) || applying.value || busy.value) return
  applying.value = true
  pageError.value = ''
  try {
    const remaining = history.snapshotDisableTime - Date.now()
    if (remaining >= 0) await new Promise(resolve => window.setTimeout(resolve, remaining + 1))
    if (layoutPreview.value !== page || !active) return
    const turn = page.turn
    if (page.moved.length) {
      if (!turn?.plan?.changes || !turn.proof) throw Error(t('outdated'))
      const validated = await conversation.verify(turn.ctx, turn.plan, turn.proof)
      if (!isEqual(validated.changes, turn.plan.changes)) throw Error(t('outdated'))
    }
    if (
      page.theme &&
      !('palette' in page.theme) &&
      !(await authoringThemeTemplateStillAvailable(page.theme))
    )
      throw Error(t('editor.theme_changed'))
    if (
      !active ||
      layoutPreview.value !== page ||
      !store.dataPrepareState ||
      Date.now() <= history.snapshotDisableTime ||
      !sameConfig(snapshot(), page.version, { action: 'arrange', canvasType: props.canvasType })
    )
      throw Error(t('outdated'))
    const cell = turn?.previewGrid
      ? dashboardCell(page.canvasId, page.canvas.canvasStyleData)
      : undefined
    if (!(await commitLayoutStylePreview(page, turn?.previewGrid, cell))) throw Error(t('outdated'))
    if (turn) turn.applied = true
    preparedPage.value = undefined
    pendingTheme.value = undefined
    screenPalette.value = 'keep'
    update()
  } catch (error) {
    preparedPage.value = undefined
    pageError.value = error instanceof Error ? error.message : t('outdated')
  } finally {
    applying.value = false
  }
}
const checkTurn = computed(() => {
  const turn = turns.value.at(-1)
  return action.value === 'check' && turn?.ctx.action === 'check' ? turn : undefined
})
const conversationTurns = computed(() =>
  turns.value.filter(
    turn =>
      turn !== checkTurn.value &&
      (!checkTurn.value || !!checkTurn.value.issues || turn.ctx.action !== 'check')
  )
)
const inspectionMembers = computed(() =>
  checkTurn.value ? inspectableComponents(checkTurn.value.version, props.canvasType) : []
)
const inspectionTitles = computed(() =>
  checkTurn.value ? inspectionDisplayTitles(checkTurn.value.version, inspectionMembers.value) : {}
)
function inspectionCell(id: string, canvas: NativeCanvasSnapshot) {
  const bounds = canvasDesignBounds(canvas, id)
  return dashboardCell(id, { ...canvas.canvasStyleData, ...bounds })
}
const repairPreviews = computed(() => {
  const turn = turns.value.at(-1)
  if (turn?.action !== 'check') return []
  if (!turn.change || !turn.selectedFixes) return []
  return inspectionPreviews(
    turn.version,
    turn.change,
    turn.selectedFixes,
    props.canvasType,
    inspectionTitles.value
  ).map(p => {
    if (props.canvasType !== 'dashboard') return { ...p, grid: undefined, cell: undefined }
    if (!p.layerId) return { ...p, grid: chartPreviewGrid, cell: chartPreviewCell }
    const layer = dashboardLayerItems(
      canvasItems(p.canvas.componentData, p.layerId) || [],
      p.layerId
    )
    return {
      ...p,
      grid: describeDashboardGrid(layer, p.canvas.canvasViewInfo, store.pcMatrixCount.x, true),
      cell: inspectionCell(p.layerId, p.canvas)
    }
  })
})
const renderedRepairs = shallowRef(new Map<string, NativeCanvasSnapshot>())
watch(
  () => checkTurn.value?.change,
  () => {
    renderedRepairs.value = new Map()
  },
  { flush: 'sync' }
)
const previewsRendered = computed(
  () =>
    repairPreviews.value.length > 0 &&
    repairPreviews.value.every(p => renderedRepairs.value.get(p.id) === p.canvas)
)
function repairRendered(id: string, canvas: NativeCanvasSnapshot, rendered: boolean) {
  if (repairPreviews.value.find(p => p.id === id)?.canvas !== canvas) return
  const previous = renderedRepairs.value
  if (rendered === (previous.get(id) === canvas)) return
  const next = new Map(previous)
  if (rendered) next.set(id, canvas)
  else next.delete(id)
  renderedRepairs.value = next
}
function toggleInspectionFix(issue: Issue) {
  const turn = checkTurn.value
  if (!turn?.issues || !fresh(turn) || applying.value || issue.locked || !issue.fix) return
  const key = inspectionKey(issue)
  const selected = turn.issues.filter(i => {
    if (!i.fix) return false
    const id = inspectionKey(i)
    if (id === key) return !fixIds.value.includes(key)
    return (
      fixIds.value.includes(id) &&
      (fixIds.value.includes(key) || !alternativeInspectionFixes(issue, i))
    )
  })
  const nextIds = selected.map(inspectionKey)
  try {
    const change = selected.length
      ? fixSelectedIssues(turn.version, selected, id => inspectionCell(id, turn.version))
      : undefined
    turn.change = change
    turn.selectedFixes = selected
    turn.selectionError = undefined
    fixIds.value = nextIds
  } catch (error) {
    turn.selectionError = error instanceof Error ? error.message : t('review.conflict')
  }
  update()
}
async function reviewPendingChange(turn: Turn, original: Change, isCurrent: () => boolean) {
  if (turn.jumps || turn.outerParameters || (!turn.tasks && hasNativeLinkages(turn.plan)))
    throw Error(t('review.external_edit'))
  let base = original
  if (turn.ctx.action === 'arrange' && (pendingTheme.value || screenPalette.value !== 'keep')) {
    const { canvas, theme } = pageStyle(base, turn.canvasId)
    if (theme) {
      if (!('palette' in theme)) turn.subjectTemplate = { ...theme, title: theme.name }
      const styled = 'palette' in theme ? theme.ids : Object.keys(canvas.canvasViewInfo)
      base = { ...base, ...canvas, affectedIds: [...new Set([...base.affectedIds, ...styled])] }
      turn.change = base
    }
  }
  const ctx = scope('check', 'canvas-main', undefined, base)
  const currentDraft = () => {
    if (!isCurrent()) return false
    if (!fresh(turn) || !sameConfig(snapshot(), turn.version, turn.ctx)) throw Error(t('outdated'))
    return true
  }
  const review = await reviewDraft(
    base,
    ctx,
    turn.input,
    currentDraft,
    phase => {
      turn.checkPhase = phase
      if (phase === 'rules') advance(turn.progress, 'rules')
      update()
    },
    true
  )
  if (!review) return
  turn.draftReview = {
    ...review,
    ctx,
    base,
    selected: [],
    titles: inspectionDisplayTitles(base, inspectableComponents(base, props.canvasType))
  }
}

function reviewedGridLayers(selected: Issue[]) {
  if (props.canvasType !== 'dashboard') return []
  return [
    ...new Set(
      selected
        .filter(issue => issue.layout?.grid || issue.peer?.position)
        .map(issue => issue.canvasId || 'canvas-main')
    )
  ]
}

function reviewedChange(base: Change, selected: Issue[]): Change {
  if (!selected.length) return base
  const repaired = fixSelectedIssues(base, selected, id => inspectionCell(id, base))
  for (const id of reviewedGridLayers(selected)) {
    const layer = dashboardLayerItems(canvasItems(repaired.componentData, id) || [], id)
    rememberVerifiedGrid(repaired.canvasStyleData, id, layer)
  }
  return {
    ...base,
    canvasStyleData: repaired.canvasStyleData,
    componentData: repaired.componentData,
    canvasViewInfo: repaired.canvasViewInfo,
    affectedIds: [...new Set([...base.affectedIds, ...repaired.affectedIds])],
    calcIds: base.calcIds ?? (base.refresh === 'calcData' ? base.affectedIds : [])
  }
}

function toggleDraftFix(turn: Turn, issue: Issue) {
  const review = turn.draftReview
  if (
    !review ||
    !fresh(turn) ||
    busy.value ||
    applying.value ||
    turn.applied ||
    !issue.fix ||
    issue.locked
  )
    return
  const selected = review.selected.includes(issue)
    ? review.selected.filter(row => row !== issue)
    : review.issues.filter(
        row =>
          row === issue ||
          (review.selected.includes(row) && !alternativeInspectionFixes(row, issue))
      )
  try {
    turn.change = reviewedChange(review.base, selected)
    review.selected = selected
    turn.selectionError = undefined
  } catch (error) {
    turn.selectionError = error instanceof Error ? error.message : t('review.conflict')
  }
  update()
}

const draftReviewGrid = computed(() => {
  const change = latest.value?.change
  if (!change || !latest.value?.draftReview || props.canvasType !== 'dashboard') return
  return describeDashboardGrid(
    dashboardLayerItems(change.componentData, 'canvas-main'),
    change.canvasViewInfo,
    store.pcMatrixCount.x,
    true
  )
})
function reviewHasChanges(turn: Turn) {
  const change = turn.change
  return (
    !!change &&
    (change.affectedIds.length > 0 ||
      !isEqual(change.canvasStyleData, turn.version.canvasStyleData) ||
      !isEqual(change.resource, turn.version.resource))
  )
}

function reviewedPreviewState(turn: Turn, canvas: NativeCanvasSnapshot, ready: boolean) {
  const review = turn.draftReview
  if (!review || canvas !== turn.change || (review.rendered === canvas) === ready) return
  review.rendered = ready ? turn.change : undefined
  update()
}

async function verifyDraftReview(turn: Turn) {
  const review = turn.draftReview
  if (!review) return
  const verified = await conversation.verify(review.ctx, review.plan, review.proof)
  if (!isEqual(verified, review.plan)) throw Error(t('outdated'))
  if (!review.selected.length) return
  const datasets = await inspectionDatasets(review.ctx, review.base)
  const selected = new Set(review.selected.map(inspectionKey))
  const checked = pageCheckIssues(review.ctx, review.base, verified, true, datasets).filter(
    issue => issue.fix && !issue.locked && selected.has(inspectionKey(issue))
  )
  if (
    !isEqual(review.selected, checked) ||
    !isEqual(reviewedChange(review.base, checked), turn.change)
  )
    throw Error(t('outdated'))
}

function fillCheckPrompt(text: string, wholeLayout = false) {
  input.value = text
  layoutCheckPrompt.value = wholeLayout ? text : undefined
  composer.value?.focus()
}
async function locateChecked(id: string, configure = false) {
  const turn = checkTurn.value
  if (!turn || !fresh(turn) || !(await locateInspection(snapshot(), props.canvasType, id))) return
  const current = snapshot()
  if (fresh(turn) && sameConfig(current, turn.version, turn.ctx)) {
    // Keep the preview and apply candidates on the same initialized native label settings.
    turn.version = cloneDeep(current)
    if (turn.selectedFixes?.length)
      turn.change = fixSelectedIssues(turn.version, turn.selectedFixes, id =>
        inspectionCell(id, turn.version)
      )
    update()
  }
  if (configure) emit('close')
}
async function applyInspection() {
  const turn = checkTurn.value
  if (
    !turn?.change ||
    !turn.plan ||
    !turn.proof ||
    !turn.selectedFixes?.length ||
    !fresh(turn) ||
    !previewsRendered.value ||
    busy.value ||
    applying.value
  )
    return
  applying.value = true
  let applied = false
  try {
    const wait = history.snapshotDisableTime - Date.now()
    if (wait >= 0) await new Promise(resolve => setTimeout(resolve, wait + 1))
    const catalog = await inspectionDatasets(turn.ctx, turn.version)
    const verified = await conversation.verify(turn.ctx, turn.plan, turn.proof)
    if (
      !props.visible ||
      !fresh(turn) ||
      !store.dataPrepareState ||
      Date.now() <= history.snapshotDisableTime ||
      !sameConfig(snapshot(), turn.version, turn.ctx)
    )
      throw Error(t('outdated'))
    const current = snapshot()
    const selected = pageCheckIssues(
      turn.ctx,
      current,
      verified,
      !!turn.includeGridChecks,
      catalog
    ).filter(i => i.fix && fixIds.value.includes(inspectionKey(i)))
    if (!isEqual(turn.selectedFixes, selected)) throw Error(t('outdated'))
    const candidate = fixSelectedIssues(current, selected, id => inspectionCell(id, current))
    if (!candidate.affectedIds.length || !isEqual(candidate.affectedIds, turn.change.affectedIds))
      throw Error(t('outdated'))
    if (!(await commitInspection(current, candidate, selected, props.canvasType)))
      throw Error(t('outdated'))
    turn.applied = true
    applied = true
  } catch (e) {
    turn.error = e instanceof Error ? e.message : t('outdated')
  } finally {
    applying.value = false
    update()
  }
  if (applied && props.visible && action.value === 'check')
    await generate(t('editor.run_check'), true)
}
async function publishInspection() {
  const turn = checkTurn.value
  if (
    !turn?.issues ||
    busy.value ||
    applying.value ||
    !fresh(turn) ||
    turn.issues.some(i => i.kind === 'required')
  )
    return
  try {
    await ElMessageBox.confirm(t('review.publish_note'), t('review.publish_title'), {
      confirmButtonText: t('review.publish'),
      cancelButtonText: translate('commons.cancel'),
      type: 'warning'
    })
  } catch {
    return
  }
  if (
    props.visible &&
    !checkExampleOpen.value &&
    fresh(turn) &&
    sameConfig(snapshot(), turn.version, turn.ctx)
  )
    eventBus.emit('save', true)
}
function retry(turn: Turn) {
  if (busy.value || applying.value) return
  if (
    turn.ctx.resourceId !== props.resourceId ||
    turn.ctx.canvasType !== props.canvasType ||
    turn.originCanvasId !== canvasId.value ||
    (turn.submitted && !isEqual(turn.submitted.sources, datasetIds.value))
  ) {
    preparationError.value = t('planning.retryScope')
    update()
    return
  }
  if (turn.queryFailed && turn.proof && fresh(turn)) {
    void retryPagePreview(turn)
    return
  }
  if (turn.ctx.presetOnly && arranging.value) {
    if (turn.ctx.layout) layout.value = turn.ctx.layout
    previewPreset()
    return
  }
  if (turn.ctx.action === 'modify' && turn.selected !== selection.value) {
    showOptions.value = true
    scrollToActive()
    return
  }
  if (turn.filterQuestion && turn.ctx.filterChoice) {
    let question = turn.filterQuestion
    const { fields } = turn.ctx.filterChoice
    if (
      fields.length &&
      question.proof &&
      matchesFilterSource(question) &&
      sameConfig(snapshot(), question.appliedQuery?.version ?? question.version)
    ) {
      void generate(turn.input, false, { question, fields }, undefined, undefined, turn)
    } else if (question.applied) {
      turn.error = t('outdated')
      update()
    } else {
      while (question.filterQuestion) question = question.filterQuestion
      void generate(question.input, false, undefined, undefined, undefined, question)
    }
    return
  }
  // Re-submit the original turn. The composer can already contain a new
  // message, an expanded prompt or a new reference while the user retries.
  void generate(turn.input, !!turn.automatic, undefined, undefined, undefined, turn)
}
function canChooseFields(turn: Turn) {
  return (
    latest.value === turn &&
    matchesFilterSource(turn) &&
    !!turn.filterFields &&
    !turn.error &&
    !busy.value &&
    !applying.value
  )
}
function sameFilterField(a: AuthoringFilterField, b: AuthoringFilterField) {
  return a.datasetId === b.datasetId && a.fieldId === b.fieldId
}
function filterTargetCount(turn: Turn, choice: AuthoringFilterChoice) {
  const targets = new Set(choice.targetIds)
  if (
    turn.change &&
    turn.insertions &&
    turn.plan?.changes?.some(c => c.op === 'addQuery' && c.values['/includeNewCharts'])
  ) {
    for (const item of insertedComponents(turn)) {
      const view = turn.change.canvasViewInfo[item.id]
      if (
        item.state === 'ready' &&
        isAuthoringDataChart(item, view) &&
        String(view?.tableId) === choice.datasetId &&
        findQueryField(
          insertionDatasetFields(turn.insertions, choice.datasetId, item.innerType),
          choice.fieldId
        )
      )
        targets.add(String(item.id))
    }
  }
  return targets.size
}
function toggleFilterField(turn: Turn, choice: AuthoringFilterChoice) {
  if (!turn.filterFields || !canChooseFields(turn)) return
  const { selected } = turn.filterFields
  const index = selected.findIndex(field => sameFilterField(field, choice))
  if (index === -1) selected.push(choice)
  else selected.splice(index, 1)
  update()
}
function filterFieldsPending(turn: Turn) {
  const fields = turn.filterFields
  return (
    !!fields &&
    (!fields.selected.length ||
      fields.selected.length !== fields.confirmed.length ||
      fields.selected.some((field, index) => !sameFilterField(field, fields.confirmed[index])))
  )
}
function confirmFilterFields(turn: Turn) {
  const fields = turn.filterFields?.selected
  if (!canChooseFields(turn) || !fields?.length || !filterFieldsPending(turn)) return
  const names = fields.map(field => field.label).join(t('editor.list_separator'))
  void generate(t('editor.use_filter_field', { name: names }), false, { question: turn, fields })
}
// A large page can bind several filters to dozens of views. Keep the canvas and
// confirmation in sight, but make the full field-to-view mapping inspectable.
function bindingSummary(turn: Turn) {
  const fields = turn.queryBindings?.flatMap(query =>
    query.conditions.map(row => {
      const name = row.name || row.fieldName
      const count = t('editor.filter_target_count', { count: row.targets.length })
      return name + ' (' + count + ')'
    })
  )
  if (!fields?.length) return t('editor.specialist_interactions')
  const operations = turn.route?.taskPlan?.operations
  const mixed = operations?.some(op => ['drill', 'link', 'chartClick'].includes(op))
  const title = t(mixed ? 'editor.specialist_interactions' : 'editor.filter_bindings')
  return title + ' · ' + fields.join(t('editor.list_separator'))
}

function requiresPagePreview(turn: Turn) {
  return (
    !!turn.route?.taskPlan ||
    turn.ctx.action === 'create' ||
    (turn.ctx.action === 'illustrate' && turn.route?.delivery === 'preview') ||
    !!turn.plan?.changes?.some(
      change =>
        (change.op === 'addComponent' && change.values['/innerType'] === 'DePageHeader') ||
        (change.scope === 'componentData' &&
          turn.ctx.components?.some(item => item.id === change.id && item.type === 'DePageHeader'))
    ) ||
    !!turn.route?.rearrange ||
    ['style', 'rebind'].includes(turn.route?.specialist ?? '')
  )
}

function pageRendered(
  turn: Turn,
  canvas: NativeCanvasSnapshot,
  boxes?: AuthoringRenderBox[],
  capture?: CapturePreview,
  readings?: ChartReading[]
) {
  if (turn === requesting.value && turn.ctx.action === 'create' && !turn.route?.review)
    generation.finish(canvas, true, boxes, capture, readings)
  else batchPreviewState(turn, canvas, true)
}
function batchPreviewState(turn: Turn, canvas: NativeCanvasSnapshot, rendered: boolean) {
  if (
    !requiresPagePreview(turn) ||
    turn.change !== canvas ||
    (turn.batchRendered === canvas) === rendered
  )
    return
  turn.batchRendered = rendered ? turn.change : undefined
  update()
}
async function arrangeBatch(turn: Turn, isCurrent: () => boolean) {
  const structural = turn.change
  if (!structural || !turn.plan) return
  if (turn.jumps || turn.outerParameters || (!turn.tasks && hasNativeLinkages(turn.plan)))
    throw Error(t('invalid_layout'))
  const layout = describeBatchArrangement(
    structural,
    turn.version,
    props.canvasType,
    turn.canvasId,
    turn.previewGrid?.columns ?? store.pcMatrixCount.x,
    turn.route?.moveOnly
  )
  if (!layout) {
    if (turn.needsScreenLayout) throw Error(t('invalid_layout'))
    turn.batchLayoutSummary = t('editor.arrange_empty')
    return
  }
  if (
    dashboard.value &&
    turn.canvasId === 'canvas-main' &&
    turn.tasks &&
    turn.route?.placementIntent === 'balanced' &&
    !turn.route.moveOnly &&
    matchesCreationGrid(structural, layout, turn.gridCell)
  ) {
    advance(turn.progress, 'arrange')
    turn.batchLayoutSummary = t('editor.arrange_retained')
    return
  }
  const ctx: VisualizationContext = {
    action: 'arrange',
    canvasType: props.canvasType,
    resourceId: turn.ctx.resourceId,
    draftRevision: turn.ctx.draftRevision,
    ...(turn.route?.moveOnly === undefined &&
      turn.route && {
        route: {
          action: 'arrange',
          layer: turn.route.layer,
          delivery: 'preview',
          placementIntent: turn.route.placementIntent === 'specified' ? 'specified' : undefined,
          ...(turn.route.taskPlan?.operations.includes('arrange') && {
            taskPlan: turn.route.taskPlan
          })
        }
      }),
    ...layout
  }
  // A filter-field confirmation resolves bindings; the original author message owns the layout intent.
  const layoutRequest = turn.filterQuestion?.input ?? turn.input
  const result = await conversation.generate(ctx, layoutRequest)
  let retained = false
  try {
    if (!isCurrent()) return
    if (!fresh(turn) || !sameConfig(snapshot(), turn.version, turn.ctx)) throw Error(t('outdated'))
    if (!result.plan.changes || result.plan.questions.length) throw Error(t('invalid_layout'))
    // No provisional overlap from a full screen can become a standalone content proposal.
    if (turn.needsScreenLayout && !result.plan.changes.length) throw Error(t('layout_limit'))
    // With no layout edits only the original structural proposal needs an application receipt.
    turn.batchLayoutSummary =
      (result.plan.changes.length && turn.route?.taskPlan?.operations.includes('add')
        ? t('editor.batch_updated', {
            added: insertedComponents(turn).length,
            total: canvasItems(structural.componentData, turn.canvasId)?.length ?? 0
          })
        : result.plan.advice.join(' ')) ||
      (result.plan.changes.length
        ? t('editor.arrange_changed', { count: result.plan.changes.length })
        : t('editor.arrange_retained'))
    if (!result.plan.changes.length) return
    turn.change = composeBatchArrangement(
      structural,
      result.plan,
      layout,
      props.canvasType,
      turn.canvasId,
      turn.gridCell
    )
    turn.batchArrangement = { ...result, ctx }
    retained = true
  } finally {
    if (!retained) void conversation.release(result.proof.sessionId)
  }
}

function pendingPreviewReady(turn: Turn) {
  if (turn.tasks && (turn.tasks.active || turn.taskSteps?.length !== turn.tasks.followUps.length))
    return false
  if (turn.route?.review) return !!turn.draftReview && turn.draftReview.rendered === turn.change
  return !requiresPagePreview(turn) || turn.batchRendered === turn.change
}

function canCopy(turn: Turn) {
  return (
    turn.route?.specialist === 'rebind' &&
    turn.version.savedResource &&
    turn.canvasId === 'canvas-main' &&
    store.dvInfo.optType !== 'copy' &&
    !turn.route.rearrange &&
    !turn.route.review
  )
}

async function apply(turn: Turn, copy = false) {
  if (
    !fresh(turn) ||
    turn.error ||
    !pendingPreviewReady(turn) ||
    !turn.change ||
    !turn.proof ||
    !turn.plan ||
    applying.value ||
    adjustingChart.value ||
    ((turn.route?.review || (turn.ctx.action === 'create' && !turn.directPage)) && busy.value) ||
    turn.applied ||
    filterFieldsPending(turn)
  )
    return
  if (copy && !canCopy(turn)) return
  const tab = copy ? window.open('about:blank', '_blank') : null
  if (copy && !tab) {
    turn.error = t('editor.copy_blocked')
    return
  }
  applying.value = true
  const seq = run
  try {
    const remaining = history.snapshotDisableTime - Date.now()
    if (remaining >= 0) await new Promise(resolve => window.setTimeout(resolve, remaining + 1))
    if (seq !== run || !fresh(turn)) return
    // A layout specialist may keep every existing rectangle. Only the selected review
    // theme and review repairs may still be applied. Empty geometry has no write receipt.
    const unchangedArrangement =
      turn.ctx.action === 'arrange' && turn.plan.changes?.length === 0 && !!turn.draftReview
    const validated = unchangedArrangement
      ? turn.plan
      : await conversation.verify(turn.artOrigin?.ctx ?? turn.ctx, turn.plan, turn.proof)
    if (
      turn.art &&
      !isEqual(offeredArt(validated, turn.artBackdrop), offeredArt(turn.plan, turn.artBackdrop))
    )
      throw Error(t('outdated'))
    if (
      turn.ctx.action === 'create' &&
      (!isEqual(validated, turn.plan) || store.componentData.length)
    )
      throw Error(t('outdated'))
    if (
      turn.plan.changes &&
      (!isEqual(validated.changes, turn.plan.changes) ||
        !isEqual(validated.deletionMovableIds, turn.plan.deletionMovableIds))
    )
      throw Error(t('outdated'))
    if (
      turn.ctx.action === 'layout' &&
      turn.ctx.dashboardGrid &&
      (!isEqual(validated.placements, turn.plan.placements) ||
        validated.theme !== turn.plan.theme ||
        validated.layout !== turn.plan.layout ||
        validated.fontSize !== turn.plan.fontSize)
    )
      throw Error(t('outdated'))
    for (const step of turn.taskSteps || []) {
      const checked = await conversation.verify(step.ctx, step.plan, step.proof)
      if (
        !isEqual(checked.changes, step.plan.changes) ||
        !isEqual(checked.placements, step.plan.placements)
      )
        throw Error(t('outdated'))
    }
    if (turn.batchArrangement) {
      const layout = turn.batchArrangement
      const geometry = await conversation.verify(layout.ctx, layout.plan, layout.proof)
      if (!isEqual(geometry.changes, layout.plan.changes)) throw Error(t('outdated'))
    }
    if (
      turn.insertions &&
      !(await nativeInsertionsStillAvailable(
        turn.insertions,
        turn.artChanges || turn.plan.changes || []
      ))
    )
      throw Error(t('outdated'))
    await verifyDraftReview(turn)
    if (turn.subjectTemplate && !(await authoringThemeTemplateStillAvailable(turn.subjectTemplate)))
      throw Error(t('outdated'))
    if (
      seq !== run ||
      !fresh(turn) ||
      !sameConfig(snapshot(), turn.version, turn.ctx) ||
      (turn.directPage && (!props.visible || !emptyRoot.value))
    )
      throw Error(t('outdated'))
    if (!pendingPreviewReady(turn)) return
    if (tab) {
      await createReboundCopy(
        tab,
        props.canvasType,
        turn.version,
        validated.changes || [],
        (store.dvInfo.name || '').slice(0, 80) + t('editor.copy_suffix')
      )
      turn.copied = turn.applied = true
      return
    }
    if (turn.jumps && requiresInteractionPreview(turn.plan, turn.route?.specialist)) {
      if (
        !(await applyJumpPreview(
          turn.proof,
          turn.ctx,
          turn.plan,
          turn.contentId,
          turn.jumps,
          turn.change.canvasViewInfo
        ))
      )
        return
      turn.applied = true
      turn.previewContents = undefined
      return
    }
    if (turn.outerParameters && hasOuterParams(turn.plan)) {
      const canvas = store.dvInfo
      const result = await outerParameters(turn.proof, turn.ctx, turn.plan, turn.contentId, true)
      if (store.dvInfo === canvas && (canvas.contentId ?? null) === (turn.contentId ?? null))
        canvas.contentId = result.contentId
      turn.applied = true
      turn.previewContents = undefined
      return
    }
    if (!turn.tasks && hasNativeLinkages(turn.plan)) {
      if (!(await saveNativeLinkages(turn.proof, turn.ctx, turn.plan, turn.contentId))) return
      turn.applied = true
      turn.previewContents = undefined
      return
    }
    const next = turn.change
    const linkPlan =
      turn.tasks &&
      [turn.plan, ...(turn.taskSteps || []).map(step => step.plan)].find(plan =>
        hasNativeLinkages(plan)
      )
    if (linkPlan && (!next.linkage || store.dvInfo.optType === 'copy')) throw Error(t('outdated'))
    const refreshFor = (id: string) =>
      next.calcIds ? (next.calcIds.includes(id) ? 'calcData' : 'renderChart') : next.refresh
    if (
      !next.affectedIds.length &&
      isEqual(next.resource, turn.version.resource) &&
      isEqual(next.canvasStyleData, turn.version.canvasStyleData)
    )
      return
    if (Date.now() <= history.snapshotDisableTime || !store.dataPrepareState)
      throw Error(t('outdated'))
    history.snapshotCatchToStore()
    if (history.snapshotIndex < 0) history.recordSnapshot('before-ai-authoring')
    const removed = next.removedIds ?? removedIds(turn.plan)
    const addedId = turn.ctx.action === 'create' ? undefined : insertedComponents(turn)[0]?.id
    if (
      turn.previewGrid &&
      (removed.length ||
        addedId ||
        canvasItems(next.componentData, turn.canvasId)?.some(p => {
          const old = turn.previewGrid!.items.find(i => i.id === String(p.id))
          if (!old) return false
          return p.x !== old.x || p.y !== old.y || p.sizeX !== old.sizeX || p.sizeY !== old.sizeY
        }))
    ) {
      rememberGridBeforeUndo(
        history.snapshotData[history.snapshotIndex],
        turn.canvasId,
        turn.previewGrid.items
      )
    }
    const repairedLayers = reviewedGridLayers(turn.draftReview?.selected ?? [])
    for (const id of repairedLayers) {
      const layer = dashboardLayerItems(canvasItems(turn.version.componentData, id) || [], id)
      rememberGridBeforeUndo(history.snapshotData[history.snapshotIndex], id, layer)
    }
    const wasSelected = selection.value
    const selectionScope =
      addedId || turn.action === 'add'
        ? turn.canvasId
        : store.curComponent?.canvasId || 'canvas-main'
    const editId =
      turn.ctx.action === 'modify' && !turn.batchArrangement && !turn.draftReview?.selected.length
        ? turn.ctx.targetId
        : undefined
    if (editId) {
      const layer = canvasItems(store.componentData, turn.canvasId)
      const index = layer?.findIndex(item => String(item.id) === editId) ?? -1
      const component = canvasItems(next.componentData, turn.canvasId)?.find(
        item => String(item.id) === editId
      )
      if (!layer || index < 0 || !component || !next.canvasViewInfo[editId])
        throw Error(t('outdated'))
      const style =
        turn.ctx.canvasType === 'dashboard'
          ? { ...component.style, ...pick(layer[index].style, dashboardPixels) }
          : component.style
      layer.splice(index, 1, { ...component, style })
      store.addCanvasViewInfo(editId, next.canvasViewInfo[editId])
    } else {
      if (turn.ctx.action === 'create' && !turn.route?.review && emptyRoot.value)
        generation.commit?.(next)
      if (turn.ctx.action === 'create' && next.templateAssets) {
        const { materialBundle, materialSourceTemplateId } = next.templateAssets
        store.dvInfo.materialBundle = materialBundle
        store.dvInfo.materialSourceTemplateId = materialSourceTemplateId
        registerMaterialPreviews(materialBundle)
      }
      store.setComponentData(next.componentData)
      store.setCanvasStyle(next.canvasStyleData)
      store.setCanvasViewInfo(next.canvasViewInfo)
      if (linkPlan && next.linkage) {
        stageCanvasLinkages(store.canvasLinkageBaseline, turn.version.linkage ?? {}, next.linkage)
        installNativeLinkages(linkPlan, next.linkage)
      }
    }
    if (next.resource && !isEqual(next.resource, turn.version.resource)) {
      if (
        typeof next.resource.mobileLayout === 'boolean' &&
        next.resource.mobileLayout !== turn.version.resource?.mobileLayout
      )
        store.dvInfo.mobileLayout = next.resource.mobileLayout
      if (next.resource.name !== turn.version.resource?.name && next.resource.name)
        store.dvInfo.name = next.resource.name
      if (
        next.resource.selfWatermarkStatus !== turn.version.resource?.selfWatermarkStatus &&
        typeof next.resource.selfWatermarkStatus === 'boolean'
      )
        store.dvInfo.selfWatermarkStatus = next.resource.selfWatermarkStatus
    }
    for (const id of next.affectedIds) {
      const old = turn.version.canvasViewInfo[id]
      if (old && next.canvasViewInfo[id] && old.tableId !== next.canvasViewInfo[id].tableId) {
        if (turn.route?.specialist !== 'rebind') store.invalidateChartLinkage(id)
      }
    }
    if (turn.route?.specialist === 'rebind' && next.linkage)
      store.setNowPanelTrackInfo(next.linkage)
    const id = addedId ?? (turn.ctx.action === 'add' ? next.affectedIds[0] : wasSelected)
    const list = canvasItems(store.componentData, selectionScope) || []
    const index = list.findIndex(c => String(c.id) === id)
    // Mounting the inspector can copy the previous dataset into a query or
    // replace a numeric chart's automatic range and record extra undo steps.
    // Leave these insertions unselected until the author opens the inspector.
    if (
      addedId &&
      (list[index]?.component === 'VQuery' || ['gauge', 'liquid'].includes(list[index]?.innerType))
    )
      store.setCurComponent({ component: null, index: null })
    else if (index >= 0) store.setCurComponent({ component: list[index], index })
    else if (removed.includes(wasSelected)) store.setCurComponent({ component: null, index: null })
    for (const id of removed) {
      if (store.curBatchOptComponents.includes(id)) store.removeCurBatchComponentWithId(id)
    }
    for (const id of next.affectedIds) {
      if (next.canvasViewInfo[id]) history.recordSnapshotCache(refreshFor(id), id)
    }
    await nextTick()
    if (turn.previewGrid) eventBus.emit('restoreDashboardGrid-' + turn.canvasId)
    if (
      !dashboard.value &&
      turn.ctx.action === 'create' &&
      ((turn.directPage && !turn.version.savedResource) ||
        next.canvasStyleData.tScale !== turn.version.canvasStyleData.tScale)
    )
      emitter.emit('initScroll')
    // The native chart's selection watcher resumes refreshes on its own next tick.
    await nextTick()
    if (!dashboard.value && turn.ctx.action === 'create' && !turn.version.savedResource)
      centerNewScreen()
    // A new picture may fit below the last dashboard row or beyond a screen
    // ruler. Reveal just that insertion without changing zoom or panning on swaps.
    if (
      props.visible &&
      turn.art?.targetId &&
      turn.artChanges?.some(change => change.op === 'addComponent')
    ) {
      const picture = document.getElementById('shape-id-' + turn.art.targetId)
      if (picture && props.pageStage?.contains(picture))
        picture.scrollIntoView({ block: 'nearest', inline: 'nearest' })
    }
    for (const id of repairedLayers) eventBus.emit('restoreDashboardGrid-' + id)
    // Newly mounted charts load themselves. The store normalized and copied
    // existing views above. Refresh that copy so the native listener sends
    // the current query filters instead of the proposal's last request.
    for (const id of next.affectedIds) {
      if (
        turn.version.canvasViewInfo[id] &&
        next.canvasViewInfo[id] &&
        (turn.action !== 'add' || next.calcIds?.includes(id) || !!turn.draftReview?.selected.length)
      )
        emitter.emit(refreshFor(id) + '-' + id, store.canvasViewInfo[id])
    }
    // Native editors enqueue their own notifications when Vue applies the new view.
    // Flush those within this edit before capturing the single undo entry.
    await nextTick()
    history.recordSnapshot('ai-authoring')
    const committed = history.snapshotData[history.snapshotIndex]
    if ((turn.ctx.action === 'create' || turn.analysis) && committed)
      appliedPages.set(committed, turn.proof.executionId)
    if (turn.ctx.illustration?.referenceColors && (turn.ctx.action === 'create' || turn.art))
      clearReference()
    if (turn.ctx.action === 'create' && turn.reference) {
      turn.reference.picture = undefined
      turn.referenceChoice = undefined
      guidance.selectReference('off')
    }
    if (
      turn.ctx.action === 'create' &&
      turn.plan.illustration &&
      !turn.reference?.placed &&
      (next.componentIds.__page_header || turn.plan.illustration.placement === 'canvas')
    ) {
      turn.art = illustrationCard(next, turn.canvasId, turn.plan.illustration)
      const backdrop = offeredArt(turn.plan, true)
      if (backdrop) turn.otherArt = illustrationCard(next, turn.canvasId, backdrop)
    }
    turn.applied = true
    if (turn.plan.filterChoices?.length) {
      const queries = insertedComponents(turn).filter(c => c.component === 'VQuery')
      const id =
        turn.ctx.filterChoice?.componentId ||
        (queries.length === 1 ? String(queries[0].id) : undefined)
      if (id) turn.appliedQuery = { id, epoch: revision.value, version: cloneDeep(snapshot()) }
    }
    // A completed single-chart task must not constrain the next message to that chart.
    // Keep the native selection for follow-ups, but let the router determine the new scope.
    if (turn.action === explicitAction.value && (turn.action === 'add' || turn.action === 'modify'))
      explicitAction.value = undefined
    if (turn.ctx.action === 'create' || singleAddedChart(turn)) datasetIds.value = []
    turn.previewContents = undefined
  } catch (error) {
    turn.error = error instanceof Error ? error.message : t('outdated')
  } finally {
    if (tab && !tab.closed && tab.location.href === 'about:blank') tab.close()
    applying.value = false
    update()
  }
}
function nativeDiff(turn: Turn) {
  if (!turn.change || !turn.plan?.changes) return []
  if (turn.outerParameters)
    return outerParamDifferences(turn.outerParameters, id => labelFor(turn, id))
  const differences = nativeDifferences(
    [...turn.plan.changes, ...(turn.batchArrangement?.plan.changes || [])],
    turn.version,
    turn.change,
    canvasItems(turn.version.componentData, turn.canvasId) || [],
    canvasItems(turn.change.componentData, turn.canvasId) || [],
    turn.subjectTemplate,
    turn.targetNames
  )
  if (!turn.jumps) return differences
  return [
    ...differences.filter(d => d.path !== '/jumps' && d.path !== '/jumpActive'),
    ...jumpDifferences(turn.jumps, turn.version.canvasViewInfo)
  ]
}
function displayValue(value: unknown): string {
  if (value == null) return '—'
  if (Array.isArray(value)) return value.map(displayValue).join('、') || '—'
  if (typeof value !== 'object') return String(value)
  return Object.entries(value)
    .map(([key, child]) => key + ' = ' + displayValue(child))
    .join(' · ')
}
const labelFor = (turn: Turn, id: string) =>
  turn.change?.canvasViewInfo[id]?.title ||
  turn.ctx.components?.find(c => c.id === id)?.title ||
  (canvasItems(turn.change?.componentData ?? turn.version.componentData, turn.canvasId) || []).find(
    item => String(item.id) === id
  )?.name ||
  id
function chartDiff(turn: Turn, id: string) {
  const a = turn.version.canvasViewInfo[id],
    b = turn.change?.canvasViewInfo[id]
  const format = (v?: ChartObj) =>
    v
      ? [
          v.title,
          v.type,
          turn.catalog.find(d => d.id === String(v.tableId))?.name,
          ...(v.xAxis || [])
            .concat(v.xAxisExt || [])
            .map(f =>
              [f.name, (f as Axis & { dateStyle?: string }).dateStyle].filter(Boolean).join(' ')
            ),
          ...(v.yAxis || [])
            .concat(v.yAxisExt || [])
            .map(f =>
              [
                f.name,
                '(' +
                  (['sum', 'avg', 'min', 'max', 'count', 'count_distinct'].includes(f.summary)
                    ? t(f.summary)
                    : t('calculated')) +
                  ')',
                authoringUnit(f.formatterCfg)
              ]
                .filter(Boolean)
                .join(' ')
            )
        ]
          .filter(Boolean)
          .join(' · ')
      : '—'
  return format(a) + ' → ' + format(b)
}
</script>

<template>
  <aside class="authoring-panel" :class="{ dark: !dashboard }" :aria-label="t('assistant')">
    <Teleport v-if="activePage && pageStage" :to="pageStage">
      <AiPageStage
        :key="activePage.progress.started"
        :canvas-type="canvasType"
        :center-screen="activePage.centerScreen"
        :canvas="activePage.change"
        :review-key="activePage.progress.started"
        :cell="activePage.gridCell"
        :grid="activePage.previewGrid"
        @progress="generation.progress"
        @rendered="
          (page, boxes, capture, readings) =>
            generation.finish(page, true, boxes, capture, readings)
        "
        @failed="page => generation.finish(page, false)"
      />
    </Teleport>
    <header class="panel-heading">
      <h2>
        <AssistantMark width="24" height="24" aria-hidden="true" />
        <span>{{ t('assistant') }}</span>
      </h2>
      <button
        type="button"
        class="close-button new-chat"
        :disabled="applying"
        :title="t('chat.newChat')"
        :aria-label="t('chat.newChat')"
        @click="newChat"
      >
        <NewChatIcon aria-hidden="true" />
      </button>
      <button
        type="button"
        class="close-button"
        :aria-label="t('editor.close')"
        :title="t('editor.close')"
        @click="emit('close')"
      >
        <closeIcon aria-hidden="true" />
      </button>
    </header>
    <section ref="panelBody" class="panel-content">
      <div v-if="currentTask === 'home'" class="chat-greeting">
        <p>{{ greeting }}</p>
        <AiPageDirections
          v-if="emptyRoot && datasetIds.length"
          :guide="guidance"
          :labels="directory.labels"
          :has-draft="!!input.trim()"
          :selecting="selecting"
          @create="direction => generate({ key: 'auto', action: 'create', direction })"
        />
        <template v-else-if="emptyRoot">
          <button type="button" @click="composer?.choose()">{{ t('planning.select') }}</button>
          <button
            v-for="item in pageStarters"
            :key="item.key"
            type="button"
            @click="generate(item)"
          >
            {{ t('chat.starter.' + item.key) }}
          </button>
        </template>
        <template v-else>
          <button v-for="item in actions" :key="item.id" type="button" @click="selectTask(item.id)">
            {{ t('editor.' + item.label) }}
          </button>
        </template>
      </div>
      <div
        v-if="conversationTurns.length && !checkExampleOpen"
        class="conversation-log"
        role="log"
        aria-live="polite"
      >
        <article v-for="(entry, index) in historyText" :key="'archived-' + index">
          <div class="chat-message user">
            <p>
              <AiContextChip
                v-for="(name, i) in entry.names"
                :key="i"
                kind="dataset"
                :label="name"
              />{{ entry.input }}
            </p>
          </div>
          <div class="chat-message assistant">
            <p>{{ entry.answer }}</p>
          </div>
        </article>
        <article
          v-for="(turn, idx) in conversationTurns"
          :key="historyText.length + idx"
          :data-active="
            turn === latest &&
            turn.action === action &&
            !showOptions &&
            !arranging &&
            turn.action !== 'check'
              ? ''
              : undefined
          "
        >
          <div v-if="!turn.automatic" class="chat-message user">
            <p>
              <AiContextChip
                v-for="(name, index) in turn.sourceNames"
                :key="index"
                kind="dataset"
                :label="name"
              /><AiContextChip
                v-if="turn.selectedTitle"
                kind="chart"
                :label="turn.selectedTitle"
              />{{ turn.displayPrompt || turn.input }}
            </p>
          </div>
          <div class="chat-message assistant">
            <AiGenerationTrace
              :progress="turn.progress"
              :failed="!!turn.error"
              :waiting="
                !!pendingQuestions(turn.plan).length ||
                (!!turn.progress.referenceGap && !turn.applied)
              "
              :stopped="turn.stopped"
              :sources="sourcesFor(turn)"
            />
            <AiPageGoal
              v-if="
                turn.ctx.action === 'create' &&
                turn.plan &&
                turn.change &&
                !turn.error &&
                !turn.stopped &&
                turn !== requesting &&
                (turn.applied ? currentPage(turn) : turn === latest)
              "
              :plan="turn.plan"
              :goal="turn.analysis?.goal"
              :creative="turn.ctx.creative"
              :library="guidance.library"
            />
            <AiCreationAnalysis
              v-if="
                turn.analysis &&
                !turn.error &&
                !turn.stopped &&
                turn !== requesting &&
                turn.change &&
                (turn.applied ? currentPage(turn) : turn === latest)
              "
              :analysis="turn.analysis"
            />
            <AiPageReceipt
              v-if="turn.ctx.action === 'create' && turn.applied && turn.plan && turn.change"
              :canvas-type="canvasType"
              :canvas="turn.change"
              :component-ids="turn.change.componentIds"
              :plan="turn.plan"
              :current="currentPage(turn)"
              :has-analysis="!!turn.analysis?.sources.length"
            />
            <div v-else-if="turn.readout && !turn.error" class="draft-result">
              <p>{{ t(turn.readout.length ? 'editor.read_source' : 'editor.read_unavailable') }}</p>
              <p v-for="(row, index) in turn.readout" :key="index">
                <strong>{{ row.title }} {{ row.value }}</strong
                ><br />
                {{ row.basis }}
              </p>
            </div>
            <p v-else-if="turn === latest && previewChart && !turn.error">
              {{ t('chat.output') }}
            </p>
            <div v-else-if="turn.applied && turn.resultDetails" class="draft-result">
              <p>
                {{
                  t(
                    turn.ctx.filterChoice?.componentId
                      ? 'editor.updated_in_draft'
                      : 'editor.added_to_draft',
                    { names: turn.resultDetails.map(d => d.name).join(t('editor.list_separator')) }
                  )
                }}
              </p>
              <template v-for="(item, i) in turn.resultDetails" :key="i">
                <p v-for="source in item.sources" :key="source.dataset" class="result-source">
                  {{
                    [
                      turn.resultDetails.length > 1 ? item.name : '',
                      source.dataset,
                      source.fields.join(t('editor.list_separator'))
                    ]
                      .filter(Boolean)
                      .join(' · ')
                  }}
                </p>
              </template>
              <p v-for="id in removedIds(turn.plan)" :key="id">
                {{ t('editor.removed_from_draft', { name: labelFor(turn, id) }) }}
              </p>
              <p v-for="query in turn.queryBindings" :key="query.id" class="result-source">
                {{ t('editor.filter_targets') }} ·
                {{
                  [...new Set(query.conditions.flatMap(row => row.targets))]
                    .map(id => labelFor(turn, id))
                    .join(t('editor.list_separator'))
                }}
              </p>
            </div>
            <p v-else-if="turn.applied">
              {{
                t(
                  turn.art && !turn.change
                    ? 'art.already'
                    : turn.copied
                    ? 'editor.copy_done'
                    : turn.jumps || (!turn.tasks && hasNativeLinkages(turn.plan))
                    ? 'editor.interaction_saved'
                    : 'editor.done'
                )
              }}
            </p>
            <p
              v-else-if="
                turn.change &&
                !turn.directPage &&
                !turn.error &&
                turn.ctx.action !== 'arrange' &&
                turn !== requesting
              "
            >
              {{ t('editor.proposal_ready') }}
            </p>
            <AiIllustrationCard
              v-if="turn.art && turn.plan?.illustration && turn.applied"
              :art="offeredArt(turn.plan, turn.artBackdrop)"
              :dual="!!turn.otherArt"
              :backdrop="!!turn.artBackdrop"
              @slot-change="backdrop => selectArtSlot(turn, backdrop)"
              :card="turn === latest && activeArt ? activeArt : turn.art"
              :targets="turn === latest ? artTargets : []"
              :active="turn === latest && turn.canvasId === canvasId"
              :current="turn === latest && !!activeArt"
              :disabled="busy || applying"
              :error="turn.artError"
              @choose="(index, use) => chooseArt(turn, index, use)"
              :canvas="canvasId === 'canvas-main'"
              @regenerate="(region, text) => redrawArt(turn, region, text)"
              @remember="
                artStyle.remember(
                  turn.plan,
                  activeArt.index,
                  turn.ctx.illustration?.referenceColors,
                  turn.artBackdrop
                )
              "
            />
            <template
              v-if="
                turn.plan &&
                !turn.error &&
                turn !== requesting &&
                (!turn.directPage || !turn.change || turn.applied)
              "
            >
              <p v-if="turn.tasks && turn.change && turn.route?.taskPlan" class="proposal-scope">
                {{ turn.route.taskPlan.operations.map(op => t('editor.tasks.' + op)).join(' · ') }}
              </p>
              <p v-for="question in pendingQuestions(turn.plan)" :key="question">
                {{ question }}
              </p>
              <template
                v-if="
                  !(turn === latest && previewChart) &&
                  !(turn.applied && turn.ctx.action === 'create' && turn.change) &&
                  (!turn.applied || !turn.resultDetails) &&
                  (turn.ctx.action !== 'arrange' || !turn.change)
                "
                ><p v-for="advice in turn.plan.advice" :key="advice">{{ advice }}</p>
                <p v-if="turn.batchLayoutSummary">{{ turn.batchLayoutSummary }}</p></template
              >
              <button
                v-if="turn.plan.dataPreparation && fresh(turn)"
                class="btn"
                :disabled="busy || applying"
                @click="prepareDataset(turn)"
              >
                {{
                  t(
                    turn.plan.dataPreparation.kind === 'calculation'
                      ? 'editor.data_calculate'
                      : 'open_dataset'
                  )
                }}
              </button>
              <div
                v-if="turn.plan.filterChoices?.length"
                class="filter-choices"
                role="group"
                :aria-label="t('editor.filter_fields')"
              >
                <p>
                  {{ t(turn.change ? 'editor.alternative_filter_fields' : 'editor.filter_fields') }}
                </p>
                <button
                  v-for="choice in turn.plan.filterChoices"
                  :key="choice.datasetId + '/' + choice.fieldId"
                  type="button"
                  class="btn"
                  :aria-pressed="
                    !!turn.filterFields?.selected.some(field => sameFilterField(field, choice))
                  "
                  :disabled="!canChooseFields(turn)"
                  @click="toggleFilterField(turn, choice)"
                >
                  {{ choice.label }}
                  <small>{{
                    t('editor.filter_target_count', { count: filterTargetCount(turn, choice) })
                  }}</small>
                </button>
                <template
                  v-if="
                    latest === turn && matchesFilterSource(turn) && turn.filterFields && !turn.error
                  "
                >
                  <p v-if="!turn.filterFields.selected.length" role="status">
                    {{ t('editor.require_filter_field') }}
                  </p>
                  <p v-else-if="filterFieldsPending(turn)" role="status">
                    {{ t('editor.confirm_filter_hint') }}
                  </p>
                  <button
                    type="button"
                    class="btn confirm-filter-fields"
                    :disabled="
                      !canChooseFields(turn) ||
                      !turn.filterFields.selected.length ||
                      !filterFieldsPending(turn)
                    "
                    @click="confirmFilterFields(turn)"
                  >
                    {{ t('editor.confirm_filter_fields') }}
                  </button>
                </template>
                <p
                  v-else-if="
                    turn === latest &&
                    (!turn.applied || turn.appliedQuery) &&
                    !matchesFilterSource(turn)
                  "
                  role="status"
                >
                  {{ t('editor.filter_choices_expired') }}
                </p>
              </div>
            </template>
            <div v-if="turn.error" role="status" class="error">
              <p>{{ turn.error }}</p>
              <button
                v-if="
                  turn === latest &&
                  (!turn.filterQuestion?.applied || matchesFilterSource(turn.filterQuestion))
                "
                class="btn"
                :disabled="busy || applying"
                @click="retry(turn)"
              >
                {{ t('retry') }}
              </button>
            </div>
          </div>
          <section
            v-if="
              turn === latest && turn.draftReview && turn.change && !turn.applied && !turn.error
            "
            class="draft-review"
          >
            <h3>{{ t('editor.arrange_preview') }}</h3>
            <AiNativeInsertionPreview
              full-page
              require-rendered
              :wait-for-chart-data="turn.ctx.action === 'create' || !!turn.tasks"
              :canvas="turn.change"
              canvas-id="canvas-main"
              :canvas-type="canvasType"
              :grid="draftReviewGrid"
              :cell="
                canvasType === 'dashboard' ? inspectionCell('canvas-main', turn.change) : undefined
              "
              :live-ids="
                turn.change.calcIds ??
                (turn.change.refresh === 'calcData' ? turn.change.affectedIds : [])
              "
              @rendered="canvas => reviewedPreviewState(turn, canvas, true)"
              @unavailable="canvas => reviewedPreviewState(turn, canvas, false)"
            />
            <details v-if="turn.interactionRows?.length" class="proposal-scope">
              <summary>{{ t('editor.specialist_interactions') }}</summary>
              <AiInteractionSummary :rows="turn.interactionRows" />
            </details>
            <h3>{{ t('editor.page_check') }}</h3>
            <!-- The reviewer sees layout evidence before the native checks run. In a
                 compound preview, use verified interactions and the combined findings. -->
            <template v-if="!turn.tasks || turn.draftReview.plan.checkFocus === 'data'">
              <p v-for="message in turn.draftReview.plan.advice" :key="message">{{ message }}</p>
            </template>
            <AiPageCheckResults
              pending-draft
              :issues="turn.draftReview.issues"
              :titles="turn.draftReview.titles"
              :focus="turn.draftReview.plan.checkFocus"
              :suggestions="turn.draftReview.plan.readingSuggestions"
              :selected="turn.draftReview.selected.map(inspectionKey)"
              :previews="[]"
              :canvas-type="canvasType"
              :stale="!fresh(turn)"
              :busy="busy || applying"
              @toggle="issue => toggleDraftFix(turn, issue)"
            />
            <p v-if="turn.selectionError" class="error" role="alert">{{ turn.selectionError }}</p>
            <button
              type="button"
              class="btn primary"
              :disabled="
                busy ||
                applying ||
                !fresh(turn) ||
                turn.draftReview.rendered !== turn.change ||
                !reviewHasChanges(turn)
              "
              @click="apply(turn)"
            >
              {{ t('editor.apply_draft') }}
            </button>
          </section>
          <template
            v-if="
              turn === latest &&
              !turn.error &&
              !turn.route?.review &&
              turn.action === action &&
              turn.ctx.action !== 'arrange' &&
              turn.action !== 'check'
            "
          >
            <template v-if="previewChart && turn.plan && turn.change && (!busy || adjustingChart)">
              <AiSingleChartProposal
                :applied="turn.applied"
                :mode="turn.ctx.action === 'modify' ? 'modify' : 'add'"
                :original-view="
                  turn.ctx.action === 'modify'
                    ? turn.version.canvasViewInfo[chartTargetId(turn)]
                    : undefined
                "
                :differences="turn.ctx.action === 'modify' ? nativeDiff(turn) : undefined"
                :query-live="
                  turn.ctx.action === 'modify'
                    ? turn.change.calcIds?.includes(chartTargetId(turn)) ||
                      turn.change.refresh === 'calcData'
                    : true
                "
                :view="previewChart"
                :canvas="turn.change"
                :canvas-id="turn.canvasId"
                :canvas-type="canvasType"
                :plan="turn.plan"
                :scope="turn.scope"
                :datasets="turn.catalog"
                :directory="choices"
                :load-dataset="loadDataset"
                :dataset-selection="
                  turn.chartDatasetSelection ||
                  (turn.ctx.datasetIds?.includes(String(previewChart.tableId))
                    ? String(previewChart.tableId)
                    : undefined)
                "
                :basis="turn.plan.charts[0]?.basis"
                :existing-source-title="
                  turn.ctx.components?.find(c => c.datasetId === String(previewChart.tableId))
                    ?.title
                "
                :choice="chartChoice"
                :types="previewTypes"
                :fresh="(!!turn.applied || fresh(turn)) && !turn.error"
                :disabled="busy || applying || !!turn.error"
                :adjusting="turn === adjustingChart"
                :applying="applying"
                :can-reset="!!resetChartChoice"
                :can-auto-reset="!!resetChartChoice && !turn.ctx.datasetIds?.length"
                @type-change="changeSingleChartType(turn, $event)"
                @adjust-match="adjustChart(turn, $event)"
                @reset-match="restoreChartMatch(turn)"
                @auto-match="restoreChartMatch(turn)"
                @retry="retry(turn)"
                @apply="apply(turn)"
              />
              <p v-if="turn.chartError" class="error" role="alert">{{ turn.chartError }}</p>
            </template>
            <div
              v-else-if="
                turn.change &&
                !turn.directPage &&
                !turn.applied &&
                (!busy ||
                  (turn === requesting &&
                    turn.ctx.action === 'create' &&
                    !turn.tasks?.active &&
                    !turn.route?.review))
              "
              class="proposal-card"
            >
              <div class="proposal-heading">
                <div>
                  <span>{{
                    t(
                      requiresPagePreview(turn)
                        ? 'editor.arrange_preview'
                        : turn.action === 'add' && !addsNative(turn.plan)
                        ? 'editor.chart_preview'
                        : 'editor.change_preview'
                    )
                  }}</span>
                  <h3>
                    {{
                      turn.ctx.action === 'create'
                        ? turn.plan?.name
                        : turn.plan?.charts[0]?.title || proposalLabel(turn)
                    }}
                  </h3>
                </div>
                <span v-if="fresh(turn) && !turn.error && turn !== requesting" class="tag">{{
                  t('editor.pending')
                }}</span>
              </div>
              <p class="proposal-scope">
                {{ turn.scope
                }}<template v-if="turn.ctx.action === 'create'">
                  · {{ t('result_count', { count: turn.change.componentData.length }) }}</template
                ><template v-else-if="turn.plan?.charts[0]">
                  ·
                  {{
                    turn.catalog.find(d => d.id === turn.plan?.charts[0]?.datasetId)?.name
                  }}</template
                >
              </p>
              <p
                v-if="turn.needsScreenLayout && turn.route?.placementIntent !== 'specified'"
                class="proposal-scope"
              >
                {{ t('editor.screen_reflow') }}
              </p>
              <p v-for="id in removedIds(turn.plan)" :key="id" class="proposal-scope">
                {{ t('editor.remove_named', { name: labelFor(turn, id) }) }}
              </p>
              <AiNativeInsertionPreview
                v-if="
                  fresh(turn) &&
                  (nativeInsertionPreview(turn) || requiresPagePreview(turn)) &&
                  !turn.error
                "
                :full-page="requiresPagePreview(turn) || !!turn.route?.review"
                :require-rendered="requiresPagePreview(turn)"
                :wait-for-chart-data="turn.ctx.action === 'create' || !!turn.tasks"
                :first-render="turn.ctx.action === 'create' && !turn.route?.review && emptyRoot"
                :wait-for-artwork="
                  turn.ctx.action === 'illustrate' && turn.route?.delivery === 'preview'
                "
                :review-key="
                  turn.ctx.action === 'create' && !turn.route?.review
                    ? turn.progress.started
                    : undefined
                "
                @progress="generation.progress"
                @failed="canvas => generation.finish(canvas, false)"
                @rendered="
                  (canvas, boxes, capture, readings) =>
                    pageRendered(turn, canvas, boxes, capture, readings)
                "
                @unavailable="canvas => batchPreviewState(turn, canvas, false)"
                :canvas="turn.change"
                :canvas-id="turn.canvasId"
                :canvas-type="canvasType"
                :grid="turn.previewGrid"
                :cell="turn.gridCell"
                :focus-id="
                  requiresPagePreview(turn) || turn.route?.review
                    ? undefined
                    : String(insertedComponents(turn)[0]?.id ?? turn.change.affectedIds[0] ?? '')
                "
                :live-ids="
                  turn.change.calcIds ??
                  (turn.change.refresh === 'calcData' ? turn.change.affectedIds : [])
                "
              />
              <AiDashboardLayoutPreview
                v-else-if="
                  !nativeInsertionPreview(turn) &&
                  (turn.ctx.nativeEdit || addsNative(turn.plan)) &&
                  !turn.error &&
                  (!turn.mobilePreview || turn.previewDesktop)
                "
                :grid="turn.previewGrid"
                :cell="turn.gridCell"
                :canvas-id="turn.canvasId"
                :canvas="turn.change"
                :live-chart-ids="
                  turn.change.calcIds ??
                  (turn.change.refresh === 'calcData' ? turn.change.affectedIds : [])
                "
                :contents="turn.previewContents || {}"
              />
              <template v-if="turn.mobilePreview && !turn.error">
                <h4>{{ t('editor.mobile_preview') }}</h4>
                <p v-if="turn.mobilePreview.resource?.mobileLayout === false">
                  {{ t('editor.mobile_disabled') }}
                </p>
                <AiDashboardLayoutPreview
                  v-else
                  :grid="mobileGrid"
                  :cell="mobileCell"
                  canvas-id="canvas-main"
                  :canvas="turn.mobilePreview"
                  :live-chart-ids="turn.change.calcIds"
                  :contents="{}"
                />
              </template>
              <template
                v-if="
                  fresh(turn) &&
                  !turn.ctx.nativeEdit &&
                  !addsNative(turn.plan) &&
                  !nativeInsertionPreview(turn)
                "
              >
                <div
                  v-for="id in turn.change.affectedIds.slice(0, 3)"
                  :key="id"
                  class="chart-preview"
                >
                  <AiChartPreview
                    v-if="turn.change.canvasViewInfo[id]"
                    :view="turn.change.canvasViewInfo[id]"
                    :mode="turn.change.refresh === 'calcData' ? 'live' : 'cached'"
                    :cached-data="store.canvasViewDataInfo[id]"
                  />
                </div>
              </template>
              <div
                v-if="
                  turn.ctx.action !== 'create' &&
                  !turn.route?.rearrange &&
                  !turn.route?.review &&
                  (turn.action === 'modify' || turn.action === 'add') &&
                  turn.plan?.charts[0]
                "
                class="preview-type"
              >
                <span>{{ t('editor.proposal_type') }}</span>
                <el-select
                  :model-value="turn.plan.charts[0].type"
                  :effect="dashboard ? 'light' : 'dark'"
                  :disabled="!fresh(turn) || applying || !!turn.error"
                  :aria-label="t('editor.proposal_type')"
                  @change="selectType(turn, $event)"
                >
                  <el-option
                    v-for="type in compatibleTypes(turn.plan.charts[0])"
                    :key="type"
                    :value="type"
                    :label="t(type)"
                  />
                </el-select>
              </div>
              <component
                :is="requiresPagePreview(turn) ? 'details' : 'div'"
                v-if="turn.interactionRows?.length || turn.queryBindings?.length"
                :class="{ 'proposal-details': requiresPagePreview(turn) }"
              >
                <summary v-if="requiresPagePreview(turn)">{{ bindingSummary(turn) }}</summary>
                <AiInteractionSummary
                  v-if="turn.interactionRows?.length"
                  :rows="turn.interactionRows"
                />
                <div
                  v-for="query in turn.interactionRows?.length ? [] : turn.queryBindings"
                  :key="query.id"
                  class="query-bindings"
                >
                  <strong>{{ t('editor.filter_bindings') }}</strong>
                  <p v-if="!query.conditions.length">{{ t('editor.empty_filter') }}</p>
                  <div v-for="(row, rowIndex) in query.conditions" :key="rowIndex">
                    <b>{{ row.name || row.fieldName }}</b>
                    <span v-if="row.fieldName && row.fieldName !== row.name">
                      · {{ row.fieldName }}</span
                    >
                    <p>
                      {{ t('editor.filter_targets') }} ·
                      {{
                        row.targets
                          .map(id => labelFor(turn, id))
                          .join(t('editor.list_separator')) || t('editor.unbound_filter')
                      }}
                    </p>
                  </div>
                </div>
              </component>
              <details v-if="turn.plan?.charts.some(c => c.basis)" class="proposal-details">
                <summary>{{ t('editor.match_details') }}</summary>
                <p v-for="c in turn.plan.charts" :key="c.key">{{ c.basis }}</p>
              </details>
              <details class="proposal-details">
                <summary>{{ t('editor.diff') }}</summary>
                <template v-if="turn.plan?.changes">
                  <p v-for="d in nativeDiff(turn)" :key="(d.id || 'canvas') + d.path">
                    <template v-if="d.path === '/addQuery'"
                      >{{ t('editor.add_query') }} · {{ displayValue(d.to) }}</template
                    >
                    <template v-else-if="d.path === '/addComponent'"
                      >{{ t('editor.new_chart') }} · {{ displayValue(d.to) }}</template
                    >
                    <template v-else-if="d.path === '/delete'">
                      {{ t('editor.remove_named', { name: displayValue(d.from) }) }}
                    </template>
                    <template v-else-if="turn.previewGrid && d.path === '/y'">
                      {{
                        t('editor.grid_row_change', {
                          name: labelFor(turn, d.id || ''),
                          from: d.from,
                          to: d.to
                        })
                      }}
                    </template>
                    <template v-else-if="d.path === '/placement' && d.to === 'top'">
                      {{ t('editor.place_top', { name: labelFor(turn, d.id || '') }) }}
                    </template>
                    <template
                      v-else-if="d.path === '/placement' && d.to && typeof d.to === 'object'"
                    >
                      {{ t('editor.grid_position', { name: labelFor(turn, d.id || ''), ...d.to }) }}
                    </template>
                    <template v-else
                      >{{ d.id ? labelFor(turn, d.id) : t('editor.page') }} ·
                      {{ d.path || t('editor.layer_order') }} · {{ displayValue(d.from) }} →
                      {{ displayValue(d.to) }}</template
                    >
                  </p>
                </template>
                <template v-else>
                  <p v-for="id in turn.change.affectedIds" :key="id">
                    {{ chartDiff(turn, id) }}
                  </p>
                </template>
                <p v-if="turn.change.skippedIds.length">
                  {{ t('editor.skip') }} ·
                  {{ turn.change.skippedIds.map(id => labelFor(turn, id)).join('、') }}
                </p>
              </details>
              <div class="proposal-actions">
                <template
                  v-if="
                    fresh(turn) &&
                    !turn.error &&
                    (turn.jumps ||
                      turn.outerParameters ||
                      turn.change.affectedIds.length ||
                      !isEqual(turn.change.resource, turn.version.resource) ||
                      !isEqual(turn.change.canvasStyleData, turn.version.canvasStyleData))
                  "
                >
                  <span>{{
                    t(
                      turn.jumps
                        ? turn.interactionRows?.length
                          ? 'editor.interaction_save_note'
                          : 'editor.jump_save_note'
                        : turn.outerParameters
                        ? 'editor.outer_param_save_note'
                        : !turn.tasks && hasNativeLinkages(turn.plan)
                        ? 'editor.linkage_save_note'
                        : 'editor.undo_note'
                    )
                  }}</span>
                  <button
                    v-if="canCopy(turn)"
                    type="button"
                    class="btn"
                    :disabled="applying || !pendingPreviewReady(turn)"
                    @click="apply(turn)"
                  >
                    {{ t('editor.apply_existing') }}
                  </button>
                  <button
                    type="button"
                    class="btn primary"
                    :disabled="
                      busy ||
                      applying ||
                      filterFieldsPending(turn) ||
                      (requiresPagePreview(turn) &&
                        !turn.route?.review &&
                        turn.batchRendered !== turn.change)
                    "
                    @click="apply(turn, !!canCopy(turn))"
                  >
                    {{
                      turn.ctx.action === 'illustrate'
                        ? t('art.apply')
                        : canCopy(turn)
                        ? t('editor.copy_draft')
                        : t(
                            'editor.' +
                              (turn.ctx.action === 'create'
                                ? 'apply_existing'
                                : turn.route?.taskPlan
                                ? 'apply_draft'
                                : turn.action === 'modify' && !turn.ctx.nativeEdit
                                ? 'modify_apply'
                                : !removedIds(turn.plan).length &&
                                  (turn.action === 'add' || addsNative(turn.plan))
                                ? 'add_apply'
                                : 'apply')
                          )
                    }}
                  </button>
                </template>
                <template v-else-if="!fresh(turn) && !turn.error"
                  ><p>{{ t('outdated') }}</p>
                  <button class="btn" :disabled="busy || applying" @click="retry(turn)">
                    {{ t('retry') }}
                  </button></template
                >
                <p v-else-if="!turn.error">{{ t('editor.no_change') }}</p>
              </div>
            </div>
          </template>
          <p v-if="tokens(turn)" class="usage">{{ tokens(turn) }}</p>
        </article>
      </div>
      <section
        v-if="arranging && (!latest?.draftReview || latest.applied || latest.error || showOptions)"
        class="task-body layout-style-pane"
        data-active
      >
        <div class="layout-heading">
          <h3>{{ t('editor.arrange_title') }}</h3>
          <AiThinkingIndicator v-if="generatingLayout" class="tag" :label="t('editor.loading')" />
          <span v-else class="tag">{{ layoutStatus }}</span>
        </div>
        <p>{{ t('editor.arrange_intro') }}</p>
        <div class="layout-selectors">
          <label class="field">
            <span>{{ t('layout') }}</span>
            <el-select
              :model-value="layout"
              @update:model-value="chooseLayout"
              :disabled="busy || applying"
              :effect="dashboard ? 'light' : 'dark'"
              :aria-label="t('layout')"
            >
              <el-option
                v-for="k in ['keep', 'overview', 'trend', 'comparison']"
                :key="k"
                :value="k"
                :label="k === 'keep' ? t('editor.arrange_keep') : t(k)"
              />
            </el-select>
          </label>
          <AiLayoutThemePicker
            v-if="canvasType === 'dashboard'"
            :disabled="busy || applying"
            v-model="pendingTheme"
          />
          <label v-else class="field">
            <span>{{ t('theme') }}</span>
            <el-select
              v-model="screenPalette"
              :effect="dashboard ? 'light' : 'dark'"
              :aria-label="t('theme')"
              :disabled="busy || applying"
            >
              <el-option value="keep" :label="t('editor.theme_keep')" />
              <el-option value="business" :label="t('business')" />
              <el-option value="teal" :label="t('teal')" />
            </el-select>
          </label>
        </div>
        <p v-if="layout !== 'keep'" class="preset-description" aria-live="polite">
          {{ t('editor.arrange_hint_' + layout) }}
        </p>
        <small>{{ t('editor.arrange_theme_hint') }}</small>
        <details class="proposal-details">
          <summary>
            {{ t('editor.arrange_scope', { count: arrangementContext.components.length }) }}
          </summary>
          <ul class="layout-members">
            <li v-for="item in arrangementContext.components" :key="item.id">
              <span>{{ item.title }}</span>
              <small>{{
                t(
                  layoutPreview
                    ? layoutPreview.moved.includes(item.id)
                      ? 'editor.arrange_moved'
                      : 'editor.arrange_kept'
                    : item.locked
                    ? 'editor.arrange_kept'
                    : 'editor.arrange_movable'
                )
              }}</small>
            </li>
          </ul>
        </details>
        <p v-if="!hasMovableItems" role="status">{{ t('editor.arrange_empty') }}</p>
        <template v-if="layoutPreview">
          <h3 ref="previewHeading" class="layout-preview-title">
            {{ t('editor.arrange_preview') }}
          </h3>
          <p v-if="layoutPreview.moved.length" role="status">
            {{ t('editor.arrange_changed', { count: layoutPreview.moved.length }) }}
          </p>
          <p v-else-if="layoutPreview.turn || !layoutPreview.theme" role="status">
            {{ layoutPreview.turn?.plan?.advice[0] || t('editor.arrange_preview_current') }}
          </p>
          <AiNativeInsertionPreview
            full-page
            :canvas="layoutPreview.canvas"
            :canvas-id="layoutPreview.canvasId"
            :canvas-type="canvasType"
            :grid="layoutPreview.grid"
            :cell="layoutPreview.cell"
          />
          <p v-if="layoutPreview.theme">
            {{ t('editor.arrange_theme_preview', { name: translate(layoutPreview.theme.name) }) }}
          </p>
          <small v-if="layoutPreview.moved.length || layoutPreview.theme">{{
            t('editor.arrange_note')
          }}</small>
          <small v-else role="status">{{ t('editor.arrange_unchanged') }}</small>
        </template>
        <p v-else-if="preparedPage && !busy" role="status">{{ t('outdated') }}</p>
        <p v-if="pageError" class="error" role="alert">{{ pageError }}</p>
        <div class="proposal-actions">
          <button type="button" class="btn" :disabled="busy || applying" @click="previewLayout">
            {{ t(preparedPage ? 'editor.arrange_again' : 'editor.layout_preview') }}
          </button>
          <button
            v-if="layoutPreview && (layoutPreview.moved.length || layoutPreview.theme)"
            type="button"
            class="btn primary"
            :disabled="busy || applying"
            @click="applyPagePreview"
          >
            {{ t(layoutPreview.theme ? 'editor.arrange_apply_style' : 'editor.arrange_apply') }}
          </button>
        </div>
      </section>
      <section v-else-if="currentTask === 'check'" class="task-body check-pane" data-active>
        <h3>{{ t('editor.page_check') }}</h3>
        <p v-if="!checkExampleOpen && checkTurn?.issues">
          {{
            t('review.version', {
              n: inspectionMembers.filter(({ item }) => item.component === 'UserView').length,
              scope: t('review.scope_' + (checkTurn?.plan?.checkFocus || 'all'))
            })
          }}
        </p>
        <AiGenerationTrace
          v-if="checkTurn && !checkExampleOpen"
          :progress="checkTurn.progress"
          :failed="!!checkTurn.error"
          :stopped="checkTurn.stopped"
          :sources="[]"
        />
        <AiPageCheckExample v-model:open="checkExampleOpen" :canvas-type="canvasType" />
        <template v-if="!checkExampleOpen">
          <div class="task-starters">
            <button
              v-for="topic in ['style', 'layout', 'font', 'unit', 'data']"
              :key="topic"
              type="button"
              @click="fillCheckPrompt(t('review.prompt_' + topic), topic === 'layout')"
            >
              {{ t('review.prompt_' + topic) }}
            </button>
          </div>
          <details
            v-if="checkTurn?.issues && checkTurn.plan?.advice.length"
            :key="checkTurn.proof?.executionId"
            class="check-summary"
            open
          >
            <summary>{{ checkTurn.automatic ? t('review.explanation') : checkTurn.input }}</summary>
            <p v-for="paragraph in checkTurn.plan.advice" :key="paragraph">{{ paragraph }}</p>
          </details>
          <p v-if="checkTurn && !checkTurn.automatic && !checkTurn.issues">{{ checkTurn.input }}</p>
          <p v-if="checkTurn?.error" class="error ai-check-error" role="alert">
            {{ checkTurn.error }}
          </p>
          <p v-if="checkTurn?.selectionError" class="error" role="alert">
            {{ checkTurn.selectionError }}
          </p>
          <AiPageCheckResults
            v-if="checkTurn?.issues"
            :issues="checkTurn.issues"
            :titles="inspectionTitles"
            :focus="checkTurn.plan?.checkFocus"
            :suggestions="checkTurn.plan?.readingSuggestions"
            :selected="fixIds"
            :previews="repairPreviews"
            :preview-pending="!previewsRendered"
            :canvas-type="canvasType"
            :stale="!fresh(checkTurn)"
            :busy="busy || applying"
            :can-publish="store.editMode === 'edit'"
            @toggle="toggleInspectionFix"
            @locate="locateChecked"
            @configure="id => locateChecked(id, true)"
            @apply="applyInspection"
            @publish="publishInspection"
            @recheck="generate(t('editor.run_check'), true)"
          >
            <template #preview="{ preview }">
              <AiNativeInsertionPreview
                v-if="preview.canvas"
                require-rendered
                :canvas="preview.canvas"
                @rendered="canvas => repairRendered(preview.id, canvas, true)"
                @unavailable="canvas => repairRendered(preview.id, canvas, false)"
                :canvas-id="preview.layerId || 'canvas-main'"
                :canvas-type="canvasType"
                :focus-id="preview.focusId"
                :full-page="!!preview.layerId"
                :existing-view-id="preview.layerId ? undefined : preview.id"
                :grid="preview.grid"
                :cell="preview.cell"
              />
            </template>
          </AiPageCheckResults>
          <button
            v-else-if="!busy"
            type="button"
            class="btn"
            :disabled="busy || applying"
            @click="checkTurn?.error ? retry(checkTurn) : generate(t('editor.run_check'), true)"
          >
            {{ t(checkTurn?.error ? 'retry' : 'editor.run_check') }}
          </button>
        </template>
      </section>
      <section
        v-else-if="
          currentTask !== 'home' && (showOptions || !latest || latest.action !== currentTask)
        "
        class="task-body"
        data-active
      >
        <h3>{{ t('editor.' + keyFor(action)) }}</h3>
        <template v-if="action === 'add'">
          <p>{{ t('editor.intro_add') }}</p>
        </template>
        <template v-else-if="action === 'modify'">
          <p role="status">{{ editPrompt }}</p>
          <p>{{ t('editor.intro_modify') }}</p>
        </template>
        <template v-else
          ><p>{{ t('editor.check_intro') }}</p>
          <button
            type="button"
            class="btn"
            :disabled="busy || applying"
            @click="generate(t('editor.run_check'))"
          >
            {{ t('editor.run_check') }}
          </button></template
        >
      </section>
      <div
        v-if="action === 'add' && catalogReady && !catalog.length && !latest?.plan?.dataPreparation"
        class="help-row"
      >
        <button class="btn" @click="prepareDataset()">{{ t('open_dataset') }}</button>
      </div>
      <p v-if="loadError" class="help-row error" role="status">{{ t('editor.retry_access') }}</p>
    </section>
    <AiThinkingIndicator
      v-if="afterFieldCheck"
      class="help-row"
      :label="t('chat.checkingFields')"
    />
    <p v-if="preparationError" class="help-row error" role="status">{{ preparationError }}</p>
    <DatasetPreparationDialog
      v-if="preparation"
      :task="preparation.task"
      @close="preparation = undefined"
      @saved="resumeDataset"
    />
    <AiChatComposer
      v-if="!checkExampleOpen"
      :popper-class="popperClass"
      ref="composer"
      v-model="input"
      :dataset-ids="datasetIds"
      @update:dataset-ids="selectDatasets"
      :can-send="canSend"
      :busy="busy"
      :applying="applying"
      :directory="directory"
      :chart-name="selectedTitle"
      :loading="!catalogReady"
      :failed="loadError"
      @refresh="refreshCatalog"
      @enter="sendOnEnter"
      @send="generate()"
      @clear-chart="clearChart"
      @stop="stop"
    >
      <template #assist>
        <div v-if="referenceActive && preparingReference" class="refine">
          <AiThinkingIndicator :label="t('planning.reading')" />
          <button type="button" @click="guidance.removeReference()">
            {{ t('planning.cancel') }}
          </button>
        </div>
        <div v-else-if="guidanceActive && input.trim()" class="refine">
          <template v-if="guidanceTask === 'expand'">
            <AiThinkingIndicator :label="t('planning.expanding')" />
            <button type="button" @click="guidance.stop()">{{ t('planning.cancel') }}</button>
          </template>
          <template v-else-if="revisionText">
            <span>{{ t('planning.editHint') }}</span>
            <button data-restore type="button" @click="guidance.undo()">
              {{ t('planning.restore') }}
            </button>
          </template>
          <template v-else>
            <span v-if="guidanceError === 'expand'" role="status">{{
              t('planning.expandFail')
            }}</span>
            <button
              v-if="input.length < 1960"
              data-expand
              type="button"
              :disabled="selecting || guidanceTask === 'reference'"
              @click="guidance.expand()"
            >
              {{ t('planning.assist') }}
            </button>
          </template>
        </div>
      </template>
      <AiArtControls
        :key="artContext"
        :guide="guidance"
        :blank="referenceActive"
        :active-reference="busy ? latest?.referenceChoice : undefined"
        :model="artStyle"
        :dark="!dashboard"
        :disabled="busy || applying"
      />
      <button
        v-if="explicitAction"
        class="task-choice"
        type="button"
        :aria-label="t('chat.exitTask')"
        :disabled="busy || applying"
        @click="clearTask"
      >
        {{ t('editor.' + keyFor(explicitAction)) }} <closeIcon aria-hidden="true" />
      </button>
      <el-dropdown
        v-else-if="!emptyRoot"
        trigger="click"
        placement="top-start"
        :disabled="busy || applying"
        :popper-class="popperClass"
        @command="selectTask"
      >
        <button
          type="button"
          class="more-actions"
          :aria-label="t('editor.actions_label')"
          :title="t('editor.actions_label')"
          :disabled="busy || applying"
        >
          <MoreIcon aria-hidden="true" />
        </button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item
              v-for="item in actions"
              :key="item.id"
              :command="item.id"
              :icon="item.icon"
              >{{ t('editor.' + item.label) }}</el-dropdown-item
            >
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </AiChatComposer>
  </aside>
</template>

<style scoped lang="less">
.authoring-panel {
  --surface: #fff;
  --text: #1f2329;
  --muted: #646a73;
  --soft: #f5f6f7;
  --line: #dee0e3;
  --accent: #3370ff;
  --active-bg: #eaf0ff;
  --notice-bg: #f5f8ff;
  --notice-line: #d6e1fa;
  --notice-text: #58657a;

  display: flex;
  flex: 0 0 auto;
  flex-direction: column;
  box-sizing: border-box;
  width: min(420px, max(340px, 40vw));
  max-width: 100%;
  height: 100%;
  min-width: 0;
  overflow: hidden;
  border-inline-start: 1px solid var(--line);
  background: var(--surface);
  color: var(--text);
  font-size: 14px;
  line-height: 24px;

  *,
  *::before,
  *::after {
    box-sizing: border-box;
  }
  h2,
  h3,
  p {
    margin: 0;
  }
  h2,
  h3 {
    font-weight: 600;
  }
  button,
  textarea {
    font: inherit;
    color: inherit;
  }
  button {
    background: var(--surface);
    border: 0;
    cursor: pointer;
  }
  button:disabled {
    cursor: not-allowed;
    opacity: 0.45;
  }
  button:focus-visible,
  summary:focus-visible {
    outline: 2px solid var(--accent);
    outline-offset: 2px;
  }
  .panel-heading,
  .proposal-actions,
  .proposal-heading,
  .preview-type {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
  }
  .panel-heading {
    flex-shrink: 0;
    padding: 0 11px 0 16px;
    gap: 6px;
    height: 56px;
    border-bottom: 1px solid var(--line);
  }
  .panel-heading h2 {
    flex: none;
    width: auto;
    white-space: nowrap;
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: 16px;
    font-weight: 500;
  }
  .new-chat {
    margin-inline-start: auto;
  }
  .close-button {
    width: 28px;
    height: 28px;
    display: grid;
    place-items: center;
    padding: 0;
    border-radius: 4px;
  }
  .close-button:hover {
    background: var(--soft);
  }
  .close-button :deep(path) {
    fill: currentColor;
  }
  .close-button :deep(svg) {
    width: 18px;
    height: 18px;
  }
  .panel-content {
    margin-bottom: 12px;
    flex: 1;
    min-height: 0;
    overflow: auto;
    overscroll-behavior: contain;
  }
  .task-starters {
    display: flex;
    flex-wrap: wrap;
    gap: 6px;
    padding: 16px 16px 0;
  }
  .check-pane .task-starters {
    padding: 10px 0;
  }
  .check-summary {
    margin: 0 0 10px;
    color: var(--muted);
  }
  .check-summary summary {
    cursor: pointer;
  }
  .task-starters button {
    padding: 4px 8px;
    border: 1px solid var(--line);
    border-radius: 4px;
    color: var(--muted);
    font-size: 11px;
  }
  .task-starters button:hover {
    color: var(--accent);
    border-color: var(--accent);
  }
  .task-body {
    padding: 12px 16px 16px;
    font-size: 12px;
  }
  .task-body h3 {
    margin: 0 0 12px;
    font-size: 13px;
  }
  .task-body p {
    color: var(--muted);
    margin: 8px 0 14px;
    line-height: 1.8;
  }
  .field {
    display: flex;
    flex-direction: column;
    gap: 6px;
    margin: 0 0 14px;
  }
  .layout-heading,
  .layout-members li {
    display: flex;
    justify-content: space-between;
    align-items: center;
    gap: 8px;
  }
  .layout-heading h3 {
    margin: 0;
  }
  .layout-selectors {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(125px, 1fr));
    gap: 10px;
  }
  .layout-selectors .field {
    min-width: 0;
    margin: 0;
  }
  .layout-style-pane small {
    color: var(--muted);
    font-size: 11px;
  }
  .layout-style-pane > small {
    display: block;
    margin-block: 8px;
  }
  .layout-members {
    margin: 8px 0;
    padding: 0;
    list-style: none;
  }
  .layout-members li {
    padding: 4px 0;
  }
  .layout-members small {
    flex-shrink: 0;
  }
  .layout-preview-title {
    margin-top: 16px !important;
  }
  .field > span {
    font-weight: 500;
  }
  .field small {
    color: var(--muted);
    font-size: 11px;
  }
  .conversation-log {
    padding: 16px 16px 0;
    font-size: 14px;
  }
  .conversation-log article {
    margin-bottom: 16px;
  }
  .chat-message {
    margin-bottom: 12px;
    line-height: 24px;
  }
  .proposal-heading div > span {
    display: block;
    color: var(--muted);
    font-size: 11px;
    margin-bottom: 5px;
  }
  .chat-message p,
  .proposal-details p,
  .proposal-scope,
  .proposal-heading h3 {
    overflow-wrap: anywhere;
    white-space: pre-wrap;
  }
  .filter-choices {
    display: flex;
    flex-wrap: wrap;
    gap: 5px;
  }
  .filter-choices p {
    width: 100%;
  }
  .filter-choices .btn {
    display: inline-flex;
    gap: 6px;
    align-items: baseline;
    flex-wrap: wrap;
    max-width: 100%;
    text-align: start;
    overflow-wrap: anywhere;
  }
  .filter-choices small,
  .query-bindings p {
    color: var(--muted);
  }
  .filter-choices button[aria-pressed='true'] {
    border-color: var(--accent);
    background: var(--active-bg);
    color: var(--accent);
    font-weight: 600;
  }
  .filter-choices button[aria-pressed='true']::before {
    content: '✓';
  }
  .query-bindings {
    margin-block: 10px;
    padding-inline-start: 10px;
    border-inline-start: 2px solid var(--line);
    overflow-wrap: anywhere;
  }
  .query-bindings > div {
    margin-block-start: 5px;
  }
  .query-bindings p {
    margin: 2px 0;
  }
  .chat-message p + p {
    margin-top: 6px;
  }
  .proposal-card {
    padding: 14px;
    border: 1px solid var(--line);
    border-radius: 4px;
    background: var(--surface);
  }
  .proposal-heading {
    align-items: flex-start;
  }
  .proposal-heading div {
    min-width: 0;
  }
  .proposal-heading h3 {
    font-size: 14px;
    line-height: 1.5;
  }
  .tag {
    flex: none;
    padding: 2px 6px;
    border-radius: 4px;
    font-size: 10px;
    color: var(--accent);
    background: var(--active-bg);
  }
  .proposal-scope {
    margin: 8px 0 12px;
    color: var(--muted);
    font-size: 11px;
    line-height: 1.7;
  }
  .chart-preview {
    height: 190px;
    margin-bottom: 12px;
    padding: 8px;
    border-radius: 4px;
    background: var(--soft);
    overflow: hidden;
  }
  .preview-type {
    margin: 10px 0 12px;
  }
  .preview-type > :last-child {
    width: 150px;
  }

  .proposal-details {
    border-top: 1px solid var(--line);
    line-height: 1.7;
  }
  .proposal-details summary {
    padding: 11px 0;
    color: var(--muted);
    cursor: pointer;
  }
  .proposal-details[open] summary,
  .proposal-details summary:hover {
    color: var(--accent);
  }
  .proposal-details p {
    margin: 0 0 12px;
    padding: 8px;
    border-radius: 4px;
    background: var(--soft);
  }
  .proposal-actions {
    padding-top: 14px;
    border-top: 1px solid var(--line);
  }
  .proposal-actions span {
    color: var(--muted);
    font-size: 11px;
  }
  .help-row {
    padding: 0 16px 12px;
  }
  .error {
    color: var(--ed-color-danger, #d54941);
    font-size: 12px;
  }
  .btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    min-height: 32px;
    padding: 0 12px;
    border: 1px solid var(--line);
    border-radius: 4px;
    background: var(--surface);
    font-size: 12px;
  }
  .btn:hover:enabled {
    background: var(--soft);
  }
  .btn.primary {
    background: #3370ff;
    border-color: #3370ff;
    color: #fff;
  }
  .btn.primary:hover:enabled {
    background: #2962df;
  }
  .chat-message.user {
    display: flex;
    justify-content: flex-end;
    margin: 0 0 20px 16px;
  }
  .chat-message.user > p {
    padding: 12px 16px;
    background: var(--soft);
    color: var(--text);
    border: 0;
    border-radius: 12px;
    min-width: 0;
  }
  .usage {
    margin-top: 12px;
    color: var(--muted);
    line-height: 22px;
  }

  .refine {
    display: flex;
    align-items: center;
    justify-content: flex-end;
    gap: 8px;
    padding: 4px 0;
    color: var(--muted);
    font-size: 12px;
    line-height: 20px;
    button {
      background: none;
      border: 0;
      padding: 0 4px;
      font: inherit;
      color: var(--accent);
      white-space: nowrap;
      cursor: pointer;
    }
  }

  .chat-greeting {
    display: flex;
    align-items: flex-start;
    flex-direction: column;
    gap: 8px;
    padding: 16px;
    p {
      margin-bottom: 4px;
      text-wrap: balance;
    }
    button {
      padding: 7px 11px;
      border: 1px solid var(--line);
      border-radius: 12px;
      line-height: 22px;
      text-align: start;

      &:hover,
      &:focus-visible {
        color: var(--accent);
        border-color: var(--accent);
        background: var(--notice-bg);
      }
    }
  }

  .more-actions,
  .task-choice {
    color: var(--text);
    background: transparent;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 4px;
    height: 28px;
    padding: 0 6px;
    border-radius: 6px;

    svg {
      width: 16px;
      height: 16px;
      fill: currentColor;
    }
    &:hover {
      background: var(--control-hover, var(--soft));
    }
  }
  .task-choice {
    color: var(--accent);
    background: var(--active-bg);
    font-size: 12px;
  }
}
@media (max-width: 700px) {
  .authoring-panel {
    .proposal-card {
      padding: 12px;
    }
  }
}

// The dataset picker and actions menu are teleported outside the editor panel.
.authoring-panel.dark,
:global(.ed-popper.authoring-dark-popper) {
  --surface: #1f1f1f;
  --text: #ebebeb;
  --muted: #a6a6a6;
  --soft: #282828;
  --line: #464646;
  --accent: #91b3ff;
  --active-bg: #263b5c;
  --notice-bg: #233151;
  --notice-line: #3c5380;
  --notice-text: #b5c5df;
  --composer-bg: var(--soft);
  --composer-border: #505050;
  --composer-shadow: rgb(0 0 0 / 20%);
  --chip-bg: rgb(255 255 255 / 12%);
  --control-hover: rgb(255 255 255 / 10%);
  --placeholder: var(--muted);
  --disabled-bg: #505050;
  --ed-text-color-primary: var(--text);
  --ed-text-color-regular: var(--text);
  --ed-text-color-secondary: var(--muted);
  --ed-text-color-placeholder: var(--muted);
  --ed-bg-color: var(--soft);
  --ed-bg-color-overlay: var(--soft);
  --ed-fill-color-blank: var(--soft);
  --ed-fill-color-light: var(--control-hover);
  --ed-border-color: var(--line);
  --ed-border-color-light: var(--line);
  --ed-border-color-lighter: var(--line);
  --ed-color-primary-light-9: var(--active-bg);
  --ed-color-warning-dark-2: #ffcc7a;
  --ed-color-warning-light-9: #493616;

  color-scheme: dark;
  scrollbar-color: #606060 #282828;
}

:global(.ed-popper.authoring-dark-popper .ed-dropdown-menu__item svg path) {
  fill: currentColor;
}
</style>
