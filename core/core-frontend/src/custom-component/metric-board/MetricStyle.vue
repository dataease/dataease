<script setup lang="ts">
import { ref, watch, computed, nextTick, provide, onBeforeUnmount } from 'vue'
import { debounce } from 'lodash-es'
import { ElMessage, ElMessageBox } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import MetricColor from './MetricColor.vue'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import MetricIconPicker from './MetricIconPicker.vue'
import { iconColorFor, iconColorMode, iconPalette, useMetricPrimaryColor } from './symbols'
import { COLOR_CASES } from '@/views/chart/components/editor/util/chart'
import CollapseSwitchItem from '@/components/collapse-switch-item/src/CollapseSwitchItem.vue'
import {
  metricDateField,
  isYearField,
  styleFields,
  boardStyle,
  orderedComparisons,
  syncTrend,
  ensureTrendSelections,
  trendTime,
  trendSelection,
  metricTrendStyle,
  iconsVisible,
  type MetricScope,
  type TrendSelection,
  trendGrains,
  defaultTrendCount,
  iconPosition,
  defaults,
  appearance,
  label,
  uid,
  type TextStyle,
  type Appearance,
  type BoardAttr
} from './model'
import Control from './MetricControl.vue'
import MetricStyleTarget from './MetricStyleTarget.vue'
import MetricText from './MetricText.vue'
import MetricBasic from './MetricBasic.vue'
import MetricSurface from './MetricSurface.vue'

const props = defineProps<{
  chart: ChartObj
  element: { metricBoardImages?: Record<string, string> }
  dates: Axis[]
  themes: EditorTheme
  mobile?: boolean
  basicInChart?: boolean
  focus?: { viewId: string; uid: string; part: string }
}>()
const emit = defineEmits(['render', 'query'])
const { t } = useI18n()
const tr = (key: string) => t('chart.mb.' + key)
const effect = computed(() => (props.themes === 'dark' ? 'dark' : 'light'))
provide('metric-board-effect', effect)
const images = computed(() => props.element.metricBoardImages)
const board = computed(() => props.chart.senior.metricBoard)
const axes = computed(() => props.chart.yAxis)
// 切换为其他图表时，编辑器会先清除看板配置再卸载面板
const grouped = computed(() => board.value?.mode === 'grouped')
const style = computed(() => props.chart.customAttr.metricBoard)
// 面板外观与画布深浅色可以不同，预览使用画布主题
const store = dvMainStoreWithOut()
const primaryColor = useMetricPrimaryColor()
const preview = computed(() =>
  boardStyle(
    props.chart.customAttr,
    store.canvasStyleData.dashboard.themeColor === 'dark',
    primaryColor.value,
    !!props.chart.xAxis?.length
  )
)
const layout = computed(() => preview.value.layout)
const dimension = computed(() => preview.value.dimension)
const sub = computed(() => preview.value.sub)
const tab = ref<'main' | 'secondary'>('main')
const scope = computed<MetricScope>(() => (grouped.value ? tab.value : 'all'))
const secondaryTab = computed(() => scope.value === 'secondary')
const followMain = computed(
  () => secondaryTab.value && board.value.secondaryTrend?.followMain !== false
)
const trend = computed(() => trendTime(board.value, secondaryTab.value))
const trendUnit = computed(() =>
  t('chart.mb.trendUnits.' + (trend.value.grain || 'y_M_d'), {
    count: trend.value.resultCount ?? defaultTrendCount
  })
)
const fields = computed(() => styleFields(axes.value, scope.value))
const roleConfig = computed(() => style.value.roleStyle?.[scope.value])
const showIcons = computed(() => iconsVisible(style.value, scope.value))
const trendStyle = computed(() => metricTrendStyle(preview.value, scope.value))
const selection = computed(() => trendSelection(board.value, axes.value, scope.value))
const currentFrame = computed(() => (secondaryTab.value ? sub.value : preview.value.primary))

