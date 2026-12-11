/* eslint-disable @typescript-eslint/no-var-requires -- Node 回归入口。 */
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const { test } = require('node:test')
const vue = require('vue')
const lodash = require('lodash')
const ts = require('typescript')
const { compileScript, parse } = require('@vue/compiler-sfc')

const file = 'src/components/visualization/UserViewEnlarge.vue'
const { descriptor } = parse(fs.readFileSync(process.env.DETAIL_DIALOG_SOURCE || file, 'utf8'), {
  filename: file
})
const script = compileScript(descriptor, { id: 'details-dialog', inlineTemplate: true }).content
function load(source, modules) {
  const exports = {}
  const js = ts.transpileModule(source, {
    compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS }
  }).outputText
  vm.runInNewContext(js, { exports, require: id => modules[id] || {} })
  return exports
}
const { provideChartRuntimeCache } = load(
  fs.readFileSync('src/hooks/web/useChartRuntimeCache.ts', 'utf8'),
  { vue, 'lodash-es': lodash }
)

const renderer = vue.createRenderer({
  createElement: tag => ({ tag }),
  createText: text => ({ text }),
  createComment: text => ({ text }),
  setText: (node, text) => (node.text = text),
  setElementText: (node, text) => (node.text = text),
  insert: (node, parent) => (node.parent = parent),
  remove: node => (node.parent = null),
  parentNode: node => node.parent,
  nextSibling: () => null,
  patchProp: (node, key, oldValue, value) => (node[key] = value)
})
const tick = () => new Promise(resolve => setImmediate(resolve))
const passthrough = (props, { slots }) => slots.default?.()
function mount(t, viewOptions = {}) {
  const view = {
    id: 'same-id',
    type: 'bar',
    customStyle: { text: {} },
    xAxis: [],
    yAxis: [],
    ...viewOptions
  }
  const shared = vue.reactive({})
  const draws = []
  const reads = []
  const model = {
    dvInfo: {},
    editMode: 'edit',
    isIframe: true,
    canvasStyleData: {},
    publicLinkStatus: false,
    getViewDataDetails(id) {
      reads.push(id)
      return shared[id]
    }
  }
  const runtimes = []
  const owner = {
    setup() {
      runtimes.push(
        provideChartRuntimeCache(
          () => view,
          () => 'canvas'
        )
      )
      return () => null
    }
  }
  const chart = {
    setup(props, { expose }) {
      expose({
        renderChartFromDialog: (view, data) =>
          draws.push({ id: view.id, data, request: view.chartExtRequest })
      })
      return () => null
    }
  }
  const dialog = load(script, {
    vue,
    'lodash-es': lodash,
    pinia: { storeToRefs: () => vue.toRefs(vue.reactive(model)) },
    '@/store/modules/data-visualization/dvMain': { dvMainStoreWithOut: () => model },
    '@/utils/utils': {
      deepCopy: lodash.cloneDeep,
      exportPermission: () => [],
      shareAllows: () => true
    },
    '@/hooks/web/useI18n': { useI18n: () => ({ t: key => key }) },
    '@/store/modules/request': { useRequestStoreWithOut: () => ({ loadingMap: {} }) },
    '@/store/modules/permission': { usePermissionStoreWithOut: () => ({ currentPath: '/' }) },
    '@/components/watermark/watermark': { activeWatermarkCheckUser: t.mock.fn() },
    '@/views/chart/components/js/G2TooltipCarousel': {
      default: { closeEnlargeDialogDestroy: t.mock.fn() }
    },
    '../empty-background/src/EmptyBackground.vue': { default: () => null },
    '@/views/chart/components/views/components/ChartComponentS2.vue': { default: chart }
  }).default
  const controls = {}
  const elDialog = {
    props: ['modelValue'],
    emits: ['close', 'update:modelValue'],
    setup(props, { slots, emit }) {
      controls.close = () => {
        emit('update:modelValue', false)
        emit('close')
      }
      return () => vue.h('section', props.modelValue ? slots.default() : [])
    }
  }
  const tabs = {
    emits: ['tab-change', 'update:modelValue'],
    setup(props, { emit }) {
      controls.tab = side => {
        emit('update:modelValue', side)
        emit('tab-change', side)
      }
      return () => null
    }
  }
  const component = vue.ref()
  const app = renderer.createApp({
    render: () => vue.h('main', [vue.h(owner), vue.h(owner), vue.h(dialog, { ref: component })])
  })
  app.component('el-dialog', elDialog).component('el-tabs', tabs)
  for (const name of [
    'el-option-group',
    'el-option',
    'el-select',
    'el-button',
    'el-icon',
    'el-divider',
    'el-tab-pane'
  ]) {
    app.component(name, passthrough)
  }
  app.directive('loading', {})
  app.mount({})
  t.after(() => app.unmount())
  return {
    open: runtime => component.value.dialogInit({}, view, {}, 'details', { scale: 1, runtime }),
    controls,
    runtimes,
    view,
    draws,
    shared,
    reads
  }
}

test('仅在当前图表实例的数据到达后刷新已打开的明细', async t => {
  const f = mount(t)
  const [first, second] = f.runtimes
  f.shared[f.view.id] = ['shared']
  f.open(first)
  second.setDetails({ data: ['other instance'] })
  await tick()
  assert.deepEqual(f.draws, [])
  first.request = { pageSize: 15 }
  first.setDetails({ data: ['first instance'] })
  await tick()
  assert.deepEqual(f.draws, [
    { id: f.view.id, data: ['first instance'], request: { pageSize: 15 } }
  ])
  assert.deepEqual(f.reads, [])
})

test('切换或关闭弹窗后忽略先前实例的晚到响应', async t => {
  const f = mount(t)
  const [first, second] = f.runtimes
  f.open(first)
  f.open(second)
  first.setDetails({ data: ['stale'] })
  await tick()
  assert.deepEqual(f.draws, [])
  f.controls.close()
  second.setDetails({ data: ['closed'] })
  await tick()
  assert.deepEqual(f.draws, [])
  f.open(second)
  await tick()
  assert.deepEqual(
    f.draws.map(draw => draw.data),
    [['closed']]
  )
})

test('组合图在取数期间切轴，按当前轴显示晚到的明细', async t => {
  const f = mount(t, { type: 'chart-mix' })
  f.open(f.runtimes[0])
  await tick()
  f.controls.tab('right')
  await tick()
  f.runtimes[0].setDetails({ data: { left: ['L'], right: ['R'] } })
  await tick()
  f.controls.tab('left')
  await tick()
  assert.deepEqual(
    f.draws.map(draw => draw.data),
    [['R'], ['L']]
  )
})

test('插件通过旧 Store 的异步响应刷新已打开的明细', async t => {
  const f = mount(t, { isPlugin: true })
  f.open(f.runtimes[0])
  await tick()
  assert.deepEqual(f.draws, [])
  f.shared[f.view.id] = ['plugin']
  await tick()
  assert.deepEqual(
    f.draws.map(draw => draw.data),
    [['plugin']]
  )
})
