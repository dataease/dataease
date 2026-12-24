<script setup lang="ts">
import { computed, ref, shallowRef, watch } from 'vue'
import MoreIcon from '@/assets/svg/icon_more_outlined.svg'
import AddIcon from '@/assets/svg/icon_add_outlined.svg'
import DoneIcon from '@/assets/svg/icon_done_outlined.svg'
import { useI18n } from '@/hooks/web/useI18n'
import AiThinkingIndicator from '@/views/common/ai-visualization/AiThinkingIndicator.vue'
import {
  authoringAxisNames,
  type AuthoringCanvasType,
  type AuthoringDataset,
  type AuthoringPlan
} from '@/api/visualization/authoringTypes'
import chartViewManager from '@/views/chart/components/js/panel'
import { CHART_TYPE_CONFIGS } from '@/views/chart/components/editor/util/chart'
import {
  compareDayList,
  compareMonthList,
  compareYearList
} from '@/views/chart/components/editor/drag-item/components/compare'
import { canvasItems, type NativeCanvasSnapshot } from './nativeCanvas'
import { editableAuthoringAxes } from './authoringChartAxes'
import { authoringUnit, filterDescription, periodLabel } from './authoringChartOptions'
import type { SingleChartChoice } from './singleChartChoice'
import AiChartMatchEditor from './AiChartMatchEditor.vue'
import AiNativeInsertionPreview from './AiNativeInsertionPreview.vue'
import { chartPreviewCell, chartPreviewGrid as grid, frameNativeChart } from './nativeChartPreview'

