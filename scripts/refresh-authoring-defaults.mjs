// Refresh trusted visual defaults from the running local frontend after changing native constructors.
// Uses the browser tools installed in tests/browser. No session or dataset is required.
import { createRequire } from 'node:module'
import { readFile, writeFile } from 'node:fs/promises'

const require = createRequire(new URL('../tests/browser/package.json', import.meta.url))
const { chromium } = require('@playwright/test')
const browser = await chromium.launch({ channel: 'chrome' })
try {
  const page = await browser.newPage({ locale: 'en-US' })
  const origin = process.env.DATAEASE_DEV_ORIGIN || 'http://127.0.0.1:7070/'
  await page.goto(origin, { waitUntil: 'domcontentloaded' })
  await page.waitForFunction(() => document.querySelector('#app')?.__vue_app__)
  const ui = await page.evaluate(async () => {
    const { findNewComponentFromList: component } = await import(
      '/src/custom-component/component-list.ts'
    )
    const { createUserView, createQueryView } = await import(
      '/src/views/chart/components/editor/util/newChartView.ts'
    )
    const { adaptCurTheme, adaptTitleFontFamily } = await import('/src/utils/canvasStyle.ts')
    const { infoFormat } = await import('/src/custom-component/v-query/options.ts')
    const {
      DEFAULT_CANVAS_STYLE_DATA_LIGHT: dashboard,
      DEFAULT_CANVAS_STYLE_DATA_SCREEN_DARK: dataV
    } = await import('/src/views/chart/components/editor/util/dataVisualization.ts')
    const pick = (o, keys) => Object.fromEntries(keys.map((k) => [k, o[k]]))
    const visual = (v) => pick(v, ['customAttr', 'customStyle', 'senior'])
    const copy = (o) => JSON.parse(JSON.stringify(o))
    const diff = (a, b) =>
      Object.fromEntries(
        Object.entries(b)
          .filter(([k, v]) => JSON.stringify(a?.[k]) !== JSON.stringify(v))
          .map(([k, v]) => [
            k,
            v && typeof v === 'object' && !Array.isArray(v) && a?.[k] ? diff(a[k], v) : v
          ])
      )
    const canvases = { dashboard: copy(dashboard), dataV: copy(dataV) }
    const styled = (type, style) => {
      const view = createUserView(
        component('UserView', type, { value: style.dashboard.themeColor })
      )
      adaptCurTheme(view.customStyle, view.customAttr, style)
      adaptTitleFontFamily(style.fontFamily, view)
      return copy(visual(view))
    }
    const base = styled('bar', dashboard)
    const dark = styled('bar', dataV)
    const types = {},
      screenTypes = {}
    for (const t of [
      'bar',
      'bar-group',
      'line',
      'table-normal',
      'indicator',
      'pie',
      'chart-mix-group',
      'chart-mix-dual-line'
    ]) {
      types[t] = diff(base, styled(t, dashboard))
      screenTypes[t] = diff(dark, styled(t, dataV))
    }
    const components = {}
    for (const [target, style] of Object.entries(canvases)) {
      const v = component('UserView', 'bar', { value: style.dashboard.themeColor })
      const q = component('VQuery', 'VQuery', { value: style.dashboard.themeColor })
      components[target] = {
        UserView: copy(v),
        VQuery: copy(q),
        queryStyle: createQueryView(q, style.component.filterStyle, '').customStyle
      }
      for (const c of [components[target].UserView, components[target].VQuery])
        for (const k of ['id', 'name', 'label', 'propValue']) delete c[k]
    }
    const condition = infoFormat({ id: '', name: '', datasetId: '', deType: 0, type: '' })
    for (const k of [
      'id',
      'name',
      'field',
      'dataset',
      'displayId',
      'arbitraryTime',
      'arbitraryTimeRange',
      'defaultValue'
    ])
      delete condition[k]
    return {
      canvases: { dashboard: canvases.dashboard, dataV: diff(canvases.dashboard, canvases.dataV) },
      base,
      screenBase: diff(base, dark),
      types,
      screenTypes,
      components: {
        dashboard: components.dashboard,
        dataV: diff(components.dashboard, components.dataV)
      },
      condition
    }
  })
  const target = new URL(
    '../sdk/api/api-base/src/main/resources/ai/visualization-native-defaults.json',
    import.meta.url
  )
  const text = JSON.stringify(ui, null, 2) + '\n'
  if (process.argv.includes('--write')) await writeFile(target, text)
  else if (JSON.stringify(JSON.parse(await readFile(target, 'utf8'))) !== JSON.stringify(ui)) {
    throw new Error('Native authoring defaults have changed. Review a refresh with --write.')
  }
} finally {
  await browser.close()
}
