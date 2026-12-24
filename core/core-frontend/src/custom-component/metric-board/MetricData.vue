<script setup lang="ts">
import { ref, computed, shallowRef, reactive, toRef, toRefs, watch } from 'vue'
import DragIcon from '@/assets/svg/icon_drag_outlined.svg'
import DeleteIcon from '@/assets/svg/icon_delete-trash_outlined.svg'
import CompareEdit from '@/views/chart/components/editor/drag-item/components/CompareEdit.vue'
import { cloneDeep } from 'lodash-es'
import { ElMessage, ElMessageBox } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import { useEmitt } from '@/hooks/web/useEmitt'
import { getAxisFieldError } from '@/views/chart/components/js/panel/common/axis'
import {
  metricDateField,
  groupsOf,
  flatten,
  moveMetric,
  newMetric,
  uid,
  label,
  periods,
  orderedComparisons,
  trendScope,
  trendTime,
  syncTrend,
  type Comparison
} from './model'

const props = defineProps<{
  chart: ChartObj
  dragging: Axis[]
  dates: Axis[]
  element: { metricBoardImages?: Record<string, string> }
  spec: AxisSpec
  themes: EditorTheme
}>()
const emit = defineEmits(['change', 'render', 'query'])
const { t } = useI18n()
const tr = (k: string) => t('chart.mb.' + k)
const { emitter } = useEmitt()
const chartConfig = computed(() => props.chart)
const images = computed(() => props.element.metricBoardImages)
const effect = computed(() => (props.themes === 'dark' ? 'dark' : 'light'))
const cfg = computed(() => props.chart.senior.metricBoard)
const independent = computed(() => cfg.value.mode === 'independent')
const groups = computed(() => groupsOf(props.chart.yAxis, independent.value))
// 修改维度会改变聚合粒度，撤销或重做替换整个视图时由快照负责查询
watch(
  [chartConfig, () => props.chart.xAxis?.[0]?.id],
  ([chart, dimension], [previous, oldDimension]) => {
    if (chart === previous && dimension !== oldDimension && chart.yAxis.length) emit('query')
  }
)
const drag = shallowRef<{ field: Axis; whole: boolean }>()
const over = ref('')
const start = (e: DragEvent, field: Axis, whole = false) => {
  drag.value = { field, whole }
  e.dataTransfer.setData('text/plain', uid(field))
}
const end = () => {
  drag.value = null
  over.value = ''
}
const selectedTrend = computed(() => {
  const trend = cfg.value.trend
  if (!trend.enabled) return ''
  const scope = trendScope(cfg.value)
  // 角色变化后，展示的字段相同也可能需要切换时间配置
  return props.chart.yAxis
    .flatMap(field => {
      const secondary = !independent.value && !!field.metricBoard.parentUid
      if (
        scope === 'chosen'
          ? !trend.uids?.includes(uid(field))
          : scope !== 'all' && scope !== (secondary ? 'sub' : 'main')
      )
        return []
      const time = trendTime(cfg.value, secondary)
      if (!time.timeFieldId) return []
      return [
        [
          uid(field),
          time.timeFieldId,
          time.grain || 'y_M_d',
          time.resultMode === 'recent' ? time.resultCount : 'all'
        ].join(':')
      ]
    })
    .sort()
    .join(',')
})
const refreshOrder = (before: string) => {
  syncTrend(cfg.value, chartConfig.value.yAxis)
  if (selectedTrend.value !== before) emit('query')
  else emit('render')
}
function changeMode(mode: 'grouped' | 'independent') {
  const before = selectedTrend.value
  cfg.value.mode = mode
  refreshOrder(before)
}
function drop(group?: Axis[], index = 0, groupHeader = false) {
  const internal = drag.value
  end()
  const fields = internal ? [internal.field] : props.dragging
  if (!fields.length) return
  if (!internal) {
    for (const field of fields) {
      const error = getAxisFieldError(field, props.spec, props.chart)
      if (error) {
        ElMessage.warning(t(error))
        return
      }
    }
  }
  const next = groups.value.map(list => [...list])
  const target = next[groups.value.indexOf(group)] || []
  if (!group) next.push(target)

  // 字段区单拖已有指标与面板内拖动共用原对象，保留 uid 及其关联配置
  const existing =
    fields.length === 1 && props.chart.yAxis.find(f => String(f.id) === String(fields[0].id))
  if (existing) {
    const before = selectedTrend.value
    const original = props.chart.yAxis
      .map(f => [uid(f), f.metricBoard.parentUid].join(':'))
      .join(',')
    moveMetric(next, existing, target, index, groupHeader || internal?.whole)
    const ordered = independent.value ? next.flat() : flatten(next)
    if (original === ordered.map(f => [uid(f), f.metricBoard.parentUid].join(':')).join(',')) return
    chartConfig.value.yAxis = ordered
    refreshOrder(before)
    return
  }

  // 批量拖入只补充新指标，不能改变已有主副关系
  const seen = new Set(props.chart.yAxis.map(f => String(f.id)))
  const additions: Axis[] = []
  for (const field of fields) {
    const id = String(field.id)
    if (seen.has(id)) continue
    seen.add(id)
    additions.push(newMetric(field))
  }
  if (!additions.length) {
    ElMessage.info(tr('alreadyAdded'))
    return
  }
  if (!group || independent.value || groupHeader || (fields.length > 1 && index === 0)) {
    next.splice(next.indexOf(target), 0, ...additions.map(f => [f]))
  } else {
    target.splice(index, 0, ...additions)
  }
  chartConfig.value.yAxis = independent.value ? next.flat() : flatten(next)
  syncTrend(cfg.value, chartConfig.value.yAxis)
  emit('change')
  const skipped = fields.length - additions.length
  if (skipped) ElMessage.info(t('chart.mb.skippedDuplicates', { added: additions.length, skipped }))
}
async function remove(fields: Axis[], scope: 'field' | 'group' | 'all' = 'field') {
  if (scope !== 'field') {
    const all = scope === 'all'
    const ok = await ElMessageBox.confirm(
      all ? tr('confirmClear') : tr('confirmGroup') + ' ' + fields.map(label).join('、') + '?',
      tr(all ? 'clearMetrics' : 'removeGroup'),
      { type: 'warning', confirmButtonText: t(all ? 'commons.clear' : 'chart.delete') }
    ).then(
      () => true,
      () => false
    )
    if (!ok) return
  }
  const chart = props.chart
  const grouped = groupsOf(chart.yAxis)
  const promoted =
    scope === 'field' && !independent.value && grouped.find(group => group[0] === fields[0])?.[1]
  const remaining = grouped.map(list => list.filter(f => !fields.includes(f)))
  const kept = flatten(remaining)
  chart.yAxis = independent.value ? chart.yAxis.filter(f => kept.includes(f)) : kept
  const threshold = chart.senior.threshold
  if (threshold?.lineThreshold?.length) {
    const removed = new Set(fields.map(field => field.id))
    threshold.lineThreshold = threshold.lineThreshold.filter(item => !removed.has(item.fieldId))
  }
  for (const field of fields) {
    const id = uid(field)
    delete chart.customAttr.metricBoard.overrides?.[id]
    delete cfg.value.rules?.[id]
    delete cfg.value.thresholds?.[id]
    delete images.value?.[id]
    cfg.value.trend.uids = (cfg.value.trend.uids || []).filter(k => k !== id)
    for (const selection of Object.values(cfg.value.trendSelections || {})) {
      selection.uids = selection.uids.filter(k => k !== id)
    }
  }
  syncTrend(cfg.value, kept)
  if (promoted) ElMessage.info(tr('main') + ' · ' + label(promoted))
  emitter.emit('removeAxis', { axisType: 'yAxis', axis: fields, editType: 'remove' })
  emit('change')
}

