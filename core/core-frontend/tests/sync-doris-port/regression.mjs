import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'
import { compileScript, parse } from '@vue/compiler-sfc'
import { transformSync } from 'esbuild'
import * as vue from 'vue'
import { renderToString } from 'vue/server-renderer'

const file = new URL('../../src/views/menu/system/sync/ds/form/EditorDetail.vue', import.meta.url)
const { descriptor } = parse(readFileSync(file, 'utf8'))
const script = compileScript(descriptor, { id: 'doris', inlineTemplate: true })
const { code } = transformSync(script.content, { loader: 'ts', format: 'cjs' })
const dependencies = {
  vue,
  'element-plus-secondary': {
    ElForm: (_, { slots }) => vue.h('div', slots.default?.()),
    ElIcon: () => null
  },
  '@/components/custom-password': { CustomPassword: () => null },
  '@/components/icon-custom': { Icon: () => null },
  '@/hooks/web/useI18n': { useI18n: () => ({ t: key => key }) },
  './option': { SYNC_DATASOURCE_ROLE: { TARGET: 2 } },
  './useDatasourceError': { useDatasourceError: () => ({ clear: () => undefined }) },
  'lodash-es': { cloneDeep: structuredClone }
}
const component = { exports: {} }
new Function('module', 'require', code)(component, name => dependencies[name] ?? {})

for (const [fePort, bePort] of [
  ['8030', '8040'],
  [8030, 8040],
  [undefined, undefined]
]) {
  test('Doris 编辑保留 HTTP 端口类型 ' + typeof fePort, async () => {
    const configuration = { fePort, bePort }
    const form = { type: 'doris', datasourceRole: 2, configuration }
    const app = vue.createSSRApp(component.exports.default, { form, activeStep: 1 })
    const ports = {}
    // 仅渲染表单插槽，模拟数字输入框挂载时对字符串端口的回写
    const slot = (_, { slots }) => vue.h('div', slots.default?.())
    for (const name of ['ElFormItem', 'ElRow', 'ElCol']) app.component(name, slot)
    app.component('ElInputNumber', props => {
      const key = props.placeholder?.split(' ')[0]
      if (key === 'FE' || key === 'BE') {
        const value = props.modelValue
        ports[key] = props['onUpdate:modelValue']
        if (typeof value === 'string') ports[key](Number(value))
      }
      return null
    })
    app.config.warnHandler = msg => {
      if (!msg.startsWith('Failed to resolve component')) throw Error(msg)
    }
    await renderToString(app)
    assert.deepEqual(configuration, { fePort, bePort })
    ports.FE(8031)
    ports.BE(8041)
    assert.equal(Number(configuration.fePort), 8031)
    assert.equal(Number(configuration.bePort), 8041)
    ports.FE(null)
    assert.equal(configuration.fePort, null)
  })
}
