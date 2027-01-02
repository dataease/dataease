import { cloneDeep, isEqual } from 'lodash-es'
import { paintReport, reportRoot } from './reportDesign'
import type {
  AuthoringRenderBox as Box,
  AuthoringRenderOption,
  RenderMetric,
  DesignFeedback
} from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { PageReference } from './referenceSelection'
import { protectReferenceReading } from './referenceReview'
import { dashboardNumberLimit, dashboardReading, numberRatio } from './creationGeometry'
import { headerInk } from '@/custom-component/de-decoration/page-header/headerInk'
import { isArtworkReference } from './artworkReference'
import { framedArtwork } from './creationAppearance'
import { donutFloor, fitOuterPercentages, fittedNumberSize, timeTickAngle } from './creationReading'
import { contrastRepair, seriesContrast } from './renderContrast'
import {
  aspectCost,
  compositionOptions,
  validComposition,
  type Adjustment,
  type ReviewGrid
} from './renderComposition'

interface ReadingSize {
  titleSize: number
  labelSize: number
}
export function readingSize(page: NativeCanvasSnapshot, grid?: ReviewGrid): ReadingSize {
  if (grid) return dashboardReading
  const width = page.canvasStyleData.width
  return {
    titleSize: Math.min(24, Math.max(16, Math.round(width / 96))),
    labelSize: Math.min(18, Math.max(12, Math.round(width / 120)))
  }
}

type Change = (view: ChartObj, item: NativeCanvasSnapshot['componentData'][number]) => void
type Action = AuthoringRenderOption['action']

function collect(page: NativeCanvasSnapshot, boxes: Box[]) {
  const measured = new Map(boxes.map(b => [b.id, b]))
  if (
    !boxes.length ||
    boxes.length !== page.componentData.length ||
    measured.size !== boxes.length ||
    !page.componentData.every(c => measured.has(String(c.id))) ||
    boxes.some(b => b.x < 0 || b.y < 0 || b.width <= 0 || b.height <= 0)
  )
    return
  return measured
}

function textOptions(
  box: Box,
  view: ChartObj,
  { titleSize, labelSize }: ReadingSize,
  add: (action: Action, change: Change) => void,
  maxNumberSize = 64
) {
  const m = box.metrics
  const { titlePx, numberPx, labelPx, numberWidth } = m
  const native = view?.customStyle?.text
  if (m.titleOverflow && titlePx && native?.fontSize && titlePx > 12) {
    const ratio = Math.max(12 / titlePx, (box.width - 30) / (box.width - 30 + m.titleOverflow))
    add('fitTitle', ({ customStyle }) => {
      customStyle.text.fontSize = Math.floor(native.fontSize * ratio)
    })
  }
  if (numberPx && numberWidth && view?.customAttr?.indicator?.fontSize) {
    const font = view.customAttr.indicator.fontSize
    const fitted = fittedNumberSize(m, font)
    if (fitted !== undefined) {
      add('fitNumber', v => {
        v.customAttr.indicator.fontSize = fitted
      })
    } else if (!m.numberOverflow && numberPx < box.height * (numberRatio - 0.015)) {
      const ratio = Math.min(
        (box.height * numberRatio) / numberPx,
        (box.width * 0.8) / numberWidth,
        1.4
      )
      const next = Math.min(maxNumberSize, Math.round(font * ratio))
      if (next > font + 1)
        add('emphasizeNumber', v => {
          v.customAttr.indicator.fontSize = next
        })
    }
  }
  const title = !!(titlePx && titlePx < titleSize && native?.fontSize && !m.titleOverflow)
  const labels = !!(labelPx && labelPx < labelSize && !m.tickCollisions && !m.labelCollisions)
  if (title || labels)
    add('readableText', v => {
      const style = v.customStyle
      if (title)
        style.text.fontSize = Math.min(24, Math.ceil((native.fontSize * titleSize) / titlePx!))
      if (labels) {
        for (const target of [
          style.xAxis?.axisLabel,
          style.yAxis?.axisLabel,
          style.yAxisExt?.axisLabel,
          style.legend,
          v.customAttr?.label
        ]) {
          if (target?.show && target.fontSize)
            target.fontSize = Math.min(20, Math.ceil((target.fontSize * labelSize) / labelPx!))
        }
      }
    })
}

