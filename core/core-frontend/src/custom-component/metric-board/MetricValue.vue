<script setup lang="ts">
import { computed, type CSSProperties } from 'vue'
import { Icon } from '@/components/icon-custom'
import { useI18n } from '@/hooks/web/useI18n'
import { formattedUnit, valueFormatter } from '@/views/chart/components/js/formatter'
import {
  orderedComparisons,
  iconPosition,
  isGroupPosition,
  appearance,
  keyOf,
  uid,
  label,
  defaults,
  type ComparisonDetail,
  type TextStyle
} from './model'
import MetricDecoration from './MetricDecoration.vue'
import MetricTrend from './MetricTrend.vue'
import InfoIcon from '@/assets/svg/icon_info_outlined.svg'

const props = defineProps<{
  field: Axis
  secondary: boolean
  tooltipEffect: 'dark' | 'light'
  tooltipWidth: string
  chart: ChartObj
  row: Record<string, number | string>
  details?: Record<string, ComparisonDetail>
  reasons?: Record<string, Record<string, string>>
  rowIndex: number
  series?: string[][]
  index: number
  images?: Record<string, string>
  scale: number
}>()
const emit = defineEmits(['select'])
const { t } = useI18n()
const id = computed(() => uid(props.field))
const role = computed(() => (props.secondary ? 'secondary' : 'main'))
const style = computed(() => props.chart.customAttr.metricBoard)
const resolved = computed(() => appearance(style.value, role.value, id.value))
const icon = computed(() => {
  const config = resolved.value.icon
  const groupedMain = !props.secondary && props.chart.senior.metricBoard.mode === 'grouped'
  return { ...config, position: iconPosition(config.position, groupedMain) }
})
const name = computed(() => resolved.value.name)
const iconAnchor = computed(() => {
  const { enabled, kind, position } = icon.value
  if (style.value.icons === false || !enabled || kind === 'none' || isGroupPosition(position))
    return
  if (position === 'valueLeft' || position === 'valueRight') return 'value'
  if (name.value.visible && (position === 'nameLeft' || position === 'nameRight')) return 'name'
  return 'metric'
})
const decorationProps = computed(() => ({
  icon: icon.value,
  field: props.field,
  rowIndex: props.rowIndex,
  chart: props.chart,
  secondary: props.secondary,
  scale: props.scale,
  images: props.images
}))
const trend = computed(() => ({ ...defaults.trend, ...style.value.trend }))
const value = computed(() => props.row[keyOf(props.field)])
const px = (n: number) => n * props.scale + 'px'
const align = computed(() => {
  const sub = style.value.sub?.align
  return props.secondary && sub && sub !== 'inherit'
    ? sub
    : style.value.layout?.align || defaults.layout.align
})
const direction = (position: string): CSSProperties['flexDirection'] =>
  (({ top: 'column', bottom: 'column-reverse', left: 'row', right: 'row-reverse' } as const)[
    position
  ])
const font = (s: TextStyle): CSSProperties => ({
  fontSize: px(s.size),
  fontWeight: s.bold ? 600 : 400,
  fontStyle: s.italic ? 'italic' : 'normal',
  color: s.color || 'inherit'
})
const currentStyle = computed(() => {
  const result = font(resolved.value.current)
  const board = props.chart.senior.metricBoard
  if (value.value == null || value.value === '') return result
  const threshold = board.thresholds?.[id.value]
  if ((threshold?.enabled ?? board.rulesEnabled) === false) return result
  const raw = Number(value.value)
  if (!Number.isFinite(raw)) return result
  // 旧看板在首次修改该指标阈值之前仍使用已保存的规则
  const rules = threshold ? [threshold] : board.rules?.[id.value]
  const rule = rules?.find(r => {
    const n = Number(r.value)
    return {
      gt: raw > n,
      lt: raw < n,
      eq: raw === n,
      not_eq: raw !== n,
      le: raw <= n,
      ge: raw >= n,
      between: raw >= Number(r.min) && raw <= Number(r.max)
    }[r.term || r.op]
  })
  if (rule?.color) result.color = rule.color
  if (rule?.backgroundColor) result.backgroundColor = rule.backgroundColor
  return result
})
const note = computed(() => props.field.metricBoard.note?.trim())
const format = (value: unknown, hideSign = false) => {
  if (value == null || value === '') return '—'
  const { formatterCfg, metricBoard } = props.field
  const text = String(formatterCfg ? valueFormatter(value, formatterCfg) : value)
  const prefix = formatterCfg?.type === 'percent' ? '' : metricBoard.prefix || ''
  // 对比箭头已表示方向，其余负值将负号放在前缀前
  if (text.startsWith('-')) return (hideSign ? '' : '-') + prefix + text.slice(1)
  return prefix + text
}
const current = computed(() => {
  const raw =
    value.value ?? (props.chart.senior.functionCfg?.emptyDataStrategy === 'setZero' ? 0 : null)
  const text = format(raw)
  const cfg = props.field.formatterCfg
  if (resolved.value.current.followUnit || raw == null || raw === '') return { text }
  const prefix = cfg?.type === 'percent' ? '' : props.field.metricBoard.prefix || ''
  const unit = cfg && ['auto', 'value', 'percent'].includes(cfg.type) ? formattedUnit(cfg) : ''
  const sign = prefix && text.startsWith('-' + prefix) ? '-' : ''
  return {
    text,
    sign,
    prefix,
    unit,
    number: text.slice(sign.length + prefix.length, text.length - unit.length)
  }
})
const unitStyle = computed(() => ({
  fontSize: px(resolved.value.current.unitSize),
  fontWeight: 400,
  color: resolved.value.current.unitColor || 'inherit'
}))
const periodLabel = (dates?: string[]) => {
  if (!dates?.length) return '—'
  const [from, to] = dates
  if (from.endsWith(' 00:00:00') && (to.endsWith(' 23:59:59') || to.endsWith(' 00:00:00'))) {
    return [...new Set(dates.map(date => date.slice(0, 10)))].join(' ~ ')
  }
  return from === to ? from : dates.join(' ~ ')
}