const edited = shallowRef<Axis>()
const visible = ref(false)
const draft = ref<Comparison>()
const active = ref(0)
const tabs = computed(() => orderedComparisons(draft.value.items))
const dates = computed(() => props.dates.filter(f => metricDateField(f)))

function save(field: Axis, config?: Comparison) {
  const metric = field.metricBoard
  // 只更新参与计算的对比项，保留各类型的单独样式供重新添加时使用
  if (config) metric.comparison = cloneDeep(config)
  else delete metric.comparison
  emit('change')
}

function compare(field: Axis, command: 'setting' | 'none' = 'setting') {
  if (command === 'none') {
    if (field.metricBoard.comparison) save(field)
    return
  }
  edited.value = field
  draft.value = cloneDeep(
    field.metricBoard.comparison || {
      timeFieldId: dates.value[0]?.id,
      grain: 'y_M',
      items: [{ type: 'month_mom', resultData: 'percent' }]
    }
  )
  active.value = draft.value.items.indexOf(tabs.value[0])
  visible.value = true
}

// 公共表单按单个对比项编辑，看板的两个页签共用日期字段和粒度
const compareItem = computed(() => {
  const config = draft.value
  return reactive({
    compareCalc: {
      ...toRefs(config.items[active.value]),
      field: toRef(config, 'timeFieldId'),
      custom: { timeType: toRef(config, 'grain') }
    }
  })
})
const available = computed(() =>
  periods[draft.value.grain].find(type => !draft.value.items.some(item => item.type === type))
)
const valid = computed(() =>
  draft.value.items.every(
    (item, i, items) =>
      periods[draft.value.grain].includes(item.type) &&
      items.findIndex(other => other.type === item.type) === i
  )
)
// 与后端 MetricWindow.supportsGrouping 一致，只提示，不改动既有分组和对比项
function incompatibleItems(config?: Comparison) {
  const axis = props.chart.xAxis?.[0]
  if (!axis || !config || axis.id !== config.timeFieldId) return []
  const style = axis.dateStyle
  return config.items
    .filter(item => {
      if (style === 'y_W') return true
      if (['y', 'y_Q', 'M_d'].includes(style)) return !item.type.startsWith('year')
      return style === 'y_M' && item.type === 'day_mom'
    })
    .map(item => t('chart.' + item.type))
}
const incompatible = computed(() => [
  ...new Set(props.chart.yAxis.flatMap(axis => incompatibleItems(axis.metricBoard?.comparison)))
])
const draftWarning = computed(() => incompatibleItems(draft.value).join('、'))
const validDate = computed(() => dates.value.some(f => f.id === draft.value.timeFieldId))
watch(
  () => draft.value?.grain,
  grain => {
    if (!visible.value || !grain) return
    const items = draft.value.items
    const current = items[active.value]
    const types = periods[grain]
    if (!types.includes(current.type)) current.type = types[0]
    const other = items[1 - active.value]
    if (other && (!types.includes(other.type) || other.type === current.type)) {
      const next = types.find(type => type !== current.type)
      if (next) other.type = next
    }
  }
)
function addComparison() {
  const items = draft.value.items
  items.push({ type: available.value, resultData: items[0].resultData })
  active.value = 1
}
function removeComparison() {
  const { items, grain } = draft.value
  items.splice(active.value, 1)
  // 年粒度只有年环比，移除当前页签后剩余项也要符合该粒度
  if (!periods[grain].includes(items[0].type)) items[0].type = periods[grain][0]
  active.value = 0
}
function apply() {
  save(edited.value, { ...draft.value, items: tabs.value })
  visible.value = false
}
</script>
<template>
  <section class="mb-data" :class="{ 'mb-dark': effect === 'dark' }">
    <div class="title">
      <span>{{ spec.name }}<span v-if="!spec.allowEmpty" class="required">*</span></span>
      <button
        type="button"
        :title="tr('clearMetrics')"
        :aria-label="tr('clearMetrics')"
        :disabled="!groups.length"
        @click="remove(chart.yAxis, 'all')"
      >
        <delete-icon class="svg-icon" />
      </button>
    </div>
    <el-radio-group :effect="effect" :model-value="cfg.mode" size="small" @change="changeMode">
      <el-radio
        v-for="mode in ['independent', 'grouped']"
        :key="mode"
        :effect="effect"
        :value="mode"
        :label="mode"
        >{{ tr(mode) }}</el-radio
      >
    </el-radio-group>
    <div
      :class="[independent || !groups.length ? 'bucket' : 'groups', { over: over === 'new' }]"
      @dragover.stop.prevent="over = 'new'"
      @dragleave="over = ''"
      @drop.stop.prevent="drop()"
    >
      <div v-if="!groups.length" class="empty">{{ t('chart.placeholder_field') }}</div>
      <article v-for="(group, n) in groups" :key="uid(group[0])">
        <header
          v-if="!independent"
          :class="{ over: over === 'g' + n }"
          @dragover.stop.prevent="over = 'g' + n"
          @drop.stop.prevent="drop(group, 0, true)"
        >
          <span draggable="true" @dragstart.stop="start($event, group[0], true)" @dragend="end">
            <drag-icon class="svg-icon" />{{ tr('main') }} {{ n + 1 }}
          </span>
          <button
            type="button"
            :title="tr('removeGroup')"
            :aria-label="tr('removeGroup') + ' ' + label(group[0])"
            @click="remove(group, 'group')"
          >
            <delete-icon class="svg-icon" />
          </button>
        </header>
        <template v-for="(field, i) in group" :key="uid(field)">
          <div
            :id="'metric-' + field.id"
            class="metric"
            :class="{ over: over === uid(field) }"
            draggable="true"
            @dragstart.stop="start($event, field)"
            @dragend="end"
            @dragover.stop.prevent="over = uid(field)"
            @drop.stop.prevent="drop(group, i)"
          >
            <slot
              :field="field"
              :index="chart.yAxis.indexOf(field)"
              :compare="compare"
              :remove="remove"
            />
          </div>
          <div
            v-if="!independent && i === 0"
            class="target"
            :class="{ over: over === 's' + n }"
            @dragover.stop.prevent="over = 's' + n"
            @drop.stop.prevent="drop(group, group.length)"
          >
            <div class="secondary">{{ tr('secondary') }}</div>
            <div v-if="group.length === 1" class="empty">{{ t('chart.placeholder_field') }}</div>
          </div>
        </template>
      </article>
      <div v-if="!independent && groups.length" class="add-main">{{ tr('dropMain') }}</div>
    </div>
    <div v-if="incompatible.length" class="compare-error" role="status">
      {{ incompatible.join('、') }} · {{ tr('dateGrain') }}
    </div>
    <el-dialog
      v-model="visible"
      append-to-body
      destroy-on-close
      :close-on-click-modal="false"
      width="600px"
      class="mb-compare-dialog"
      :title="t('chart.yoy_setting') + ' - ' + (edited ? label(edited) : '')"
    >
      <template v-if="draft">
        <div v-if="draft.items.length > 1" class="compare-tabs">
          <el-tabs v-model="active">
            <el-tab-pane
              v-for="(item, i) in tabs"
              :key="i"
              :name="draft.items.indexOf(item)"
              :label="t('chart.' + item.type)"
            />
          </el-tabs>
          <el-button link type="primary" @click="removeComparison">{{
            tr('removeComparison')
          }}</el-button>
        </div>
        <compare-edit
          :key="active"
          :compare-item="compareItem"
          :chart="chart"
          :dimension-data="dates"
        />
        <div v-if="!validDate || !valid" class="compare-error" role="alert">
          {{ tr(validDate ? 'comparisonConflict' : 'invalid') }}
        </div>
        <div v-else-if="draftWarning" class="compare-error" role="status">
          {{ draftWarning }} · {{ tr('dateGrain') }}
        </div>
      </template>
      <template #footer>
        <div class="compare-actions">
          <el-button
            v-if="draft.items.length < 2 && available"
            type="primary"
            link
            @click="addComparison"
            >{{ tr('add') }}</el-button
          >
          <el-button @click="visible = false">{{ t('common.cancel') }}</el-button>
          <el-button type="primary" :disabled="!validDate || !valid" @click="apply">{{
            t('common.sure')
          }}</el-button>
        </div>
      </template>
    </el-dialog>
  </section>
