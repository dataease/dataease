import { nextTick } from 'vue'
import { cloneDeep, omit, isEqual, isEqualWith } from 'lodash-es'
import { useEmitt } from '@/hooks/web/useEmitt'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { snapshotStoreWithOut } from '@/store/modules/data-visualization/snapshot'
import type { AuthoringCanvasType } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { inspectableComponents, inspectionFixDiff, type Issue } from './editorAuthoring'
import { frameNativeChart } from './nativeChartPreview'
import { DEFAULT_LABEL } from '@/views/chart/components/editor/util/chart'
import { normalizeMixLabelPosition } from '@/views/chart/components/js/panel/charts/g2/mix/common'

export const inspectionKey = (issue: Issue) => issue.reason + '-' + issue.id

// Selecting a native component initializes editor-only flags even on older saved canvases.
// Keep the actual tab definitions, grid / pixel geometry and chart configuration in the version check.
export function sameInspectionComponents(
  current: NativeCanvasSnapshot['componentData'],
  previous: NativeCanvasSnapshot['componentData'],
  type: AuthoringCanvasType
) {
  type Item = NativeCanvasSnapshot['componentData'][number]
  function config(item: Item) {
    const properties = omit(item, ['component', 'editing', 'canvasActive', 'dragging', 'resizing'])
    if (item.component === 'DeTabs' || item.component === 'DeScreen')
      delete properties.editableTabsValue
    if (type === 'dashboard' && item.sizeX != null && item.sizeY != null)
      return [
        item.component,
        { ...properties, style: omit(item.style, ['left', 'top', 'width', 'height']) }
      ]
    return [item.component, properties]
  }
  function compare(a: Item, b: Item): boolean | undefined {
    if (a === b) return true
    if (a?.component && b?.component && a.id != null && b.id != null)
      return isEqualWith(config(a), config(b), compare)
    return undefined
  }
  return isEqualWith(current, previous, compare)
}

// The native label editor materializes a default row per metric when the chart is selected.
// Match the whole generated row to its bound axis, including its formatter. Any user override
// or change to a previously configured series remains a new draft revision.
export function inspectionViewConfig(
  view: ChartObj,
  previous: ChartObj | undefined,
  dark: boolean
) {
  const label = view.customAttr?.label
  const before = previous?.customAttr?.label
  const rows = label?.seriesLabelFormatter
  if (!before || before.seriesLabelFormatter?.length || !rows?.length) return view
  const mix = view.type.includes('chart-mix')
  const axes =
    mix || view.type.includes('bidirectional-bar')
      ? (['yAxis', 'yAxisExt'] as const)
      : (['yAxis'] as const)
  const fields = axes.flatMap(axis => (view[axis] || []).map(field => ({ axis, field })))
  if (fields.length !== rows.length) return view
  const defaultsOnly = rows.every((row, index) => {
    const { axis, field } = fields[index]
    return (
      typeof row.optionLabel === 'string' &&
      row.optionLabel === row.optionShowName &&
      isEqual(omit(row, ['optionLabel', 'optionShowName']), {
        ...omit(field, ['optionLabel', 'optionShowName']),
        axisType: axis,
        seriesId: field.id + '-' + axis,
        show: true,
        color: dark ? '#fff' : '#000',
        fontSize: DEFAULT_LABEL.fontSize,
        showExtremum: false,
        position: mix ? normalizeMixLabelPosition(before.position) : 'top'
      })
    )
  })
  if (!defaultsOnly) return view
  const normalized = { ...label, seriesLabelFormatter: before.seriesLabelFormatter }
  if (!('seriesLabelFormatter' in before)) delete normalized.seriesLabelFormatter
  if (mix && label.seriesLabelPositionEnabled && !before.seriesLabelPositionEnabled) {
    if ('seriesLabelPositionEnabled' in before)
      normalized.seriesLabelPositionEnabled = before.seriesLabelPositionEnabled
    else delete normalized.seriesLabelPositionEnabled
  }
  return { ...view, customAttr: { ...view.customAttr, label: normalized } }
}

export function inspectionPreviews(
  before: NativeCanvasSnapshot,
  after: NativeCanvasSnapshot,
  selected: Issue[],
  type: AuthoringCanvasType
) {
  const members = inspectableComponents(after, type)
  const previews = new Map<
    string,
    {
      id: string
      title: string
      rows: ReturnType<typeof inspectionFixDiff>
      canvas: NativeCanvasSnapshot
    }
  >()
  for (const issue of selected) {
    const id = issue.id
    if (!id || !after.canvasViewInfo[id]) continue
    const diff = inspectionFixDiff(before, after, issue)
    if (!diff.length) continue
    const prior = previews.get(id)
    if (prior) prior.rows.push(...diff)
    else {
      const member = members.find(({ item }) => String(item.id) === id)
      if (member)
        previews.set(id, {
          id,
          title: issue.title || after.canvasViewInfo[id].title,
          rows: diff,
          canvas: frameNativeChart(after, member.item, after.canvasViewInfo[id])
        })
    }
  }
  return [...previews.values()]
}

export async function locateInspection(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  id: string
) {
  const member = inspectableComponents(canvas, type).find(({ item }) => String(item.id) === id)
  if (!member) return
  for (const tab of member.tabs) tab.container.editableTabsValue = tab.name
  await nextTick()
  dvMainStoreWithOut().setCurComponent({ component: member.item, index: member.index })
  await nextTick()
  const node =
    document.getElementById('shape-id-' + id) || document.getElementById('component' + id)
  node?.scrollIntoView({ block: 'nearest', inline: 'nearest' })
  return true
}

export async function commitInspection(candidate: NativeCanvasSnapshot, ids: string[]) {
  const store = dvMainStoreWithOut()
  const history = snapshotStoreWithOut()
  const { emitter } = useEmitt()
  history.snapshotCatchToStore()
  if (history.snapshotIndex < 0) history.recordSnapshot('before-ai-page-check')
  for (const id of ids) {
    // Keep runtime query results and mounted components. Only chart configuration was previewed.
    const view = cloneDeep(candidate.canvasViewInfo[id])
    view.data = store.canvasViewInfo[id].data
    store.addCanvasViewInfo(id, view)
    history.recordSnapshotCache('renderChart', id)
  }
  await nextTick()
  for (const id of ids) emitter.emit('renderChart-' + id, store.canvasViewInfo[id])
  await nextTick()
  history.recordSnapshot('ai-page-check')
}
