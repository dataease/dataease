<script setup lang="ts">
import { computed, ref, shallowRef, triggerRef, nextTick, watch, type CSSProperties } from 'vue'
import { useElementSize } from '@vueuse/core'
import { cloneDeep } from 'lodash-es'
import { ElMessage } from 'element-plus-secondary'
import { useChartDataLoader } from '@/hooks/web/useChartDataLoader'
import { useLatestQuery } from '@/hooks/web/useQueryScope'
import { provideChartRuntimeCache } from '@/hooks/web/useChartRuntimeCache'
import { useEmitt } from '@/hooks/web/useEmitt'
import { useI18n } from '@/hooks/web/useI18n'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import ChartError from '@/views/chart/components/views/components/ChartError.vue'
import ViewTrackBar from '@/components/visualization/ViewTrackBar.vue'
import MetricValue from './MetricValue.vue'
import { useMetricPrimaryColor } from './symbols'
import MetricOverflowTip from './MetricOverflowTip.vue'
import MetricSubGrid from './MetricSubGrid.vue'
import MetricDecoration from './MetricDecoration.vue'
import MetricTrendWarning, { type TrendLimit } from './MetricTrendWarning.vue'
import {
  legacyMetricThreshold,
  orderedComparisons,
  metricTracks,
  boardStyle,
  trendScope,
  trendTime,
  trendSelection,
  type MetricScope,
  iconsVisible,
  syncTrend,
  uid,
  groupsOf,
  keyOf,
  appearance,
  isGroupPosition,
  type ComparisonDetail,
  type Decoration
} from './model'

interface Result {
  tableRow: Record<string, number | string>[]
  fields: ChartViewField[]
  metricBoardComparisonDetails?: Record<string, ComparisonDetail>
  metricBoardComparisonReasons?: Record<string, Record<string, string>>
  metricBoardNullRow?: number
  metricBoardInvalidDate?: boolean
  metricBoardWarning?: string
  metricBoardTrendLimit?: TrendLimit
  metricBoardSecondary?: Result['metricBoard']
  metricBoard?: { uids: string[]; series: string[][][] }
}
const props = defineProps<{
  view: ChartObj
  element: { metricBoardImages?: Record<string, string> }
  scale: number
  themes: string
  editing: boolean
  showPosition: string
  fontFamily?: string
  commonParams?: { eventEnable?: boolean; eventType?: string }
}>()
const emit = defineEmits(['onPointClick', 'onJumpClick', 'onDrillFilters', 'onComponentEvent'])
const { t } = useI18n()
const { emitter } = useEmitt()
const store = dvMainStoreWithOut()
const tooltipEffect = computed(() => (props.themes === 'light' ? 'light' : 'dark'))
const tooltipWidth = computed(() => (store.mobileInPc && !store.inMobile ? '270px' : '500px'))
const runtime = provideChartRuntimeCache(
  () => props.view as unknown as Chart,
  () => props.showPosition
)
const loadChartData = useChartDataLoader()
const query = useLatestQuery('chart-data')
const error = ref('')
const showEmpty = ref(false)
const data = shallowRef<Result>()
const chart = shallowRef(props.view)
const conditions = computed(() => {
  const threshold = legacyMetricThreshold(chart.value) ?? chart.value.senior.threshold
  const groups = new Map<string, (Threshold & { fieldId: string })[]>()
  if (threshold?.enable) {
    // 与基础柱状图一致，同一字段取最后一组，组内按配置顺序匹配
    for (const { fieldId, conditions } of threshold.lineThreshold ?? []) {
      groups.set(
        fieldId,
        conditions.map(item => ({ ...item, fieldId }))
      )
    }
  }
  return groups
})
const rows = computed(() => data.value?.tableRow || [])
const series = computed(() => data.value?.metricBoard)
const secondarySeries = computed(() => data.value?.metricBoardSecondary ?? series.value)
const trendWarning = computed(
  () => chart.value.senior.metricBoard?.trend?.enabled && data.value?.metricBoardWarning
)
const dim = computed(() => chart.value.xAxis?.[0])
const groups = computed(() =>
  groupsOf(chart.value.yAxis || [], chart.value.senior.metricBoard?.mode === 'independent')
)
const primaryColor = useMetricPrimaryColor()
const style = computed(() =>
  boardStyle(chart.value.customAttr, props.themes === 'dark', primaryColor.value, !!dim.value)
)
const layout = computed(() => style.value.layout)
const sub = computed(() => style.value.sub)
const dimension = computed(() => style.value.dimension)
const groupIcons = computed(() => {
  if (chart.value.senior.metricBoard.mode !== 'grouped' || !iconsVisible(style.value, 'main'))
    return []
  return groups.value.map(([field]) => {
    const { icon } = appearance(style.value, 'main', uid(field))
    return icon.enabled && isGroupPosition(icon.position) ? icon : undefined
  })
})
// 只有单组维度卡片的图标可以跨越维度标题，多组时各自跟随所属主指标
const regionIcon = computed(() =>
  dim.value && groups.value.length === 1 ? groupIcons.value[0] : undefined
)
const px = (n: number) => n * props.scale + 'px'
const renderChart = (view: ChartObj) => {
  chart.value = view
  if (data.value?.fields) {
    const keys = [
      ...view.xAxis.map(f => f.dataeaseName),
      ...view.yAxis.flatMap(f => [
        keyOf(f),
        ...orderedComparisons(f.metricBoard.comparison?.items).map(item => keyOf(f, item.type))
      ])
    ]
    const order = new Map(keys.map((key, index) => [key, index]))
    data.value.fields.sort((a, b) => order.get(a.dataeaseName) - order.get(b.dataeaseName))
  }
  return nextTick()
}
/**
 * 只记录已展示结果对应的查询条件，连续修改时以最后一次成功响应为准
 */