const props = defineProps<{
  view: ChartObj
  mode?: 'add' | 'modify'
  originalView?: ChartObj
  differences?: { id?: string; path: string; from: unknown; to: unknown }[]
  queryLive?: boolean
  canvas: NativeCanvasSnapshot
  canvasId?: string
  canvasType: AuthoringCanvasType
  plan: AuthoringPlan
  choice?: SingleChartChoice
  types: { value: string; label: string }[]
  scope: string
  datasets: AuthoringDataset[]
  datasetSelection?: string
  existingSourceTitle?: string
  basis?: string
  fresh: boolean
  disabled?: boolean
  adjusting?: boolean
  applying?: boolean
  applied?: boolean
  canReset?: boolean
  canAutoReset?: boolean
}>()
const emit = defineEmits<{
  'type-change': [type: string]
  'adjust-match': [choice: SingleChartChoice]
  'reset-match': []
  'auto-match': []
  retry: []
  apply: []
}>()
const { t } = useI18n('ai_authoring')
const { t: tr } = useI18n()
const compact = computed(() => props.canvasType === 'dashboard')
const detailsOpen = ref(false)
const rendered = shallowRef<NativeCanvasSnapshot>()
const editing = ref<string>()
const modifying = computed(() => props.mode === 'modify')
const heading = computed(() =>
  t(modifying.value ? 'editor.change_preview' : 'editor.chart_preview')
)
const autoDataset = 'auto'
const locked = computed(() =>
  Boolean(props.applied || !props.fresh || props.disabled || props.applying)
)
const dataset = computed(() => props.datasets.find(d => d.id === String(props.view.tableId)))
const sourceBasis = computed(() => {
  if (!dataset.value) return t('dataset_required')
  if (modifying.value) return t('editor.match_bound_source')
  if (props.datasetSelection === dataset.value.id) return t('editor.match_selected_source')
  if (props.existingSourceTitle)
    return t('editor.match_canvas_source', { name: props.existingSourceTitle })
  return t('editor.match_catalog_source')
})
function chartTypeLabel(value: string) {
  return (
    props.types.find(option => option.value === value)?.label ||
    CHART_TYPE_CONFIGS.flatMap(group => group.details).find(type => type.value === value)?.title ||
    value
  )
}
const typeLabel = computed(() => chartTypeLabel(props.view.type))
const typeOptions = computed(() =>
  props.types.some(option => option.value === props.view.type)
    ? props.types
    : [{ value: props.view.type, label: typeLabel.value }, ...props.types]
)
const component = computed(() =>
  canvasItems(props.canvas.componentData, props.canvasId || 'canvas-main')?.find(
    item => String(item.id) === String(props.view.id)
  )
)
const title = computed(() => props.view.title || component.value?.name)
// Allow more vertical space for the native legend and labels in the narrow chat card.
const cell = computed(() => (compact.value ? { width: 310, height: 222 } : chartPreviewCell))
const preview = computed(() => {
  const item = component.value
  return item && frameNativeChart(props.canvas, item, props.view, cell.value)
})
// Committing a chart advances the native selection and revision before the receipt is marked
// applied. Keep the confirmed frame mounted during that interval, without enabling any controls.
const showPreview = computed(
  () => props.fresh || (props.applying && !!rendered.value && rendered.value === preview.value)
)
// The native renderer already draws a visible title, including its actual alignment and style.
const nativeHeading = computed(
  () =>
    compact.value &&
    showPreview.value &&
    !props.adjusting &&
    !detailsOpen.value &&
    !!props.view.customStyle?.text?.show
)
const measureAxes = new Set(['yAxis', 'yAxisExt', 'extLabel', 'extTooltip'])
const groupingAxes = new Set([
  'xAxis',
  'xAxisExt',
  'extStack',
  'flowMapStartName',
  'flowMapEndName'
])
const authoringDateStyles = new Set([
  'y',
  'y_Q',
  'y_M',
  'y_M_d',
  'y_M_d_h',
  'y_M_d_h_m',
  'y_M_d_h_m_s'
])
function boundAxes(view: ChartObj) {
  const definition = chartViewManager.getChartView(view.render, view.type)
  const allowed = definition ? editableAuthoringAxes(view) : authoringAxisNames
  return allowed.flatMap(axis => {
    const splitDimension = axis === 'extBubble' && definition?.axis.includes('xAxisExtRight')
    const colorMeasure = axis === 'extColor' && ['quadrant', 't-heatmap'].includes(view.type)
    const measure =
      measureAxes.has(axis) || (axis === 'extBubble' && !splitDimension) || colorMeasure
    const grouping =
      groupingAxes.has(axis) || splitDimension || (axis === 'extColor' && !colorMeasure)
    const detail = ['table-info', 'multi-scatter'].includes(view.type)
    const fields = (view[axis] || []).map(field => {
      const metadata = dataset.value?.fields.find(f => f.id === String(field.id))
      const name = field.chartShowName || metadata?.name || field.name
      // Native fields carry default dateStyle and summary even on axes where the query ignores them.
      const date = field.deType === 1
      const rangeDate =
        definition?.supportsDateAggregate &&
        date &&
        field.groupType === 'd' &&
        (axis === 'yAxis' || axis === 'yAxisExt')
      const summary = rangeDate
        ? view.aggregate
          ? axis === 'yAxis'
            ? 'min'
            : 'max'
          : ''
        : !detail && measure && definition?.showSummary !== false && field.summary !== 'none'
        ? field.summary
        : ''
      const granularity =
        !detail && date && (grouping || (rangeDate && !view.aggregate)) && field.dateStyle
      const identifiers = [name, field.name, metadata?.name].map(value => value?.trim())
      const description = [metadata?.semantic, metadata?.description]
        .map(value => value?.trim())
        .find(value => value && !identifiers.includes(value))
      return {
        field,
        name,
        summary,
        description,
        grain:
          granularity &&
          (authoringDateStyles.has(granularity) ? t(granularity) : tr('chart.' + granularity))
      }
    })
    if (!fields.length) return []
    const name =
      definition?.axisConfig[axis === 'drillFields' ? 'drill' : axis]?.name ||
      t(fields.every(({ field }) => field.groupType === 'd') ? 'dimension' : 'metric')
    return [{ axis, name, fields }]
  })
}
const axes = computed(() => boundAxes(props.view))
const names = (values: string[]) =>
  [...new Set(values.filter(Boolean))].join(t('editor.list_separator'))
