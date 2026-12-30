import { cloneDeep } from 'lodash-es'
import { hasMobileGeometry, initTabMobileLayout } from '@/utils/canvasUtils'
import type { NativeEditChange, NativeValues } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'

// MobileConfigPanel persists the root override; dashboard.mobileSetting is a legacy theme default.
export const defaultMobileBackground = {
  customSetting: false,
  backgroundColorSelect: false,
  backgroundImageEnable: false,
  color: '#ffffff',
  background: ''
}

type Item = NativeCanvasSnapshot['componentData'][number]
const mirrors = {
  mStyle: 'style',
  mEvents: 'events',
  mCommonBackground: 'commonBackground',
  customAttrMobile: 'customAttr',
  customStyleMobile: 'customStyle'
}
const coordinates = ['mx', 'my', 'mSizeX', 'mSizeY'] as const
const mobilePath =
  /^\/(?:mobileLayout|inMobile|mx|my|mSizeX|mSizeY|mStyle|mEvents|mCommonBackground|customAttrMobile|customStyleMobile|mobileSetting)(?:\/|$)|\/(?:mPlaceholder|mQueryConditionWidth)$/
export const hasMobileEdit = (changes: NativeEditChange[] = []) =>
  changes.some(
    c =>
      c.op === 'set' &&
      Object.entries(c.values).some(
        ([path, value]) =>
          mobilePath.test(path) ||
          (path === '/pivotFormulas' &&
            Array.isArray(value) &&
            value.some(r => r?.device === 'mobile'))
      )
  )
export const hasDesktopEdit = (changes: NativeEditChange[] = []) =>
  changes.some(
    c =>
      c.op !== 'set' ||
      Object.entries(c.values).some(([path, value]) =>
        path === '/pivotFormulas' && Array.isArray(value)
          ? value.some(r => r?.device !== 'mobile')
          : !mobilePath.test(path)
      )
  )
export const desktopSection = (section: string): string | undefined =>
  Object.hasOwn(mirrors, section) ? mirrors[section] : undefined
export const mobileSource = (source: object): Record<string, unknown> => {
  const copy: Record<string, unknown> = { ...source }
  for (const [mobile, desktop] of Object.entries(mirrors)) {
    if (source[desktop]) copy[mobile] = source[mobile] || source[desktop]
  }
  return copy
}

// The mobile Tab editor initializes unconfigured children in desktop reading order. Run that
// original geometry algorithm on lightweight copies so projection cannot mutate the live canvas.
export function mobilePlacements(items: Item[], root: boolean): Map<string, NativeValues> {
  const copies = items.map(item => ({
    id: String(item.id),
    component: item.component,
    innerType: item.innerType,
    x: item.x,
    y: item.y,
    sizeX: item.sizeX,
    sizeY: item.sizeY,
    ...Object.fromEntries(coordinates.map(k => [k, item[k]]))
  }))
  if (!root) initTabMobileLayout({ component: 'DeTabs', propValue: [{ componentData: copies }] })
  const nextRow = items
    .filter(i => i.inMobile && hasMobileGeometry(i))
    .reduce((n, i) => Math.max(n, i.my + i.mSizeY), 1)
  return new Map(
    copies.map((copy, i) => {
      const has = hasMobileGeometry(copy)
      const values = {
        '/mx': has ? copy['mx'] : root ? 1 : copy.x,
        '/my': has ? copy['my'] : root ? nextRow : copy.y,
        '/mSizeX': has ? copy['mSizeX'] : root ? 72 : copy.sizeX,
        '/mSizeY': has ? copy['mSizeY'] : root ? 20 : copy.sizeY,
        ...(root ? { '/inMobile': !!items[i].inMobile } : {})
      }
      return [copy.id, values]
    })
  )
}

