import { useI18n } from '@/hooks/web/useI18n'
import type { AuthoringChart, AuthoringDataset } from '@/api/visualization/authoringTypes'
import { type TemplateComposition, type TemplateLayer } from './templateDesign'

// Only accept a short alias when its characters still refer to the binding we kept.
export function abbreviatedTitle(title: string, hint?: string) {
  if (!hint || !title || hint.length >= title.length) return title
  const normalize = (s: string) =>
    Array.from(
      s
        .normalize('NFKC')
        .toLowerCase()
        .replace(/[^\p{L}\p{N}%]/gu, '')
    )
  const original = normalize(title)
  const short = normalize(hint)
  if (short.length < 2) return title
  let offset = 0
  for (const letter of short) {
    const index = original.indexOf(letter, offset)
    if (index < 0) return title
    offset = index + 1
  }
  return hint
}

// An annual series can currently have just one observed year.
export function annualCaption(title: string) {
  return title.replace(/^历年(?=.+)/, '年度')
}

export function sharedSubject(a: string, b: string) {
  let longest = ''
  for (let start = 0; start < a.length - 1; start++) {
    for (let end = start + longest.length + 1; end <= a.length; end++) {
      const word = a.slice(start, end)
      if (!b.includes(word)) break
      // A shared character can belong to two different measure names
      // (增加值 and 增速). It must not become part of the group heading.
      if (
        word.endsWith('增') &&
        /[加速幅量长]/.test(a.charAt(end) + b.charAt(b.indexOf(word) + word.length))
      )
        continue
      if (
        !/^(?:人均|年度|平均|增速|增量|占比|数量|其中|总额|增长|同比|总量|金额|合计|增加值|增长率|销售额|增长速度|全市)$/.test(
          word
        )
      )
        longest = word
    }
  }
  return longest.length >= 2 ? longest : ''
}

export function pairedReadings(native: TemplateComposition) {
  const groups = new Map<number, TemplateLayer[]>()
  for (const layer of native.slots) {
    if (!layer.group || layer.box.role !== 'metric') continue
    const group = groups.get(layer.group) || []
    group.push(layer)
    groups.set(layer.group, group)
  }
  return [...groups.values()].filter(
    group =>
      group.length === 2 &&
      native.layers.some(l => l.kind === 'caption' && l.group === group[0].group)
  )
}

function related(label: TemplateLayer, native: TemplateComposition) {
  const a = label.box
  const cx = a.x + a.w / 2,
    cy = a.y + a.h / 2
  const available = native.slots.filter(
    l => l.tab?.parent === label.tab?.parent && l.tab?.position === label.tab?.position
  )
  const siblings = available.filter(l => label.group && l.group === label.group)
  if (siblings.length) return siblings
  const distance = (l: TemplateLayer) => {
    const b = l.box
    const x = Math.max(b.x - cx, cx - b.x - b.w, 0)
    const y = Math.min(Math.abs(b.y - cy), Math.abs(b.y + b.h - cy))
    return x * 2 + y + Math.abs(cx - b.x - b.w / 2) * 0.2 + (b.y < cy && a.w > 90 ? 75 : 0)
  }
  const candidates = available.length ? available : native.slots
  const nearest = [...candidates].sort((x, y) => distance(x) - distance(y))[0]
  if (!nearest) return []
  const strip = native.layers.find(l => l.index === label.group)?.box || a
  const row = candidates.filter(
    l =>
      l.box.role === 'metric' &&
      Math.abs(l.box.y - nearest.box.y) < Math.max(25, Math.min(140, nearest.box.h * 2.2)) &&
      l.box.y >= a.y + a.h / 2 &&
      l.box.x + l.box.w / 2 >= strip.x - 8 &&
      l.box.x + l.box.w / 2 <= strip.x + strip.w + 8
  )
  return nearest.box.role === 'metric' && row.length > 1 && strip.w > nearest.box.w * 1.5
    ? row
    : [nearest]
}

export function missingTemplateData(layer: TemplateLayer, heading = false) {
  const { t } = useI18n('ai_authoring')
  if (layer.box.role === 'map') return t('reference.geoMissing')
  if (layer.type === 'progress-bar')
    return t(heading ? 'reference.progressTitle' : 'reference.progressMissing')
  if (layer.type === 'bidirectional-bar')
    return t(heading ? 'reference.comparisonTitle' : 'reference.comparisonMissing')
}

export function templateSections(
  native: TemplateComposition,
  charts: AuthoringChart[],
  catalog: AuthoringDataset[]
) {
  const { t } = useI18n('ai_authoring')
  const byKey = new Map(charts.map(c => [c.key, c]))
  const sections: { index: number; keys: string[] }[] = []
  native.sections = new Map()
  for (const label of native.layers.filter(l => l.kind === 'caption')) {
    const neighbors = related(label, native)
    const keys = neighbors.flatMap(l => native.assignments.get(l.index) || [])
    // A date printed in the example is not evidence of the new reporting
    // period. Attribute the reading to its actual source instead.
    if (
      /(?:19|20|21)\d{2}\s*(?:年\s*\d{1,2}\s*月|[-/.]\d{1,2}[-/.]\d{1,2})/.test(
        label.text?.text || ''
      )
    ) {
      const datasetIds = new Set(keys.map(key => byKey.get(key)?.datasetId))
      const source = datasetIds.size === 1 ? catalog.find(ds => datasetIds.has(ds.id)) : undefined
      if (source?.name) {
        native.sections.set(label.index, source.name)
        continue
      }
    }
    const titles = keys.map(k => byKey.get(k)?.title).filter(Boolean)
    if (titles.length > 1) {
      const subject = titles.reduce(sharedSubject)
      if (subject && neighbors.every(l => label.group && l.group === label.group)) {
        native.sections.set(label.index, subject)
        continue
      }
      sections.push({ index: label.index, keys })
    } else if (titles.length) {
      const target = neighbors.find(l => native.assignments.has(l.index))
      const short = target && native.captions?.get(target.index)
      const characters = label.rect.width / (label.font || 16)
      const tight = characters < titles[0].length && characters > 3.5
      native.sections.set(
        label.index,
        annualCaption(tight ? abbreviatedTitle(titles[0], short) : titles[0])
      )
    } else if (neighbors.length) {
      const reason = neighbors.length === 1 && missingTemplateData(neighbors[0], true)
      native.sections.set(label.index, reason || t('reference.unbound'))
    }
  }
  return sections
}

export function readingLabel(native: TemplateComposition, layer: TemplateLayer, title: string) {
  const hint = abbreviatedTitle(title, native.captions?.get(layer.index))
  // A suffix such as "占比" is meaningful only with a separate subject.
  const short =
    /^(?:第.产业|.*生产总值)|^(?:占比|总额|总值|增长率|增速|增加值)$/.test(title) ||
    /^(?:占比|总额|总值|增长率|增速|增加值)$/.test(hint)
      ? title
      : hint
  if (!layer.group) return short
  const heading = native.layers.find(l => l.kind === 'caption' && l.group === layer.group)
  const subject = heading && native.sections?.get(heading.index)
  if (!subject || !title.includes(subject)) return short
  const detail = title.slice(title.indexOf(subject) + subject.length)
  if (detail && !/^(总额|总量|合计|总计)$/.test(detail)) return detail
  const prefix = title.slice(0, title.indexOf(subject))
  if (/^(?:第.+|新增|净增|减少|累计|本期|上期)$/.test(prefix)) return prefix
  return /[一-龥]/.test(title) ? '现值' : short
}
