import { nextTick } from 'vue'
import { cloneDeep, get, set, omit, isEqual, isEqualWith } from 'lodash-es'
import { useEmitt } from '@/hooks/web/useEmitt'
import { useI18n } from '@/hooks/web/useI18n'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { snapshotStoreWithOut } from '@/store/modules/data-visualization/snapshot'
import type { AuthoringCanvasType } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { inspectableComponents, inspectionFixDiff, type Issue } from './editorAuthoring'
import { inspectionWrites } from './inspectionPeers'
import { layoutDifferenceRows } from './inspectionFinding'
import { rememberGridBeforeUndo, rememberVerifiedGrid } from '@/utils/dashboardGridPosition'
import eventBus from '@/utils/eventBus'
import { canvasItems, dashboardLayerItems } from './nativeCanvas'
import { frameNativeChart } from './nativeChartPreview'
import { DEFAULT_LABEL, getViewConfig } from '@/views/chart/components/editor/util/chart'
import { normalizeMixLabelPosition } from '@/views/chart/components/js/panel/charts/g2/mix/common'

export { inspectionKey } from './inspectionFinding'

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

// Native titles may repeat. Keep display labels separate from component IDs and the inspected draft.
export function inspectionDisplayTitles(
  canvas: NativeCanvasSnapshot,
  members: ReturnType<typeof inspectableComponents>
): Record<string, string> {
  const { t } = useI18n()
  const groups = new Map<string, typeof members>()
  const titles: Record<string, string> = {}
  for (const member of members) {
    const { item } = member
    const title = String(canvas.canvasViewInfo[item.id]?.title || item.name || item.component)
    titles[item.id] = title
    const group = groups.get(title)
    if (group) group.push(member)
    else groups.set(title, [member])
  }
  for (const [title, group] of groups) {
    if (group.length < 2) continue
    const byType = new Map<string, string[]>()
    for (const { item } of group) {
      if (item.component !== 'UserView') continue
      const type = canvas.canvasViewInfo[item.id]?.type || item.innerType
      if (!type) continue
      const label = t(getViewConfig(type)?.title || type)
      const ids = byType.get(label)
      if (ids) ids.push(String(item.id))
      else byType.set(label, [String(item.id)])
    }
    for (const [label, ids] of byType) {
      ids.forEach((id, index) => {
        titles[id] = t('ai_authoring.review.chart_with_type', {
          title,
          type: ids.length > 1 ? label + ' ' + (index + 1) : label
        })
      })
    }
  }
  return titles
}

