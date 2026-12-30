export type AuthoringCanvasType = 'dashboard' | 'dataV'
export type AuthoringAction = 'create' | 'add' | 'modify' | 'layout' | 'check'
export type AuthoringTask =
  | 'create'
  | 'remove'
  | 'add'
  | 'edit'
  | 'filters'
  | 'appendFilters'
  | 'drill'
  | 'link'
  | 'style'
  | 'arrange'
  | 'check'
export type AuthoringTaskStep =
  | 'sources'
  | 'create'
  | 'compose'
  | 'filters'
  | 'interactions'
  | 'style'
  | 'arrange'
  | 'check'
export interface AuthoringTaskPlan {
  operations: AuthoringTask[]
  steps: { kind: AuthoringTaskStep; dependsOn: AuthoringTaskStep[] }[]
  maxExecutions: number
}
export interface AuthoringRoute {
  action: AuthoringAction | 'arrange' | 'illustrate'
  layer: string
  layerName?: string
  chartId?: string
  delivery: 'preview' | 'apply' | 'chooseFields'
  placementIntent?: 'specified' | 'balanced'
  rearrange?: boolean
  review?: boolean
  moveOnly?: string[]
  specialist?:
    | 'compose'
    | 'style'
    | 'data'
    | 'chart'
    | 'derive'
    | 'filters'
    | 'interactions'
    | 'mobile'
    | 'rebind'
  taskPlan?: AuthoringTaskPlan
  appendOnly?: boolean
}
export interface AuthoringRouteContext {
  activeLayer: string
  previousLayer?: string
  preferredAction?: AuthoringAction
  layers: {
    key: string
    name: string
    components: { id: string; selected?: boolean }[]
  }[]
}
export type AuthoringChartType =
  | 'brief'
  | 'indicator'
  | 'bar'
  | 'line'
  | 'pie'
  | 'table'
  | 'detail'
  | 'dual'
export type AuthoringControl = 'date-range' | 'single' | 'multiple' | 'text'

export interface AuthoringField {
  id: string
  name: string
  deType: number
  groupType: string
  dataeaseName?: string
  type?: string
  extField?: number
  deExtractType?: number
  precision?: number
  scale?: number
  dateFormat?: string
  description?: string
  semantic?: string
  agg?: boolean
  percentPoints?: boolean | null
}

export interface AuthoringDataset {
  id: string
  name: string
  fields: AuthoringField[]
}

export const authoringAxisNames = [
  'xAxis',
  'xAxisExt',
  'yAxis',
  'yAxisExt',
  'extStack',
  'extBubble',
  'extColor',
  'extLabel',
  'extTooltip',
  'flowMapStartName',
  'flowMapEndName',
  'drillFields'
] as const

type AuthoringSort = 'asc' | 'desc' | 'none'

export interface AuthoringDimension {
  fieldId: string
  sort?: AuthoringSort
  dateStyle?: string
}

export interface AuthoringMetric {
  fieldId: string
  sort?: AuthoringSort
  aggregation: string
  percentPoints?: boolean | null
  unit?: string
}

export interface AuthoringChart {
  limit?: number
  slot?: {
    row: number
    weight: number
    focus?: boolean
    anchor?: 'left' | 'center' | 'right'
    fixedRow?: boolean
    overlay?: { host: string; corner: 'topLeft' | 'topRight' | 'bottomLeft' | 'bottomRight' }
  }
  key: string
  title: string
  type: AuthoringChartType
  datasetId: string
  dimensions: AuthoringDimension[]
  metrics: AuthoringMetric[]
  filters?: {
    fieldId: string
    operator?: 'eq' | 'not_eq' | 'in' | 'not_in' | 'between' | 'period'
    latestCompleteYear?: string[]
    values: string[]
  }[]
  questions?: string[]
  basis?: string
}

export interface AuthoringQuery {
  row?: number
  key: string
  title: string
  datasetId: string
  fieldId: string
  control: AuthoringControl
  targets: string[]
  defaults: string[]
}

export interface DashboardRectangle {
  x: number
  y: number
  sizeX: number
  sizeY: number
}