</template>
<style scoped lang="less">
.mb-data {
  --mb-muted: #646a73;
  --mb-line: #bbbfc4;
  &.mb-dark {
    --mb-muted: #a6a6a6;
    --mb-line: #5f5f5f;
    --ed-fill-color-light: #ffffff0d;
    color: #dee0e3;
  }
  font-size: 12px;
  .title,
  header,
  header span,
  button {
    display: flex;
    align-items: center;
  }
  .title,
  header {
    justify-content: space-between;
  }
  .required {
    margin-left: 2px;
    color: var(--ed-color-danger);
  }
  .ed-radio-group {
    margin: 6px 0 8px;
    gap: 18px;
    :deep(.ed-radio) {
      margin-right: 0;
    }
    :deep(.ed-radio__label) {
      font-weight: 400;
    }
    :deep(.ed-radio__inner) {
      width: 14px;
      height: 14px;
    }
  }
  button {
    background: none;
    border: 0;
    width: 18px;
    height: 18px;
    padding: 2px;
    border-radius: 4px;
    color: var(--mb-muted);
    cursor: pointer;
    &:disabled {
      cursor: default;
      opacity: 0.4;
    }
    &:enabled:hover {
      color: var(--ed-color-danger);
      background: var(--ed-color-danger-light-9);
    }
  }
  .svg-icon {
    width: 14px;
    height: 14px;
    fill: currentColor;
  }
  .groups {
    display: flex;
    flex-direction: column;
    gap: 9px;
  }
  .groups article,
  .bucket,
  .add-main {
    border: 1px dashed var(--mb-line);
    border-radius: 6px;
  }
  .bucket:has(.metric) {
    padding: 2px 2px 0;
  }
  .groups article {
    padding: 4px 3px 2px;
  }
  header,
  .secondary {
    padding: 1px 3px 4px 4px;
  }
  header span {
    flex: 1;
    min-height: 20px;
    font-weight: 500;
    gap: 5px;
    cursor: grab;
    user-select: none;
    .svg-icon {
      color: var(--ed-text-color-secondary, #8f959e);
    }
    &:hover {
      color: var(--ed-color-primary);
    }
  }
  .secondary {
    color: var(--mb-muted);
    padding-top: 3px;
    line-height: 17px;
  }
  .add-main,
  .empty {
    background: var(--ed-fill-color-light, #1f23290d);
    color: var(--ed-text-color-secondary, #8d9199);
    line-height: 28px;
    text-align: center;
  }
  .empty {
    padding-left: 14px;
    text-align: left;
    border-radius: 4px;
  }
  .over {
    box-shadow: inset 0 2px var(--ed-color-primary);
    background: var(--ed-color-primary-light-9);
  }
}
.compare-tabs,
.compare-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  .ed-tabs {
    flex: 1;
    min-width: 0;
    margin-right: 12px;
  }
  .ed-button.is-link {
    margin-right: auto;
  }
}
.compare-tabs {
  margin-bottom: 14px;
  border-bottom: 1px solid var(--ed-border-color, #dee0e3);
  :deep(.ed-tabs__header) {
    margin-bottom: 0;
  }
  :deep(.ed-tabs__nav-wrap::after) {
    display: none;
  }
}
.compare-error {
  color: var(--ed-color-danger);
  font-size: 12px;
  margin: 0 0 8px 80px;
}
.mb-data .compare-error {
  margin: 6px 0 0;
  color: var(--ed-color-warning);
}
</style>

<style lang="less">
.ed-dialog.mb-compare-dialog {
  padding: 0;
  max-width: calc(100vw - 24px);
  max-height: calc(100dvh - 54px);
  margin-top: max(24px, 12vh);
  overflow: auto;
  .ed-dialog__header {
    margin: 0;
    padding: 16px 24px;
  }
  .ed-dialog__title {
    display: block;
    line-height: 24px;
    padding-right: 22px;
    overflow-wrap: anywhere;
  }
  .ed-dialog__headerbtn {
    top: 16px;
    right: 19px;
    width: 24px;
    height: 24px;
  }
  .ed-dialog__body {
    padding: 16px 24px 6px;
  }
  .ed-dialog__footer {
    padding: 14px 24px 18px;
  }
  .ed-form-item__label {
    justify-content: flex-start;
    align-items: flex-start;
    line-height: 16px;
    height: 32px;
  }
  .ed-form-item__content {
    line-height: 1.65;
    align-content: center;
  }
  .exp-style {
    color: var(--ed-text-color-regular, #646a73);
    line-height: 20px;
  }
  .ed-radio-group {
    flex-wrap: wrap;
    min-width: 0;
  }
  @media (max-width: 620px) {
    margin-top: 5vh;
    .ed-dialog__body {
      padding: 10px 14px;
    }
  }
}
</style>