function editRole() {
  const roles = (style.value.roleStyle ??= {})
  return (roles[scope.value] ??= {})
}
function toggleComparisons(show: boolean) {
  editRole().comparisons = show
  emit('render')
}
function setTrendStyle(key: string, value: unknown) {
  const local = (editRole().trend ??= {})
  // 旧看板的共用趋势色仍供其他区域使用，当前区域清空后直接跟随系统主色
  if (value === '' && !style.value.trend?.color) delete local[key]
  else local[key] = value
  emit('render')
}
const dateFields = computed(() => props.dates.filter(f => metricDateField(f, true)))
const yearOnly = computed(() =>
  isYearField(dateFields.value.find(f => String(f.id) === String(trend.value.timeFieldId)))
)
const sections = ref(['metrics'])
const active = ref<string[]>([])
const defaultTarget = (): string => scope.value
const currentTarget = ref(defaultTarget())
const target = ref(defaultTarget())
const nameTarget = ref(defaultTarget())
const iconTarget = ref(defaultTarget())
const iconPicker = ref<InstanceType<typeof MetricIconPicker>>()
const part = ref('comparison')
const field = computed(() => axes.value.find(f => uid(f) === target.value))
const panel = ref<HTMLElement>()
const alignOptions = ['start', 'center', 'end']
const positions = ['top', 'bottom', 'left', 'right']
const namePositions = [...positions, 'space']
const directions = ['row', 'column']
const valueFields = computed(() => styleFields(axes.value, target.value))
const comparisons = computed(() =>
  valueFields.value.flatMap(f => orderedComparisons(f.metricBoard.comparison?.items))
)
const parts = computed(() => {
  const types = [...new Set(comparisons.value.map(item => item.type))]
  const order = ['year_yoy', 'month_mom', 'year_mom', 'month_yoy', 'day_mom']
  return types.sort((a, b) => order.indexOf(a) - order.indexOf(b))
})
const prior = computed(() =>
  comparisons.value
    .filter(i => part.value === 'comparison' || i.type === part.value)
    .every(i => i.resultData === 'pre')
)
const currentStyle = computed(
  () => appearance(preview.value, role(currentTarget.value), currentTarget.value).current
)
function role(key: string) {
  return grouped.value &&
    (key === 'secondary' || axes.value.find(f => uid(f) === key)?.metricBoard.parentUid)
    ? 'secondary'
    : 'main'
}
const batchType = computed(() => !field.value && !['current', 'comparison'].includes(part.value))
const hasTypeStyle = computed(
  () => batchType.value && !!style.value[role(target.value)]?.comparison?.[part.value]
)
function inheritComparison() {
  delete style.value[role(target.value)]?.comparison?.[part.value]
  emit('render')
}
const resolved = computed(() =>
  appearance(preview.value, role(target.value), target.value, part.value)
)
const nameStyle = computed(
  () => appearance(preview.value, role(nameTarget.value), nameTarget.value).name
)
const cmp = computed(() => resolved.value.comparison)
const icon = computed(
  () => appearance(preview.value, role(iconTarget.value), iconTarget.value).icon
)
function markOf(config: TextStyle) {
  return !config.arrow ? 'none' : config.mark === 'arrow' ? 'arrowMark' : config.mark
}

const groupedMain = computed(() => grouped.value && role(iconTarget.value) === 'main')
const iconPositions = computed(() => [
  'nameLeft',
  'nameRight',
  'valueLeft',
  'valueRight',
  'left',
  'right',
  'top',
  ...(groupedMain.value ? ['groupLeft', 'groupRight'] : [])
])
watch([parts, field], ([items, selected]) => {
  if (!items.includes(part.value)) part.value = selected && items.length ? items[0] : 'comparison'
})
watch(
  grouped,
  () => {
    tab.value = 'main'
  },
  { flush: 'sync' }
)
watch(
  scope,
  () => {
    for (const selected of [currentTarget, target, nameTarget, iconTarget])
      selected.value = defaultTarget()
    part.value = 'comparison'
  },
  { flush: 'sync' }
)
watch(
  () => fields.value.map(uid),
  ids => {
    for (const selected of [currentTarget, target, nameTarget, iconTarget]) {
      if (!ids.includes(selected.value)) selected.value = defaultTarget()
    }
  }
)
watch(
  () => props.focus,
  async focus => {
    if (!focus || focus.viewId !== props.chart.id) return
    if (grouped.value && focus.uid) tab.value = role(focus.uid)
    const section = ['icon', 'dimension', 'name', 'trend'].includes(focus.part)
      ? focus.part
      : focus.part === 'sub'
      ? 'layout'
      : focus.part === 'current'
      ? 'value'
      : 'comparison'
    if (section === 'icon') iconTarget.value = focus.uid
    if (section === 'name') nameTarget.value = focus.uid
    if (section === 'value') currentTarget.value = focus.uid
    if (section === 'comparison') {
      target.value = focus.uid
      part.value = focus.part
    }
    if (section === 'dimension') sections.value = ['dimension']
    else {
      sections.value = ['metrics']
      active.value = [section]
    }
    await nextTick()
    // 展开和折叠会改变滚动目标的位置，只处理最后一次点击
    const el = panel.value?.querySelector<HTMLElement>('[data-mb-section="' + section + '"]')
    if (!el) return
    await new Promise(resolve => requestAnimationFrame(resolve))
    const transitions =
      panel.value?.getAnimations({ subtree: true }).filter(a => a instanceof CSSTransition) || []
    await Promise.allSettled(transitions.map(a => a.finished))
    if (props.focus !== focus || !el.isConnected) return
    const scroll = el.closest('.ed-scrollbar__wrap')
    if (scroll)
      scroll.scrollTop += el.getBoundingClientRect().top - scroll.getBoundingClientRect().top
    else el.scrollIntoView({ block: 'nearest' })
  },
  { immediate: true }
)
function changeTrendQuery(patch: Partial<typeof trend.value>) {
  Object.assign(trend.value, patch)
  if (board.value.trend.enabled && trend.value.timeFieldId) emit('query')
  else emit('render')
}
function changeFollow(follow: boolean) {
  const cfg = board.value
  if (cfg.secondaryTrend) cfg.secondaryTrend.followMain = follow
  else {
    const { timeFieldId, grain, resultMode, resultCount } = cfg.trend
    cfg.secondaryTrend = { followMain: follow, timeFieldId, grain, resultMode, resultCount }
  }
  if (selection.value.enabled) emit('query')
  else emit('render')
}
function commitTrendCount(value: number) {
  if (
    !followMain.value &&
    trend.value.resultMode === 'recent' &&
    trend.value.resultCount !== value
  ) {
    changeTrendQuery({ resultCount: value })
  }
}
const queueTrendCount = debounce(commitTrendCount, 400)
function inputTrendCount(value: number | null) {
  queueTrendCount.cancel()
  if (value != null && Number.isInteger(value) && value >= 1 && value <= 1000000)
    queueTrendCount(value)
}
function confirmTrendCount(value: number) {
  queueTrendCount.cancel()
  commitTrendCount(value)
}
watch([scope, trend, () => trend.value.resultMode, () => selection.value.enabled], () =>
  queueTrendCount.cancel()
)
onBeforeUnmount(() => queueTrendCount.cancel())

