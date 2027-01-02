import { isEqual } from 'lodash-es'
import { useI18n } from '@/hooks/web/useI18n'
import { pairedReadings, sharedSubject, templateSections } from './templateHeadings'
import type {
  AuthoringChart,
  AuthoringDataset,
  AuthoringPlan,
  PageGuidance
} from '@/api/visualization/authoringTypes'
import type {
  useVisualizationConversation,
  VisualizationContext
} from '@/views/common/ai-visualization/useVisualizationConversation'
import { assignment, roleOf } from './referenceZones'
import type { TemplateComposition, TemplateLayer } from './templateDesign'

type Conversation = ReturnType<typeof useVisualizationConversation>

// Scores apply only to the authorized binding. The layer always keeps its own renderer.
function compatibility(slot: TemplateLayer, c: AuthoringChart, geo: Set<string>) {
  const { role } = slot.box
  const d = c.dimensions.length,
    m = c.metrics.length
  if (role === 'map')
    return d === 1 && m === 1 && geo.has(c.key) && ['map', 'bubble-map'].includes(slot.type)
      ? 180
      : 0
  if (role === 'metric')
    return c.type === 'indicator' ? 100 : c.type === 'brief' && slot.text?.values === m ? 85 : 0
  if (!d) return 0
  if (role === 'table') {
    if (slot.type === 'table-info') {
      if (c.type === 'detail') return 180
      // Row-level tables cannot display a distinct count or an aggregate
      // formula. A grouped total is usable as raw rows with a new caption.
      if (
        c.type === 'dual' ||
        c.metrics.some(x => x.aggregation.startsWith('count') || x.aggregation === 'none')
      )
        return 0
      return c.type === 'table' ? 120 : 60
    }
    const sameAxes = slot.plot?.dimensions === d && slot.plot?.measures === m
    return (c.type === 'table' ? 120 : 60) + (sameAxes ? 35 : 0)
  }
  if (!m || c.type === 'detail') return 0
  // These native plots have a single measure slot. A percentage change
  // or a non-additive ratio cannot supply area or flow.
  if (role === 'share' || slot.type === 'funnel') return c.type === 'pie' && m === 1 ? 125 : 0
  if (slot.type === 'word-cloud' || slot.type === 'sankey') {
    if (
      m !== 1 ||
      d > (slot.type === 'sankey' ? 2 : 1) ||
      c.metrics[0].unit === '%' ||
      !['sum', 'count', 'count_distinct'].includes(c.metrics[0].aggregation)
    )
      return 0
    return d === 2 ? 120 : 65
  }
  if (slot.type === 'progress-bar' || slot.type === 'bidirectional-bar')
    return d === 1 &&
      m === 2 &&
      c.metrics[0].fieldId !== c.metrics[1].fieldId &&
      c.metrics[0].unit === c.metrics[1].unit &&
      (c.metrics[0].unit !== '%' || !!c.metrics[0].percentPoints === !!c.metrics[1].percentPoints)
      ? 110
      : 0
  if (slot.type.startsWith('chart-mix'))
    return c.type === 'dual' ? 128 : m === 2 ? 106 : d === 1 && m === 1 ? 60 : 0
  if (c.type === 'dual') return 0
  if (slot.type === 'scatter') return m >= 2 ? 100 : 0
  if (m > 1 && new Set(c.metrics.map(x => x.unit)).size > 1) return 0
  if (slot.type.includes('stack') && (m > 1 || d > 1)) {
    if (
      c.metrics.some(x => x.unit === '%' && x.percentPoints === false) ||
      /增速|增长率|同比|环比/.test(c.title)
    )
      return 0
  }
  if (slot.type.startsWith('percentage-') && m === 1 && d === 1) return 0
  if (role === 'rank' && m > 1 && !slot.type.includes('stack')) return 0
  const count = slot.plot?.axisCounts?.yAxis || slot.plot?.measures || 1
  let score = roleOf(c) === role ? 90 : 65
  if (c.type === 'pie' || c.type === 'table') score -= 20
  if (m === count) score += 15
  if (slot.type.includes('stack') && (m > 1 || d > 1)) score += 35
  if (slot.type === 'bar-group' && d > 1) score += 25
  if (role === 'trend' && d === 1 && m === 1) score += 40
  if (role === 'trend' && c.dimensions[0].dateStyle) score += 48
  if (role === 'trend' && m > 1 && !c.dimensions[0].dateStyle) return 0
  return score
}