type Tile = NativeCanvasSnapshot['componentData'][number]

function artworkOptions(
  item: Tile,
  box: Box,
  dark: boolean,
  fixedFont: boolean,
  add: (action: Action, change: Change) => void
) {
  const m = box.metrics
  const heading = item.innerType === 'DePageHeader'
  if (heading && !fixedFont && m.headingPx) {
    const size = item.propValue.titleSize ?? 100
    if (m.headingOverflow && size > 40) {
      const ratio = Math.min(0.92, (box.width * 0.5) / (box.width * 0.5 + m.headingOverflow))
      add('balanceHeading', (_, next) => {
        next.propValue.titleSize = Math.max(40, Math.floor(size * ratio))
      })
    } else if (!m.headingOverflow && m.headingRatio && m.headingRatio < 120 && size < 175) {
      add('balanceHeading', (_, next) => {
        next.propValue.titleSize = Math.min(
          180,
          Math.max(100, Math.ceil((size * 135) / m.headingRatio))
        )
      })
    }
  }
  if (
    item.component === 'Picture' &&
    m.imageLoss >= 35 &&
    isArtworkReference(item.propValue?.url)
  ) {
    add('fitArtwork', (_, next) => {
      next.style.adaptation = 'equiratio'
    })
    return
  }
  const bg = item.commonBackground
  if (heading && !bg?.backgroundImageEnable && m.artContrast && m.artContrast < 300) {
    add('protectText', (_, next) => {
      next.style.color1 = headerInk(!!next.propValue.night)
    })
    return
  }
  if (
    !bg?.backgroundImageEnable ||
    bg.backgroundType !== 'outerImage' ||
    !isArtworkReference(bg.outerImage)
  )
    return
  if (heading && m.imageLoss >= 35) {
    add('fitArtwork', (_, next) => {
      next.commonBackground.illustration = framedArtwork(bg.outerImage, 100 - m.imageLoss)
    })
  }
  if (
    !m.artContrast ||
    (m.artContrast >= (heading ? 300 : 450) && !(m.artEdges >= 16 || m.artHues >= 4))
  )
    return
  if (heading) {
    add('protectText', (_, next) => {
      next.propValue.intensity = Math.min(
        next.propValue.intensity ?? 82,
        m.imageLoss >= 35 ? 80 : 30
      )
      if (m.artContrast < 300) next.style.color1 = headerInk(!!next.propValue.night)
    })
  } else if (item.component === 'UserView' && !bg.illustration?.protect) {
    add('protectText', (_, next) => {
      next.commonBackground.illustration = {
        reference: bg.outerImage,
        treatment: dark ? 'dark' : 'light',
        protect: true
      }
    })
  }
}