const summaries = computed(() =>
  names(
    axes.value.flatMap(a =>
      a.fields.flatMap(({ summary, name }) =>
        summary ? [name + ' · ' + tr('chart.' + summary)] : []
      )
    )
  )
)
const units = computed(() =>
  names(
    axes.value.flatMap(a =>
      a.fields.flatMap(({ field, name }) => {
        const value = authoringUnit(field.formatterCfg)
        return value ? [name + ' · ' + value] : []
      })
    )
  )
)
interface FilterBranch {
  logic?: string
  items?: {
    fieldId?: string
    term?: string
    value?: unknown
    enumValue?: unknown[]
    dynamicTimeSetting?: { relativeToCurrent?: string }
    subTree?: FilterBranch
  }[]
}
function boundFilters(tree: FilterBranch | undefined): string {
  const conditions = (tree?.items || []).flatMap(item => {
    if (item.subTree) {
      const child = boundFilters(item.subTree)
      return child ? ['(' + child + ')'] : []
    }
    const field = dataset.value?.fields.find(field => field.id === String(item.fieldId))
    if (!field) return []
    const operator = item.enumValue
      ? tr('chart.filter_include')
      : item.term
      ? tr('chart.filter_' + item.term)
      : ''
    const value =
      periodLabel(item.dynamicTimeSetting?.relativeToCurrent) ||
      item.enumValue ||
      item.dynamicTimeSetting ||
      item.value
    return [
      [field.name, operator, value !== undefined && diffValue('', value)]
        .filter(Boolean)
        .join(' · ')
    ]
  })
  return conditions.join(' ' + tr(tree?.logic === 'or' ? 'chart.or' : 'chart.and') + ' ')
}
const appliedFilters = computed(() => {
  if (modifying.value) return boundFilters(props.view.customFilter)

  const change = props.plan.changes?.find(c => c.op === 'addComponent')
  const filters =
    (change?.op === 'addComponent' && change.values['/bindings']?.filters) ||
    props.plan.charts[0]?.filters ||
    []
  return filters
    .flatMap(filter => {
      const field = dataset.value?.fields.find(f => f.id === filter.fieldId)
      return field ? [field.name + ' · ' + filterDescription(filter)] : []
    })
    .join(t('editor.list_separator'))
})
const comparisonTypes = new Set(
  [...compareDayList, ...compareMonthList, ...compareYearList].map(c => c.value)
)
const comparisonAxes = new Set(['yAxis', 'yAxisExt', 'extColor', 'extLabel', 'extTooltip'])
function periodComparisons(view: ChartObj, bound: ReturnType<typeof boundAxes>) {
  const labels = bound
    .filter(axis => comparisonAxes.has(axis.axis))
    .flatMap(axis =>
      axis.fields.flatMap(({ field, name }) => {
        const calc = field.compareCalc
        if (!calc || !comparisonTypes.has(calc.type)) return []
        const date = dataset.value?.fields.find(f => f.id === String(calc.field))?.name
        const result = ['pre', 'sub', 'percent'].includes(calc.resultData)
          ? tr('chart.data_' + calc.resultData)
          : ''
        return [[name, tr('chart.' + calc.type), date, result].filter(Boolean).join(' · ')]
      })
    )
  if (labels.length) return names(labels)
  return view.isPlugin || view.plugin?.isPlugin ? '' : tr('chart.close')
}
const config = computed(() => {
  const legend = props.view.customStyle?.legend?.show
  return [
    [tr('chart.title'), title.value],
    [t('editor.proposal_type'), typeLabel.value],
    [t('dataset'), dataset.value?.name],
    ...axes.value.map(a => [a.name, names(a.fields.map(({ name }) => name))]),
    [t('aggregate'), summaries.value],
    [t('unit'), units.value],
    [tr('chart.yoy_label'), periodComparisons(props.view, axes.value)],
    [t('filter'), appliedFilters.value],
    [
      tr('chart.legend'),
      typeof legend === 'boolean' ? tr(legend ? 'chart.show' : 'chart.hide') : ''
    ]
  ].filter(([, value]) => Boolean(value))
})
const diffLabels: Record<string, string> = {
  title: 'title',
  name: 'title',
  xAxis: 'x_axis',
  yAxis: 'y_axis',
  label: 'label',
  legend: 'legend',
  tooltip: 'tooltip',
  sortPriority: 'sort_priority',
  drillFields: 'drill',
  axisLabelFormatter: 'axis_label',
  show: 'show',
  color: 'color',
  fontSize: 'font_size',
  position: 'position',
  summary: 'summary',
  sort: 'sort',
  suffix: 'value_formatter_suffix',
  unit: 'value_formatter_unit',
  decimalCount: 'value_formatter_decimal_count',
  unitLanguage: 'value_formatter_unit_language',
  type: 'value_formatter_type'
}
function diffLabel(path: string) {
  if (path === '/type') return tr('chart.chart_type')
  if (path === '/tableId') return t('dataset')
  if (path === '/customFilter') return t('filter')
  const parts = path.split('/').filter(Boolean)
  const axis = axes.value.find(axis => axis.axis === parts[0])
  if (parts.length === 1 && axis) return axis.name
  return (
    parts
      .filter(part => !['customAttr', 'customStyle', 'style', 'formatterCfg'].includes(part))
      .map(part => (diffLabels[part] ? tr('chart.' + diffLabels[part]) : part))
      .join(' · ') || t('editor.layer_order')
  )
}
function diffValue(path: string, value: unknown): string {
  if (value == null || value === '') return '—'
  if (path === '/type' && typeof value === 'string') return chartTypeLabel(value)
  if (typeof value === 'boolean') return tr(value ? 'chart.open' : 'chart.close')
  if (Array.isArray(value))
    return value.map(item => diffValue('', item)).join(t('editor.list_separator')) || '—'
  if (typeof value !== 'object') return String(value)
  return (
    Object.entries(value)
      .map(([key, item]) => diffLabel('/' + key) + ' = ' + diffValue('', item))
      .join(' · ') || '—'
  )
}
const diffRows = computed(() => {
  if (!modifying.value) return []
  const id = String(props.view.id)
  const direct = (props.differences || [])
    .filter(d => !d.id || d.id === id)
    .map(d => ({
      path: d.path,
      label: diffLabel(d.path),
      from: diffValue(d.path, d.from),
      to: diffValue(d.path, d.to)
    }))
  const rows = new Map(direct.map(row => [row.path, row]))
  function compare(path: string, label: string, from: string, to: string) {
    if (from !== to) rows.set(path, { path, label, from, to })
  }
  // Type conversion can also change native bindings and options without separate signed set operations.
  const source = props.originalView
  if (!source) return [...rows.values()]
  const oldAxes = boundAxes(source)
  const describe = (axis: ReturnType<typeof boundAxes>[number] | undefined) =>
    axis?.fields
      .map(({ field, name, summary, grain }) =>
        [
          name,
          summary && tr('chart.' + summary),
          grain,
          authoringUnit(field.formatterCfg),
          field.sort && field.sort !== 'none' && tr('chart.' + field.sort),
          field.sort === 'custom_sort' && (field.customSort || []).join(' / ')
        ]
          .filter(Boolean)
          .join(' · ')
      )
      .join(t('editor.list_separator')) || '—'
  for (const key of authoringAxisNames) {
    const path = '/' + key
    const before = oldAxes.find(a => a.axis === key)
    const after = axes.value.find(a => a.axis === key)
    compare(path, after?.name || before?.name || diffLabel(path), describe(before), describe(after))
  }
  const target = props.view
  compare('/type', tr('chart.chart_type'), chartTypeLabel(source.type), typeLabel.value)
  compare('/title', tr('chart.title'), source.title || '—', target.title || '—')
  compare(
    '/customFilter',
    t('filter'),
    boundFilters(source.customFilter) || '—',
    boundFilters(target.customFilter) || '—'
  )
  const priorities = (v: ChartObj) =>
    names((v.sortPriority || []).map(field => field.chartShowName || field.name)) || '—'
  compare('/sortPriority', tr('chart.sort_priority'), priorities(source), priorities(target))
  compare(
    '/customStyle/legend/show',
    tr('chart.legend'),
    diffValue('', source.customStyle?.legend?.show),
    diffValue('', target.customStyle?.legend?.show)
  )
  if (!direct.some(d => d.path.includes('/compareCalc')))
    compare(
      '/compareCalc',
      tr('chart.yoy_label'),
      periodComparisons(source, oldAxes),
      periodComparisons(target, axes.value)
    )
  return [...rows.values()]
})
function confirmMatch(choice: SingleChartChoice) {
  if (!locked.value && (!modifying.value || choice.datasetId === dataset.value?.id))
    emit('adjust-match', choice)
}
function selectDataset(id: string) {
  if (modifying.value || locked.value || !props.choice) return
  if (id === autoDataset) {
    if (props.canAutoReset) emit('auto-match')
  } else if (props.datasets.some(d => d.id === id)) {
    editing.value = id
  }
}
watch([() => props.plan, () => props.fresh], () => {
  editing.value = undefined
})
</script>

