import type {
  AuthoringRoute,
  AuthoringRouteContext,
  AuthoringCanvasType,
  AuthoringPlan
} from '@/api/visualization/authoringTypes'
import type { VisualizationOpen } from '@/api/aiVisualization'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { describeComponents, type EditorAction } from './editorAuthoring'

type Items = NativeCanvasSnapshot['componentData']

// The model chooses from layer aliases. Actual layer IDs stay in the editor.
export function authoringRouteDirectory(
  snapshot: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  name: string,
  activeId: string,
  selected: string,
  previousId?: string,
  preferredAction?: EditorAction,
  batchSelection: readonly string[] = []
) {
  const all = new Map<string, { name: string; items: Items }>()
  function visit(id: string, title: string, source: Items) {
    if (all.has(id)) return
    const items = source.filter(
      item =>
        item.category !== 'hidden' &&
        item.isShow !== false &&
        !(type === 'dashboard' && item.dashboardHidden)
    )
    all.set(id, { name: String(title ?? '').slice(0, 256), items })
    for (const item of items) {
      if (item.isLock || item.freeze || !Array.isArray(item.propValue)) continue
      const container = String(item.name || item.component)
      if (item.component === 'Group') visit('Group-' + item.id, container, item.propValue)
      if (item.component === 'DeTabs' || item.component === 'DeScreen') {
        for (const page of item.propValue) {
          if (!page.hidden)
            visit(
              item.id + '--' + page.name,
              container + ' / ' + (page.title || page.name),
              page.componentData || []
            )
        }
      }
    }
  }
  visit('canvas-main', name, snapshot.componentData)
  if (!all.has(activeId)) return
  const layerIds = [
    ...new Set([
      activeId,
      ...(previousId && all.has(previousId) ? [previousId] : []),
      ...all.keys()
    ])
  ].slice(0, 128)
  const selectedIds = new Set(batchSelection.length ? batchSelection : [selected])
  let remaining = 128
  const components: NonNullable<VisualizationOpen['components']> = []
  const layers = layerIds.map((id, index) => {
    const layer = all.get(id)!
    const items = [
      ...layer.items.filter(c => selectedIds.has(String(c.id))),
      ...layer.items.filter(c => !selectedIds.has(String(c.id)))
    ]
    const entries = describeComponents(items.slice(0, remaining), snapshot.canvasViewInfo).flatMap(
      c => {
        const fieldIds = [
          ...new Set(Object.values(c.axes || {}).flatMap(axis => axis.map(field => field.fieldId)))
        ]
        if (fieldIds.length > 64) return []
        return [
          { id: c.id, title: c.title.slice(0, 100), type: c.type, datasetId: c.datasetId, fieldIds }
        ]
      }
    )
    remaining -= entries.length
    components.push(...entries)
    return {
      key: 'L' + index,
      name: layer.name,
      components: entries.map(c => ({
        id: c.id,
        ...(selectedIds.has(c.id) && { selected: true })
      }))
    }
  })
  const previous = layerIds.indexOf(previousId || '')
  const routeContext: AuthoringRouteContext = {
    activeLayer: layers[0].key,
    ...(preferredAction && { preferredAction }),
    ...(previous >= 0 && { previousLayer: layers[previous].key }),
    layers
  }
  return {
    routeContext,
    components,
    ids: new Map(layers.map((layer, index) => [layer.key, layerIds[index]]))
  }
}

// A router can choose ordinary insertion before the actual component is known.
// Once the draft resolves to a single query, consult the native filters specialist
// on the original canvas. It can extend a bar or verify an explicit second one.
export function queryReviewRoute(
  ctx: VisualizationOpen,
  plan: AuthoringPlan
): AuthoringRoute | undefined {
  const route = ctx.route
  if (
    ctx.action !== 'add' ||
    route?.action !== 'add' ||
    route.specialist ||
    route.taskPlan ||
    route.rearrange ||
    route.review ||
    route.delivery === 'chooseFields' ||
    ctx.filterChoice ||
    ctx.chartChoice ||
    ctx.plan ||
    ctx.dialogue?.some(entry => entry.state === 'pending') ||
    plan.questions.length ||
    plan.charts.length ||
    plan.changes?.length !== 1 ||
    plan.changes[0].op !== 'addQuery' ||
    !ctx.components?.some(component => component.type === 'VQuery' && !component.locked)
  )
    return
  return {
    action: 'layout',
    specialist: 'filters',
    layer: route.layer,
    layerName: route.layerName,
    delivery: 'preview'
  }
}

// Report a single target only after a real proposal has identified it.
export function routedTargetName(
  layer: string,
  plan?: AuthoringPlan,
  components?: VisualizationOpen['components']
) {
  const changes = plan?.changes
  if (!changes?.length) return layer
  const id = changes[0].id
  if (
    !id ||
    !changes.every(
      c => c.id === id && (c.scope === 'componentData' || c.scope === 'canvasViewInfo')
    )
  )
    return layer
  const name = components?.find(c => c.id === id)?.title
  return name && name !== layer ? [layer, name].filter(Boolean).join(' · ') : layer
}
