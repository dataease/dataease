import { getCustomGeoArea } from '@/api/map'
import { getGeoJsonFile } from '../../js/util'

export async function getAreaMapping(
  areaId: string,
  global = false
): Promise<Record<string, string>> {
  if (!areaId) return {}
  if (areaId.startsWith('custom_')) {
    const { data } = await getCustomGeoArea(areaId)
    return Object.fromEntries(data.map(area => [area.name, area.name]))
  }
  const geo = await getGeoJsonFile(areaId, global)
  const mapped = geo && 'deMapping' in geo ? geo.deMapping : undefined
  if (global && mapped && typeof mapped === 'object') {
    const pairs = Object.entries(mapped).filter(
      (entry): entry is [string, string] => typeof entry[1] === 'string'
    )
    return Object.fromEntries(pairs)
  }
  const key = Object.keys(geo?.features?.[0]?.properties || {})
    .filter(k => k.startsWith('NAME_'))
    .at(-1)
  const result: [string, string][] = []
  for (const feature of geo?.features || []) {
    const name = feature.properties?.name || (key && feature.properties?.[key])
    if (typeof name === 'string' && name) result.push([name, name])
  }
  return Object.fromEntries(result)
}
