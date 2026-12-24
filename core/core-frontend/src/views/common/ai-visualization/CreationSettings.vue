<script setup lang="ts">
import { computed } from 'vue'
import { cloneDeep } from 'lodash-es'
import { ElMessage, ElMessageBox } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import type {
  AuthoringChart,
  AuthoringChartType,
  AuthoringControl,
  AuthoringDataset,
  AuthoringQuery
} from '@/api/visualization/authoringTypes'
import { filterDescription } from '@/views/visualization/ai/authoringChartOptions'
import { sampleOptions } from '@/views/visualization/ai/demoData'
import {
  chartTypes,
  fitsType,
  queryControls,
  queryInputDate,
  isChart,
  issue,
  aggregationsFor,
  type CreationItem
} from './creationPlan'
const props = defineProps<{
  item: CreationItem
  catalog: AuthoringDataset[]
  charts: AuthoringChart[]
  position: number
  total: number
}>()
const emit = defineEmits<{ update: [CreationItem]; move: [string, number] }>()
const { t } = useI18n('ai_authoring')
const ds = computed(() => props.catalog.find(d => d.id === props.item.datasetId))
const fields = computed(() => ds.value?.fields || [])
const chart = computed(() => (isChart(props.item) ? props.item : null))
const query = computed(() => (isChart(props.item) ? null : props.item))
const queryField = computed(() => fields.value.find(f => f.id === query.value?.fieldId))
const options = computed(() =>
  queryField.value ? sampleOptions(queryField.value.name, queryField.value.deType) : []
)
const compatibleTargets = computed(() =>
  props.charts.filter(c => c.datasetId === props.item.datasetId)
)
const omitted = computed(() => props.charts.filter(c => !query.value?.targets.includes(c.key)))
const controls = computed(() => queryControls(queryField.value))
const canConfirm = computed(
  () => chart.value && !issue({ ...chart.value, questions: [] }, props.catalog, props.charts)
)
const groups = computed<('dimensions' | 'metrics')[]>(() =>
  chart.value?.type === 'detail' ? ['dimensions'] : ['dimensions', 'metrics']
)
const dates = ['y', 'y_Q', 'y_M', 'y_M_d', 'y_M_d_h', 'y_M_d_h_m', 'y_M_d_h_m_s']
function chartChange(fn: (c: AuthoringChart) => void) {
  if (chart.value) {
    const next = cloneDeep(chart.value)
    fn(next)
    emit('update', next)
  }
}
function queryChange(patch: Partial<AuthoringQuery>) {
  if (query.value) emit('update', { ...query.value, ...patch })
}
function chartType(type: AuthoringChartType) {
  if (!chart.value) return
  if (
    (chart.value.dimensions.length || chart.value.metrics.length) &&
    !fitsType(chart.value, type)
  ) {
    ElMessage.warning(t('incompatible'))
    return
  }
  chartChange(c => {
    c.type = type
  })
}
async function datasetChange(id: string) {
  if (props.item.datasetId === id) return
  const target = props.item
  if (target.datasetId) {
    try {
      await ElMessageBox.confirm(t('replace_dataset'))
    } catch {
      return
    }
    if (props.item.key !== target.key || props.item.datasetId !== target.datasetId) return
  }
  if (chart.value)
    chartChange(c => {
      c.datasetId = id
      c.dimensions = []
      c.metrics = []
      c.filters = []
      c.basis = ''
    })
  else
    queryChange({
      datasetId: id,
      fieldId: '',
      defaults: [],
      targets: props.charts.filter(c => c.datasetId === id).map(c => c.key)
    })
}
function setQueryField(id: string) {
  if (!query.value) return
  const supported = queryControls(fields.value.find(f => f.id === id))
  if (!supported.length) return
  const control = supported.includes(query.value.control) ? query.value.control : supported[0]
  queryChange({ fieldId: id, control, defaults: [] })
}
function setControl(type: AuthoringControl) {
  if (!query.value || query.value.control === type) return
  const prev = query.value.control
  const keep = ['single', 'multiple'].includes(prev) && ['single', 'multiple'].includes(type)
  const values = keep ? query.value.defaults : []
  queryChange({ control: type, defaults: type === 'multiple' ? [...values] : values.slice(0, 1) })
}
function addField(kind: 'dimensions' | 'metrics', id: string) {
  if (!id) return
  chartChange(c => {
    if (kind === 'dimensions')
      c.dimensions.push({
        fieldId: id,
        ...(fields.value.find(f => f.id === id)?.deType === 1 ? { dateStyle: 'y_M_d' } : {})
      })
    else
      c.metrics.push({
        fieldId: id,
        aggregation: aggregationsFor(fields.value.find(f => f.id === id))[0]
      })
  })
}
function shiftField(kind: 'dimensions' | 'metrics', index: number, offset: number) {
  chartChange(c => {
    const rows = c[kind]
    const next = index + offset
    if (next >= 0 && next < rows.length) [rows[index], rows[next]] = [rows[next], rows[index]]
  })
}
const fieldName = (id: string) => fields.value.find(f => f.id === id)?.name || id
function updateDefaultDate(index: number, value: string) {
  if (!query.value) return
  const defaults = [...query.value.defaults]
  defaults[index] = value
  queryChange({ defaults: defaults.some(Boolean) ? [defaults[0] || '', defaults[1] || ''] : [] })
}
</script>
<template>
  <div class="config">
    <label
      >{{ t('title')
      }}<el-input
        :model-value="item.title"
        maxlength="128"
        @update:model-value="emit('update', { ...item, title: $event })"
    /></label>
    <label
      >{{ t('dataset')
      }}<el-select :model-value="item.datasetId" filterable @change="datasetChange"
        ><el-option v-for="d in catalog" :key="d.id" :value="d.id" :label="d.name" /></el-select
    ></label>
    <template v-if="chart">
      <label
        >{{ t('type')
        }}<el-select :model-value="chart.type" @change="chartType"
          ><el-option
            v-for="type in chartTypes"
            :key="type"
            :value="type"
            :label="t(type)" /></el-select
      ></label>
      <div v-for="kind in groups" :key="kind" class="bindings">
        <strong>{{
          t(
            chart.type === 'detail'
              ? 'detailColumns'
              : kind === 'dimensions'
              ? 'dimension'
              : 'metric'
          )
        }}</strong>
        <div
          v-for="(binding, index) in chart[kind]"
          :key="binding.fieldId + '-' + index"
          :class="['binding', kind]"
        >
          <div class="bind-title">
            <span>{{ fieldName(binding.fieldId) }}</span
            ><button
              :disabled="!index"
              :aria-label="t('increase')"
              @click="shiftField(kind, index, -1)"
            >
              ↑</button
            ><button
              :disabled="index === chart[kind].length - 1"
              :aria-label="t('decrease')"
              @click="shiftField(kind, index, 1)"
            >
              ↓</button
            ><button :aria-label="t('remove')" @click="chartChange(c => c[kind].splice(index, 1))">
              ×
            </button>
          </div>
          <div v-if="kind === 'metrics'" class="detail-row">
            <el-select
              :aria-label="t('aggregate')"
              :model-value="chart.metrics[index].aggregation"
              @change="v => chartChange(c => (c.metrics[index].aggregation = v))"
              ><el-option
                v-for="a in aggregationsFor(fields.find(f => f.id === binding.fieldId))"
                :key="a"
                :value="a"
                :label="t(a === 'none' ? 'calculated' : a)"
            /></el-select>
            <el-input
              :aria-label="t('unit')"
              :placeholder="t('unit')"
              maxlength="24"
              :model-value="chart.metrics[index].unit"
              @update:model-value="v => chartChange(c => (c.metrics[index].unit = v))"
            />
          </div>
          <el-select
            v-else-if="fields.find(f => f.id === binding.fieldId)?.deType === 1"
            :aria-label="t('granularity')"
            :model-value="chart.dimensions[index].dateStyle || 'y_M_d'"
            @change="v => chartChange(c => (c.dimensions[index].dateStyle = v))"
            ><el-option v-for="d in dates" :key="d" :value="d" :label="t(d)"
          /></el-select>
        </div>
        <el-select
          filterable
          :model-value="''"
          :disabled="!fields.length"
          :placeholder="t('add')"
          @change="v => addField(kind, v)"
        >
          <el-option
            v-for="f in fields.filter(
              f =>
                !chart[kind].some(b => b.fieldId === f.id) &&
                (kind !== 'dimensions' || (!f.agg && f.id !== '-1'))
            )"
            :key="f.id"
            :value="f.id"
            :label="f.name"
          />
        </el-select>
      </div>
      <details v-if="chart.basis || chart.filters?.length">
        <summary>{{ t('data_source') }}</summary>
        <p>{{ chart.basis || ds?.name }}</p>
        <p v-for="(f, i) in chart.filters" :key="i">
          {{ fieldName(f.fieldId) }} · {{ filterDescription(f) }}
        </p>
      </details>
      <p v-for="v in chart.questions" :key="v" class="problem">{{ v }}</p>
      <el-button
        v-if="chart.questions?.length"
        :disabled="!canConfirm"
        secondary
        @click="chartChange(c => (c.questions = []))"
        >{{ t('confirm_chart') }}</el-button
      >
    </template>
    <template v-if="query">
      <label
        >{{ t('field')
        }}<el-select :model-value="query.fieldId" filterable @change="setQueryField"
          ><el-option
            v-for="f in fields"
            :key="f.id"
            :label="f.name"
            :value="f.id"
            :disabled="!queryControls(f).length" /></el-select
      ></label>
      <label
        >{{ t('control')
        }}<el-select :model-value="query.control" @change="setControl"
          ><el-option v-for="c in controls" :key="c" :value="c" :label="t(c)" /></el-select
      ></label>
      <label
        >{{ t('defaults') }}
        <span v-if="query.control === 'date-range'" class="date-pair"
          ><input
            v-for="i in [0, 1]"
            :key="i"
            type="date"
            :value="queryInputDate(query.defaults[i])"
            @change="updateDefaultDate(i, ($event.target as HTMLInputElement).value)"
        /></span>
        <el-input
          v-else-if="query.control === 'text'"
          :model-value="query.defaults[0] || ''"
          @update:model-value="v => queryChange({ defaults: v ? [v] : [] })"
        />
        <el-select
          v-else
          :key="query.control"
          :multiple="query.control === 'multiple'"
          filterable
          allow-create
          clearable
          collapse-tags
          :model-value="query.control === 'multiple' ? query.defaults : query.defaults[0] || ''"
          @change="v => queryChange({ defaults: Array.isArray(v) ? v : v ? [v] : [] })"
          ><el-option
            v-for="v in [...new Set([...query.defaults, ...options])]"
            :key="v"
            :label="v"
            :value="v"
        /></el-select>
      </label>
      <label
        >{{ t('scope')
        }}<el-select
          :model-value="query.targets"
          multiple
          collapse-tags
          filterable
          @change="targets => queryChange({ targets })"
          ><el-option
            v-for="c in compatibleTargets"
            :key="c.key"
            :value="c.key"
            :label="c.title" /></el-select
      ></label>
      <details v-if="omitted.length">
        <summary>{{ t('not_linked') }} ({{ omitted.length }})</summary>
        <ul>
          <li v-for="c in omitted" :key="c.key">{{ c.title }}</li>
        </ul>
      </details>
    </template>
    <label
      >{{ t('order')
      }}<el-input-number
        :min="1"
        :max="total"
        :model-value="position"
        @change="v => v && emit('move', item.key, v)"
    /></label>
  </div>
</template>
<style scoped>
.config {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 16px;
  font-size: 13px;
}

label,
.bindings {
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.date-pair,
.detail-row,
.bind-title {
  display: flex;
  align-items: center;
  gap: 5px;
}

.detail-row > * {
  min-width: 0;
  flex: 1;
}

.bind-title span {
  flex: 1;
  overflow-wrap: anywhere;
}

.bind-title button {
  color: inherit;
  cursor: pointer;
  background: none;
  border: 0;
}

.bind-title button:disabled {
  opacity: 0.35;
}

.binding {
  padding: 5px 8px;
  border-radius: 4px;
}

.binding.dimensions {
  color: #235cbe;
  background: #eaf2ff;
}

.binding.metrics {
  color: #157453;
  background: #e8f6f0;
}

.binding .detail-row {
  margin-top: 5px;
}

.date-pair input {
  width: 48%;
  min-width: 0;
}

details summary {
  cursor: pointer;
}

.problem {
  color: #a05b06;
}
</style>
