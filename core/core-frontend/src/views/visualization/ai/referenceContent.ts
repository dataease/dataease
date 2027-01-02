import type {
  AuthoringChart,
  AuthoringPlan,
  ScreenPanel,
  ScreenReport
} from '@/api/visualization/authoringTypes'
import { reportPictureKey } from './creationGeometry'
import type { PageReference } from './referenceSelection'

// Layout has one address per visible panel. A ranked plot and its rich
// heading, or a mix panel and its donut, must move together. These proxies
// never go through chart creation, a query or the conversation protocol.
export function referenceContent(plan: AuthoringPlan): AuthoringPlan {
  const design = plan.design
  if (!design?.report) return plan
  const source = new Map(plan.charts.map(c => [c.key, c]))
  const charts: AuthoringChart[] = []
  for (const panel of design.report.rows.flat()) {
    const own = source.get(panel.key)
    const graph = panel.plot && source.get(panel.plot)
    const item = own || graph
    if (!item && panel.kind !== 'feature') return plan
    const type =
      panel.kind === 'card'
        ? 'indicator'
        : panel.kind === 'plot' && graph
        ? graph.type
        : panel.kind === 'mix'
        ? 'pie'
        : panel.kind === 'feature'
        ? 'brief'
        : 'table'
    charts.push({
      ...(item || { title: panel.artTitle || '', datasetId: '', metrics: [], dimensions: [] }),
      key: panel.key,
      type,
      slot: undefined
    })
  }
  if (!charts.length || new Set(charts.map(c => c.key)).size !== charts.length) return plan
  return { ...plan, charts, design: { ...design, asset: undefined, report: undefined } }
}

export function panelAddress(panel: ScreenPanel) {
  return panel.kind === 'plot' ? '__report_frame_' + panel.key : panel.key
}

export function bindReportFrames(
  ref: PageReference,
  report: ScreenReport,
  ids: Record<string, string>
) {
  const owners = new Map<string, string>()
  const assemblies = new Map<string, string[]>()
  for (const panel of report.rows.flat()) {
    const outer = ids[panelAddress(panel)]
    if (!outer) continue
    owners.set(panel.key, outer)
    const children = [
      panel.plot && ids[panel.plot],
      panel.kind === 'feature' && ids[reportPictureKey]
    ].filter((id): id is string => !!id && id !== outer)
    assemblies.set(outer, children)
  }
  ref.assemblies = assemblies
  return owners
}

// Outer connectors and a complete percentage need space on both sides.
// Allocate it in the plot's own coordinates, before preview or delivery.
export function fitReferenceRing(view: ChartObj, width: number, height: number) {
  if (!view.type.startsWith('pie')) return
  const { label, basicStyle: basic } = view.customAttr
  if (!basic || !label?.show || label.position !== 'outer' || width < 1 || height < 1) return
  const available = width - Math.max(132, Math.min(188, (label.fontSize || 12) * 11.5))
  const radius = Math.min(
    basic.radius || 82,
    Math.max(50, Math.round((100 * available) / Math.min(width, height)))
  )
  if (basic.innerRadius) basic.innerRadius = Math.min(basic.innerRadius, Math.round(radius * 0.73))
  basic.radius = radius
}
