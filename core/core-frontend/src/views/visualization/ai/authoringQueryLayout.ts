import type { createQueryView } from '@/views/chart/components/editor/util/newChartView'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { queryBand, queryFieldWidth } from './creationGeometry'

type QueryStyle = ReturnType<typeof createQueryView>['customStyle']['component']
type QueryField = {
  visible?: boolean
  queryConditionWidth?: number
  displayType?: string
  name?: string
}

export function controlWidths(draft: NativeCanvasSnapshot, id: string, fields: QueryField[]) {
  const style = draft.canvasViewInfo[id]?.customStyle as ChartStyle & { component?: QueryStyle }
  const component = style?.component
  const input = Number(component?.queryConditionWidth) || 227
  const spacing =
    Math.max(0, (Number(component?.nameboxSpacing) || 8) - 8) +
    Math.max(0, (Number(component?.queryConditionSpacing) || 16) - 16)
  return fields
    .filter(field => field.visible !== false)
    .map(
      field =>
        queryFieldWidth(
          field.name || '',
          String(field.displayType) === '7',
          Number(field.queryConditionWidth) || input
        ) + spacing
    )
}

// The native controls wrap as a group, including the action buttons. Dashboard
// cells and screen coordinates have different units. Match the initial page solver.
export function querySpace(
  draft: NativeCanvasSnapshot,
  item: NativeCanvasSnapshot['componentData'][number],
  columns: number,
  screenWidth?: number
) {
  if (item.component !== 'VQuery' || !Array.isArray(item.propValue)) return
  const id = String(item.id)
  const widths = controlWidths(draft, id, item.propValue)
  if (!widths.length) return
  const style = draft.canvasViewInfo[id]?.customStyle as ChartStyle & { component?: QueryStyle }
  const config = style?.component
  const extra = Math.max(0, (Number(config?.queryConditionHeight) || 32) - 32)
  const above =
    config?.labelShow && config.layout && config.layout !== 'horizontal'
      ? 22 + (Number(config.nameboxSpacing) || 8)
      : 0
  const title = config?.titleShow && config.title ? 22 : 0
  const grid = screenWidth === undefined
  if (grid) {
    const { lines } = queryBand(1920, widths, true)
    const padding = title + lines * (extra + above)
    return { queryMinHeight: Math.ceil((columns * (1 + lines * 2 + padding / 25)) / 72) }
  }
  return screenQuerySpace(screenWidth, widths, title, extra + above)
}

// Report the width at which each native row count fits. The arrangement service
// can validate a narrower proposal without estimating how labels, dates or buttons wrap.
export function screenQuerySpace(width: number, fields: number[], title: number, extra: number) {
  const minimum = Math.ceil(Math.max(192, ...fields) + 40)
  const queryBreaks: number[][] = []
  const measure = (w: number) => {
    const { lines, height } = queryBand(w, fields, false)
    return Math.ceil((lines === 1 ? 72 : height) + title + lines * extra)
  }
  const queryMinHeight = measure(width)
  const queryWidth = Math.ceil(
    Math.max(
      fields.reduce((sum, field) => sum + field, 232),
      224 + fields.length * 308
    )
  )
  // The number of distinct thresholds is bounded by the controls plus the button group.
  for (let upper = Math.min(65535, Math.floor(width)); upper >= minimum; ) {
    const height = measure(upper)
    let low = minimum
    let high = upper
    while (low < high) {
      const mid = Math.floor((low + high) / 2)
      if (measure(mid) <= height) high = mid
      else low = mid + 1
    }
    queryBreaks.push([low, height])
    upper = low - 1
  }
  return { queryWidth, queryMinHeight, queryBreaks }
}
