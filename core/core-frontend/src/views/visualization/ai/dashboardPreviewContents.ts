import type { NativeCanvasSnapshot } from './nativeCanvas'
import { defineAsyncComponent } from 'vue'
import { get, isEqual } from 'lodash-es'
import chartViewManager from '@/views/chart/components/js/panel'
import { ChartLibraryType } from '@/views/chart/components/js/panel/types'

type Item = NativeCanvasSnapshot['componentData'][number]
const nativePreviews = new Set([
  ChartLibraryType.G2,
  ChartLibraryType.L7,
  ChartLibraryType.L7_PLOT,
  ChartLibraryType.S2,
  ChartLibraryType.INDICATOR
])
export const nativePreviewComponents = {
  CanvasIcon: defineAsyncComponent(() => import('@/custom-component/canvas-icon/Component.vue')),
  CanvasBoard: defineAsyncComponent(() => import('@/custom-component/canvas-board/Component.vue')),
  SvgTriangle: defineAsyncComponent(
    () => import('@/custom-component/svgs/svg-triangle/Component.vue')
  ),
  SvgStar: defineAsyncComponent(() => import('@/custom-component/svgs/svg-star/Component.vue')),
  ScrollText: defineAsyncComponent(() => import('@/custom-component/scroll-text/Component.vue')),
  DeTimeClock: defineAsyncComponent(() => import('@/custom-component/de-time-clock/Component.vue')),
  Picture: defineAsyncComponent(() => import('@/custom-component/picture/Component.vue')),
  DeDecoration: defineAsyncComponent(
    () => import('@/custom-component/de-decoration/Component.vue')
  ),
  RectShape: defineAsyncComponent(() => import('@/custom-component/rect-shape/Component.vue')),
  CircleShape: defineAsyncComponent(() => import('@/custom-component/circle-shape/Component.vue'))
}
export function hasChartPreview(c: Item, view?: ChartObj) {
  return (
    c.component === 'UserView' &&
    !!view &&
    nativePreviews.has(chartViewManager.getChartView(view.render, view.type)?.library)
  )
}

export interface GridPreviewContent {
  image?: string
}

// Retain the native controls and scoped CSS, without mounting a second VQuery or
// registering query handlers. Only the isolated clone receives proposed styles.
function proposedQuery(
  content: HTMLElement,
  item: Item,
  original: Item,
  style: Record<string, any>
) {
  const clone = content.cloneNode(true) as HTMLElement
  const root = clone.matches('.v-query-container')
    ? clone
    : clone.querySelector<HTMLElement>('.v-query-container')
  const body = root?.querySelector<HTMLElement>('.v-query')
  if (!root || !body) return
  const apply = (selector: string, properties: Partial<CSSStyleDeclaration>) => {
    root.querySelectorAll<HTMLElement>(selector).forEach(el => Object.assign(el.style, properties))
  }
  const layout = style.labelShow === false ? 'horizontal' : style.layout || 'horizontal'
  body.classList.remove('horizontal', 'vertical')
  body.classList.add(layout)
  body.classList.toggle('title-show', !!style.titleShow && !!style.title)
  let title = root.querySelector<HTMLElement>(':scope > .title')
  if (style.titleShow) {
    if (!title) {
      title = document.createElement('p')
      title.className = 'title'
      for (const name of root.getAttributeNames().filter(n => n.startsWith('data-v-'))) {
        title.setAttribute(name, '')
      }
      root.prepend(title)
    }
    title.textContent = style.title || ''
    title.style.color = style.titleColor || '#1f2329'
    title.style.textAlign = style.titleLayout || 'left'
  } else {
    title?.remove()
  }
  const spacing = style.nameboxSpacing ?? 8
  apply('.query-field', { paddingTop: layout === 'horizontal' ? '0' : spacing + 22 + 'px' })
  apply('.label', { marginRight: (layout === 'horizontal' ? spacing : 8) + 'px' })
  apply('.label-wrapper', { display: style.labelShow === false ? 'none' : '' })
  apply('.label-wrapper-text', { color: style.labelColor || '' })
  apply('.query-item', { marginRight: (style.queryConditionSpacing ?? 16) + 'px' })
  const height = (style.queryConditionHeight ?? 32) + 'px'
  apply('.ed-select__wrapper,.text-search-select .ed-input__wrapper', { height })
  root
    .querySelectorAll<HTMLElement>('.ed-input,.ed-date-editor')
    .forEach(el => el.style.setProperty('--ed-input-height', height))
  apply('.query-button .is-plain', { color: style.btnColor, borderColor: style.btnColor })
  apply('.query-button .ed-button--primary', {
    color: style.labelColorBtn,
    backgroundColor: style.btnColor,
    borderColor: style.btnColor
  })
  const controls =
    '.ed-select__wrapper,.ed-input__wrapper,.ed-date-editor,.num-search-select,.text-search-select'
  root.querySelectorAll<HTMLElement>(controls).forEach(el => {
    if (style.bgColor) el.style.setProperty('background-color', style.bgColor, 'important')
    if (style.borderColor) {
      el.style.setProperty('border-color', style.borderColor, 'important')
      el.style.setProperty('--ed-input-border-color', style.borderColor)
      el.style.setProperty('--ed-border-color', style.borderColor)
    }
  })
  const conditions = Array.isArray(item.propValue) ? item.propValue.filter(c => c.visible) : []
  const previous = Array.isArray(original.propValue)
    ? original.propValue.filter(c => c.visible)
    : []
  const rows = new Map(
    [...root.querySelectorAll<HTMLElement>('.query-item')].map((row, i) => [previous[i]?.id, row])
  )
  const container = root.querySelector('.query-fields-container')
  const buttons = container?.querySelector('.query-button') || null
  for (const row of rows.values()) row.remove()
  for (const condition of conditions) {
    const row = rows.get(condition.id)
    const old = previous.find(c => c.id === condition.id)
    // Controls with different bindings/types must never show cached values from the old control.
    if (
      !row ||
      !old ||
      !container ||
      old.displayType !== condition.displayType ||
      !isEqual(old.field, condition.field) ||
      !isEqual(old.defaultValue, condition.defaultValue)
    )
      return
    container.insertBefore(row, buttons)
    const label = row.querySelector<HTMLElement>('.label-wrapper-text')
    if (label) label.textContent = condition.name
    const wrapper = row.querySelector<HTMLElement>('.label-wrapper')
    wrapper?.querySelector('.required')?.remove()
    if (condition.required && wrapper) {
      const required = document.createElement('span')
      required.className = 'required'
      required.textContent = '*'
      wrapper.append(required)
    }
    const placeholder = style.placeholderShow === false ? ' ' : condition.placeholder || ' '
    row
      .querySelectorAll<HTMLInputElement>('input[placeholder]')
      .forEach(input => (input.placeholder = placeholder))
    row
      .querySelectorAll<HTMLElement>('.ed-select__placeholder.is-transparent')
      .forEach(el => (el.textContent = placeholder))
  }
  clone.querySelectorAll('[id]').forEach(el => el.removeAttribute('id'))
  clone.removeAttribute('id')
  const host = document.createElement('div')
  host.inert = true
  Object.assign(host.style, {
    position: 'fixed',
    left: '-100000px',
    top: '0',
    pointerEvents: 'none',
    width: (item.style.width || content.offsetWidth) + 'px',
    height: (item.style.height || content.offsetHeight) + 'px'
  })
  host.append(clone)
  document.body.append(host)
  return { clone, host }
}