export function prepareRenderRepairs<T extends NativeCanvasSnapshot>(
  page: T,
  boxes: Box[],
  grid?: ReviewGrid,
  fixedFont = false,
  fixedLayoutIds?: ReadonlySet<string>,
  withImage = false,
  reference?: PageReference
) {
  const measured = collect(page, boxes)
  if (!measured) return
  const sizing = readingSize(page, grid)
  const { options, pinned } = reference?.native
    ? { options: [] as Adjustment[], pinned: new Set<string>() }
    : compositionOptions(page, measured, grid, fixedLayoutIds)
  const grouped = new Map<Action, { id: string; change: Change }[]>()
  for (const c of page.componentData) {
    const id = String(c.id)
    if (reference?.underlays?.has(id) || (reference?.native && !reference.placed.has(id))) continue
    // An intentionally layered screen may still need font and contrast repairs.
    // Geometry trials continue to exclude overlapping components.
    if (c.isLock || c.freeze || (pinned.has(id) && (grid || measured.get(id)?.metrics.empty)))
      continue
    const box = measured.get(id)!
    const m = box.metrics
    const view = page.canvasViewInfo[id]
    function add(action: Action, change: Change) {
      const group = grouped.get(action) || []
      group.push({ id, change })
      grouped.set(action, group)
    }
    const dark = page.canvasStyleData.dashboard?.themeColor === 'dark'
    if (m.reportOverflow != null && !c.freeze && !c.isLock) {
      const root = reportRoot(c)
      if (!root) continue
      if (m.reportOverflow || m.reportCollisions) {
        if (!root.classList.contains('dr-compact'))
          add('fitTitle', (_, tile) => paintReport(tile, { panelDensity: 'compact' }))
      } else if (!fixedFont && (m.fitLabel ?? 11) < 10 && !root.classList.contains('dr-large')) {
        const panelLabels = root.classList.contains('dr-readable') ? 'large' : 'clear'
        add('readableText', (_, tile) => paintReport(tile, { panelLabels }))
      }
      continue
    }
    // A deliberate gradient on a template KPI is part of the design. Prefer
    // changing its ink over putting a veil on just one of several peer cards.
    // Keep the safety treatment available for genuinely illegible text.
    const layers = reference?.paint?.layers
    const image =
      view?.type === 'indicator' && c.commonBackground?.backgroundImageEnable
        ? c.commonBackground.outerImage
        : undefined
    const alternative = image && layers?.protected?.[layers.sections.indexOf(image)]
    if (alternative) {
      if (m.artContrast && m.artContrast < 450)
        add('protectText', (_, tile) => {
          tile.commonBackground.outerImage = alternative
        })
    } else if (
      !image ||
      !(
        layers?.card === image ||
        layers?.protected?.includes(image) ||
        (m.artContrast >= 300 && reference?.scene.parts.some(p => p.artwork === image))
      )
    ) {
      artworkOptions(c, box, dark, fixedFont, add)
    }
    if (!view) continue
    if (c.component === 'VQuery' && c.commonBackground?.innerPadding?.mode === 'uniform') {
      const padding = c.commonBackground.innerPadding.top
      if (m.controlOverflow && padding > 4) {
        add('fitControls', (_, item) => {
          item.commonBackground.innerPadding.top = 4
        })
      } else if (!m.controlOverflow && m.controlOffset > 4 && m.controlHeight) {
        const scale = grid ? (page.canvasStyleData.scale || 100) * 0.012 : 1
        const inset = Math.min(40, padding + Math.round(m.controlOffset / (2 * scale)))
        if (inset > padding)
          add('fitControls', (_, item) => {
            Object.assign(item.commonBackground.innerPadding, {
              mode: 'per_edge',
              top: inset,
              bottom: inset,
              left: padding,
              right: padding
            })
          })
      }
    }
    if (c.component !== 'UserView') continue
    const label = view.customAttr?.label
    if (
      ['pie', 'pie-donut'].includes(view.type) &&
      label?.show &&
      label.position === 'outer' &&
      !label.fullDisplay &&
      label.showProportion &&
      !label.showDimension &&
      !label.showQuota &&
      m.brokenLabels &&
      m.visibleLabels &&
      m.labelCollisions === 0
    )
      add('fitPieLabels', next => {
        fitOuterPercentages(next, m)
      })
    if (withImage) {
      const title = contrastRepair(page, measured, c, 'titleContrast')
      const number = contrastRepair(page, measured, c, 'numberContrast')
      if (title || number)
        add('restoreContrast', next => {
          title?.(next)
          number?.(next)
        })
    }
    if (!fixedFont) {
      const limit = grid && c.sizeY ? dashboardNumberLimit(c.sizeY, grid.columns) : undefined
      textOptions(box, view, sizing, add, limit)
    }
    if (m.tickCollisions && view.customStyle?.xAxis?.axisLabel?.show) {
      const angle =
        timeTickAngle(view, m.plotHeight) ??
        (!view.customStyle.xAxis.axisLabel.rotate ? 35 : undefined)
      if (angle !== undefined)
        add('rotateTicks', v => {
          v.customStyle.xAxis.axisLabel.rotate = angle
        })
    }
    const legend = view.customStyle?.legend
    if (
      legend?.show &&
      legend.orient === 'vertical' &&
      m.legendWidth &&
      m.legendWidth > box.width * 0.25
    )
      add('dockLegend', v => {
        Object.assign(v.customStyle.legend, {
          vPosition: 'bottom',
          hPosition: 'center',
          orient: 'horizontal'
        })
      })
  }
  for (const [action, changes] of grouped) {
    while (changes.length) {
      const chunk = changes.splice(0, 16)
      options.push({
        action,
        targets: chunk.map(c => c.id),
        apply(draft) {
          for (const { id, change } of chunk)
            change(draft.canvasViewInfo[id], draft.componentData.find(c => String(c.id) === id)!)
        }
      })
    }
  }
  if (!options.length || options.length > 64) return
  const describe = ({ action, targets, after }: Adjustment) => ({ action, targets, after })
  return {
    options: options.map(describe),
    // v1, v2, ... are local to one execution. A theme-only follow-up must match
    // the actual targets and sizes, even when the available options changed order.
    match(previous: AuthoringRenderOption[]) {
      return options.flatMap((option, i) =>
        previous.some(item => isEqual(item, describe(option))) ? ['v' + (i + 1)] : []
      )
    },
    apply(ids: string[]) {
      const choices = new Map(options.map((opt, i) => ['v' + (i + 1), opt]))
      const selected = ids.map(id => choices.get(id)).filter((opt): opt is Adjustment => !!opt)
      if (!ids.length || selected.length !== ids.length || new Set(ids).size !== ids.length) return
      const draft = cloneDeep(page)
      for (const opt of selected) opt.apply(draft)
      protectReferenceReading(draft, reference)
      if (!validComposition(draft, page, grid)) return
      return {
        draft,
        accepted: selected.map(describe),
        actions: selected.map(c => c.action),
        improves: (after: Box[]) => improves(page, measured, after, sizing, draft, selected)
      }
    }
  }
}