function bindSlots(
  native: TemplateComposition,
  plan: AuthoringPlan,
  geo: Set<string>,
  hints?: PageGuidance
) {
  const { charts } = plan
  const { slots } = native
  native.assignments = new Map()
  native.captions = new Map()
  const used = new Set<AuthoringChart>()
  // A tab can intentionally reuse a verified distribution in another
  // view. Two simultaneously visible copies of the same chart cannot
  // substitute for a second analysis.
  const placed = new Map<TemplateLayer, AuthoringChart>()
  const duplicate = (slot: TemplateLayer, c: AuthoringChart) => {
    for (const [other, bound] of placed) {
      if (other.type !== slot.type || c.datasetId !== bound.datasetId) continue
      if (
        slot.tab &&
        other.tab?.parent === slot.tab.parent &&
        other.tab.position !== slot.tab.position
      )
        continue
      if (
        c === bound ||
        (isEqual(c.dimensions, bound.dimensions) &&
          isEqual(c.metrics, bound.metrics) &&
          isEqual(c.filters || [], bound.filters || []))
      )
        return true
    }
    return false
  }
  const recommended = (l: TemplateLayer) => charts[(hints?.choices?.[slots.indexOf(l)] || 0) - 1]
  const link = (l: TemplateLayer, c: AuthoringChart) => {
    placed.set(l, c)
    used.add(c)
    native.assignments.set(l.index, [c.key])
    const caption = hints?.captions?.[slots.indexOf(l)]
    if (recommended(l) === c && caption) native.captions.set(l.index, caption)
  }
  // Two values under one title should describe the same subject. A complete
  // pair takes precedence over a locally plausible but unrelated assignment.
  const metrics = charts.filter(c => c.type === 'indicator')
  for (const [left, right] of pairedReadings(native)) {
    let best = 0
    let pair: AuthoringChart[] = []
    for (const a of metrics)
      for (const b of metrics) {
        if (
          a === b ||
          used.has(a) ||
          used.has(b) ||
          a.datasetId !== b.datasetId ||
          JSON.stringify(a.filters || []) !== JSON.stringify(b.filters || [])
        )
          continue
        const subject = sharedSubject(a.title, b.title)
        if (!subject) continue
        const score =
          subject.length +
          (recommended(left) === a ? 7 : 0) +
          (recommended(right) === b ? 7 : 0) +
          (a.metrics[0].unit !== '%' && b.metrics[0].unit === '%' ? 6 : 0) +
          (a.title.length <= b.title.length ? 2 : 0) +
          (a.metrics[0].unit === '%' && b.metrics[0].unit !== '%' ? -30 : 0)
        if (score > best) {
          best = score
          pair = [a, b]
        }
      }
    if (pair.length) {
      link(left, pair[0])
      link(right, pair[1])
    }
  }
  const available = charts.filter(c => !used.has(c))
  const positions = slots.filter(l => !native.assignments.has(l.index))
  const score = (slot: TemplateLayer, chart: AuthoringChart) => {
    // The native progress renderer divides the second measure by the first.
    // Matching units alone cannot establish that the first is a target.
    if (slot.type === 'progress-bar' && recommended(slot) !== chart) return 0
    const base = compatibility(slot, chart, geo)
    if (!base) return 0
    const main = slot.box.type === 'primary' && metrics[0] === chart
    // A standalone number cannot move a long unit to a separate title line.
    // Prefer short units for tight readouts, leaving longer ones for cards.
    const tight =
      slot.text?.values === 1 && !slot.text.labels.length && slot.rect.width < (slot.font || 16) * 5
    const unit = chart.metrics[0]?.unit || ''
    const fit = tight ? (unit === '%' ? 30 : -9 * Math.max(0, unit.length - 1)) : 0
    return base + (recommended(slot) === chart ? 27 : 0) + (main ? 85 : 0) + fit
  }
  const result = assignment(
    positions.map(l => [...available.map(c => -score(l, c)), ...positions.map(() => 0)])
  )
  for (const [i, slot] of positions.entries()) {
    const chart = available[result[i]]
    if (chart && score(slot, chart) > 0 && !duplicate(slot, chart)) link(slot, chart)
  }
  // A repeated tab may present the same verified distribution. Never invent
  // a second dimension or use a growth rate as the denominator of a pie.
  for (const slot of positions.filter(l => !native.assignments.has(l.index))) {
    if (slot.box.role === 'metric') continue
    const [fallback] = charts
      .filter(c => score(slot, c) > 0 && !duplicate(slot, c))
      .sort((a, b) => score(slot, b) - score(slot, a))
    if (fallback) link(slot, fallback)
  }
}