// Capture a read-only image of native controls and text. Do not mount a second query component
// or embed live frames from the editor in a suggestion.
export async function captureGridContents(
  canvasId: string,
  items: Item[],
  views: Record<string, ChartObj>,
  proposedViews: Record<string, ChartObj>,
  originalItems: Item[]
) {
  const contents: Record<string, GridPreviewContent> = Object.create(null)
  const editor = document.getElementById('editor-' + canvasId)
  for (const c of items) {
    if (c.isShow === false || Object.hasOwn(nativePreviewComponents, c.component)) continue
    const native = document.getElementById('shape-id-' + c.id)
    const inner =
      native && editor?.contains(native)
        ? native.querySelector<HTMLElement>('.shape-inner')
        : undefined
    if (!inner) continue
    if (hasChartPreview(c, proposedViews[c.id])) continue
    const tabs = c.component === 'DeTabs' || c.component === 'DeScreen'
    const content = tabs
      ? inner.querySelector<HTMLElement>(
          '[role="tabpanel"]:not([aria-hidden="true"]), .ed-tabs__content'
        )
      : inner.querySelector<HTMLElement>(':scope > .component-slot') || inner
    if (!content || content.querySelector('iframe,object,embed,video,audio')) continue
    if (c.component === 'UserView' && !isEqual(views[c.id], proposedViews[c.id])) continue
    const { toPng } = await import('html-to-image')
    const before = get(views[c.id], 'customStyle.component')
    const after = get(proposedViews[c.id], 'customStyle.component')
    const original = originalItems.find(item => item.id === c.id)
    const restyleQuery =
      c.component === 'VQuery' &&
      original &&
      (!isEqual(before, after) || !isEqual(original.propValue, c.propValue))
    const query = restyleQuery ? proposedQuery(content, c, original, after || {}) : undefined
    if (!restyleQuery && original && !isEqual(original.propValue, c.propValue)) continue
    if (restyleQuery && !query) continue
    try {
      contents[c.id] = {
        image: await toPng(query?.clone || content, { skipFonts: true, pixelRatio: 1 })
      }
    } catch {
      // A cross-origin asset may disallow rasterization. Its geometry and label remain available.
    } finally {
      query?.host.remove()
    }
  }
  return contents
}