export interface DashboardPlacement extends DashboardRectangle {
  id: string
}

export type NativeInsertionPlacement = 'auto' | 'top' | DashboardRectangle

export interface DashboardGrid {
  columns: number
  items: (DashboardPlacement & { movable: boolean; indicator: boolean })[]
}

export type NativeEditScope = 'canvasStyleData' | 'componentData' | 'canvasViewInfo' | 'dvInfo'
export type NativeValues = Record<string, unknown>
export interface NativeEditContext {
  width: number
  height: number
  canvas: NativeValues
  resource?: NativeValues
  items: {
    id: string
    kind: string
    chartType: string
    values: NativeValues
    view: NativeValues
    series?: Record<string, string>
    colorThreshold?: boolean
  }[]
}
export interface NativeContextRead {
  scope: NativeEditScope | 'container'
  id?: string
  section: string
}
// A data-only projection of the registered chart's axisConfig. Never send callbacks or UI labels.
export interface NativeAxisRule {
  type?: 'd' | 'q'
  required?: boolean
  duplicate?: boolean
  limit?: number
  limitAxis?: string
  limitWhen?: number
  sameTypeAs?: string
  deTypes?: number[]
  excludeCount?: boolean
  excludeIds?: string[]
  alternatives?: { type: 'q' | 'd'; deTypes?: number[] }[]
  summaries?: string[]
}
export interface NativeInsertionEntry {
  component: string
  innerType: string
  label: string
  axes?: string[]
  axisRules?: Record<string, NativeAxisRule>
}
export interface NativeSourceAxisField {
  fieldId: string
  aggregation?: string
  dateStyle?: string
}
export interface NativeInsertionBindings {
  datasetId: string
  /** Signed reference to the source chart on this revision, never a filter literal. */
  filterSource?: string
  /** Author-supplied fixed scale in the underlying measure's original unit. */
  range?: { min?: number; max: number }
  pointMode?: 'grouped' | 'detail'
  limit?: number
  axes?: Record<string, string[]>
  dimensions?: AuthoringDimension[]
  metrics?: AuthoringMetric[]
  filters?: AuthoringChart['filters']
}
export interface NativeInsertionValues {
  '/placement'?: NativeInsertionPlacement
  '/component': string
  '/innerType'?: string
  '/name'?: string
  '/text'?: string
  '/url'?: string
  '/images'?: { name: string; url: string }[]
  '/carousel'?: boolean
  '/interval'?: number
  '/bindings'?: NativeInsertionBindings
  '/material'?: { materialName: string; reference: string }
  '/artwork'?: Pick<PageEffects, 'block' | 'icon' | 'motion'> & {
    pattern?: PagePattern
    intensity?: number
    accent?: string
    caption?: string
  }
  '/resourceId'?: string
  '/resourceName'?: string
  '/sourceId'?: string
  '/sourceName'?: string
  '/sourceVersion'?: string
  '/adaptTheme'?: boolean
}
export type NativeEditChange =
  | {
      op: 'reviseChart'
      scope: 'canvasViewInfo'
      id: string
      values: { '/type': string; '/bindings': NativeInsertionBindings }
    }
  | { op: 'addComponent'; scope: 'componentData'; id?: never; values: NativeInsertionValues }
  | {
      op: 'addQuery'
      scope: 'componentData'
      id?: never
      values: {
        '/conditions': unknown[]
        '/includeNewCharts'?: true
        '/placement'?: NativeInsertionPlacement
        '/name'?: string
      }
    }
  | { op: 'delete'; scope: 'componentData'; id: string; values?: never }
  | {
      op: 'set'
      scope: NativeEditScope
      id?: string
      values: NativeValues
      bindingMap?: Record<string, string>
    }
  | {
      op: 'reorder'
      scope: 'componentData'
      id: string
      relativeTo: string
      place: 'before' | 'after'
    }

export interface AuthoringFilterField {
  datasetId: string
  fieldId: string
}

export interface AuthoringFilterChoice extends AuthoringFilterField {
  label: string
  targetIds: string[]
}