<template>
  <section
    class="single-chart-proposal"
    :class="{ compact }"
    :data-mode="modifying ? 'modify' : 'add'"
    :aria-label="title || heading"
  >
    <header
      :class="{
        'native-heading': nativeHeading,
        leading: view.customStyle?.text?.hPosition === 'right'
      }"
    >
      <div v-if="!nativeHeading">
        <span v-if="!compact" class="eyebrow">{{ heading }}</span>
        <h3>{{ title }}</h3>
      </div>
      <AiThinkingIndicator v-if="adjusting" class="tag" :label="t('editor.loading')" />
      <button
        v-else-if="compact"
        :aria-label="t('chat.details')"
        :title="t('chat.details')"
        :aria-expanded="detailsOpen"
        class="chart-details"
        type="button"
        @click="detailsOpen = !detailsOpen"
      >
        <MoreIcon aria-hidden="true" />
      </button>
      <span v-else-if="fresh" class="tag">{{ t('editor.pending') }}</span>
    </header>
    <p v-if="!compact || detailsOpen" class="scope">
      {{
        (modifying
          ? [t('editor.modify_scope', { name: originalView?.title || scope }), dataset?.name]
          : [t('editor.proposal_scope_add'), scope, dataset?.name]
        )
          .filter(Boolean)
          .join(' · ')
      }}
    </p>
    <div v-if="!showPreview" class="stale" role="status">
      {{ t('outdated') }}
      <button type="button" class="link" :disabled="applying" @click="emit('retry')">
        {{ t('retry') }}
      </button>
    </div>
    <div class="candidate-chart">
      <AiNativeInsertionPreview
        v-if="showPreview && preview"
        :key="view.id + '-' + view.type"
        :canvas="preview"
        :require-rendered="compact"
        :wait-for-chart-data="compact"
        @rendered="page => (rendered = page)"
        @unavailable="() => (rendered = undefined)"
        canvas-id="canvas-main"
        :canvas-type="canvasType"
        :cell="canvasType === 'dashboard' ? cell : undefined"
        :grid="canvasType === 'dashboard' ? grid : undefined"
        :existing-view-id="modifying ? String(view.id) : undefined"
        :live-ids="!modifying || queryLive ? [String(view.id)] : []"
      >
        <template #loading>
          <div class="chart-loading">
            <AiThinkingIndicator :label="t('editor.loading_preview')" />
          </div>
        </template>
      </AiNativeInsertionPreview>
      <span v-else>{{ fresh ? t('empty_chart') : t('outdated') }}</span>
    </div>
    <div v-show="!compact || detailsOpen" class="chart-options">
      <label class="type-row">
        <span>{{ t('editor.proposal_type') }}</span>
        <el-select
          :model-value="view.type"
          :aria-label="t('editor.suggested_chart_type')"
          :effect="canvasType === 'dataV' ? 'dark' : 'light'"
          :disabled="locked || !!editing || typeOptions.length < 2 || (!modifying && !choice)"
          @change="emit('type-change', $event)"
        >
          <el-option
            v-for="option in typeOptions"
            :key="option.value"
            :value="option.value"
            :label="option.label"
          />
        </el-select>
      </label>
      <details class="details">
        <summary>{{ t('editor.match_details') }}</summary>
        <AiChartMatchEditor
          v-if="editing && choice"
          :choice="choice"
          :initial-dataset-id="editing"
          :fixed-dataset="modifying"
          :datasets="modifying ? (dataset ? [dataset] : []) : datasets"
          :plan="plan"
          :dark="canvasType === 'dataV'"
          :disabled="locked"
          @cancel="editing = undefined"
          @confirm="confirmMatch"
        />
        <template v-else>
          <label v-if="!modifying" class="dataset-choice">
            <span>{{ t('dataset') }}</span>
            <el-select
              :model-value="datasetSelection || autoDataset"
              :aria-label="t('dataset')"
              :effect="canvasType === 'dataV' ? 'dark' : 'light'"
              filterable
              :disabled="locked || !choice"
              @change="selectDataset"
            >
              <el-option
                :value="autoDataset"
                :label="t('editor.auto_match')"
                :disabled="!!datasetSelection && !canAutoReset"
              />
              <el-option v-for="d in datasets" :key="d.id" :value="d.id" :label="d.name" />
            </el-select>
            <small>{{ t('editor.match_hint') }}</small>
          </label>
          <div class="evidence">
            <div class="evidence-heading">
              <span>{{ t('data_source') }}</span>
              <button
                v-if="choice && (!modifying || choice.datasetId === dataset?.id)"
                type="button"
                class="link"
                :disabled="locked"
                @click="editing = choice.datasetId"
              >
                {{ t('editor.adjust_match') }}
              </button>
            </div>
            <strong v-if="dataset">{{ t('dataset') }} · {{ dataset.name }}</strong>
            <p v-if="basis">{{ basis }}</p>
            <p>{{ sourceBasis }}</p>
            <details v-if="axes.length || appliedFilters">
              <summary>{{ t('editor.match_evidence') }}</summary>
              <dl v-for="a in axes" :key="a.axis">
                <dt>{{ a.name }}</dt>
                <dd v-for="({ name, summary, grain, description }, i) in a.fields" :key="i">
                  {{ name }}<template v-if="summary"> · {{ tr('chart.' + summary) }}</template>
                  <template v-if="grain"> · {{ grain }}</template>
                  <small v-if="description">{{ description }}</small>
                </dd>
              </dl>
              <dl v-if="units">
                <dt>{{ t('unit') }}</dt>
                <dd>{{ units }}</dd>
              </dl>
              <dl v-if="appliedFilters">
                <dt>{{ t('filter') }}</dt>
                <dd>{{ appliedFilters }}</dd>
              </dl>
            </details>
            <button
              v-if="canReset"
              type="button"
              class="link reset"
              :disabled="locked"
              @click="emit('reset-match')"
            >
              {{ t('editor.reset_chart_match') }}
            </button>
          </div>
        </template>
      </details>
      <details v-if="modifying && diffRows.length" class="details">
        <summary>{{ t('editor.chart_diff_count', { count: diffRows.length }) }}</summary>
        <table>
          <thead>
            <tr>
              <th>{{ t('editor.config_key') }}</th>
              <th>{{ t('editor.before') }}</th>
              <th>{{ t('editor.after') }}</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(row, index) in diffRows" :key="index">
              <td :title="row.path">{{ row.label }}</td>
              <td>{{ row.from }}</td>
              <td>{{ row.to }}</td>
            </tr>
          </tbody>
        </table>
      </details>
      <p v-else-if="modifying" class="scope">{{ t('editor.chart_unchanged') }}</p>
      <details v-else class="details">
        <summary>{{ t('editor.chart_config_count', { count: config.length }) }}</summary>
        <table>
          <thead>
            <tr>
              <th>{{ t('editor.config_key') }}</th>
              <th>{{ t('editor.proposed_value') }}</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="([name, value], index) in config" :key="index">
              <td>{{ name }}</td>
              <td>{{ value }}</td>
            </tr>
          </tbody>
        </table>
      </details>
    </div>
    <footer>
      <span v-if="!compact">{{
        t(modifying ? 'editor.modify_undo_note' : 'editor.undo_note')
      }}</span>
      <el-button
        type="primary"
        :loading="applying"
        :disabled="
          locked ||
          !!editing ||
          (modifying && !diffRows.length) ||
          (compact && (!rendered || rendered !== preview))
        "
        @click="emit('apply')"
        :class="{ applied }"
      >
        <DoneIcon v-if="applied" aria-hidden="true" />
        <AddIcon v-else-if="compact && !modifying" aria-hidden="true" />
        {{
          applied
            ? t(modifying ? 'chat.modified' : 'chat.added')
            : t(modifying ? 'editor.modify_apply' : 'editor.add_apply')
        }}
      </el-button>
    </footer>
    <p v-if="!compact" class="draft-note">{{ t('editor.chart_preview_draft') }}</p>
  </section>