function queryState(view: ChartObj) {
  const cfg = view.senior.metricBoard
  const time = (secondary: boolean) => {
    const t = trendTime(cfg, secondary)
    return [t.timeFieldId, t.grain || 'y_M_d', t.resultMode === 'recent' ? t.resultCount : null]
  }
  const main = time(false)
  const secondary = time(true)
  return {
    base: JSON.stringify([
      view.tableId,
      cfg.mode,
      view.xAxis,
      view.yAxis,
      view.customFilter,
      view['chartExtRequest'],
      view['calParams'] ?? [],
      view.drillFields,
      view.resultMode,
      view.resultCount,
      view['sortPriority']
    ]),
    combined: cfg.mode === 'independent' || JSON.stringify(main) === JSON.stringify(secondary),
    main: JSON.stringify([main, trendSelection(cfg, view.yAxis, 'main')]),
    secondary: JSON.stringify([secondary, trendSelection(cfg, view.yAxis, 'secondary')])
  }
}
let displayed: ReturnType<typeof queryState>

function trendRequest(view: ChartObj, state: ReturnType<typeof queryState>) {
  if (!rows.value.length || displayed?.base !== state.base || view['dataFrom'] === 'template')
    return
  const dimension = view.xAxis[0]
  const members = dimension ? rows.value.map(row => row[dimension.dataeaseName]) : []
  // 明细把空字符串与空值显示为同一值，不能据此还原精确的成员条件
  if (
    members.some(key => typeof key !== 'string' || !key) ||
    new Set(members).size !== members.length
  )
    return
  let scope: MetricScope = 'all'
  if (!state.combined && !data.value.metricBoardWarning && !data.value.metricBoardInvalidDate) {
    if (displayed.main === state.main) scope = 'secondary'
    else if (displayed.secondary === state.secondary) scope = 'main'
  }
  return { scope, members }
}

function mergeTrends(previous: Result, patch: Partial<Result>, scope: MetricScope): Result {
  const result = {
    ...previous,
    metricBoardInvalidDate: patch.metricBoardInvalidDate,
    metricBoardWarning: patch.metricBoardWarning,
    metricBoardTrendLimit: patch.metricBoardTrendLimit
  }
  if (scope === 'secondary') {
    result.metricBoardSecondary = patch.metricBoard ?? { uids: [], series: [] }
  } else {
    result.metricBoard = patch.metricBoard
    result.metricBoardSecondary =
      scope === 'main'
        ? previous.metricBoardSecondary ?? previous.metricBoard
        : patch.metricBoardSecondary
  }
  return result
}