function candidate(analysis: AuthoringChart, i: number, catalog?: AuthoringDataset[]) {
  const fields =
    analysis.metrics.length === 2 && catalog?.find(d => d.id === analysis.datasetId)?.fields
  const pair = fields
    ? analysis.metrics.map(m => fields.find(f => f.id === m.fieldId)?.name).join(' / ')
    : ''
  const units = [...new Set(analysis.metrics.map(m => m.unit).filter(Boolean))]
  return [i + 1, analysis.type, pair, analysis.title, ...units]
    .filter(Boolean)
    .join(' ')
    .replace(/[\r\n\t]+/g, ' ')
    .slice(0, 160)
    .trim()
}

export async function planTemplate(
  native: TemplateComposition,
  ctx: VisualizationContext,
  plan: AuthoringPlan,
  conversation: Conversation,
  signal: AbortSignal,
  input: string,
  catalog: AuthoringDataset[] = []
) {
  const { slots } = native
  const { charts } = plan
  const guide = async (
    purpose: 'populate' | 'captions',
    regions: string[],
    directory: string[]
  ) => {
    signal.throwIfAborted()
    const result = await conversation
      .generate(
        {
          action: 'guide',
          purpose,
          components: [],
          datasetIds: [],
          creative: { grouping: { regions, charts: directory } },
          canvasType: ctx.canvasType,
          resourceId: ctx.resourceId,
          draftRevision: ctx.draftRevision
        },
        input.trim() || plan.name
      )
      .catch(() => undefined)
    if (result) void conversation.release(result.proof.sessionId)
    signal.throwIfAborted()
    return result?.plan.guidance
  }
  let hints: PageGuidance | undefined
  const progress = slots.some(slot => slot.type === 'progress-bar')
  if (
    charts.length <= 40 &&
    ((charts.length > 1 && slots.length > 1) || (progress && charts.length > 0))
  ) {
    const regions = slots.map(({ box: b, plot, group, tab, text }, i) =>
      [
        i + 1,
        b.role,
        slots[i].type,
        b.type,
        b.x,
        b.y,
        b.w,
        b.h,
        group ? '组' + group : '',
        tab ? '页签' + tab.parent + '第' + (tab.position + 1) + '页' : '',
        text?.labels?.length ? '短名≤' + Math.max(2, ...text.labels.map(l => l.length)) : '',
        plot ? '维度' + plot.dimensions + ' 度量' + plot.measures : ''
      ]
        .join(' ')
        .trim()
    )
    const pairs = progress || slots.some(s => s.type === 'bidirectional-bar')
    hints = await guide(
      'populate',
      regions,
      charts.map((c, i) => candidate(c, i, pairs ? catalog : undefined))
    )
  }
  const geo = new Set(
    charts
      .filter(chart =>
        catalog
          .find(ds => ds.id === chart.datasetId)
          ?.fields.some(field => field.deType === 5 && field.id === chart.dimensions[0]?.fieldId)
      )
      .map(chart => chart.key)
  )
  bindSlots(native, plan, geo, hints)
  const sections = templateSections(native, charts, catalog)
  if (!sections.length) return
  const { t } = useI18n('ai_authoring')
  const directory = sections.flatMap(({ keys }, i) =>
    charts.filter(c => keys.includes(c.key)).map(c => candidate(c, i))
  )
  const titles =
    sections.length <= 8 && directory.length <= 40
      ? (
          await guide(
            'captions',
            sections.map((s, i) => {
              const label = native.layers.find(l => l.index === s.index)
              const length = Math.max(
                2,
                Math.min(12, Math.floor(label.rect.width / (label.font || 16)))
              )
              return i + 1 + ' metric × ' + s.keys.length + ' 标题最多' + length + '字'
            }),
            directory
          )
        )?.captions
      : undefined
  for (const [i, section] of sections.entries()) {
    const name = titles?.[i]?.trim()
    // Long lists of unrelated measures read poorly on a single small
    // ribbon. Retain a short common topic, otherwise use a neutral heading.
    const compact = name && Array.from(name).length <= 12 && name.split(/[、，,]/).length < 3
    const members = charts.filter(c => section.keys.includes(c.key))
    const topics = members.map(c => c.title).slice(0, 2)
    const label = compact ? name : topics.join('与') || t('reference.indicatorGroup')
    const repeated = [...native.sections.values()].filter(
      text => text === label || text.startsWith(label + ' ')
    ).length
    native.sections.set(section.index, repeated ? label + ' ' + (repeated + 1) : label)
  }
}