export interface AuthoringFilterCondition extends AuthoringFilterField {
  retainIndex?: number
  name: string
  displayType: string
  multiple?: boolean
  defaults?: string[]
  relativeRange?: string
  targets: Record<string, string>
}

export type AuthoringCheckFocus = 'all' | 'font' | 'unit' | 'data' | 'layout' | 'style'
export interface AuthoringLayoutRect {
  id: string
  x: number
  y: number
  w: number
  h: number
}
export interface AuthoringLayoutCandidate {
  id: string
  kind: 'closeGap' | 'balanceSize' | 'fillGrid' | 'modelGrid' | 'modelScreen'
  references: string[]
  placements: AuthoringLayoutRect[]
}
export type RenderMetric =
  | 'wrappedPercent'
  | 'artContrast'
  | 'artEdges'
  | 'artHues'
  | 'imageLoss'
  | 'headingPx'
  | 'reportLabel'
  | 'reportValue'
  | 'reportOverflow'
  | 'reportCollisions'
  | 'rankSkipped'
  | 'fitLabel'
  | 'fitValue'
  | 'detailView'
  | 'headingOverflow'
  | 'headingRatio'
  | 'titleContrast'
  | 'numberContrast'
  | 'empty'
  | 'titlePx'
  | 'titleOverflow'
  | 'numberPx'
  | 'numberWidth'
  | 'numberHeight'
  | 'numberOverflow'
  | 'labelPx'
  | 'plotWidth'
  | 'plotHeight'
  | 'tickCollisions'
  | 'pointOverlap'
  | 'labelCollisions'
  | 'visibleLabels'
  | 'brokenLabels'
  | 'legendWidth'
  | 'legendHeight'
  | 'clipped'
  | 'controlHeight'
  | 'controlOverflow'
  | 'controlOffset'

export interface AuthoringRenderBox {
  id: string
  x: number
  y: number
  width: number
  height: number
  metrics: Partial<Record<RenderMetric, number>>
}

export interface AuthoringRenderOption {
  after?: { width: number; height: number }[]
  action:
    | 'protectText'
    | 'fitArtwork'
    | 'balanceHeading'
    | 'restoreContrast'
    | 'fitPieLabels'
    | 'readableText'
    | 'fitTitle'
    | 'fitNumber'
    | 'emphasizeNumber'
    | 'rotateTicks'
    | 'dockLegend'
    | 'balanceRow'
    | 'splitSide'
    | 'fitControls'
  targets: string[]
}

export type DesignStyle = Record<string, string | string[] | number | boolean>
export type DesignRect = [number, number, number, number]
export type DesignFocus =
  | 'layout'
  | 'hierarchy'
  | 'color'
  | 'typography'
  | 'artwork'
  | 'readability'
  | 'balance'
export type DesignFeedback =
  | DesignFocus
  | 'bounds'
  | 'gap'
  | 'small'
  | 'overlap'
  | 'clipped'
  | 'contrast'
  | 'labels'
  | 'repeat'
  | 'invalid'
  | 'unmeasured'
  | 'fixed'
  | 'unsupported'
  | 'value'
  | 'target'
  | 'option'
  | 'syntax'
  | 'structure'
  | 'observation'
  | 'points'
  | 'isolate'
export type DesignAnchor = 'left' | 'center' | 'right'
export interface DesignReview {
  round: number
  width: number
  height: number
  items: {
    id: string
    rect: DesignRect
    fixed: boolean
    style: DesignStyle
    anchor?: DesignAnchor
  }[]
  canvas: DesignStyle
  beforeId?: string
  priorChoice?: 'before' | 'after'
  attempted?: Pick<DesignDecision, 'edits' | 'canvas'>
  differences?: { id: string; metric: RenderMetric; before: number; after: number }[]
  control?: string
  feedback?: DesignFeedback
  affected?: string[]
}
export interface DesignDecision {
  choice: 'current' | 'before' | 'after' | 'revise'
  revision?: { reason: DesignFeedback; componentId?: string; control?: string }
  satisfied: boolean
  focus: DesignFocus
  edits: { id: string; rect?: DesignRect; style: DesignStyle }[]
  canvas: DesignStyle
}