const defects: RenderMetric[] = [
  'reportOverflow',
  'reportCollisions',
  'headingOverflow',
  'imageLoss',
  'empty',
  'titleOverflow',
  'numberOverflow',
  'tickCollisions',
  'labelCollisions',
  'clipped',
  'controlOverflow',
  'controlOffset'
]

// A wider horizontal tile can still make a ring illegible if it loses height.
// Compare the physical diameter with its labels, not just the radius setting.
function ringTooSmall(before: ChartObj, a: Box['metrics'], after: ChartObj, b: Box['metrics']) {
  if (before?.type !== 'pie-donut' || after?.type !== 'pie-donut' || !donutFloor(a)) return false
  const diameter = (chart: ChartObj, m: Box['metrics']) =>
    (Math.min(m.plotWidth || 0, m.plotHeight || 0) *
      (chart.customAttr?.basicStyle?.radius || 100)) /
    100
  const floor = Math.min(diameter(before, a), 8 * (a.labelPx || 12))
  return diameter(after, b) + 2 < floor
}

// Local repairs require a measurable gain. For a design trial the model judges
// aesthetic gains from the two renders, but it cannot waive a readability regression.
export function designRegression(
  page: NativeCanvasSnapshot,
  boxes: Box[],
  draft: NativeCanvasSnapshot,
  after: Box[],
  actions: AuthoringRenderOption[],
  grid?: ReviewGrid
): { feedback: DesignFeedback; affected?: string[] } | undefined {
  const previous = collect(page, boxes)
  const next = collect(draft, after)
  if (!previous || !next) return { feedback: 'unmeasured' }
  const sizing = readingSize(page, grid)
  for (const [id, box] of previous) {
    const a = box.metrics
    const proposed = next.get(id)!
    const b = proposed.metrics
    const affected = [id]
    // Do not turn a readable Cartesian plot into a tall sliver just
    // to align more plots in the same row of a generated dashboard.
    if (
      grid &&
      ['bar', 'bar-group', 'line'].includes(page.canvasViewInfo[id]?.type) &&
      box.width >= box.height &&
      proposed.width < box.width * 0.8 &&
      proposed.height > 1.28 * proposed.width
    )
      return { feedback: 'readability', affected }
    if ((b.pointOverlap || 0) > (a.pointOverlap || 0)) return { feedback: 'points', affected }
    if (
      (b.rankSkipped || 0) > (a.rankSkipped || 0) ||
      (b.rankUnscaled || 0) > (a.rankUnscaled || 0) ||
      (b.missingCategories || 0) > (a.missingCategories || 0) ||
      (b.visibleLabels || 0) < (a.visibleLabels || 0) ||
      (b.brokenLabels || 0) > (a.brokenLabels || 0) ||
      (b.tickCollisions || 0) > (a.tickCollisions || 0) ||
      (b.labelCollisions || 0) > (a.labelCollisions || 0)
    )
      return { feedback: 'labels', affected }
    const original = seriesContrast(page, id)
    const trial = seriesContrast(draft, id)
    if (original != null && trial != null && trial + 0.05 < Math.min(original, 3))
      return { feedback: 'contrast', affected }
    for (const key of ['numberContrast', 'titleContrast', 'artContrast'] as const) {
      const first = a[key]
      if (first && (b[key] || 0) < Math.min(first, 450) - 5)
        return { feedback: 'contrast', affected }
    }
    if (defects.some(k => (b[k] || 0) > (a[k] || 0))) return { feedback: 'clipped', affected }
    if (
      ringTooSmall(page.canvasViewInfo[id], a, draft.canvasViewInfo[id], b) ||
      (a.plotWidth && !b.plotWidth) ||
      (a.plotHeight && !b.plotHeight) ||
      (a.legendWidth && (!b.legendWidth || !b.legendHeight))
    )
      return { feedback: 'readability', affected }
    if (
      !a.titleOverflow &&
      !a.numberOverflow &&
      readingTargets(box, sizing).some(
        ([key, target]) => (b[key] || 0) < Math.min(a[key] || 0, target)
      )
    )
      return { feedback: 'small', affected }
  }
  if (!improves(page, previous, after, sizing, draft, actions, true))
    return { feedback: 'readability' }
}