function updateTrend(patch: Partial<TrendSelection>) {
  const cfg = board.value
  const options = dateFields.value
  if (patch.enabled && !options.length) {
    ElMessage.warning(tr('time'))
    return
  }
  Object.assign(ensureTrendSelections(cfg, axes.value)[scope.value], patch)
  syncTrend(cfg, axes.value)
  if (patch.enabled && !trend.value.timeFieldId) {
    const compared = new Set(
      axes.value.map(f => f.metricBoard.comparison?.timeFieldId).filter(Boolean)
    )
    const shared = compared.size === 1 && options.find(f => compared.has(f.id))
    trend.value.timeFieldId = shared ? shared.id : options.length === 1 ? options[0].id : undefined
    if (yearOnly.value) trend.value.grain = 'y'
  }
  if ((patch.enabled != null || selection.value.enabled) && trend.value.timeFieldId) emit('query')
  else emit('render')
}
function change(section: 'layout' | 'dimension' | 'sub' | 'primary', key: string, value: unknown) {
  const config = (style.value[section] ??= {})
  if (value === '') delete config[key]
  else config[key] = value
  emit('render')
}
function styleFor(id: string): Appearance {
  const config = style.value
  return id === 'main' || id === 'secondary'
    ? (config[id] ??= {})
    : ((config.overrides ??= {})[id] ??= {})
}
// 独立模式使用主指标的统一配置，保留副指标配置供切回分组模式使用
const styleKey = (id: string) => (id === 'all' ? 'main' : id)
function set(section: keyof Appearance, key: string, value: unknown, id = target.value) {
  const scope = styleKey(id)
  const type = part.value === 'comparison' ? 'all' : part.value
  if (value === '') {
    const base =
      scope === 'main' || scope === 'secondary'
        ? style.value[scope]
        : style.value.overrides?.[scope]
    const config = section === 'comparison' ? base?.comparison?.[type] : base?.[section]
    if (!config) return
    if (section === 'icon') clearPalette(base)
    else {
      delete config[key]
      if (section === 'comparison' && !Object.keys(config).length) delete base.comparison[type]
      if (!Object.keys(base[section]).length) delete base[section]
    }
    if (!Object.keys(base).length) delete style.value.overrides?.[scope]
    emit('render')
    return
  }
  const base = styleFor(scope)
  if (section === 'comparison') {
    const map = (base.comparison ??= {})
    const patch =
      key === 'mark'
        ? value === 'none'
          ? { arrow: false }
          : { arrow: true, mark: value === 'arrowMark' ? 'arrow' : String(value) }
        : { [key]: value }
    map[type] = { ...map[type], ...patch }
    // 统一修改时仅让当前属性重新继承，保留各对比类型的其他属性和单指标覆盖
    if (type === 'all') {
      for (const name of parts.value) {
        if (!map[name]) continue
        for (const prop of Object.keys(patch)) delete map[name][prop]
        if (!Object.keys(map[name]).length) delete map[name]
      }
    }
  } else base[section] = { ...base[section], [key]: value }
  emit('render')
}
function setIcon(key: string, value: unknown) {
  set('icon', key, value, iconTarget.value)
}
function reset(section: keyof Appearance, ids: string[]) {
  for (const id of ids) {
    const base = style.value.overrides?.[id]
    if (section === 'icon') delete images.value?.[id]
    if (section === 'comparison' && part.value !== 'comparison') {
      delete base?.comparison?.[part.value]
      if (!Object.keys(base?.comparison || {}).length) delete base?.comparison
    } else delete base?.[section]
    if (!Object.keys(base || {}).length) delete style.value.overrides[id]
  }
  emit('render')
}
function toggleIcons(enabled: boolean) {
  if (
    enabled &&
    appearance(preview.value, role(scope.value)).icon.kind === 'none' &&
    !fields.value.some(f => {
      const kind = style.value.overrides?.[uid(f)]?.icon?.kind
      return kind && kind !== 'none'
    })
  ) {
    iconTarget.value = scope.value
    nextTick(() => iconPicker.value?.choose())
    return
  }
  editRole().icons = enabled
  emit('render')
}
function toggleIcon(enabled: boolean) {
  if (enabled && icon.value.kind === 'none') {
    iconPicker.value.choose()
    return
  }
  setIcon('enabled', enabled)
}
function applyIcon(kind: string, reference?: string) {
  const element = props.element
  const id = styleKey(iconTarget.value)
  if (reference) (element.metricBoardImages ??= {})[id] = reference
  else delete images.value?.[id]
  // 创建配置前读取原有显隐，单独换图时保留对整组显隐的继承
  const enable = !icon.value.enabled
  const base = styleFor(id)
  base.icon = { ...base.icon, kind, ...(enable ? { enabled: true } : {}) }
  editRole().icons = true
  emit('render')
}
const iconField = computed(() => axes.value.find(f => uid(f) === iconTarget.value))
const iconName = computed(() =>
  iconField.value
    ? label(iconField.value)
    : tr(
        iconTarget.value === 'secondary'
          ? 'allSub'
          : iconTarget.value === 'main'
          ? 'allMain'
          : 'all'
      )
)
const paletteMode = computed(() => iconColorMode(props.chart, icon.value))
const paletteFields = computed(() => styleFields(axes.value, iconTarget.value))
const previewColor = computed(() => iconColorFor(props.chart, icon.value, paletteFields.value[0]))
const paletteKeys = ['colorMode', 'scheme', 'color', 'follow'] as const
const paletteOverrides = computed(() =>
  paletteFields.value.filter(field => {
    const local = style.value.overrides?.[uid(field)]?.icon
    return local && paletteKeys.some(key => local[key] != null)
  })
)
function clearPalette(base: Appearance) {
  for (const key of paletteKeys) delete base.icon[key]
  if (!Object.keys(base.icon).length) delete base.icon
}
async function resetPalette() {
  const fields = paletteOverrides.value
  const ok = await ElMessageBox.confirm(
    t('chart.mb.resetPaletteConfirm', { count: fields.length }),
    tr('resetPalette'),
    { type: 'warning', confirmButtonText: t('chart.confirm'), cancelButtonText: t('chart.cancel') }
  ).then(
    () => true,
    () => false
  )
  if (!ok || fields !== paletteOverrides.value) return
  for (const field of fields) {
    const id = uid(field)
    const local = style.value.overrides[id]
    clearPalette(local)
    if (!Object.keys(local).length) delete style.value.overrides[id]
  }
  emit('render')
}
const iconImage = computed(
  () => images.value?.[iconTarget.value] || images.value?.[role(iconTarget.value)]
)
const palettes = computed(() => [
  {
    name: tr('themePalette'),
    value: 'theme',
    colors: iconPalette(props.chart)
  },
  ...COLOR_CASES
])
</script>
<template>
  <section ref="panel" class="mb-style" :class="{ 'mb-dark': themes === 'dark' }">
    <el-collapse v-model="sections" class="style-collapse">
      <metric-basic
        v-if="!mobile && !basicInChart"
        :chart="chart"
        :themes="themes"
        @render="emit('render')"
      />
      <collapse-switch-item
        v-if="!mobile && chart.xAxis?.length"
        name="dimension"
        data-mb-section="dimension"
        :title="tr('dimensionName')"
        :themes="themes"
        :model-value="dimension.visible"
        @update:model-value="v => change('dimension', 'visible', v)"
      >
        <control label="labelStyle">
          <metric-text :text="dimension" :max="36" @change="(k, v) => change('dimension', k, v)" />
        </control>
        <control
          label="align"
          kind="align"
          :options="alignOptions"
          :value="dimension.align"
          @change="v => change('dimension', 'align', v)"
        />
        <control
          label="bottomDivider"
          :value="dimension.divider"
          @change="v => change('dimension', 'divider', v)"
        />
        <control
          label="memberDivider"
          :value="dimension.memberDivider"
          @change="v => change('dimension', 'memberDivider', v)"
        />
        <control
          label="contentGap"
          kind="slider"
          :max="40"
          :value="dimension.gap"
          @change="v => change('dimension', 'gap', v)"
        />
      </collapse-switch-item>
      <el-collapse-item
        name="metrics"
        :effect="effect"
        :title="tr(mobile ? 'layout' : 'metricStyle')"
      >
        <template v-if="mobile">
          <control
            :label="layout.direction === 'column' ? 'perColumn' : 'perRow'"
            kind="count"
            :max="3"
            :value="layout.count"
            @change="v => change('layout', 'count', v)"
          />
          <control
            label="flow"
            kind="radio"
            :options="['wrap', 'scroll']"
            :value="layout.flow"
            @change="v => change('layout', 'flow', v)"
          />
        </template>
        <template v-else>
          <el-tabs v-if="grouped" v-model="tab" stretch class="mb-tabs">
            <el-tab-pane name="main" :label="tr('main')" />
            <el-tab-pane name="secondary" :label="tr('secondary')" />
          </el-tabs>
          <div class="mb-stack" data-mb-section="surface">
            <metric-surface
              :section="secondaryTab ? 'sub' : 'primary'"
              :frame="currentFrame"
              :grouped="grouped"
              :style-config="style"
              @render="emit('render')"
            />
          </div>
          <el-collapse v-model="active" class="mb-inner">
            <el-collapse-item
              name="layout"
              data-mb-section="layout"
              :effect="effect"
              :title="tr('metricLayout')"
            >
              <template v-if="secondaryTab">
                <control
                  label="relative"
                  kind="segment"
                  :options="positions"
                  :value="sub.position"
                  @change="v => change('sub', 'position', v)"
                />
                <control
                  label="direction"
                  kind="radio"
                  :options="directions"
                  :value="sub.direction"
                  @change="v => change('sub', 'direction', v)"
                />
                <control
                  :label="sub.direction === 'column' ? 'perColumn' : 'perRow'"
                  kind="count"
                  :value="sub.count"
                  @change="v => change('sub', 'count', v)"
                />
                <control
                  label="align"
                  kind="align"
                  :options="['inherit', ...alignOptions]"
                  :value="sub.align"
                  @change="v => change('sub', 'align', v)"
                />
                <control
                  label="mainGap"
                  kind="slider"
                  :max="40"
                  :value="sub.mainGap"
                  @change="v => change('sub', 'mainGap', v)"
                />
                <control
                  label="innerGap"
                  kind="slider"
                  :max="32"
                  :value="sub.innerGap"
                  @change="v => change('sub', 'innerGap', v)"
                />
                <control
                  label="subDivider"
                  :value="!!sub.divider"
                  @change="v => change('sub', 'divider', v)"
                />
                <control
                  label="innerDivider"
                  :value="sub.innerDivider"
                  @change="v => change('sub', 'innerDivider', v)"
                />
              </template>
              <template v-else>
                <control
                  label="direction"
                  kind="radio"
                  :options="directions"
                  :value="layout.direction"
                  @change="v => change('layout', 'direction', v)"
                />
                <control
                  :label="layout.direction === 'column' ? 'perColumn' : 'perRow'"
                  kind="count"
                  :max="6"
                  :value="layout.count"
                  @change="v => change('layout', 'count', v)"
                />
                <control
                  label="flow"
                  kind="radio"
                  :options="['wrap', 'scroll']"
                  :value="layout.flow"
                  @change="v => change('layout', 'flow', v)"
                />

                <control
                  :label="grouped ? 'groupGap' : 'metricGap'"
                  kind="slider"
                  :max="40"
                  :value="layout.gap"
                  @change="v => change('layout', 'gap', v)"
                />
                <control
                  label="align"
                  kind="align"
                  :options="['inherit', ...alignOptions]"
                  :value="currentFrame.align"
                  @change="v => change('primary', 'align', v)"
                />
                <control
                  label="metricDivider"
                  :caption="grouped ? 'groupDivider' : 'metricDivider'"
                  :value="layout.metricDivider"
                  @change="v => change('layout', 'metricDivider', v)"
                />
              </template>
            </el-collapse-item>
            <collapse-switch-item
              name="name"
              data-mb-section="name"
              :title="tr('name')"
              :themes="themes"
              :model-value="nameStyle.visible"
              @update:model-value="v => set('name', 'visible', v, nameTarget)"
            >
              <metric-style-target
                v-model="nameTarget"
                :fields="fields"
                :scope-id="scope"
                :config="style"
                section="name"
                @reset="ids => reset('name', ids)"
              />
              <control
                label="namePosition"
                :options="namePositions"
                :value="nameStyle.position"
                @change="v => set('name', 'position', v, nameTarget)"
              />
              <control
                label="nameGap"
                :value="nameStyle.gap"
                :max="50"
                @change="v => set('name', 'gap', v, nameTarget)"
              />
              <control label="labelStyle">
                <metric-text
                  italic
                  :text="nameStyle"
                  :max="32"
                  @change="(k, v) => set('name', k, v, nameTarget)"
                />
              </control>
            </collapse-switch-item>
            <el-collapse-item
              name="value"
              data-mb-section="value"
              :effect="effect"
              :title="tr('value')"
            >
              <metric-style-target
                v-model="currentTarget"
                :fields="fields"
                :scope-id="scope"
                :config="style"
                section="current"
                @reset="ids => reset('current', ids)"
              />
              <control label="valueStyle">
                <metric-text
                  italic
                  :text="currentStyle"
                  @change="(k, v) => set('current', k, v, currentTarget)"
                />
              </control>
              <control
                label="followUnit"
                :value="currentStyle.followUnit"
                @change="v => set('current', 'followUnit', v, currentTarget)"
              />
              <control v-if="!currentStyle.followUnit" label="unitStyle">
                <metric-text
                  label-only
                  :text="{
                    size: currentStyle.unitSize,
                    color: currentStyle.unitColor || currentStyle.color
                  }"
                  @change="
                    (k, v) =>
                      set('current', k === 'size' ? 'unitSize' : 'unitColor', v, currentTarget)
                  "
                />
              </control>
            </el-collapse-item>
            <collapse-switch-item
              name="comparison"
              data-mb-section="comparison"
              :themes="themes"
              :title="tr('comparison')"
              :model-value="roleConfig?.comparisons !== false"
              @update:model-value="toggleComparisons"
            >
              <div class="mb-stack">
                <metric-style-target
                  v-model="target"
                  :fields="fields"
                  :scope-id="scope"
                  :config="style"
                  section="comparison"
                  :part="part"
                  @reset="ids => reset('comparison', ids)"
                />
                <span v-if="!parts.length" class="mb-icon-hint">{{ tr('noComparisons') }}</span>
                <template v-else>
                  <control label="comparisonItem">
                    <el-select v-model="part" :effect="effect" size="small">
                      <el-option v-if="!field" value="comparison" :label="tr('allComparisons')" />
                      <el-option v-for="k in parts" :key="k" :value="k" :label="t('chart.' + k)" />
                    </el-select>
                  </control>
                  <el-button
                    v-if="hasTypeStyle"
                    link
                    type="primary"
                    size="small"
                    @click="inheritComparison"
                  >
                    {{ tr('inheritComparison') }}
                  </el-button>
                  <control
                    label="visible"
                    :value="cmp.visible"
                    @change="v => set('comparison', 'visible', v)"
                  />
                  <control v-if="cmp.visible" label="labelStyle">
                    <metric-text
                      :max="36"
                      :text="{ color: cmp.labelColor, size: cmp.labelSize, bold: cmp.labelBold }"
                      @change="
                        (k, v) =>
                          set(
                            'comparison',
                            k === 'size' ? 'labelSize' : k === 'bold' ? 'labelBold' : 'labelColor',
                            v
                          )
                      "
                    />
                  </control>
                  <control label="valueStyle">
                    <metric-text
                      :hide-color="!prior"
                      :text="{ ...cmp, color: cmp.other }"
                      :max="36"
                      @change="(k, v) => set('comparison', k === 'color' ? 'other' : k, v)"
                    />
                  </control>
                  <template v-if="!prior">
                    <control
                      label="arrow"
                      kind="segment"
                      :options="['triangle', 'arrowMark', 'sign', 'none']"
                      :value="markOf(cmp)"
                      @change="v => set('comparison', 'mark', v)"
                    />
                    <div class="mb-colors">
                      <label v-for="k in ['up', 'down', 'other']" :key="k"
                        >{{ tr(k) }}
                        <metric-color
                          :model-value="cmp[k]"
                          @change="v => set('comparison', k, v)"
                        />
                      </label>
                    </div>
                  </template>
                  <template v-if="part === 'comparison'">
                    <control
                      v-if="valueFields.some(f => f.metricBoard.comparison?.items.length > 1)"
                      label="direction"
                      kind="radio"
                      :options="directions"
                      :value="cmp.direction || style.comparisonDirection || 'row'"
                      @change="v => set('comparison', 'direction', v)"
                    />
                    <control
                      label="topGap"
                      :max="40"
                      :value="cmp.gap ?? style.comparisonGap ?? 6"
                      @change="v => set('comparison', 'gap', v)"
                    />
                  </template>
                </template>
              </div>
            </collapse-switch-item>
            <collapse-switch-item
              name="icon"
              data-mb-section="icon"
              :themes="themes"
              :title="tr('icon')"
              :model-value="showIcons"
              @update:model-value="toggleIcons"
            >
              <div class="mb-stack">
                <metric-style-target
                  v-model="iconTarget"
                  :fields="fields"
                  :scope-id="scope"
                  :config="style"
                  section="icon"
                  @reset="ids => reset('icon', ids)"
                />
                <control
                  v-if="showIcons"
                  label="show"
                  caption="showTarget"
                  :value="icon.enabled"
                  @change="toggleIcon"
                />
                <control v-show="showIcons && icon.enabled" label="symbol">
                  <metric-icon-picker
                    ref="iconPicker"
                    :key="iconTarget"
                    :name="iconName"
                    :color="previewColor"
                    :icon="icon"
                    :image="iconImage"
                    :themes="themes"
                    @apply="applyIcon"
                  />
                </control>
                <template v-if="showIcons && icon.enabled">
                  <control
                    label="position"
                    :options="iconPositions"
                    :value="iconPosition(icon.position, groupedMain)"
                    @change="v => setIcon('position', v)"
                  />
                  <template
                    v-if="
                      [
                        'left',
                        'right',
                        'valueLeft',
                        'valueRight',
                        'groupLeft',
                        'groupRight'
                      ].includes(icon.position)
                    "
                  >
                    <control
                      label="vertical"
                      kind="align"
                      :options="alignOptions"
                      :value="icon.align"
                      @change="v => setIcon('align', v)"
                    />
                    <control
                      label="arrange"
                      kind="segment"
                      :options="['follow', 'space']"
                      :value="icon.spread ? 'space' : 'follow'"
                      @change="v => setIcon('spread', v === 'space')"
                    />
                  </template>
                  <control
                    label="size"
                    kind="slider"
                    :min="12"
                    :max="72"
                    :value="icon.size"
                    @change="v => setIcon('size', v)"
                  />
                  <control
                    label="gap"
                    kind="slider"
                    :max="32"
                    :value="icon.gap"
                    @change="v => setIcon('gap', v)"
                  />
                  <control
                    label="shape"
                    kind="segment"
                    :options="['plain', 'tint', 'solid']"
                    :value="icon.shape"
                    @change="v => setIcon('shape', v)"
                  />
                  <control
                    v-if="icon.shape !== 'plain'"
                    label="radius"
                    kind="slider"
                    :max="36"
                    :value="icon.radius"
                    @change="v => setIcon('radius', v)"
                  />
                  <template v-if="icon.kind !== 'image' || icon.shape !== 'plain'">
                    <control
                      label="palette"
                      :options="
                        chart.xAxis?.length
                          ? ['theme', 'series', 'dimension', 'custom']
                          : ['theme', 'series', 'custom']
                      "
                      :value="paletteMode"
                      @change="v => setIcon('colorMode', v)"
                    />
                    <control
                      v-if="paletteMode === 'series' || paletteMode === 'dimension'"
                      label="scheme"
                    >
                      <el-select
                        :effect="effect"
                        size="small"
                        :model-value="icon.scheme"
                        @change="v => setIcon('scheme', v)"
                      >
                        <el-option
                          v-for="p in palettes"
                          :key="p.value"
                          :label="p.name"
                          :value="p.value"
                        >
                          <div class="mb-palette">
                            {{ p.name
                            }}<span
                              ><i
                                v-for="(color, i) in p.colors.slice(0, 6)"
                                :key="i"
                                :style="{ backgroundColor: color }"
                            /></span>
                          </div>
                        </el-option>
                      </el-select>
                    </control>
                    <control
                      v-else-if="paletteMode === 'custom'"
                      label="color"
                      kind="color"
                      :value="previewColor"
                      @change="v => setIcon('color', v)"
                    />
                    <div
                      v-if="paletteOverrides.length && !iconField"
                      class="mb-icon-hint mb-palette-hint"
                    >
                      <span>{{
                        t('chart.mb.paletteOverride', {
                          names: paletteOverrides.map(label).join(tr('nameSeparator'))
                        })
                      }}</span>
                      <el-button link type="primary" size="small" @click="resetPalette">
                        {{ tr('resetPalette') }}
                      </el-button>
                    </div>
                  </template>
                </template>
              </div>
            </collapse-switch-item>
            <collapse-switch-item
              name="trend"
              data-mb-section="trend"
              :title="tr('trend')"
              :themes="themes"
              :model-value="selection.enabled"
              @update:model-value="v => updateTrend({ enabled: v })"
            >
              <el-checkbox
                v-if="secondaryTab"
                :effect="effect"
                size="small"
                :model-value="followMain"
                @change="v => changeFollow(!!v)"
                >{{ tr('followMainTime') }}</el-checkbox
              >
              <control label="dateField"
                ><el-select
                  :effect="effect"
                  size="small"
                  :disabled="followMain"
                  v-model="trend.timeFieldId"
                  :placeholder="tr('time')"
                  @change="changeTrendQuery(yearOnly ? { grain: 'y' } : {})"
                  ><el-option
                    v-for="f in dateFields"
                    :key="f.id"
                    :label="f.name"
                    :value="f.id" /></el-select
              ></control>
              <div
                v-if="selection.enabled && !trend.timeFieldId"
                class="mb-empty-trend"
                role="status"
              >
                {{ tr(followMain ? 'chooseMainTrendDate' : 'chooseTrendDate') }}
              </div>
              <control label="trendGrain">
                <el-select
                  :effect="effect"
                  size="small"
                  :disabled="followMain"
                  :model-value="trend.grain || 'y_M_d'"
                  @change="v => changeTrendQuery({ grain: v })"
                >
                  <el-option
                    v-for="(caption, key) in trendGrains"
                    :disabled="yearOnly && key !== 'y'"
                    :key="key"
                    :value="key"
                    :label="tr(caption)"
                  />
                </el-select>
              </control>
              <control label="trendRange">
                <div class="mb-trend-range">
                  <el-radio-group
                    :effect="effect"
                    size="small"
                    :disabled="followMain"
                    :model-value="trend.resultMode || 'all'"
                    @change="
                      v =>
                        changeTrendQuery({
                          resultMode: v,
                          resultCount: trend.resultCount ?? defaultTrendCount
                        })
                    "
                  >
                    <el-radio :effect="effect" label="all">{{
                      t('chart.result_mode_all')
                    }}</el-radio>
                    <el-radio :effect="effect" label="recent">{{ tr('recent') }}</el-radio>
                  </el-radio-group>
                  <!-- 数字框只在挂载时同步 aria-disabled -->
                  <el-input-number
                    :key="!followMain && trend.resultMode === 'recent'"
                    :effect="effect"
                    size="small"
                    :controls="false"
                    :min="1"
                    :max="1000000"
                    :step-strictly="true"
                    :value-on-clear="defaultTrendCount"
                    :disabled="followMain || trend.resultMode !== 'recent'"
                    :model-value="trend.resultCount ?? defaultTrendCount"
                    @input="inputTrendCount"
                    @change="confirmTrendCount"
                  />
                  <span>{{ trendUnit }}</span>
                </div>
              </control>
              <control
                label="chartType"
                :options="['area', 'line', 'bar']"
                :value="trendStyle.kind"
                @change="v => setTrendStyle('kind', v)"
              />
              <control label="showMetrics">
                <el-select
                  :effect="effect"
                  size="small"
                  :model-value="selection.chosen ? 'chosen' : 'all'"
                  @change="v => updateTrend({ chosen: v === 'chosen' })"
                >
                  <el-option
                    value="all"
                    :label="tr(scope === 'all' ? 'all' : secondaryTab ? 'allSub' : 'allMain')"
                  />
                  <el-option value="chosen" :label="tr('chosen')" />
                </el-select>
              </control>
              <el-checkbox-group
                v-if="selection.chosen"
                :model-value="selection.uids"
                class="mb-choices"
                @change="v => updateTrend({ uids: v.map(String) })"
              >
                <el-checkbox
                  :effect="effect"
                  v-for="f in fields"
                  :key="uid(f)"
                  :value="uid(f)"
                  :label="uid(f)"
                  :title="label(f)"
                  >{{ label(f) }}</el-checkbox
                >
              </el-checkbox-group>
              <div
                v-if="
                  selection.enabled &&
                  selection.chosen &&
                  !fields.some(f => selection.uids.includes(uid(f)))
                "
                class="mb-empty-trend"
                role="status"
              >
                {{ tr('emptyTrend') }}
              </div>
              <control
                label="tips"
                :value="trendStyle.tooltip"
                @change="v => setTrendStyle('tooltip', v)"
              />
              <control
                label="color"
                kind="color"
                :value="trendStyle.color"
                @change="v => setTrendStyle('color', v)"
              />
              <control
                label="height"
                :min="20"
                :max="160"
                :value="trendStyle.height"
                @change="v => setTrendStyle('height', v)"
              />
            </collapse-switch-item>
          </el-collapse>
        </template>
      </el-collapse-item>
    </el-collapse>
  </section>