/**
 * 悬浮时只补充分组和日期，结果由标题展示，异常原因由提示组件追加
 */
function comparisonDetail(key: string) {
  const detail = props.details?.[key]
  if (!detail) return ''
  const { range, priorMembers } = detail
  const group = props.chart.xAxis?.[0]
  const priorGroup = priorMembers?.[props.rowIndex]
  const groups = [
    group && t('chart.mb.groupLabel') + '  ' + (props.row[group.dataeaseName] ?? '—'),
    priorGroup && t('chart.mb.priorMember') + '  ' + priorGroup
  ]
  return [
    groups.filter(Boolean).join(' · '),
    t('chart.mb.currentRange') + '  ' + periodLabel(range.current),
    t('chart.mb.priorRange') + '  ' + periodLabel(range.prior)
  ]
    .filter(Boolean)
    .join('\n')
}
const items = computed(() =>
  orderedComparisons(props.field.metricBoard.comparison?.items).map(item => {
    // 未匹配日期筛选时响应可能缺少整列，仍按已配置的对比项占位
    const key = keyOf(props.field, item.type)
    const raw = props.row[key]
    const config = appearance(style.value, role.value, id.value, item.type).comparison
    const numeric = Number(raw)
    const missing = raw == null || raw === '' || !Number.isFinite(numeric)
    const reason = missing
      ? props.reasons?.[props.rowIndex]?.[key] || props.reasons?.all?.[key] || 'noPrior'
      : ''
    const neutral = missing || item.resultData === 'pre' || numeric === 0
    const mark =
      config.mark === 'arrow' ? ['↑ ', '↓ '] : config.mark === 'sign' ? ['+', '-'] : ['▲ ', '▼ ']
    const arrow = neutral || !config.arrow ? '' : mark[numeric > 0 ? 0 : 1]
    const color = neutral ? config.other || config.color : numeric > 0 ? config.up : config.down
    const display = missing
      ? '—'
      : item.resultData === 'percent'
      ? ((arrow ? Math.abs(numeric) : numeric) * 100).toFixed(2) + '%'
      : format(raw, !!arrow)
    return {
      type: item.type,
      detail: props.details?.[key] ? () => comparisonDetail(key) : undefined,
      visible: config.visible,
      reason: reason && t('chart.mb.' + reason),
      style: font({ ...config, color }),
      labelStyle: font({
        size: config.labelSize,
        color: config.labelColor,
        bold: config.labelBold
      }),
      display: arrow + display
    }
  })
)
const spreadValue = computed(() => iconAnchor.value === 'value' && icon.value.spread)
</script>
<template>
  <div
    class="mb-cell"
    :class="{
      inline: iconAnchor === 'metric' && !icon.spread && ['left', 'right'].includes(icon.position)
    }"
    :style="{
      flexDirection: icon.position === 'top' ? 'column' : 'row',
      gap: px(icon.gap),
      justifyContent: align
    }"
    @click.stop="emit('select', $event, secondary ? 'sub' : 'current')"
  >
    <div class="mb-content" :style="{ alignItems: align }">
      <div
        class="mb-pair"
        :style="{
          flexDirection: direction(name.position),
          gap: px(name.gap),
          width: !spreadValue && ['left', 'right'].includes(name.position) ? undefined : '100%',
          justifyContent: name.position === 'space' ? 'space-between' : undefined,
          alignItems: ['top', 'bottom'].includes(name.position) ? align : 'center'
        }"
      >
        <div v-if="name.visible" class="mb-name" :style="font(name)">
          <span
            :class="{ italic: name.italic }"
            :data-mb-tip="label(field)"
            @click.stop="emit('select', $event, 'name')"
            >{{ label(field) }}</span
          >
          <el-tooltip
            v-if="note"
            :content="note"
            :effect="tooltipEffect"
            :trigger="['hover', 'focus']"
            :popper-style="{
              maxWidth: 'min(' + tooltipWidth + ', 100vw - 10px)',
              whiteSpace: 'pre-wrap',
              overflowWrap: 'anywhere'
            }"
            placement="top"
          >
            <button type="button" class="mb-note" :aria-label="t('chart.mb.note')" @click.stop>
              <el-icon :size="px(16)">
                <Icon name="icon_info_outlined"><info-icon class="svg-icon" /></Icon>
              </el-icon>
            </button>
          </el-tooltip>
          <metric-decoration
            v-if="iconAnchor === 'name'"
            :style="{ [icon.position === 'nameLeft' ? 'marginRight' : 'marginLeft']: px(icon.gap) }"
            v-bind="decorationProps"
            @click.stop="emit('select', $event, 'icon')"
          />
        </div>
        <div
          class="mb-number"
          :class="{ 'with-icon': iconAnchor === 'value' }"
          :style="{
            gap: iconAnchor === 'value' ? px(icon.gap) : undefined,
            justifyContent: spreadValue ? 'space-between' : align,
            flexGrow: spreadValue ? 1 : undefined,
            textAlign: align === 'center' || align === 'end' ? align : 'start',
            width: ['top', 'bottom'].includes(name.position) ? '100%' : undefined
          }"
        >
          <metric-decoration
            v-if="iconAnchor === 'value'"
            v-bind="decorationProps"
            @click.stop="emit('select', $event, 'icon')"
          />
          <strong
            @click.stop="emit('select', $event, 'current')"
            :class="{ italic: resolved.current.italic }"
            :style="currentStyle"
            :data-mb-tip="current.text"
            ><template v-if="current.prefix || current.unit"
              >{{ current.sign
              }}<span v-if="current.prefix" :style="unitStyle">{{ current.prefix }}</span
              >{{ current.number
              }}<span v-if="current.unit" :style="unitStyle">{{ current.unit }}</span></template
            ><template v-else>{{ current.text }}</template></strong
          >
        </div>
      </div>
      <div
        class="mb-items"
        v-if="items.length"
        :style="{
          flexDirection: resolved.comparison.direction || style.comparisonDirection,
          marginTop: px(resolved.comparison.gap ?? style.comparisonGap ?? 6),
          justifyContent: align,
          alignItems: align
        }"
      >
        <span
          v-for="item in items"
          :key="item.type"
          :data-mb-tip="
            item.detail
              ? label(field) + ' · ' + t('chart.' + item.type)
              : item.visible
              ? t('chart.' + item.type)
              : ''
          "
          :data-mb-result="item.display"
          :data-mb-reason="item.reason || undefined"
          :mbDetail.prop="item.detail"
          :style="item.style"
          @click.stop="emit('select', $event, item.type)"
        >
          <span v-if="item.visible" :style="item.labelStyle" style="margin-right: 4px">{{
            t('chart.' + item.type)
          }}</span
          >{{ item.display }}
        </span>
      </div>
      <metric-trend
        v-if="chart.senior.metricBoard.trend.enabled && index > 0 && series?.length"
        :config="trend"
        @click.stop="emit('select', $event, 'trend')"
        :rows="series"
        :name="label(field)"
        :format-value="format"
        :index="index"
        :scale="scale"
      />
    </div>
    <metric-decoration
      v-if="iconAnchor === 'metric'"
      v-bind="decorationProps"
      @click.stop="emit('select', $event, 'icon')"
    />
  </div>