function clearData() {
  displayed = undefined
  data.value = undefined
  selected.value = undefined
  runtime.setDetails({ data: undefined })
  if (runtime.publishToStore) store.setViewDataDetails(props.view.id, { data: undefined })
}
function invalidateQuery() {
  query.invalidate()
  showEmpty.value = false
}
// 先清掉上次聚合的结果，再由编辑器发起新查询，避免旧明细按新布局重复展开
watch(
  [() => props.view.tableId, () => props.view.id, () => props.view.xAxis?.[0]?.id],
  () => {
    invalidateQuery()
    clearData()
    error.value = ''
  },
  { flush: 'sync' }
)
async function calcData(view: ChartObj & { metricTrendOnly?: boolean }, done?: () => void) {
  const request = query.start()
  let partial: ReturnType<typeof trendRequest>
  showEmpty.value = false
  try {
    error.value = ''
    if (!view.yAxis.length || (!view.tableId && view['dataFrom'] !== 'template')) {
      clearData()
      return
    }
    const { metricTrendOnly, ...source } = view
    const payload = cloneDeep(source)
    const config = payload.senior.metricBoard
    syncTrend(config, payload.yAxis)
    if (config.trend?.enabled) config.trend.scope = trendScope(config)
    const state = config.trend && queryState(payload)
    if (metricTrendOnly && state) partial = trendRequest(payload, state)
    if (partial) Object.assign(config, { trendQuery: partial })
    else displayed = undefined
    const res = (await loadChartData(payload, request)) as IResponse & {
      drillFilters?: Chart['drillFilters']
    }
    if (!request.isCurrent()) return
    if (res.code && res.code !== 0) throw new Error(res.msg)
    const patch = partial && res.data?.metricBoardTrendOnly
    if (patch) res.data = mergeTrends(data.value, res.data, partial.scope)
    else selected.value = undefined
    displayed = state
    data.value = res.data
    runtime.setDetails(res)
    if (runtime.publishToStore) store.setViewDataDetails(view.id, res)
    if (!patch) emit('onDrillFilters', res.drillFilters || [])
    await renderChart(props.view)
    const images = board.value?.querySelectorAll('img') || []
    await Promise.allSettled(Array.from(images, img => img.decode()))
    if (request.isCurrent()) showEmpty.value = !rows.value.length
  } catch (e) {
    if (!request.isCurrent()) return
    const message = e instanceof Error ? e.message : t('chart.mb.failed')
    if (partial && data.value) {
      // 失败的序列不再视为已加载，恢复到原配置时也要重新取数
      if (partial.scope !== 'secondary') displayed.main = undefined
      if (partial.scope !== 'main') displayed.secondary = undefined
      // 画布与明细共用这一份结果，只清除失败的趋势，保留参数和本期明细
      Object.assign(data.value, mergeTrends(data.value, {}, partial.scope))
      triggerRef(data)
      ElMessage.error(message)
      return
    }
    error.value = message
    clearData()
  } finally {
    if (request.isCurrent()) done?.()
    request.finish()
  }
}
// 有维度时按成员排列，成员内部的指标组根据可用宽度独立换行
const groupWidth = computed(() => {
  if (!groups.value.some(group => group.length > 1)) return 188
  if (['left', 'right'].includes(sub.value.position)) return 402
  return sub.value.direction === 'row' ? 224 : 210
})
const packetStyle = computed<CSSProperties>(() => ({
  gap: px(layout.value.gap),
  gridTemplateColumns: 'repeat(auto-fit,minmax(min(100%,' + px(groupWidth.value) + '),1fr))'
}))
const board = ref<HTMLElement>()
const grid = ref<HTMLElement>()
const { width: gridWidth, height: gridHeight } = useElementSize(grid)
const gridLength = computed(() => Math.max(1, dim.value ? rows.value.length : groups.value.length))
// 维度分区按至多两组指标预留宽度，更多指标在分区内部换行
const unitWidth = computed(() =>
  dim.value
    ? Math.max(
        228,
        groups.value.length > 1 ? 2 * groupWidth.value + layout.value.gap : groupWidth.value
      )
    : groupWidth.value
)
const capacity = computed(() => {
  const gap = layout.value.gap
  return Math.max(1, Math.floor((gridWidth.value / props.scale + gap) / (unitWidth.value + gap)))
})
const gridDivider = computed(() => {
  const { direction, flow, count, metricDivider } = layout.value
  const enabled = dim.value ? dimension.value.memberDivider : metricDivider
  if (!enabled || gridLength.value < 2) return
  const column = direction === 'column'
  // 平铺每行或每列只有一项时，沿换行方向分隔。滚动布局始终沿滚动方向分隔
  const single =
    flow !== 'scroll' &&
    (count ? count === 1 : column ? gridLength.value <= capacity.value : capacity.value === 1)
  return column !== single ? 'horizontal-divider' : 'vertical-divider'
})
const gridStyle = computed<CSSProperties>(() => {
  const { direction, flow, count, gap, vertical } = layout.value
  const column = direction === 'column'
  const style: CSSProperties = {
    gap: px(gap),
    '--separator-offset': px(-gap / 2)
  }
  if (flow === 'scroll') {
    if (column) {
      // 每屏个数只规定最小高度，组内换行时允许整组撑高
      const height = count
        ? Math.max(0, (gridHeight.value - (count - 1) * gap * props.scale) / count) + 'px'
        : px(118)
      return {
        ...style,
        gridTemplateColumns: 'minmax(0,1fr)',
        gridAutoRows: 'max-content',
        '--unit-height': height
      }
    }
    const track = count
      ? 'calc((100% - ' + px((count - 1) * gap) + ') / ' + count + ')'
      : px(unitWidth.value)
    return {
      ...style,
      gridAutoFlow: 'column',
      gridAutoColumns: track,
      gridAutoRows: 'minmax(max-content,1fr)'
    }
  }
  // 自适应时横纵向共用一套行列容量，方向只决定填充顺序
  return {
    ...style,
    ...metricTracks(gridLength.value, column, count, capacity.value),
    alignContent: column ? undefined : 'safe ' + vertical
  }
})
const surfaceStyle = computed(() => {
  const { padding, radius, background } = layout.value
  const config = chart.value.customAttr.metricBoard.layout
  // 未配置卡片内边距的历史看板在指标组内留白，背景开关不改变留白所在层级
  const regionPadding = dim.value && config?.padding != null
  const packetPadding = regionPadding ? 0 : px(padding)
  // 旧版只存颜色时仅填充指标组，保留其显示范围
  const regionBackground = dim.value && (regionPadding || config?.radius != null)
  const fill = { background, borderRadius: px(radius) }
  return {
    region: { padding: regionPadding ? px(padding) : undefined, ...(regionBackground && fill) },
    packet: { padding: packetPadding, ...(!regionBackground && fill) }
  }
})
const headerStyle = computed<CSSProperties>(() => {
  const d = dimension.value
  return {
    fontSize: px(d.size),
    fontWeight: d.bold ? 600 : 400,
    color: d.color || 'inherit',
    textAlign: d.align as CSSProperties['textAlign'],
    borderBottom: d.divider ? 'var(--divider)' : undefined,
    // 旧看板在指标组内留白，维度名称仅补齐卡片这一层的内边距
    paddingInline:
      chart.value.customAttr.metricBoard.layout?.padding == null
        ? px(layout.value.padding)
        : undefined,
    paddingBottom: d.divider ? px(6) : 0,
    marginBottom: px(d.gap)
  }
})
const compositeStyle = (icon?: Decoration): CSSProperties =>
  icon
    ? {
        gap: px(icon.gap),
        justifyContent: layout.value.align,
        '--group-flex': icon.spread ? '1 1 0%' : '0 1 auto'
      }
    : {}