</template>

<style scoped>
.single-chart-proposal {
  min-width: 0;
  padding: 14px;
  font-size: 12px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: 4px;
  overflow-wrap: anywhere;
}

header,
.type-row,
.evidence-heading,
footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

header {
  align-items: flex-start;
}

.eyebrow,
.scope,
footer span,
.draft-note {
  font-size: 11px;
  color: var(--muted);
}

h3 {
  margin: 6px 0 0;
  font-size: 14px;
  line-height: 1.5;
}

.tag {
  padding: 2px 7px;
  font-size: 10px;
  color: var(--accent);
  background: var(--active-bg);
  border-radius: 3px;
  flex: none;
}

.scope {
  margin: 8px 0 12px;
  line-height: 1.7;
}

.candidate-chart {
  display: grid;
  min-height: 150px;
  padding: 8px;
  color: var(--muted);
  background: var(--soft);
  border-radius: 4px;
  align-content: center;
}

.candidate-chart :deep(.native-insertion-preview) {
  overflow: hidden;
  border: 0;
  border-radius: 0;
}

.chart-loading {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  color: var(--muted);
  background: var(--soft);
  border-radius: 6px;
}

.type-row {
  margin: 10px 0 12px;
}

.type-row :deep(.ed-select) {
  width: 150px;
  max-width: 60%;
}

