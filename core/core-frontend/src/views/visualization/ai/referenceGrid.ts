import type { AuthoringChart, AuthoringPlan } from '@/api/visualization/authoringTypes'
import {
  distribute,
  pageHeaderKey,
  queryBand,
  queryFieldWidth,
  type Position
} from './creationGeometry'
import { bottom, centerX, centerY, envelope, right, type Bounds, type Zone } from './referenceZones'

export interface BoundZone extends Zone {
  sectionBounds?: Bounds
  chart: AuthoringChart
}

interface GridBranch {
  bounds: Bounds
  width: number
  height: number
  leaf?: BoundZone
  direction?: 'x' | 'y'
  children?: GridBranch[]
}

export interface ReferenceGrid {
  columns: number
  cell: { width: number; height: number }
}

export function querySize(plan: AuthoringPlan, width: number, grid: boolean) {
  return queryBand(
    width,
    plan.queries.map(q => queryFieldWidth(q.title, q.control === 'date-range')),
    grid
  ).height
}

// Split at continuous shared edges. A chart that spans two rows keeps the entire
// height of its column. Gaps and empty cells left by unbound charts disappear.
function partition(items: BoundZone[], axis: 'x' | 'y', sections = false) {
  const rect = (item: BoundZone) => (sections && item.sectionBounds) || item.box
  const groups: BoundZone[][] = []
  let edge = -Infinity
  for (const item of [...items].sort((a, b) => rect(a)[axis] - rect(b)[axis])) {
    const box = rect(item)
    if (box[axis] >= edge - 3) groups.push([])
    groups[groups.length - 1].push(item)
    edge = Math.max(edge, axis === 'x' ? right(box) : bottom(box))
  }
  return groups
}

// A run of cards can span a subset of the page. Dropping an unmatched card
// must not split that shared row into independently sized column headers.
function alignCardRows(columns: BoundZone[][]) {
  const result: BoundZone[][] = []
  let edge = -1
  for (const column of columns) {
    const top = Math.min(...column.map(x => x.box.y))
    const first = column.filter(x => x.box.y < top + 8)
    const row = first.every(x => x.chart.type === 'indicator')
    const end = Math.max(...first.map(x => bottom(x.box)))
    if (row && edge >= 0 && Math.abs(edge - end) < 12) result[result.length - 1].push(...column)
    else result.push(column)
    edge = row ? end : -1
  }
  return result
}

function branch(items: BoundZone[], grid: ReferenceGrid): GridBranch {
  if (items.length === 1) {
    const leaf = items[0]
    const small = leaf.chart.type === 'indicator'
    const table = ['table', 'detail'].includes(leaf.chart.type)
    const minWidth = small ? 127 : table ? 247 : 204
    const minHeight = small ? (leaf.box.type === 'primary' ? 128 : 78) : table ? 198 : 161
    return {
      leaf,
      bounds: leaf.box,
      width: Math.ceil(minWidth / Math.max(grid.cell.width, 1024 / grid.columns)),
      height: Math.ceil(minHeight / grid.cell.height)
    }
  }
  // Resolve continuous cuts between parent panels before aligning
  // their contents. Two neighbouring columns can start with KPIs of
  // equal height but must still have independent row boundaries.
  const nested =
    items.every(i => i.sectionBounds) && new Set(items.map(i => i.sectionBounds)).size > 1
  const vertical = nested ? partition(items, 'x', true) : []
  const horizontal = nested ? partition(items, 'y', true) : []
  const panels = vertical.length > 1 || horizontal.length > 1
  const rows = panels ? horizontal : partition(items, 'y')
  const split = panels ? vertical : partition(items, 'x')
  const columns = panels ? split : alignCardRows(split)
  const bounds = envelope(items.map(p => p.box))
  const cardsFirst = rows.length > 1 && rows[0].every(item => item.chart.type === 'indicator')
  const across =
    columns.length > 1 && (columns.length > rows.length || split.length > columns.length)
  let direction: 'x' | 'y' = (panels ? columns.length > 1 : !cardsFirst && across) ? 'x' : 'y'
  let groups = direction === 'x' ? columns : rows
  if (groups.length === 1) {
    // Staggered or estimated image boundaries may not have a continuous cut.
    // Pick the widest separation of centres, then constrain both subtrees.
    let score = -Infinity
    for (const axis of ['x', 'y'] as const) {
      const center = axis === 'x' ? centerX : centerY
      const sorted = [...items].sort((a, b) => center(a.box) - center(b.box))
      for (let i = 1; i < sorted.length; i++) {
        const delta =
          (center(sorted[i].box) - center(sorted[i - 1].box)) * (axis === 'x' ? 1.65 : 1)
        if (delta > score) {
          direction = axis
          groups = [sorted.slice(0, i), sorted.slice(i)]
          score = delta
        }
      }
    }
  }
  const children = groups.map(group => {
    const child = branch(group, grid)
    if (panels) child.bounds = envelope(group.map(i => i.sectionBounds!))
    return child
  })
  const span = (field: 'width' | 'height', split: boolean) => {
    const lengths = children.map(c => c[field])
    return split ? lengths.reduce((a, b) => a + b, 0) : Math.max(...lengths)
  }
  return {
    children,
    bounds,
    direction,
    width: span('width', direction === 'x'),
    height: span('height', direction === 'y')
  }
}