const subFrameStyle = computed<CSSProperties>(() => {
  const { background, radius, padding } = sub.value
  // 未留内边距时仍保留主副分隔线与内容之间的间隔
  return { background, borderRadius: px(radius), padding: padding ? px(padding) : undefined }
})
const inlineSubNames = computed(() =>
  groups.value.map(group =>
    group.some((field, index) => {
      if (index === 0) return false
      const { name } = appearance(style.value, 'secondary', uid(field))
      return name.visible && ['left', 'right', 'space'].includes(name.position)
    })
  )
)
const stacked = computed(() => ['top', 'bottom'].includes(sub.value.position))
const groupStyle = computed<CSSProperties>(() => ({
  flexDirection: (
    { top: 'column-reverse', bottom: 'column', left: 'row-reverse', right: 'row' } as const
  )[sub.value.position],
  gap: px(sub.value.mainGap),
  '--mb-main-gap': px(sub.value.mainGap),
  justifyContent: stacked.value ? 'safe ' + layout.value.vertical : layout.value.align,
  alignItems: stacked.value ? 'stretch' : layout.value.vertical
}))
const track = ref()
const selected = shallowRef<{ field: Axis; row: Result['tableRow'][number] }>()
const position = ref<CSSProperties>()
const source = (field: Axis) => chart.value.id + '#' + field.id
const menus = (fields: Axis[]) => {
  const result: string[] = []
  const view = chart.value
  if (props.showPosition === 'viewDialog') return result
  if (
    view.jumpActive &&
    (!store.mobileInPc || store.inMobile) &&
    fields.some(f => store.nowPanelJumpInfo[source(f)])
  )
    result.push('jump')
  if (view.linkageActive && fields.some(f => store.nowPanelTrackInfo[source(f)]))
    result.push('linkage')
  if (props.commonParams?.eventEnable) result.push('event_' + props.commonParams.eventType)
  return result
}
const trackMenu = computed(() => menus([...chart.value.xAxis, ...chart.value.yAxis]))
const actions = computed(() =>
  selected.value ? menus([...chart.value.xAxis, selected.value.field]) : []
)
function action(option: string) {
  const { field, row } = selected.value
  const rowIndex = option === 'linkage' ? rows.value.indexOf(row) : -1
  const exactMember = rowIndex >= 0 && data.value?.metricBoardNullRow != null
  const param = {
    option,
    innerType: 'metric-board',
    viewId: chart.value.id,
    name: field.id,
    dimensionList: chart.value.xAxis.map(f => ({
      ...f,
      value: exactMember && data.value.metricBoardNullRow === rowIndex ? null : row[f.dataeaseName]
    })),
    quotaList: [{ ...field, value: row[keyOf(field)] }],
    customFilter: chart.value.customFilter
  }
  if (option === 'linkage') store.addViewTrackFilter({ ...param, exactMember }, runtime.data)
  else if (option === 'jump') {
    if (!store.nowPanelJumpInfo[source(field)] && dim.value) param.name = dim.value.id
    emit('onJumpClick', param)
  } else if (option === 'pointClick') emit('onPointClick', param)
  else emit('onComponentEvent', param)
}
async function select(
  event: MouseEvent,
  field: Axis,
  row: Result['tableRow'][number],
  part: string
) {
  if (props.editing) {
    emitter.emit('metric-board-focus', { viewId: chart.value.id, uid: uid(field), part })
    return
  }
  selected.value = { field, row }
  if (store.embeddedCallBack === 'yes') action('pointClick')
  if (actions.value.length === 1) action(actions.value[0])
  if (actions.value.length > 1) {
    const rect = board.value.getBoundingClientRect()
    position.value = {
      position: 'absolute',
      left: event.clientX - rect.left + 'px',
      top: event.clientY - rect.top + 'px'
    }
    await nextTick()
    track.value?.trackButtonClick(chart.value.id)
  }
}
defineExpose({ calcData, renderChart, trackMenu, invalidateQuery })
</script>
<template>
  <chart-error v-if="error" :err-msg="error" />
  <div
    v-else
    class="mb-board"
    ref="board"
    :class="{ interactive: editing || trackMenu.length }"
    :style="{
      fontFamily,
      color: style.textColor,
      '--divider': '1px solid ' + style.divider,
      '--mb-note-color': store.canvasStyleData.component.seniorStyleSetting.linkageIconColor
    }"
  >
    <view-track-bar
      v-if="actions.length > 1"
      ref="track"
      :track-menu="actions"
      :font-family="fontFamily"
      :style="position"
      @trackClick="action"
    />
    <div
      v-if="data?.metricBoardInvalidDate && chart.senior.metricBoard?.trend?.enabled"
      role="status"
    >
      {{ t('chart.mb.reselectDate') }}
    </div>
    <metric-trend-warning
      v-if="trendWarning"
      :message="trendWarning"
      :stats="data.metricBoardTrendLimit"
      :dark="themes === 'dark'"
      :font-size="px(12)"
    />
    <div class="mb-empty" v-if="showEmpty">{{ t('chart.mb.empty') }}</div>
    <metric-overflow-tip v-if="grid" :grid="grid" :effect="tooltipEffect" :width="tooltipWidth" />
    <div
      v-if="rows.length"
      ref="grid"
      class="mb-grid"
      :style="gridStyle"
      :class="[gridDivider, { 'by-dimension': dim }]"
    >
      <section
        v-for="(row, r) in rows"
        :key="r"
        :class="{ 'mb-unit': dim, composite: regionIcon }"
        :style="[surfaceStyle.region, compositeStyle(regionIcon)]"
      >
        <metric-decoration
          v-if="regionIcon"
          class="mb-group-icon"
          :icon="regionIcon"
          :chart="chart"
          :field="groups[0][0]"
          :row-index="r"
          :scale="scale"
          :images="element.metricBoardImages"
          @click.stop="select($event, groups[0][0], row, 'icon')"
        />
        <div class="mb-region">
          <header
            v-if="dim && dimension.visible"
            :style="headerStyle"
            :class="{ editable: editing }"
            @click="
              editing &&
                emitter.emit('metric-board-focus', { viewId: chart.id, uid: '', part: 'dimension' })
            "
            :data-mb-tip="String(row[dim.dataeaseName] ?? '—')"
          >
            {{ row[dim.dataeaseName] ?? '—' }}
          </header>
          <div
            class="mb-packets"
            :class="{ 'packet-dividers': dim && layout.metricDivider && groups.length > 1 }"
            :style="dim ? packetStyle : undefined"
          >
            <div
              v-for="(group, g) in groups"
              :key="uid(group[0])"
              class="mb-packet"
              :class="{ 'mb-unit': !dim, composite: !regionIcon && groupIcons[g] }"
              :style="[surfaceStyle.packet, compositeStyle(regionIcon ? undefined : groupIcons[g])]"
            >
              <metric-decoration
                v-if="!regionIcon && groupIcons[g]"
                class="mb-group-icon"
                :icon="groupIcons[g]"
                :chart="chart"
                :field="group[0]"
                :row-index="r"
                :scale="scale"
                :images="element.metricBoardImages"
                @click.stop="select($event, group[0], row, 'icon')"
              />
              <article :class="{ side: !stacked }" :style="groupStyle">
                <metric-value
                  :field="group[0]"
                  :conditions="conditions.get(group[0].id)"
                  :board-style="style"
                  :tooltip-effect="tooltipEffect"
                  :tooltip-width="tooltipWidth"
                  :secondary="false"
                  :chart="chart"
                  :row="row"
                  :row-index="r"
                  :reasons="data?.metricBoardComparisonReasons"
                  :details="data?.metricBoardComparisonDetails"
                  :scale="scale"
                  :images="element.metricBoardImages"
                  :series="series?.series[r]"
                  :index="(series?.uids.indexOf(uid(group[0])) ?? -1) + 1"
                  @select="(e, part) => select(e, group[0], row, part)"
                />
                <div
                  v-if="group.length > 1"
                  class="mb-sub-frame"
                  @click="editing && select($event, group[1], row, 'sub')"
                  :style="subFrameStyle"
                  :class="[
                    sub.divider && 'divider-' + sub.position,
                    editing && 'gap-' + sub.position
                  ]"
                >
                  <metric-sub-grid
                    :class="{ 'inner-divider': sub.innerDivider }"
                    :length="group.length - 1"
                    :count="sub.count"
                    :direction="sub.direction"
                    :gap="sub.innerGap"
                    :scale="scale"
                    :inline-name="inlineSubNames[g]"
                  >
                    <metric-value
                      v-for="field in group.slice(1)"
                      :key="uid(field)"
                      :field="field"
                      :conditions="conditions.get(field.id)"
                      :board-style="style"
                      :tooltip-effect="tooltipEffect"
                      :tooltip-width="tooltipWidth"
                      secondary
                      :chart="chart"
                      :row="row"
                      :row-index="r"
                      :reasons="data?.metricBoardComparisonReasons"
                      :details="data?.metricBoardComparisonDetails"
                      :scale="scale"
                      :images="element.metricBoardImages"
                      :series="secondarySeries?.series[r]"
                      :index="(secondarySeries?.uids.indexOf(uid(field)) ?? -1) + 1"
                      @select="(e, part) => select(e, field, row, part)"
                    />
                  </metric-sub-grid>
                </div>
              </article>
            </div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>