.details {
  line-height: 1.7;
  border-top: 1px solid var(--line);
}

.details > summary {
  padding: 11px 0;
  color: var(--muted);
  cursor: pointer;
}

.details[open] > summary,
.details > summary:hover,
.evidence summary,
.link {
  color: var(--accent);
}

.evidence {
  padding: 10px;
  margin: 0 0 14px;
  background: var(--soft);
  border-radius: 4px;
}

.dataset-choice {
  display: grid;
  gap: 6px;
  margin-bottom: 12px;
}

.dataset-choice small {
  color: var(--muted);
}

.evidence-heading {
  margin-bottom: 8px;
}

.evidence-heading span {
  font-size: 11px;
  color: var(--muted);
}

.evidence > strong,
dt {
  font-weight: 500;
}

.evidence p,
dd {
  margin: 4px 0 0;
  color: var(--muted);
}

dd small {
  display: block;
}

.evidence details,
dl {
  margin: 8px 0 0;
}

.evidence summary,
.link {
  cursor: pointer;
}

.link {
  padding: 0;
  font: inherit;
  background: transparent;
  border: 0;
}

.link:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

.reset {
  margin-top: 8px;
}

table {
  width: 100%;
  border-collapse: collapse;
}

th,
td {
  padding: 8px;
  text-align: start;
  vertical-align: top;
}

