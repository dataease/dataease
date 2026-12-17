<script setup lang="ts">
import { ref, watch, computed, nextTick, provide } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import MetricIconPicker from './MetricIconPicker.vue'
import { iconColorFor, iconColorMode, iconPalette } from './symbols'
import { COLOR_CASES } from '@/views/chart/components/editor/util/chart'
import CollapseSwitchItem from '@/components/collapse-switch-item/src/CollapseSwitchItem.vue'
import {
  styleFields,
  subLayout,
  orderedComparisons,
  trendScope,
  trendGrains,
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
import MetricThreshold from './MetricThreshold.vue'

const props = defineProps<{
  chart: ChartObj
  element: { metricBoardImages?: Record<string, string> }
  dates: Axis[]
  themes: EditorTheme
  mobile?: boolean
  advanced?: boolean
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
const grouped = computed(() => board.value.mode === 'grouped')
const style = computed(() => props.chart.customAttr.metricBoard)
const layout = computed(() => ({ ...defaults.layout, ...style.value.layout }))
const dimension = computed(() => ({ ...defaults.dimension, ...style.value.dimension }))
const sub = computed(() => subLayout(style.value.sub))
const trend = computed(() => board.value.trend)
const trendStyle = computed(() => ({ ...defaults.trend, ...style.value.trend }))
const dateFields = computed(() => props.dates.filter(f => f.deType === 1 && !f['desensitized']))
const active = ref(props.advanced ? ['rules'] : ['layout', 'value'])
const defaultTarget = () => (grouped.value ? 'main' : 'all')
const target = ref(defaultTarget())
const nameTarget = ref(defaultTarget())
const iconTarget = ref(defaultTarget())
const iconPicker = ref<InstanceType<typeof MetricIconPicker>>()
const part = ref('current')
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
const valueSection = computed(() => (part.value === 'current' ? 'current' : 'comparison'))
function role(key: string) {
  return grouped.value &&
    (key === 'secondary' || axes.value.find(f => uid(f) === key)?.metricBoard.parentUid)
    ? 'secondary'
    : 'main'
}
const main = computed(() => appearance(style.value, 'main'))
const secondary = computed(() => appearance(style.value, 'secondary'))
const batchType = computed(() => !field.value && !['current', 'comparison'].includes(part.value))
const hasTypeStyle = computed(
  () => batchType.value && !!style.value[role(target.value)]?.comparison?.[part.value]
)
function inheritComparison() {
  delete style.value[role(target.value)]?.comparison?.[part.value]
  emit('render')
}
const resolved = computed(() =>
  appearance(style.value, role(target.value), target.value, part.value)
)
const nameStyle = computed(
  () => appearance(style.value, role(nameTarget.value), nameTarget.value).name
)
const cmp = computed(() => resolved.value.comparison)
const icon = computed(() => appearance(style.value, role(iconTarget.value), iconTarget.value).icon)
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
function selectPart(section: string) {
  if (section === valueSection.value) return
  part.value = section === 'comparison' && field.value ? parts.value[0] : section
}
watch(parts, items => {
  if (part.value === 'current' || items.includes(part.value)) return
  part.value = !items.length ? 'current' : field.value ? items[0] : 'comparison'
})
watch([grouped, () => axes.value.map(uid)], ([mode, ids], [oldMode]) => {
  for (const selected of [target, nameTarget, iconTarget]) {
    if (
      mode !== oldMode ||
      (!ids.includes(selected.value) && !['all', 'main', 'secondary'].includes(selected.value))
    )
      selected.value = defaultTarget()
  }
  if (mode !== oldMode) part.value = 'current'
})
watch(
  () => props.focus,
  async focus => {
    if (!focus || focus.viewId !== props.chart.id) return
    const section = props.advanced
      ? 'rules'
      : ['icon', 'dimension', 'name', 'sub', 'trend'].includes(focus.part)
      ? focus.part
      : 'value'
    if (section === 'icon') iconTarget.value = focus.uid
    if (section === 'name') nameTarget.value = focus.uid
    if (section === 'value') {
      target.value = focus.uid
      part.value = focus.part
    }
    active.value = [section]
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
function toggleTrend(enabled: boolean) {
  if (enabled && !dateFields.value.length) {
    ElMessage.warning(tr('time'))
    return
  }
  trend.value.enabled = enabled
  if (enabled && !trend.value.timeFieldId) {
    const compared = new Set(
      axes.value.map(f => f.metricBoard.comparison?.timeFieldId).filter(Boolean)
    )
    const options = dateFields.value
    const shared = compared.size === 1 && options.find(f => compared.has(f.id))
    trend.value.timeFieldId = shared ? shared.id : options.length === 1 ? options[0].id : undefined
    if (!trend.value.timeFieldId) return
  }
  emit('query')
}
function change(
  section: keyof Pick<BoardAttr, 'layout' | 'dimension' | 'sub' | 'trend'>,
  key: string,
  value: unknown
) {
  style.value[section] = { ...style.value[section], [key]: value }
  emit('render')
}
function toggleBackground(value: boolean) {
  const color = layout.value.background || layout.value.savedBackground || '#f5f7fa'
  style.value.layout = {
    ...style.value.layout,
    background: value ? color : '',
    savedBackground: value ? undefined : color,
    padding: layout.value.padding
  }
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
  const base = styleFor(styleKey(id))
  if (section === 'comparison') {
    const map = (base.comparison ??= {})
    const type = part.value === 'comparison' ? 'all' : part.value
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
  // 关闭只隐藏，已有统一配置或单指标配置时可直接恢复
  if (
    enabled &&
    main.value.icon.kind === 'none' &&
    secondary.value.icon.kind === 'none' &&
    !Object.values(style.value.overrides || {}).some(
      item => item.icon?.kind && item.icon.kind !== 'none'
    )
  ) {
    iconPicker.value.choose()
    return
  }
  style.value.icons = enabled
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
  style.value.icons = true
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
    for (const key of paletteKeys) delete local.icon[key]
    if (!Object.keys(local.icon).length) delete local.icon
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
    <el-collapse v-model="active" class="style-collapse">
      <el-collapse-item
        v-if="advanced"
        name="rules"
        data-mb-section="rules"
        :effect="effect"
        :title="tr('thresholds')"
      >
        <metric-threshold :chart="chart" :focus="focus" :effect="effect" @render="emit('render')" />
      </el-collapse-item>
      <template v-else>
        <el-collapse-item name="layout" :effect="effect" :title="tr('layout')">
          <control
            v-if="!mobile"
            label="direction"
            kind="radio"
            :options="directions"
            :value="layout.direction"
            @change="v => change('layout', 'direction', v)"
          />
          <control
            :label="layout.direction === 'column' ? 'perColumn' : 'perRow'"
            kind="count"
            :max="mobile ? 3 : 6"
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
          <template v-if="!mobile">
            <control
              v-for="k in ['align', 'vertical']"
              :key="k"
              :label="k"
              kind="align"
              :options="alignOptions"
              :value="layout[k]"
              @change="v => change('layout', k, v)"
            />
            <control
              :label="grouped ? 'groupGap' : 'metricGap'"
              kind="slider"
              :max="40"
              :value="layout.gap"
              @change="v => change('layout', 'gap', v)"
            />
            <control
              label="namePosition"
              :options="namePositions"
              :value="main.name.position"
              @change="v => set('name', 'position', v, 'main')"
            />
            <div class="mb-decoration">
              <el-checkbox
                :effect="effect"
                size="small"
                :model-value="layout.divider"
                @change="v => change('layout', 'divider', !!v)"
                >{{ tr('divider') }}</el-checkbox
              >
              <el-checkbox
                :effect="effect"
                size="small"
                :model-value="!!layout.background"
                @change="v => toggleBackground(!!v)"
                >{{ tr('background') }}</el-checkbox
              >
              <el-color-picker
                is-custom
                :effect="effect"
                v-if="layout.background"
                size="small"
                show-alpha
                :model-value="layout.background"
                @change="v => change('layout', 'background', v || '')"
              />
            </div>
            <template v-if="layout.background">
              <control
                v-for="key in ['radius', 'padding']"
                :key="key"
                :label="key"
                kind="slider"
                :max="32"
                :value="layout[key]"
                @change="v => change('layout', key, v)"
              />
            </template>
          </template>
        </el-collapse-item>
        <template v-if="!mobile">
          <collapse-switch-item
            v-if="chart.xAxis?.length"
            name="dimension"
            data-mb-section="dimension"
            :title="tr('dimensionName')"
            :themes="themes"
            :model-value="dimension.visible"
            @update:model-value="v => change('dimension', 'visible', v)"
          >
            <metric-text
              :text="dimension"
              :max="36"
              @change="(k, v) => change('dimension', k, v)"
            />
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
              label="contentGap"
              kind="slider"
              :max="40"
              :value="dimension.gap"
              @change="v => change('dimension', 'gap', v)"
            />
          </collapse-switch-item>
          <el-collapse-item name="name" data-mb-section="name" :title="tr('name')" :effect="effect">
            <metric-style-target
              v-model="nameTarget"
              :fields="axes"
              :grouped="grouped"
              :config="style"
              section="name"
              @reset="ids => reset('name', ids)"
            />
            <control
              label="visible"
              :value="nameStyle.visible"
              @change="v => set('name', 'visible', v, nameTarget)"
            />
            <control
              label="nameGap"
              :value="nameStyle.gap"
              :max="50"
              @change="v => set('name', 'gap', v, nameTarget)"
            />
            <metric-text
              italic
              :text="nameStyle"
              :max="32"
              @change="(k, v) => set('name', k, v, nameTarget)"
            />
          </el-collapse-item>
          <el-collapse-item
            name="value"
            data-mb-section="value"
            :effect="effect"
            :title="tr('value')"
          >
            <div class="mb-stack">
              <metric-style-target
                v-model="target"
                :fields="axes"
                :grouped="grouped"
                :config="style"
                :section="valueSection"
                :part="part"
                @reset="ids => reset(valueSection, ids)"
              />
              <control v-if="parts.length" label="valuePart">
                <div class="mb-segments">
                  <button
                    type="button"
                    v-for="k in ['current', 'comparison']"
                    :key="k"
                    :aria-pressed="valueSection === k"
                    @click="selectPart(k)"
                  >
                    {{ tr(k) }}
                  </button>
                </div>
              </control>
              <control v-if="part !== 'current'" label="comparisonItem">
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
              <template v-if="part === 'current'">
                <metric-text
                  italic
                  :text="resolved.current"
                  @change="(k, v) => set('current', k, v)"
                />
                <control
                  label="followUnit"
                  :value="resolved.current.followUnit"
                  @change="v => set('current', 'followUnit', v)"
                />
                <control v-if="!resolved.current.followUnit" label="unitStyle">
                  <metric-text
                    label-only
                    :text="{ size: resolved.current.unitSize, color: resolved.current.unitColor }"
                    @change="(k, v) => set('current', k === 'size' ? 'unitSize' : 'unitColor', v)"
                  />
                </control>
              </template>
              <template v-else>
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
                      <el-color-picker
                        is-custom
                        :effect="effect"
                        size="small"
                        show-alpha
                        :model-value="cmp[k]"
                        @change="v => set('comparison', k, v || '')"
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
          </el-collapse-item>
          <collapse-switch-item
            name="icon"
            data-mb-section="icon"
            :themes="themes"
            :title="tr('icon')"
            :model-value="style.icons !== false"
            @update:model-value="toggleIcons"
          >
            <div class="mb-stack">
              <div class="mb-icon-hint">{{ tr('iconHint') }}</div>
              <metric-style-target
                v-model="iconTarget"
                :fields="axes"
                :grouped="grouped"
                :config="style"
                section="icon"
                @reset="ids => reset('icon', ids)"
              />
              <control
                v-if="style.icons !== false"
                label="show"
                caption="showTarget"
                :value="icon.enabled"
                @change="toggleIcon"
              />
              <control v-show="style.icons !== false && icon.enabled" label="symbol">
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
              <template v-if="style.icons !== false && icon.enabled">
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
                    @change="v => setIcon('color', v || defaults.icon.color)"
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
          <el-collapse-item
            v-if="grouped"
            name="sub"
            data-mb-section="sub"
            :title="tr('subLayout')"
            :effect="effect"
          >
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
              label="namePosition"
              :options="namePositions"
              :value="secondary.name.position"
              @change="v => set('name', 'position', v, 'secondary')"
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
            <div class="mb-decoration">
              <el-checkbox
                :effect="effect"
                size="small"
                :model-value="!!sub.background"
                @change="v => change('sub', 'background', v ? '#3370ff14' : '')"
                >{{ tr('background') }}</el-checkbox
              >
              <el-color-picker
                v-if="sub.background"
                is-custom
                :effect="effect"
                size="small"
                show-alpha
                :model-value="sub.background"
                @change="v => change('sub', 'background', v || '')"
              />
            </div>
            <template v-if="sub.background">
              <control
                v-for="key in ['radius', 'padding']"
                :key="key"
                :label="key"
                kind="slider"
                :max="32"
                :value="sub[key]"
                @change="v => change('sub', key, v)"
              />
            </template>
          </el-collapse-item>
          <collapse-switch-item
            name="trend"
            data-mb-section="trend"
            :title="tr('trend')"
            :themes="themes"
            :model-value="trend.enabled"
            @update:model-value="toggleTrend"
          >
            <control label="dateField"
              ><el-select
                :effect="effect"
                size="small"
                v-model="trend.timeFieldId"
                :placeholder="tr('time')"
                @change="emit('query')"
                ><el-option
                  v-for="f in dateFields"
                  :key="f.id"
                  :label="f.name"
                  :value="f.id" /></el-select
            ></control>
            <div v-if="trend.enabled && !trend.timeFieldId" class="mb-empty-trend" role="status">
              {{ tr('chooseTrendDate') }}
            </div>
            <control label="trendGrain">
              <el-select
                :effect="effect"
                size="small"
                :model-value="trend.grain || 'y_M_d'"
                @change="
                  v => {
                    trend.grain = v
                    if (trend.enabled && trend.timeFieldId) emit('query')
                  }
                "
              >
                <el-option
                  v-for="(caption, key) in trendGrains"
                  :key="key"
                  :value="key"
                  :label="tr(caption)"
                />
              </el-select>
            </control>
            <control
              label="chartType"
              :options="['area', 'line', 'bar']"
              :value="trendStyle.kind"
              @change="v => change('trend', 'kind', v)"
            />
            <control label="showMetrics">
              <el-select
                :effect="effect"
                size="small"
                :model-value="trendScope(board)"
                @change="
                  v => {
                    trend.scope = v
                    if (trend.enabled) emit('query')
                  }
                "
              >
                <el-option v-if="grouped" value="main" :label="tr('allMain')" />
                <el-option v-if="grouped" value="sub" :label="tr('allSub')" />
                <el-option value="all" :label="tr('all')" /><el-option
                  value="chosen"
                  :label="tr('chosen')"
                />
              </el-select>
            </control>
            <el-checkbox-group
              v-if="trend.scope === 'chosen'"
              v-model="trend.uids"
              class="mb-choices"
              @change="trend.enabled && emit('query')"
            >
              <el-checkbox
                :effect="effect"
                v-for="f in axes"
                :key="uid(f)"
                :value="uid(f)"
                :label="uid(f)"
                :title="label(f)"
                >{{ label(f) }}</el-checkbox
              >
            </el-checkbox-group>
            <div
              v-if="
                trend.enabled &&
                trend.scope === 'chosen' &&
                !axes.some(f => trend.uids?.includes(uid(f)))
              "
              class="mb-empty-trend"
              role="status"
            >
              {{ tr('emptyTrend') }}
            </div>
            <control
              label="tips"
              :value="trendStyle.tooltip"
              @change="v => change('trend', 'tooltip', v)"
            />
            <control
              label="color"
              kind="color"
              :value="trendStyle.color"
              @change="v => change('trend', 'color', v)"
            />
            <control
              label="height"
              :min="20"
              :max="160"
              :value="trendStyle.height"
              @change="v => change('trend', 'height', v)"
            />
          </collapse-switch-item>
        </template>
      </template>
    </el-collapse>
  </section>
</template>
<style scoped lang="less">
.mb-style {
  min-width: 0;
  font-size: 12px;
  --mb-border: var(--ed-border-color, #dee0e3);
  --mb-bg: var(--ed-fill-color-light, #f2f3f5);
  --mb-selected: var(--ed-bg-color, #fff);
  --mb-accent: var(--ed-color-primary, #3370ff);
  &.mb-dark {
    --mb-border: #444b58;
    --mb-bg: #262b34;
    --mb-selected: #383e49;
    color: #dee0e3;
  }
  :deep(.ed-collapse-item__content),
  .mb-stack {
    display: grid;
    grid-template-columns: minmax(0, 1fr);
    gap: 10px;
    font-size: 12px;
  }
  :deep(.ed-collapse-item__content) {
    padding: 12px 8px !important;
  }
  :deep(.mb-buttons),
  :deep(.mb-segments) {
    display: flex;
    align-items: center;
    gap: 7px;
    button {
      display: grid;
      place-items: center;
      flex: none;
      padding: 0;
      height: 28px;
      width: 28px;
      background: none;
      border: 1px solid var(--mb-border);
      border-radius: 4px;
      cursor: pointer;
      color: inherit;
      font-size: 14px;
      &:hover,
      &[aria-pressed='true'] {
        border-color: var(--mb-accent);
        color: var(--mb-accent);
      }
      svg {
        width: 16px;
        height: 16px;
      }
    }
  }
  :deep(.mb-segments) {
    background: var(--mb-bg);
    border-radius: 5px;
    padding: 2px;
    gap: 2px;
    flex-wrap: wrap;
    button {
      flex: 1 0 auto;
      width: auto;
      padding: 0 2px;
      border: 0;
      height: 24px;
      font-size: 12px;
      &[aria-pressed='true'] {
        background: var(--mb-selected);
        box-shadow: 0 1px 3px #0001;
      }
    }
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
.mb-decoration,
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
.mb-decoration .ed-checkbox {
  margin-right: 0;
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