</template>
<style scoped lang="less">
.mb-style {
  min-width: 0;
  font-size: 12px;
  :deep(.ed-collapse-item__content),
  .mb-stack {
    display: grid;
    grid-template-columns: minmax(0, 1fr);
    gap: 8px;
    font-size: 12px;
  }
  :deep(.ed-collapse-item__content) {
    padding: 12px 8px !important;
  }
  .mb-inner {
    border: 0;
    border-top: 1px solid var(--mb-border);
    padding-top: 6px;
    :deep(.ed-collapse-item__header) {
      background: transparent !important;
      border: 0 !important;
      padding-left: 0;
    }
    :deep(.ed-collapse-item__wrap) {
      border: 0;
    }
    :deep(.ed-collapse-item__content) {
      padding: 6px 0 12px !important;
    }
    :deep(.collapse-header) {
      min-width: 0;
      padding-right: 0;
    }
  }
  .mb-trend-range {
    display: flex;
    padding-right: 4px;
    align-items: center;
    gap: 4px;
    width: 100%;
    .ed-radio {
      margin-right: 8px;
    }
    .ed-input-number {
      flex: 1;
      min-width: 48px;
    }
  }
  .mb-tabs {
    // 与组合图一致，抵消折叠面板顶部留白
    margin-top: -12px;
  }
  :deep(.mb-tabs .ed-tabs__header) {
    border-top: none !important;
    margin: 0;
    padding: 0 8px;
  }
  :deep(.mb-tabs .ed-tabs__item) {
    font-size: 12px;
    height: 34px;
  }
}
.mb-icon-hint {
  color: var(--ed-text-color-secondary, #646a73);
  line-height: 18px;
}
.mb-palette-hint {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  span {
    max-height: 72px;
    overflow: auto;
    overflow-wrap: anywhere;
  }
  button {
    margin-left: auto;
  }
}
.mb-colors,
.mb-colors label {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.mb-colors {
  justify-content: space-between;
  label {
    flex-direction: column;
    gap: 4px;
  }
}
.mb-palette {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  span {
    display: flex;
  }
  i {
    width: 10px;
    height: 14px;
  }
}
.mb-empty-trend {
  color: var(--ed-color-warning);
  line-height: 18px;
}
.mb-choices {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px 10px;
  padding: 10px 8px;
  border: 1px solid var(--mb-border);
  border-radius: 4px;
  max-height: 160px;
  overflow-y: auto;
  .ed-checkbox {
    min-width: 0;
    margin: 0;
    height: 22px;
  }
  :deep(.ed-checkbox__label) {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    font-size: 12px;
  }
}
.mb-stack input {
  max-width: 100%;
}
</style>