export function applyMobilePositions(
  items: Item[],
  before: Map<string, NativeValues>,
  changes: NativeEditChange[],
  invalid: () => never
) {
  const touched = new Map<string, NativeValues>()
  for (const c of changes)
    if (c.op === 'set' && c.scope === 'componentData' && c.id) {
      for (const [p, v] of Object.entries(c.values))
        if (p === '/inMobile' || coordinates.some(k => '/' + k === p)) {
          const row = touched.get(c.id) || {}
          row[p] = v
          touched.set(c.id, row)
        }
    }
  if (!touched.size) return
  // Resolve additions after positioned components. This matches addToMobile in the native iframe
  // and gives two additions in one response separate rows. Explicit coordinates always win.
  let bottom = 1
  const boxes: { id: string; x: number; y: number; w: number; h: number }[] = []
  const append = (item: Item, automatic: boolean) => {
    const id = String(item.id),
      old = before.get(id),
      patch = touched.get(id) || {}
    if (!old || ('/inMobile' in old && !item.inMobile)) return
    const adding = '/inMobile' in old && !old['/inMobile'] && patch['/inMobile'] === true
    if (automatic !== (adding && !Object.hasOwn(patch, '/my'))) return
    const rect = coordinates.map((k, i) =>
      Number(patch['/' + k] ?? (adding ? [1, bottom, 72, 20][i] : old['/' + k]))
    )
    const [x, y, w, h] = rect
    if (!rect.every(n => Number.isInteger(n) && n > 0) || x + w > 73) return invalid()
    if (touched.has(id))
      coordinates.forEach((k, i) => {
        item[k] = rect[i]
      })
    bottom = Math.max(bottom, y + h)
    boxes.push({ id, x, y, w, h })
  }
  for (const auto of [false, true]) items.forEach(i => append(i, auto))
  boxes.forEach((a, i) => {
    if (
      boxes
        .slice(i + 1)
        .some(
          b =>
            (touched.has(a.id) || touched.has(b.id)) &&
            a.x < b.x + b.w &&
            b.x < a.x + a.w &&
            a.y < b.y + b.h &&
            b.y < a.y + a.h
        )
    )
      return invalid()
  })
}

export function mobilePreviewSnapshot(
  snapshot: NativeCanvasSnapshot,
  items: Item[],
  root: boolean
): NativeCanvasSnapshot {
  const copy = cloneDeep({ ...snapshot, componentData: items }),
    positions = mobilePlacements(items, root)
  const display = (item: Item, geometry: NativeValues) => {
    item.x = Number(geometry['/mx'])
    item.y = Number(geometry['/my'])
    item.sizeX = Number(geometry['/mSizeX'])
    item.sizeY = Number(geometry['/mSizeY'])
    for (const k of ['mStyle', 'mEvents', 'mCommonBackground'])
      if (item[k]) item[desktopSection(k)!] = item[k]
    if (item.component === 'VQuery' && Array.isArray(item.propValue))
      for (const c of item.propValue) {
        c.placeholder = c.mPlaceholder || c.placeholder
        c.queryConditionWidth = c.mQueryConditionWidth || c.queryConditionWidth
      }
    if (item.component === 'DeTabs')
      for (const tab of item.propValue || []) {
        const children = tab.componentData || [],
          pos = mobilePlacements(children, false)
        children.forEach(child => display(child, pos.get(String(child.id))!))
      }
    const chart = copy.canvasViewInfo[item.id]
    if (chart) {
      chart.customAttr = chart.customAttrMobile || chart.customAttr
      chart.customStyle = chart.customStyleMobile || chart.customStyle
    }
  }
  copy.componentData = copy.componentData.filter(i => !root || i.inMobile)
  copy.componentData.forEach(i => display(i, positions.get(String(i.id))!))
  const mobile = copy.canvasStyleData.mobileSetting
  if (mobile?.customSetting) {
    if (mobile.backgroundColorSelect)
      Object.assign(copy.canvasStyleData, {
        backgroundColorSelect: true,
        backgroundColor: mobile.color
      })
    if (mobile.backgroundImageEnable)
      Object.assign(copy.canvasStyleData, {
        backgroundImageEnable: true,
        background: mobile.background
      })
  }
  return copy
}