</template>
<style scoped lang="less">
.mb-cell,
.mb-content,
.mb-pair,
.mb-name,
.mb-items {
  display: flex;
  min-width: 0;
  max-width: 100%;
  line-height: 1.35;
}
.mb-content {
  flex: 1;
  flex-direction: column;
  justify-content: center;
}
.inline .mb-content {
  flex: 0 1 auto;
}
.mb-items {
  gap: 4px 12px;
  flex-wrap: wrap;
}
.mb-name {
  align-items: center;
}
.mb-note {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: none;
  margin-inline-start: 8px;
  border: 0;
  padding: 0;
  background: none;
  color: var(--mb-note-color);
  cursor: pointer;
}
.mb-number {
  min-width: 0;
  max-width: 100%;
  line-height: 0;
}
.mb-number.with-icon {
  display: flex;
  align-items: center;
}
.mb-number strong {
  display: inline-block;
  vertical-align: top;
  line-height: 1.35;
}
.mb-name span,
strong,
.mb-items > span {
  max-width: 100%;
  min-width: 0;
  text-overflow: ellipsis;
  overflow: hidden;
  white-space: nowrap;
}
.mb-name span.italic,
.mb-number strong.italic {
  // 斜体末尾笔画可能超出文字宽度，只放宽绘制边界，保持排版和省略位置
  overflow: clip;
  overflow-clip-margin: 0.15em;
}
</style>