function readingTargets(box: Box, { titleSize, labelSize }: ReadingSize) {
  return [
    ['titlePx', titleSize],
    ['labelPx', labelSize],
    ['fitLabel', 11],
    ['fitValue', 14],
    ['numberPx', box.height * numberRatio]
  ] as const
}

function improves(
  page: NativeCanvasSnapshot,
  before: Map<string, Box>,
  after: Box[],
  sizing: ReadingSize,
  draft: NativeCanvasSnapshot,
  repairs: AuthoringRenderOption[],
  comparing = false
) {
  const next = collect(page, after)
  if (!next) return false
  let gain = 0
  for (const item of page.componentData) {
    const id = String(item.id),
      a = before.get(id)!,
      b = next.get(id)!
    const applied = (action: Action) =>
      repairs.some(opt => opt.action === action && opt.targets.includes(id))
    if (applied('balanceHeading')) {
      if (!b.metrics.headingPx || b.metrics.headingOverflow == null) return false
      if (a.metrics.headingOverflow) {
        if (b.metrics.headingOverflow >= a.metrics.headingOverflow || b.metrics.headingPx < 12)
          return false
      } else if (
        !b.metrics.headingRatio ||
        b.metrics.headingRatio <= a.metrics.headingRatio ||
        b.metrics.headingRatio < 120
      )
        return false
      gain++
    }
    if (applied('fitArtwork')) {
      if (b.metrics.imageLoss == null || b.metrics.imageLoss >= a.metrics.imageLoss) return false
      gain++
    }
    if (a.metrics.artContrast != null) {
      const first = a.metrics.artContrast
      const last = b.metrics.artContrast
      if (
        !last ||
        last < Math.min(first, 450) - 5 ||
        (b.metrics.artEdges >= 16 && b.metrics.artEdges > a.metrics.artEdges) ||
        (b.metrics.artHues >= 4 && b.metrics.artHues > a.metrics.artHues)
      )
        return false
      if (applied('protectText')) {
        if (
          last < 450 ||
          !(
            last > first + 10 ||
            b.metrics.artEdges < a.metrics.artEdges ||
            b.metrics.artHues < a.metrics.artHues
          )
        )
          return false
        gain++
      }
    }
    const view = page.canvasViewInfo[id]
    const changed = draft.canvasViewInfo[id]
    if (view?.customAttr?.label?.fullDisplay !== changed?.customAttr?.label?.fullDisplay) {
      // Enabling native full display can expose hidden labels on dense pies.
      if (
        !a.metrics.brokenLabels ||
        !a.metrics.visibleLabels ||
        !b.metrics.visibleLabels ||
        b.metrics.visibleLabels < a.metrics.visibleLabels ||
        b.metrics.brokenLabels !== 0 ||
        b.metrics.labelCollisions !== 0
      )
        return false
      gain++
    }
    for (const [key, updated] of [
      ['titleContrast', view?.customStyle?.text?.color !== changed?.customStyle?.text?.color],
      [
        'numberContrast',
        view?.customAttr?.indicator?.color !== changed?.customAttr?.indicator?.color
      ]
    ] as const) {
      if (!updated) continue
      const measured = b.metrics[key]
      if (comparing && !applied('restoreContrast')) {
        // A different ink on a different surface may be equally legible.
        if (measured != null && measured < 450) return false
      } else if (!measured || measured < 450 || measured <= (a.metrics[key] || 0)) return false
      gain++
    }
    if ((b.metrics.pointOverlap || 0) > (a.metrics.pointOverlap || 0)) return false
    for (const metric of defects) {
      const previous = a.metrics[metric],
        current = b.metrics[metric]
      if ((previous != null && current == null) || (current || 0) > (previous || 0)) return false
      if ((previous || 0) > (current || 0)) gain++
    }
    for (const [key, target] of readingTargets(a, sizing)) {
      const previous = a.metrics[key],
        current = b.metrics[key]
      if (!previous) continue
      if (!current) return false
      if (
        current < Math.min(previous, target) &&
        !a.metrics.numberOverflow &&
        !a.metrics.titleOverflow
      )
        return false
      if (Math.min(current, target) > previous) gain++
    }
    if (
      (a.metrics.plotWidth && !b.metrics.plotWidth) ||
      (a.metrics.plotHeight && !b.metrics.plotHeight)
    )
      return false
    if (a.metrics.legendWidth && (!b.metrics.legendWidth || !b.metrics.legendHeight)) return false
    gain += aspectCost(item.innerType, a) - aspectCost(item.innerType, b)
    if (
      a.metrics.legendWidth &&
      b.metrics.plotWidth &&
      a.metrics.plotWidth &&
      b.metrics.plotWidth > a.metrics.plotWidth + 10 &&
      b.metrics.plotHeight &&
      b.metrics.plotHeight > b.height * 0.55
    )
      gain++
  }
  return comparing || gain > 0.1
}
