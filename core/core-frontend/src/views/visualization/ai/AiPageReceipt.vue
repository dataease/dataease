<script setup lang="ts">
import { computed } from 'vue'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { valueFormatter } from '@/views/chart/components/js/formatter'
import type {
  AuthoringCanvasType,
  AuthoringChart,
  AuthoringPlan
} from '@/api/visualization/authoringTypes'
import { useI18n } from '@/hooks/web/useI18n'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { leadingPoint } from './dashboardHighlights'
import { CHART_TYPE_CONFIGS } from '@/views/chart/components/editor/util/chart'

const props = defineProps<{
  canvasType: AuthoringCanvasType
  plan: AuthoringPlan
  canvas: NativeCanvasSnapshot
  componentIds: Record<string, string>
  current: boolean
  hasAnalysis?: boolean
}>()
const { t } = useI18n('ai_authoring')
const store = dvMainStoreWithOut()

// Show only the live indicator's formatted aggregate. Never put result rows in model
// history or keep a stale value when the author filters or undoes the page.
function indicatorValue(id: string) {
  if (!props.current) return
  const view = store.canvasViewInfo[id]
  if (view?.type !== 'indicator' || view.yAxis?.length !== 1) return
  const result = store.canvasViewDataInfo[id]?.series?.[0]?.data?.[0]
  if (result == null || result === '' || !Number.isFinite(Number(result))) return
  const format = view.yAxis[0].formatterCfg
  const value = format ? valueFormatter(result, { ...format }) : result
  const indicator = view.customAttr?.indicator
  return String(value) + (indicator?.suffixEnable ? indicator.suffix || '' : '')
}

const findings = computed(() => {
  if (!props.current) return []
  const facts: string[] = []
  for (const chart of props.plan.charts) {
    const id = props.componentIds[chart.key]
    const view = store.canvasViewInfo[id] as ChartObj | undefined
    if (!view || String(view.tableId) !== chart.datasetId) continue
    const rendered = props.canvas.canvasViewInfo[id]
    if (!rendered || view.type !== rendered.type) continue
    const point = leadingPoint(view, store.canvasViewDataInfo[id]?.data)
    if (!point) continue
    const format = view.yAxis[0].formatterCfg
    let value = String(point.value)
    if (point.share != null) value = (point.share * 100).toFixed(2) + '%'
    else if (format) value = String(valueFormatter(point.value, { ...format }))
    facts.push(
      t(point.share != null ? 'chat.largestShare' : 'chat.highest', {
        name: view.title,
        label: point.label,
        value
      })
    )
    if (facts.length === 2) break
  }
  return facts
})

type Entry = { type?: string; title: string; value?: string }
function typeLabel(chart: AuthoringChart) {
  const native = props.canvas.canvasViewInfo[props.componentIds[chart.key]]?.type
  const variant =
    native && native !== chart.type
      ? CHART_TYPE_CONFIGS.flatMap(group => group.details).find(entry => entry.value === native)
      : undefined
  return variant?.title || t(chart.type)
}
const rows = computed(() => {
  const { plan, canvas, componentIds } = props
  const types = new Map(plan.charts.map(chart => [componentIds[chart.key], typeLabel(chart)]))
  const layers = new Map<number, Entry[]>()
  const screen = props.canvasType === 'dataV'
  const sorted = [...canvas.componentData].sort((a, b) =>
    screen ? a.style.top - b.style.top || a.style.left - b.style.left : a.y - b.y || a.x - b.x
  )
  for (const item of sorted) {
    const top = screen ? item.style.top : item.y
    const row = layers.get(top) ?? []
    if (item.component === 'VQuery') {
      row.push({ title: plan.queries.map(q => q.title).join(t('editor.list_separator')) })
    } else {
      // Decoration, pictures and the page heading are not filters.
      if (!types.has(item.id)) continue
      row.push({
        type: types.get(item.id),
        value: indicatorValue(item.id),
        title: canvas.canvasViewInfo[item.id]?.title || item.name
      })
    }
    layers.set(top, row)
  }
  return [...layers.values()].map(items => {
    const common = items[0].type
    const mixed = items.some(item => item.type !== common)
    const label = mixed ? t('chat.analysis') : common || t('chat.filters')
    return {
      label,
      items: items.map(item => ({
        ...item,
        title:
          mixed && item.type
            ? t('chat.chartType', { name: item.title, type: item.type })
            : item.title
      }))
    }
  })
})
</script>

<template>
  <div class="page-receipt">
    <p>{{ t('chat.created', { name: plan.name, count: canvas.componentData.length }) }}</p>
    <p v-for="(row, index) of rows" :key="index">
      <strong>{{ row.label }}</strong>
      <template v-for="(item, i) of row.items" :key="i">
        {{ i ? t('editor.list_separator') : '' }}{{ item.title
        }}<b v-if="item.value">{{ item.value }}</b>
      </template>
    </p>
    <p v-if="findings.length" class="findings">
      <strong>{{ t(hasAnalysis ? 'analysis.live' : 'chat.findings') }}</strong
      >{{ findings.join(' ') }}
    </p>
    <details v-if="plan.advice.length" class="notes">
      <summary>{{ t('chat.notes', { count: plan.advice.length }) }}</summary>
      <p v-for="note in plan.advice" :key="note">{{ note }}</p>
    </details>
    <p v-if="current" class="undo-hint">{{ t('chat.undo') }}</p>
  </div>
</template>

<style scoped>
.page-receipt p {
  margin: 0;
  overflow-wrap: anywhere;
  line-height: 24px;
}

.page-receipt strong {
  margin-right: 8px;
  font-weight: 600;
}

.page-receipt b {
  margin-inline-start: 4px;
  font-weight: 600;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.findings,
.notes {
  padding-top: 8px;
}

.notes summary {
  color: var(--muted);
  cursor: pointer;
}

.notes p {
  padding-top: 4px;
}

.undo-hint {
  padding-top: 8px;
  color: var(--muted);
}
</style>