export interface AuthoringCheckLayout {
  render?: {
    boxes: AuthoringRenderBox[]
    options: AuthoringRenderOption[]
    previewId?: string
    designer?: DesignReview
  }
  modelFirst?: boolean
  layers: {
    unit: 'grid' | 'px'
    width: number
    height: number
    items: AuthoringLayoutRect[]
    viewportRows?: number
    writableIds?: string[]
  }[]
  candidates: AuthoringLayoutCandidate[]
}
export interface AuthoringLayoutSuggestion {
  candidateId: string
  references?: string[]
  placements?: AuthoringLayoutRect[]
  reason: string
  impact: string
}
export interface AuthoringReadingSuggestion {
  suggestedTitle?: string
  basis?: AuthoringCheckFinding['reason'] | 'visibleTitle' | 'layoutGeometry'
  componentId: string
  reason: string
  impact: string
  action: string
}

export interface AuthoringCheckFinding {
  componentId?: string
  kind: 'required' | 'recommended' | 'unchecked'
  reason:
    | 'bounds'
    | 'source'
    | 'fields'
    | 'binding'
    | 'emptyQuery'
    | 'small'
    | 'unit'
    | 'business'
    | 'title'
    | 'colors'
    | 'peerStyle'
    | 'peerStyleDifference'
    | 'peerAxisUnit'
    | 'peerAlignment'
    | 'query'
    | 'catalog'
  size?: number
  peer?: {
    references: string[]
    property: string
    before: string
    after: string
    fontSize?: boolean
  }
}

export interface AuthoringStylePeerGroup {
  members: string[]
  reason: string
}

export interface AuthoringDataPreparation {
  kind: 'calculation' | 'sql'
  datasetId?: string
  purpose: string
}

export interface AuthoringImageFinding {
  componentId: string
  issue: 'contrast' | 'background' | 'hierarchy' | 'palette'
}

export type PagePattern = 'landscape' | 'city' | 'flow' | 'geometry'
export type PageMark =
  | 'hero'
  | 'amount'
  | 'orders'
  | 'rate'
  | 'people'
  | 'target'
  | 'pulse'
  | 'stock'
  | 'time'
  | 'horizontal'
  | 'donut'
export interface DesignAsset {
  materialName: string
  reference: string
}
export interface PageEffects {
  block?: 'standard' | 'ribbon' | 'centered' | 'panorama'
  icon?: 'bars' | 'trend' | 'compass' | 'none'
  motion?: 'off' | 'glow' | 'scan'
  metrics?: 'standard' | 'soft' | 'clean'
  backdrop?: DesignAsset
  backdropOffer?: Illustration
}
export type ArtRegion = 'sky' | 'subject' | 'foreground'
export interface ArtDetails {
  source?: string
  creator?: string
  license?: string
  palette?: string[]
  regions?: ArtRegion[]
}
export interface ArtPreference extends Pick<PageEffects, 'block' | 'icon' | 'metrics'> {
  pattern?: PagePattern
  composition?: PageDesign['composition']
  intensity?: number
  scene?: string
  palette?: string[]
}
export interface ScreenValue {
  index: number
  change?: number
  detail?: number
  label?: string
  code?: string
  digits?: number
}

export interface ScreenPanel {
  kind: 'card' | 'feature' | 'ledger' | 'matrix' | 'mix' | 'plot'
  key: string
  plot?: string
  tag?: string
  note?: string
  weight: number
  values: ScreenValue[]
  artTitle?: string
  linkedLegend?: boolean
  rank?: { top: number; accent?: string }
}

export interface ScreenReport {
  badge?: string
  kicker?: string
  period?: string
  source?: string
  rows: ScreenPanel[][]
}

export interface PageDesign {
  report?: ScreenReport
  effects?: PageEffects
  version: 1
  pattern: PagePattern | 'plain'
  palettePattern?: PagePattern | 'plain'
  composition: 'feature' | 'compare' | 'balanced'
  intensity: number
  accent?: string
  caption?: string
  marks: Record<string, PageMark>
  asset?: DesignAsset
  cardImages?: Record<string, DesignAsset>
}