th {
  font-weight: 400;
  color: var(--muted);
  background: var(--soft);
}

td {
  border-bottom: 1px solid var(--line);
}

td:last-child {
  color: var(--accent);
}

footer {
  padding-top: 14px;
  border-top: 1px solid var(--line);
}

footer :deep(.ed-button) {
  font-size: 12px;
}

.draft-note {
  margin: 10px 0 0;
  font-size: 10px;
  text-align: end;
}

.stale {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  color: var(--ed-color-danger);
}

.compact {
  position: relative;
  padding: 15px;
  border-radius: 12px;
}

.compact header {
  margin-bottom: 12px;
  align-items: center;
}

.compact header.native-heading {
  position: absolute;
  top: 19px;
  right: 19px;
  z-index: 1;
  margin: 0;
  background: var(--surface);
  border-radius: 4px;
}

.compact header.native-heading.leading {
  right: auto;
  left: 19px;
}

.compact h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 500;
  color: var(--text);
}

.compact .chart-details {
  display: inline-flex;
  width: 24px;
  height: 24px;
  color: var(--muted);
  cursor: pointer;
  background: transparent;
  border: none;
  border-radius: 4px;
  flex: none;
  align-items: center;
  justify-content: center;
}

.compact .chart-details:hover,
.compact .chart-details[aria-expanded='true'] {
  color: var(--accent);
  background: var(--soft);
}

.compact .chart-details svg,
.compact footer svg {
  width: 16px;
  height: 16px;
  fill: currentcolor;
}

.compact .candidate-chart {
  padding: 0;
  background: transparent;
}

.compact .candidate-chart :deep(.native-insertion-preview) {
  scrollbar-gutter: auto;
}

.compact footer {
  padding-top: 16px;
  border: 0;
}

.compact footer :deep(.ed-button) {
  width: 100%;
  height: 32px;
  font-size: 14px;
}

.compact footer :deep(.ed-button.applied) {
  color: #fff;
  background: #bbbfc4;
  border-color: #bbbfc4;
}

@media (max-width: 700px) {
  .single-chart-proposal {
    padding: 12px;
  }
}
</style>
