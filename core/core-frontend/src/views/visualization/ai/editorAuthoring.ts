import { nativeComponentType, nativeEditable } from './nativeEdit'
import { CHART_TYPE_CONFIGS } from '@/views/chart/components/editor/util/chart'
import { authoringAxisNames } from './authoringChartAxes'
import { nativeRemovalMetadata } from './nativeRemoval'
import { reportRole } from './reportDesign'
import { isEqual } from 'lodash-es'
import type {
  AuthoringAction,
  AuthoringCanvasType,
  AuthoringChart,
  AuthoringPlan
} from '@/api/visualization/authoringTypes'
import {
  canvasDesignBounds,
  describeDashboardGrid,
  filterTargetIds,
  isAuthoringDataChart,
  authoringUnit,
  type NativeCanvasSnapshot
} from './nativeCanvas'

type Item = NativeCanvasSnapshot['componentData'][number]

export function changedQueryBindings(before: Item[], after: Item[]) {
  const original = new Map(before.map(item => [String(item.id), item]))
  return after.flatMap(item => {
    if (item.component !== 'VQuery') return []
    const old = original.get(String(item.id))
    if (old && isEqual(old.propValue, item.propValue)) return []
    const conditions: { name: string; fieldName: string; targets: string[] }[] = (
      Array.isArray(item.propValue) ? item.propValue : []
    ).map(condition => ({
      name: String(condition.name || ''),
      fieldName: String(condition.field?.name || ''),
      targets: Array.isArray(condition.checkedFields) ? condition.checkedFields.map(String) : []
    }))
    return [{ id: String(item.id), conditions }]
  })
}

export type EditorAction = Exclude<AuthoringAction, 'create'>
const axes = (view?: ChartObj) =>
  view
    ? [
        ...(view.xAxis || []),
        ...(view.xAxisExt || []),
        ...(view.yAxis || []),
        ...(view.yAxisExt || [])
      ]
    : []

export function describeArrangement(
  items: Item[],
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  canvasId: string,
  columns: number
) {
  const grid = type === 'dashboard'
  const components = items.map(item => ({
    id: String(item.id),
    title: item.name || canvas.canvasViewInfo[item.id]?.title || item.component,
    type: nativeComponentType(item, canvas.canvasViewInfo[item.id]),
    locked: !nativeEditable(item) || item.category === 'hidden'
  }))
  const dashboardGrid = grid
    ? describeDashboardGrid(items, canvas.canvasViewInfo, columns, true)
    : undefined
  dashboardGrid?.items.forEach((item, index) => {
    item.movable = !components[index].locked
  })
  return {
    components,
    dashboardGrid,
    nativeEdit: {
      ...canvasDesignBounds(canvas, canvasId),
      canvas: {},
      items: items.map((item, index) => ({
        id: components[index].id,
        kind: item.component,
        chartType: components[index].type,
        values: grid
          ? { '/x': item.x, '/y': item.y, '/sizeX': item.sizeX, '/sizeY': item.sizeY }
          : {
              '/style/left': item.style.left,
              '/style/top': item.style.top,
              '/style/width': item.style.width,
              '/style/height': item.style.height
            },
        view: {
          ...(canvas.canvasViewInfo[item.id]?.xAxis?.some(field => field.deType === 1) && {
            timeDimension: true
          }),
          ...(!grid && { reportRole: reportRole(item) })
        }
      }))
    }
  }
}

export function describeComponents(
  items: Item[],
  views: Record<string, ChartObj>,
  native = false,
  snapshot?: NativeCanvasSnapshot,
  type?: AuthoringCanvasType,
  canvasId = 'canvas-main',
  detachQueryTargets = false
) {
  const removal =
    snapshot && nativeRemovalMetadata(snapshot, detachQueryTargets ? items : undefined)
  const filterTargets = snapshot && type && filterTargetIds(snapshot, canvasId, type)
  return items.map(item => {
    const view = views[item.id]
    const bindings = Object.fromEntries(
      authoringAxisNames.flatMap(axis => {
        const fields = (view?.[axis] || []).map(field => {
          const dateStyle = (field as Axis & { dateStyle?: string }).dateStyle
          return {
            fieldId: String(field.id),
            ...(field.summary
              ? { aggregation: field.summary }
              : field.groupType === 'q' && 'agg' in field && field.agg
              ? { aggregation: 'none' }
              : {}),
            ...(field.deType === 1 && dateStyle ? { dateStyle } : {})
          }
        })
        return fields.length ? [['/' + axis, fields]] : []
      })
    )
    return {
      id: String(item.id),
      title: String(item.name || view?.title || item.component),
      type: nativeComponentType(item, view),
      ...(filterTargets && { filterTarget: filterTargets.has(String(item.id)) }),
      locked: native ? !nativeEditable(item) : !!(item.isLock || item.freeze),
      ...(removal && removal(item)),
      ...(type && { top: type === 'dashboard' ? item.y : item.style?.top }),
      datasetId: view?.tableId ? String(view.tableId) : undefined,
      fieldIds: [...new Set(axes(view).map(f => String(f.id)))],
      ...(item.component === 'VQuery' &&
        Array.isArray(item.propValue) && {
          queryFields: item.propValue
            .filter(row => row?.visible !== false && row?.dataset?.id && row?.field?.id)
            .slice(0, 64)
            .map(row => ({ datasetId: String(row.dataset.id), fieldId: String(row.field.id) }))
        }),
      ...(view?.tableId && { hasFixedFilters: !!view.customFilter?.items?.length }),
      ...(Object.keys(bindings).length && { axes: bindings }),
      fontSize: Number(view?.customStyle?.text?.fontSize) || undefined
    }
  })
}

export function selectedPlan(view: ChartObj, name: string): AuthoringPlan | undefined {
  const types: Record<string, AuthoringChart['type']> = {
    indicator: 'indicator',
    bar: 'bar',
    'bar-group': 'bar',
    line: 'line',
    pie: 'pie',
    funnel: 'funnel',
    'table-normal': 'table',
    'table-info': 'detail',
    'chart-mix-group': 'dual',
    'chart-mix-dual-line': 'dual'
  }
  const type = types[view.type]
  if (!type || !view.tableId) return
  const dimensions = [...(view.xAxis || []), ...(view.xAxisExt || [])].map(f => ({
    fieldId: String(f.id),
    dateStyle: f.deType === 1 ? (f as Axis & { dateStyle?: string }).dateStyle : undefined
  }))
  const metrics = [...(view.yAxis || []), ...(view.yAxisExt || [])].map(f => ({
    fieldId: String(f.id),
    aggregation: f.summary || 'none',
    unit: authoringUnit(f.formatterCfg) || undefined,
    ...(f.formatterCfg?.type === 'percent'
      ? { percentPoints: false }
      : f.formatterCfg?.suffix === '%'
      ? { percentPoints: true }
      : {})
  }))
  if (type === 'detail' ? !dimensions.length || metrics.length : !metrics.length) return
  return {
    name,
    layout: 'keep',
    theme: 'keep',
    queries: [],
    questions: [],
    advice: [],
    charts: [
      {
        key: String(view.id),
        title: view.title || name,
        datasetId: String(view.tableId),
        type,
        dimensions,
        metrics
      }
    ]
  }
}

export {
  inspectCanvas,
  inspectableComponents,
  inspectionFixDiff,
  fixSelectedIssues,
  fixFontSizes,
  type Issue
} from './authoringInspection'
