import { unset } from 'lodash-es'
import catalog from '../../../../../../sdk/api/api-base/src/main/resources/ai/visualization-design-fields.json?raw'
export type Field = {
  scope: 'canvasStyleData' | 'componentData' | 'canvasViewInfo' | 'report'
  path: string
  kind: 'integer' | 'boolean' | 'enum' | 'color' | 'colors'
  options?: string[]
  min: number
  max: number
}
export const fields: Record<string, Field> = JSON.parse(catalog)

// These are the only chart paths that the designer can change. Rendering a
// different palette, stroke or text size must not re-query a moving data source.
// Never strip selectors, filters, axes bindings, formatters or interactions.
const paintPaths = Object.values(fields)
  .filter(field => field.scope === 'canvasViewInfo')
  .map(field => field.path.slice(1).split('/'))

export function stripDesignPaint(binding: ChartObj) {
  for (const path of paintPaths) unset(binding, path)
}