export interface Illustration {
  details?: Record<string, ArtDetails>
  choice?: number
  placement: 'background' | 'picture' | 'replace' | 'canvas'
  targetId?: string
  scene: string
  dark: boolean
  generated: boolean
  choices: DesignAsset[]
}
export const designCases = [
  'civic',
  'executive',
  'command',
  'regions',
  'showcase',
  'concise',
  'analytical'
] as const

export type DesignCase = (typeof designCases)[number]

export interface DesignProfile {
  theme?: 'light' | 'dark'
  density?: 'airy' | 'balanced' | 'dense'
  focus?: 'left' | 'center' | 'right' | 'top' | 'balanced'
  heading?: 'left' | 'center' | 'minimal'
  surface?: 'flat' | 'outlined' | 'soft' | 'glass'
  decoration?: 'none' | 'lines' | 'gradient' | 'illustration'
  bands?: number[]
  widths?: number[]
  palette?: string[]
}

export interface PageGoal {
  subject: string
  audience?: string
  chapters: string[]
  emphasis?: string
  designCase: DesignCase
  artwork?: string
}

export interface PageDirection {
  recommendedFields?: AuthoringFilterField[]
  title: string
  focus: string
  designCase: DesignCase
  fields: string[]
}

export interface PageGuidance {
  directions?: PageDirection[]
  expansion?: string
  style?: DesignProfile
}

export interface CreativeContext {
  recommendedFields?: AuthoringFilterField[]
  designCase?: DesignCase
  style?: DesignProfile
  topic?: string
  emphasis?: string
  supplement?: string
  excluded?: string[]
  previewId?: string
  goal?: PageGoal
  automatic?: boolean
}

export interface AuthoringAnalysis {
  coverage?: {
    dataset: string
    status: 'verified' | 'partial' | 'notProbed' | 'budget' | 'empty' | 'unavailable'
    charted: boolean
    scopes: number
    verified: number
  }[]
  goal?: PageGoal
  reused?: boolean
  elapsedMillis: number
  queries: number
  skipped: number
  sources: {
    dataset: string
    filters: { name: string; operator: string; values: string[] }[]
    rows: string | null
    fields: { name: string; missing: string | null; distinctValues: string | null }[]
    metrics: { name: string; aggregation: string; value: string; unit: string }[]
    leaders: {
      dimension: string
      member: string
      metric: string
      value: string
      unit: string
      share: string | null
      tied: boolean
    }[]
    timeField: string | null
    earliest: string | null
    latest: string | null
    change: {
      metric: string
      unit: string
      from: string
      to: string
      before: string
      after: string
      difference: string
      percent: string | null
      contributions: {
        dimension: string
        member: string
        before: string | null
        after: string | null
        difference: string
        share: string | null
      }[]
    } | null
    limitations: string[]
  }[]
}

export interface AuthoringPlan {
  guidance?: PageGuidance
  illustration?: Illustration
  design?: PageDesign
  imageFindings?: AuthoringImageFinding[]
  visualRepairs?: string[]
  visualDecision?: DesignDecision
  dataPreparation?: AuthoringDataPreparation
  stylePeerGroups?: AuthoringStylePeerGroup[]
  verifiedLayoutComponentIds?: string[]
  verifiedGridCandidateIds?: string[]
  layoutSuggestions?: AuthoringLayoutSuggestion[]
  readingSuggestions?: AuthoringReadingSuggestion[]
  checkFocus?: AuthoringCheckFocus
  route?: AuthoringRoute
  deletionMovableIds?: string[]
  filterChoices?: AuthoringFilterChoice[]
  changes?: NativeEditChange[]
  contextReads?: NativeContextRead[]
  placements?: DashboardPlacement[]
  name: string
  layout: string
  theme: string
  charts: AuthoringChart[]
  queries: AuthoringQuery[]
  questions: string[]
  advice: string[]
  fontSize?: number
}

export interface AuthoringProof {
  /** Client transport budget for the separate capability check. Never sent as authorization. */
  reviewTimeoutMs?: number
  sessionId: string
  executionId: string
  contextVersion: string
  draftVersion: string
}
