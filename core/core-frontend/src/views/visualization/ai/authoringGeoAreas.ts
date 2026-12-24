import { getWorldTree, listCustomGeoArea } from '@/api/map'
import { getAreaMapping } from '@/views/chart/components/editor/util/areaMapping'
import type { NativeEditChange } from '@/api/visualization/authoringTypes'
import { useI18n } from '@/hooks/web/useI18n'

export const mapRegion = '/customAttr/map/id'
export const mapNames = '/senior/areaMapping'
type ChartArea = ChartObj['customAttr']['map']
interface AreaEdit {
  area?: ChartArea
  mapping?: Record<string, string>
  id: string
}

async function resolveRegion(name: string): Promise<ChartArea> {
  const [tree, custom] = await Promise.all([getWorldTree(), listCustomGeoArea()])
  const matches = new Map<string, ChartArea>()
  const visit = (node: AreaNode | CustomGeoArea, parent: string) => {
    const path = parent ? parent + '/' + node.name : node.name
    if ([String(node.id), node.name, path].includes(name))
      matches.set(String(node.id), {
        id: String(node.id),
        level: ('level' in node ? node.level : undefined) as ChartArea['level']
      })
    if ('children' in node) node.children?.forEach(c => visit(c, path))
  }
  visit(tree.data, '')
  custom.data.forEach(item => visit(item, ''))
  if (matches.size !== 1) throw Error(useI18n('ai_authoring').t('editor.geo_area_choice', { name }))
  return [...matches.values()][0]
}

export async function hydrateGeoEdits(
  views: Record<string, ChartObj>,
  changes: NativeEditChange[]
) {
  const edits: Record<string, AreaEdit> = Object.create(null)
  const byChart = new Map<string, Record<string, unknown>>()
  for (const c of changes)
    if (c.scope === 'canvasViewInfo' && c.op === 'set' && c.id)
      byChart.set(c.id, { ...byChart.get(c.id), ...c.values })
  await Promise.all(
    [...byChart].map(async ([id, values]) => {
      if (!(mapRegion in values || mapNames in values)) return
      const chart = views[id]
      if (!chart) throw Error(useI18n('ai_authoring').t('outdated'))
      const area =
        typeof values[mapRegion] === 'string' ? await resolveRegion(values[mapRegion]) : undefined
      const areaId = area?.id || chart.customAttr?.map?.id
      if (!areaId) throw Error(useI18n('ai_authoring').t('outdated'))
      const edit: AreaEdit = { id: areaId, area }
      if (mapNames in values) {
        const mappings = values[mapNames]
        if (!Array.isArray(mappings) || values['/senior/useGlobalAreaMapping'] === true)
          throw Error(useI18n('ai_authoring').t('outdated'))
        const base = await getAreaMapping(areaId)
        const updated = { ...base, ...chart.senior?.areaMapping?.[areaId] }
        for (const entry of mappings) {
          if (!Object.hasOwn(updated, entry.name) || !entry.value)
            throw Error(
              useI18n('ai_authoring').t('editor.geo_mapping_choice', { name: entry.name })
            )
          updated[entry.name] = entry.value
        }
        edit.mapping = updated
      }
      edits[id] = edit
    })
  )
  return edits
}
