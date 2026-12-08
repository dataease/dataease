<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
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
import { authoringUnit } from './authoringChartOptions'
import type { SingleChartChoice } from './singleChartChoice'
import AiChartMatchEditor from './AiChartMatchEditor.vue'
import AiNativeInsertionPreview from './AiNativeInsertionPreview.vue'

const props = defineProps<{
  view: ChartObj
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
  applying?: boolean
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
const editing = ref<string>()
const autoDataset = 'auto'
const locked = computed(() => Boolean(!props.fresh || props.disabled || props.applying))
const dataset = computed(() => props.datasets.find(d => d.id === String(props.view.tableId)))
const sourceBasis = computed(() => {
  if (!dataset.value) return t('dataset_required')
  if (props.datasetSelection === dataset.value.id) return t('editor.match_selected_source')
  if (props.existingSourceTitle)
    return t('editor.match_canvas_source', { name: props.existingSourceTitle })
  return t('editor.match_catalog_source')
})
const typeLabel = computed(
  () =>
    props.types.find(option => option.value === props.view.type)?.label ||
    CHART_TYPE_CONFIGS.flatMap(group => group.details).find(type => type.value === props.view.type)
      ?.title ||
    props.view.type
)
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
// Frame the one proposed native view without copying neighbouring views, resizing the proposal,
// or substituting the chart's dataset, query limit or renderer.
const cell = { width: 380, height: 216 }
const grid = { columns: 1, items: [] }
const preview = computed<NativeCanvasSnapshot | undefined>(() => {
  const item = component.value
  if (!item) return
  return {
    resource: props.canvas.resource,
    canvasStyleData: { ...props.canvas.canvasStyleData, ...cell },
    componentData: [
      {
        ...item,
        canvasId: 'canvas-main',
        x: 1,
        y: 1,
        sizeX: 1,
        sizeY: 1,
        style: { ...item.style, left: 0, top: 0, ...cell }
      }
    ],
    canvasViewInfo: { [props.view.id]: props.view }
  }
})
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
const axes = computed(() => {
  const view = props.view
  const definition = chartViewManager.getChartView(view.render, view.type)
  return authoringAxisNames.flatMap(axis => {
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
})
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
const appliedFilters = computed(() => {
  const change = props.plan.changes?.find(c => c.op === 'addComponent')
  const filters =
    (change?.op === 'addComponent' && change.values['/bindings']?.filters) ||
    props.plan.charts[0]?.filters ||
    []
  return filters
    .flatMap(filter => {
      const field = dataset.value?.fields.find(f => f.id === filter.fieldId)
      return field
        ? [field.name + ' · ' + t(filter.operator || 'eq') + ' · ' + filter.values.join(' / ')]
        : []
    })
    .join(t('editor.list_separator'))
})
const comparisonTypes = new Set(
  [...compareDayList, ...compareMonthList, ...compareYearList].map(c => c.value)
)
const comparisonAxes = new Set(['yAxis', 'yAxisExt', 'extColor', 'extLabel', 'extTooltip'])
const periodComparisons = computed(() => {
  const labels = axes.value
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
  return props.view.isPlugin || props.view.plugin?.isPlugin ? '' : tr('chart.close')
})
const config = computed(() => {
  const legend = props.view.customStyle?.legend?.show
  return [
    [tr('chart.title'), title.value],
    [t('editor.proposal_type'), typeLabel.value],
    [t('dataset'), dataset.value?.name],
    ...axes.value.map(a => [a.name, names(a.fields.map(({ name }) => name))]),
    [t('aggregate'), summaries.value],
    [t('unit'), units.value],
    [tr('chart.yoy_label'), periodComparisons.value],
    [t('filter'), appliedFilters.value],
    [
      tr('chart.legend'),
      typeof legend === 'boolean' ? tr(legend ? 'chart.show' : 'chart.hide') : ''
    ]
  ].filter(([, value]) => Boolean(value))
})
function confirmMatch(choice: SingleChartChoice) {
  if (!locked.value) emit('adjust-match', choice)
}
function selectDataset(id: string) {
  if (locked.value || !props.choice) return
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
  <section class="single-chart-proposal" :aria-label="t('editor.chart_preview')">
    <header>
      <div>
        <span class="eyebrow">{{ t('editor.chart_preview') }}</span>
        <h3>{{ title }}</h3>
      </div>
      <span v-if="fresh" class="tag">{{ t('editor.pending') }}</span>
    </header>
    <p class="scope">
      {{ [t('editor.proposal_scope_add'), scope, dataset?.name].filter(Boolean).join(' · ') }}
    </p>
    <div v-if="!fresh" class="stale" role="status">
      {{ t('outdated') }}
      <button type="button" class="link" :disabled="applying" @click="emit('retry')">
        {{ t('retry') }}
      </button>
    </div>
    <div class="candidate-chart">
      <AiNativeInsertionPreview
        v-if="fresh && preview"
        :key="view.id + '-' + view.type"
        :canvas="preview"
        canvas-id="canvas-main"
        :canvas-type="canvasType"
        :cell="canvasType === 'dashboard' ? cell : undefined"
        :grid="canvasType === 'dashboard' ? grid : undefined"
        :live-ids="[String(view.id)]"
      />
      <span v-else>{{ fresh ? t('empty_chart') : t('outdated') }}</span>
    </div>
    <label class="type-row">
      <span>{{ t('editor.proposal_type') }}</span>
      <el-select
        :model-value="view.type"
        :aria-label="t('editor.suggested_chart_type')"
        :effect="canvasType === 'dataV' ? 'dark' : 'light'"
        :disabled="locked || !!editing || !choice || typeOptions.length < 2"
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
        :datasets="datasets"
        :plan="plan"
        :dark="canvasType === 'dataV'"
        :disabled="locked"
        @cancel="editing = undefined"
        @confirm="confirmMatch"
      />
      <template v-else>
        <label class="dataset-choice">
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
              v-if="choice"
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
    <details class="details">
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
    <footer>
      <span>{{ t('editor.undo_note') }}</span>
      <el-button
        type="primary"
        :loading="applying"
        :disabled="locked || !!editing"
        @click="emit('apply')"
        >{{ t('editor.add_apply') }}</el-button
      >
    </footer>
    <p class="draft-note">{{ t('editor.chart_preview_draft') }}</p>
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

@media (max-width: 700px) {
  .single-chart-proposal {
    padding: 12px;
  }
}
</style>