export function inspectionPreviews(
  before: NativeCanvasSnapshot,
  after: NativeCanvasSnapshot,
  selected: Issue[],
  type: AuthoringCanvasType,
  titles: Record<string, string> = {}
) {
  const members = inspectableComponents(after, type)
  const byId = new Map(members.map(loc => [String(loc.item.id), loc]))
  const layerOf = (id: string) => {
    let location = byId.get(id)
    // A Group's children render inside its native wrapper, including its scale and rotation.
    while (location?.parent?.component === 'Group') location = byId.get(String(location.parent.id))
    return location?.canvasId
  }
  const sharedLayers = new Set(
    selected.filter(issue => issue.peer || issue.layout).map(issue => layerOf(issue.id))
  )
  const previews = new Map<
    string,
    {
      id: string
      title: string
      rows: ReturnType<typeof inspectionFixDiff>
      canvas: NativeCanvasSnapshot
      layerId?: string
      focusId?: string
    }
  >()
  for (const issue of selected) {
    const id = issue.id
    if (!id) continue
    const diff = issue.layout
      ? layoutDifferenceRows(issue, titles)
      : inspectionFixDiff(before, after, issue)
    if (!diff.length) continue
    const member = byId.get(id)
    if (!member) continue
    const layer = layerOf(id)
    const layerId = sharedLayers.has(layer) ? layer : undefined
    const key = layerId ? 'layer:' + layerId : id
    const title = titles[id] || issue.title
    const rows =
      layerId && !issue.layout
        ? diff.map(row => ({ ...row, label: title + ' · ' + row.label }))
        : diff
    const prior = previews.get(key)
    if (prior) prior.rows.push(...rows)
    else if (layerId || after.canvasViewInfo[id]) {
      previews.set(key, {
        id: key,
        layerId,
        focusId: id,
        title: layerId ? member.layerNames.join(' / ') : title,
        rows,
        canvas: layerId ? after : frameNativeChart(after, member.item, after.canvasViewInfo[id])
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

export async function commitInspection(
  current: NativeCanvasSnapshot,
  candidate: NativeCanvasSnapshot,
  selected: Issue[],
  type: AuthoringCanvasType
) {
  const store = dvMainStoreWithOut()
  const history = snapshotStoreWithOut()
  const { emitter } = useEmitt()
  const live = new Map(inspectableComponents(current, type).map(loc => [String(loc.item.id), loc]))
  const next = new Map(
    inspectableComponents(candidate, type).map(loc => [String(loc.item.id), loc])
  )
  const renderIds = new Set<string>()
  const viewIds = new Set<string>()
  const grids = new Set<string>()
  const patches: { target: object; path: string[]; value: unknown }[] = []
  for (const issue of selected) {
    if (issue.layout) {
      for (const placement of issue.layout.candidate.placements) {
        const member = live.get(placement.id)
        const proposed = next.get(placement.id)
        if (!member || member.locked || !proposed || member.canvasId !== issue.canvasId)
          return false
        const dimensions = ['left', 'top', 'width', 'height']
        const paths = dimensions.map(k => ['style', k])
        if (issue.layout.grid) {
          grids.add(member.canvasId)
          paths.push(...['x', 'y', 'sizeX', 'sizeY'].map(k => [k]))
        }
        if (member.parent && proposed.item.groupStyle)
          paths.push(
            ...dimensions
              .filter(k => proposed.item.groupStyle[k] != null)
              .map(k => ['groupStyle', k])
          )
        for (const path of paths)
          patches.push({ target: member.item, path, value: get(proposed.item, path) })
        if (store.canvasViewInfo[placement.id]) renderIds.add(placement.id)
      }
      continue
    }
    const id = issue.id
    const member = live.get(id)
    const proposed = next.get(id)
    if (!member || member.locked || !proposed) return false
    if (store.canvasViewInfo[id]) renderIds.add(id)
    if (issue.peer?.scope !== 'component') {
      if (!store.canvasViewInfo[id] || !candidate.canvasViewInfo[id]) return false
      if (issue.fix === 'title') {
        // The editor's title control also updates the name used in the layer list.
        for (const key of ['name', 'title'])
          patches.push({ target: member.item, path: [key], value: proposed.item[key] })
      }
      viewIds.add(id)
      continue
    }
    const { position } = issue.peer
    const paths = inspectionWrites(issue.peer).map(write => write.path)
    if (position) {
      if (type === 'dashboard' && member.parent?.component !== 'Group') {
        grids.add(member.canvasId)
        paths.push(...['left', 'top', 'width', 'height'].map(k => ['style', k]))
      }
      if (proposed.item.groupStyle && member.parent)
        paths.push(...['left', 'top'].map(k => ['groupStyle', k]))
    }
    for (const keys of paths)
      patches.push({ target: member.item, path: keys, value: get(proposed.item, keys) })
  }
  const layers = [...grids].map(id => ({
    id,
    items: dashboardLayerItems(canvasItems(store.componentData, id) || [], id)
  }))
  history.snapshotCatchToStore()
  if (history.snapshotIndex < 0) history.recordSnapshot('before-ai-page-check')
  for (const layer of layers)
    rememberGridBeforeUndo(history.snapshotData[history.snapshotIndex], layer.id, layer.items)
  for (const patch of patches) set(patch.target, patch.path, patch.value)
  for (const layer of layers) rememberVerifiedGrid(store.canvasStyleData, layer.id, layer.items)
  for (const id of viewIds) {
    const view = cloneDeep(candidate.canvasViewInfo[id])
    view.data = store.canvasViewInfo[id].data
    store.addCanvasViewInfo(id, view)
  }
  for (const id of renderIds) history.recordSnapshotCache('renderChart', id)
  await nextTick()
  for (const layer of layers) eventBus.emit('restoreDashboardGrid-' + layer.id)
  for (const id of renderIds) emitter.emit('renderChart-' + id, store.canvasViewInfo[id])
  await nextTick()
  history.recordSnapshot('ai-page-check')
  return true
}