// Treat an authored row as a boundary, not a reason to abandon the template.
// Unpinned sections on either side still use their own reference proportions.
function gridGroups(items: BoundZone[], plan: AuthoringPlan, grid: ReferenceGrid) {
  const query = plan.queries.find(q => q.row != null)?.row ?? 0
  const fixed = new Set(items.flatMap(z => (z.chart.slot?.fixedRow ? [z.chart.slot.row] : [])))
  const groups: { node?: GridBranch; weight: number }[] = []
  const rowOf = (z: BoundZone) => z.chart.slot?.row ?? 1
  let rest = items
  const add = (list: BoundZone[]) => {
    if (!list.length) return
    const node = branch(list, grid)
    groups.push({ node, weight: node.bounds.h })
  }
  // A suggested query row is relative to the planner's provisional
  // rows. After matching, the same cut may split a map or a full-height
  // side column. Only insert the query through a continuous horizontal
  // gap. Explicit author rows continue through the fixed-row path.
  if (plan.queries.length && !fixed.size) {
    const above = items.filter(z => rowOf(z) < query)
    const below = items.filter(z => rowOf(z) >= query)
    const intersects =
      above.length &&
      below.length &&
      Math.max(...above.map(z => bottom(z.box))) > Math.min(...below.map(z => z.box.y)) + 3
    if (intersects) {
      groups.push({ weight: 0 })
      add(items)
      return groups
    }
  }
  if (plan.queries.length) fixed.add(query)
  for (const row of [...fixed].sort((a, b) => a - b)) {
    add(rest.filter(z => rowOf(z) < row))
    if (plan.queries.length && row === query) groups.push({ weight: 0 })
    const selected = rest.filter(z => rowOf(z) === row)
    if (selected.length) {
      const children = selected.map(z => branch([z], grid))
      const bounds = envelope(selected.map(z => z.box))
      groups.push({
        weight: selected.every(z => z.chart.type === 'indicator')
          ? Math.min(155, bounds.h)
          : bounds.h,
        node: {
          bounds,
          direction: 'x',
          children,
          height: Math.max(...children.map(c => c.height)),
          width: children.reduce((sum, c) => sum + c.width, 0)
        }
      })
    }
    rest = rest.filter(z => rowOf(z) > row)
  }
  add(rest)
  return groups
}

export function referenceGrid(
  plan: AuthoringPlan,
  grid: ReferenceGrid,
  items: BoundZone[],
  headerHeight: number,
  aspect?: number
) {
  const { columns, cell } = grid
  if (!columns || cell.width <= 0 || cell.height <= 0 || !items.length) return
  const groups = gridGroups(items, plan, grid)
  if (groups.some(group => group.node && group.node.width > columns)) return
  const positions: Position[] = []
  const put = (key: string, x: number, y: number, w: number, h: number) => {
    positions.push({
      key,
      x: x + 1,
      y: y + 1,
      sizeX: w,
      sizeY: h,
      left: x * cell.width,
      top: y * cell.height,
      width: w * cell.width,
      height: h * cell.height
    })
  }
  const allocate = (node: GridBranch, x: number, y: number, w: number, h: number): boolean => {
    if (node.leaf) {
      put(node.leaf.chart.key, x, y, w, h)
      return true
    }
    const across = node.direction === 'x'
    const children = node.children!
    const sizes = distribute(
      across ? w : h,
      children.map(c => (across ? c.width : c.height)),
      children.map(c =>
        across
          ? children.every(s => s.leaf?.chart.type === 'indicator')
            ? 1
            : c.bounds.w
          : c.bounds.h
      )
    )
    if (!sizes) return false
    let offset = 0
    return children.every((child, i) => {
      const span = sizes[i]
      const result = across
        ? allocate(child, x + offset, y, span, h)
        : allocate(child, x, y + offset, w, span)
      offset += span
      return result
    })
  }
  // Only extend the native grid for a visibly taller source. Keep
  // ordinary widescreens on one page and never compress small cells.
  const scale = aspect && aspect < 1.5 ? Math.min(2.4, 16 / 9 / aspect) : 1
  const height = Math.ceil((columns * scale) / 2)
  const head = headerHeight
    ? Math.min(
        Math.ceil(height / 6),
        Math.max(Math.round((headerHeight * height) / 1000), Math.ceil(56 / cell.height))
      )
    : 0
  const query = Math.ceil(querySize(plan, cell.width * columns, true) / cell.height)
  if (head) put(pageHeaderKey, 0, 0, columns, head)
  const minimums = groups.map(g => g.node?.height ?? query)
  const rows = distribute(
    Math.max(
      height - head,
      minimums.reduce((a, b) => a + b, 0)
    ),
    minimums,
    groups.map(g => g.weight)
  )
  if (!rows) return
  let top = head
  for (const [i, { node }] of groups.entries()) {
    if (node) {
      if (!allocate(node, 0, top, columns, rows[i])) return
    } else put('__query_container', 0, top, columns, rows[i])
    top += rows[i]
  }
  return positions
}