<style scoped lang="less">
.mb-board {
  width: 100%;
  height: 100%;
  position: relative;
  display: flex;
  flex-direction: column;
  overflow: auto;
  font-variant-numeric: tabular-nums;
}
.mb-empty {
  height: 100%;
  display: grid;
  place-content: center;
  opacity: 0.6;
}
header.editable,
.interactive .mb-group-icon,
.interactive :deep(.mb-cell) {
  cursor: pointer;
}
.mb-grid {
  display: grid;
  flex: 1;
  min-height: 0;
  overflow: auto;
}
.mb-unit {
  position: relative;
  min-height: var(--unit-height, auto);
  min-width: 0;
}
section,
.mb-region,
.mb-packets {
  display: contents;
}
.by-dimension {
  section,
  .mb-region {
    display: flex;
    flex-direction: column;
    min-width: 0;
    flex: 1;
  }
  section.composite {
    flex-direction: row;
  }
  .mb-packets {
    display: grid;
    flex: 1;
  }
}
header {
  padding-top: 8px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.mb-packet {
  display: flex;
  min-width: 0;
  box-sizing: border-box;
}
.composite > article,
.composite > .mb-region {
  flex: var(--group-flex);
  max-width: 100%;
}
.mb-sub-frame {
  min-width: 0;
  min-height: 0;

  // 仅在编辑态将副指标布局的点击范围延伸到间距，不占用主副指标的排版空间
  &[class*='gap-'] {
    position: relative;
    &::before {
      content: '';
      position: absolute;
      cursor: pointer;
    }
  }
  &.gap-top::before,
  &.gap-bottom::before {
    left: 0;
    right: 0;
    height: var(--mb-main-gap);
  }
  &.gap-left::before,
  &.gap-right::before {
    top: 0;
    bottom: 0;
    width: var(--mb-main-gap);
  }
  &.gap-top::before {
    top: 100%;
  }
  &.gap-bottom::before {
    bottom: 100%;
  }
  &.gap-left::before {
    left: 100%;
  }
  &.gap-right::before {
    right: 100%;
  }
}
.mb-sub {
  display: grid;
  min-width: 0;
  min-height: 0;
}
.inner-divider {
  overflow: clip;
  > .mb-cell {
    position: relative;
    &::before,
    &::after {
      content: '';
      position: absolute;
      pointer-events: none;
    }
    &::before {
      left: calc(var(--inner-offset) - 1px);
      top: 0;
      bottom: 0;
      border-left: var(--divider);
    }
    &::after {
      top: calc(var(--inner-offset) - 1px);
      left: 0;
      right: 0;
      border-top: var(--divider);
    }
  }
}
article {
  flex: 1;
  min-width: 0;
  display: flex;
  box-sizing: border-box;
}
article:not(.side) > .mb-sub-frame {
  flex-shrink: 0;
}
.side > .mb-cell,
.side > .mb-sub-frame {
  flex: 1;
}
// 图标跟随整组内容时，主副指标按自身宽度分配空间，避免等分后提前省略数值
.composite .side > .mb-cell,
.composite .side > .mb-sub-frame {
  flex-basis: auto;
}
// 分区内按实际列宽自动换行，裁掉首行和首列伸出网格的分隔线
.packet-dividers {
  overflow: clip;
  > .mb-packet {
    position: relative;
  }
}
.vertical-divider .mb-unit:not(:first-child)::before,
.horizontal-divider .mb-unit:not(:first-child)::before,
.packet-dividers > .mb-packet::before,
.packet-dividers > .mb-packet::after {
  content: '';
  position: absolute;
  pointer-events: none;
}
.vertical-divider .mb-unit::before,
.packet-dividers > .mb-packet::before {
  left: min(-1px, var(--separator-offset));
  top: 8px;
  bottom: 8px;
  border-left: var(--divider);
}
.horizontal-divider .mb-unit::before,
.packet-dividers > .mb-packet::after {
  top: min(-1px, var(--separator-offset));
  left: 8px;
  right: 8px;
  border-top: var(--divider);
}
.divider-right {
  border-left: var(--divider);
  padding-left: 8px;
}
.divider-bottom {
  border-top: var(--divider);
  padding-top: 8px;
}
.divider-top {
  border-bottom: var(--divider);
  padding-bottom: 8px;
}
.divider-left {
  border-right: var(--divider);
  padding-right: 8px;
}
</style>
