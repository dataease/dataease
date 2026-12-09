import type { AuthoringCanvasType } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import { nativeEditable } from './nativeEdit'

type Item = NativeCanvasSnapshot['componentData'][number]
export interface PeerGroup {
  direction: 'row' | 'column'
  members: InspectionLocation[]
}
export interface InspectionDifferenceRow {
  label: string
  before: string
  after: string
  swatches?: { before: string[]; after: string[] }
}
export interface PeerDifference extends InspectionDifferenceRow {
  property: string
  referenceIds: string[]
  scope: 'view' | 'component'
  path: string[]
  value: string | number | boolean | string[] | Partial<BaseFormatter>
  style?: { role: string; expected: string; reference?: string }
  alsoSet?: { path: string[]; value: string | number | boolean }
  previewAfter?: string
  previewColors?: string[]
  details?: InspectionDifferenceRow[]
  comparisonOnly?: boolean
  unit?: boolean
  position?: boolean
  manual?: boolean
  fontSize?: boolean
}
export function inspectionWrites(peer: PeerDifference) {
  const primary = { path: peer.path, value: peer.value }
  return peer.alsoSet ? [primary, peer.alsoSet] : [primary]
}

export interface PeerFinding {
  target: InspectionLocation
  differences: PeerDifference[]
}

export interface InspectionLocation {
  item: Item
  index: number
  canvasId: string
  layerNames: string[]
  locked: boolean
  parent?: Item
  tabs: { container: Item; name: string }[]
}

export function inspectableComponents(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType
): InspectionLocation[] {
  const locations: InspectionLocation[] = []
  function visit(
    items: Item[],
    canvasId: string,
    layerNames: string[],
    tabs: InspectionLocation['tabs'],
    parent?: InspectionLocation
  ) {
    items.forEach((item, index) => {
      if (
        item.isShow === false ||
        item.category === 'hidden' ||
        (type === 'dashboard' && item.dashboardHidden)
      )
        return
      const entry = {
        item,
        index,
        canvasId,
        layerNames,
        tabs,
        locked: !!parent?.locked || !nativeEditable(item),
        parent: parent?.item
      }
      locations.push(entry)
      if (!Array.isArray(item.propValue)) return
      const next = [...layerNames, String(item.name || item.component)]
      if (item.component === 'Group') visit(item.propValue, 'Group-' + item.id, next, tabs, entry)
      if (item.component === 'DeTabs' || item.component === 'DeScreen') {
        for (const page of item.propValue) {
          if (!page.hidden && Array.isArray(page.componentData))
            visit(
              page.componentData,
              item.id + '--' + page.name,
              [...next, String(page.title || page.name)],
              [...tabs, { container: item, name: String(page.name) }],
              entry
            )
        }
      }
    })
  }
  visit(canvas.componentData, 'canvas-main', [], [])
  return locations
}
