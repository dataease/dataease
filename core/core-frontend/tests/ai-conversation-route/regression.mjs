import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { test } from 'node:test'
import { runInNewContext } from 'node:vm'
import { compileScript, compileTemplate, parse } from '@vue/compiler-sfc'
import axios from 'axios'
import { transformSync } from 'esbuild'
import * as vue from 'vue'

const require = createRequire(import.meta.url)
function load(file, dependencies = {}, globals = {}) {
  const source = readFileSync(new URL('../../src/' + file + '.ts', import.meta.url), 'utf8')
  return evaluate(source, dependencies, globals)
}

function loadLocale(locale) {
  return load('locales/' + locale, {
    ['./authoring/' + locale]: load('locales/authoring/' + locale)
  }).default
}

function evaluate(source, dependencies, globals) {
  const { code } = transformSync(source, {
    loader: 'ts',
    format: 'cjs',
    define: { 'import.meta.env': JSON.stringify({ MODE: 'distributed' }) }
  })
  const module = { exports: {} }
  runInNewContext(code, {
    module,
    require: name => dependencies[name] ?? require(name),
    ...globals
  })
  return module.exports
}

const errors = load('config/axios/error', { '@/hooks/web/useI18n': {} })

test('only opt-in assistant lookups present folder and table errors locally', async () => {
  const calls = []
  const failure = new Error('lookup failed')
  const dependencies = {
    '@/config/axios': {
      post: async config => {
        calls.push(config)
        throw failure
      }
    },
    '@/utils/utils': {},
    '@/utils/CalculateFields': {},
    'lodash-es': {}
  }
  const { getDatasetCreationFolders } = load('api/dataset', dependencies)
  const { listDatasourceTables } = load('api/datasource', dependencies)
  const data = { datasourceId: '11' }
  await assert.rejects(getDatasetCreationFolders(), failure)
  await assert.rejects(getDatasetCreationFolders(true), failure)
  await assert.rejects(listDatasourceTables(data), failure)
  await assert.rejects(listDatasourceTables(data, true), failure)
  assert.deepEqual(
    calls.map(({ url, handleErrorLocally }) => [url, handleErrorLocally]),
    [
      ['/datasetTree/tree', false],
      ['/datasetTree/tree', true],
      ['/datasource/getTables', false],
      ['/datasource/getTables', true]
    ]
  )
})

test('metadata recovery reads the exact ordered submission until settled and never reposts it', async () => {
  const calls = []
  const request = {
    post: async config => {
      calls.push(config)
      if (calls.length === 1) throw new errors.DataEaseError({ status: 504, headers: {}, data: {} })
      if (calls.length === 2) return { data: null }
      return { data: { id: '777', status: 'SUCCESS', owned: true } }
    }
  }
  const service = load('api/aiService', {
    '@/config/axios': request,
    '@/config/axios/error': errors
  })
  const api = load(
    'api/datasourceMetadataAi',
    {
      '@/config/axios': request,
      '@/config/axios/error': errors,
      './aiService': service
    },
    { window: { setTimeout: callback => callback() } }
  )
  const tables = ['Orders', 'Customers']
  let checking = 0
  const accepted = await api.submitMetadataAiTask(
    '11',
    'SEMANTIC',
    tables,
    'operation',
    () => true,
    () => checking++
  )
  assert.equal(checking, 1)
  assert.equal(accepted.id, '777')
  assert.equal(calls[0].params.submissionKey, 'operation')
  assert.equal(calls.length, 3)
  for (const read of calls.slice(1)) {
    assert.equal(read.url, '/datasource/metadata/11/ai/SEMANTIC/status')
    assert.equal(read.data.submissionKey, 'operation')
    assert.deepEqual([...read.data.tables], tables)
  }
  assert.ok(calls.every(config => config.handleErrorLocally))

  for (const data of [
    { messageKey: 'i18n_ai_task_resource_busy', data: { admission: 'REJECTED' } },
    { messageKey: 'i18n_ai_task_queue_full' },
    { messageKey: 'i18n_ai_task_user_queue_full' },
    { messageKey: 'i18n_ai_task_resource_busy' },
    { messageKey: 'i18n_ai_model_disabled' },
    { messageKey: 'i18n_ai_model_unavailable' },
    { messageKey: 'i18n_ai_model_unverified' },
    { messageKey: 'i18n_ai_model_not_configured' }
  ]) {
    const refused = new errors.DataEaseError({ status: 409, headers: {}, data })
    request.post = async () => {
      throw refused
    }
    await assert.rejects(
      api.submitMetadataAiTask(
        '11',
        'RELATION',
        tables,
        'another',
        () => true,
        () => assert.fail('must not poll a refusal')
      ),
      error => error === refused && !service.rejectedAdmission(error)?.diagnosticId
    )
  }
  request.post = async config => {
    if (!config.url.endsWith('/status'))
      throw new errors.DataEaseError({ status: 409, headers: {}, data: {} })
    return { data: { id: 'unrelated', status: 'RUNNING' } }
  }
  await assert.rejects(
    api.submitMetadataAiTask(
      '11',
      'RELATION',
      tables,
      'legacy',
      () => true,
      () => checking++
    ),
    /unconfirmed/
  )
  assert.equal(checking, 2)
})

const datasource = 'views/visualized/data/datasource/'
const filename = datasource + 'DatasourceMetadataAi.vue'
const { descriptor } = parse(
  readFileSync(new URL('../../src/' + filename, import.meta.url), 'utf8')
)
const script = compileScript(descriptor, { id: 'metadata' })
const template = compileTemplate({
  filename,
  id: 'metadata',
  source: descriptor.template.content,
  compilerOptions: { bindingMetadata: script.bindings }
})
const settle = () => new Promise(resolve => setImmediate(resolve))
const noop = () => undefined

async function metadataDrawer(context, status, tables, submit) {
  const messages = []
  const timers = new Set()
  const user = vue.reactive({ uid: '1' })
  const wsCache = new Map()
  const provided = new Map()
  const i18n = { useI18n: () => ({ t: key => key }) }
  const service = load('api/aiService', { '@/config/axios': {}, '@/config/axios/error': errors })
  const api = load('api/datasourceMetadataAi', {
    '@/config/axios': {},
    '@/config/axios/error': errors,
    './aiService': service
  })
  const dependencies = {
    vue: {
      ...vue,
      provide: (key, value) => provided.set(key, value),
      inject: key => provided.get(key),
      onBeforeUnmount: vue.onScopeDispose,
      resolveComponent: name => ({ name }),
      resolveDirective: noop,
      withDirectives: vnode => vnode
    },
    'vue-uuid': { uuid: { v4: () => 'key' } },
    'vue-clipboard3': () => ({}),
    '@/assets/svg/icon_search-outline_outlined.svg': {},
    '@/utils/emptyStateIcons': { emptyStateIcons: {} },
    '@/hooks/web/useCache': { useCache: () => ({ wsCache }) },
    '@/hooks/web/useEmitt': { useEmitt: noop },
    '@/store/modules/user': { useUserStoreWithOut: () => user },
    '@/config/axios/error': errors,
    '@/api/aiService': service,
    '@/api/datasource': { listDatasourceTables: tables },
    '@/api/datasourceMetadataAi': {
      ...api,
      getMetadataAiTask: status,
      submitMetadataAiTask: submit
    },
    'element-plus-secondary': { ElMessage: message => messages.push(message) },
    '@/hooks/web/useI18n': i18n,
    './metadataAiResult': load(datasource + 'metadataAiResult', {
      '@/api/aiService': service,
      '@/hooks/web/useI18n': i18n
    })
  }
  const globals = {
    window: { addEventListener: noop, removeEventListener: noop },
    setTimeout: fn => timers.add(fn) && fn,
    clearTimeout: fn => timers.delete(fn)
  }
  const page = vue.effectScope()
  context.after(() => page.stop())
  dependencies['./metadataAiTasks'] = load(datasource + 'metadataAiTasks', dependencies, globals)
  const selected = vue.ref('11')
  page.run(() => dependencies['./metadataAiTasks'].provideMetadataAiTasks(() => selected.value))
  const component = evaluate(script.content + '\n' + template.code, dependencies, globals)
  const mount = async props => {
    const events = []
    page.run(() =>
      vue.watch(
        () => props.datasourceId,
        id => (selected.value = id),
        { flush: 'sync' }
      )
    )
    const scope = page.run(() => vue.effectScope())
    const state = scope.run(() =>
      vue.proxyRefs(
        component.default.setup(props, { emit: event => events.push(event), expose: noop })
      )
    )
    await settle()
    const render = () => component.render({}, [], props, state).children
    return {
      props,
      user,
      state,
      events,
      messages,
      timers,
      leave: () => page.stop(),
      switchTab(kind) {
        scope.stop()
        return mount(vue.reactive({ ...props, kind }))
      },
      async open() {
        const trigger = render()[0].children.default()[0].children[0].props
        assert.equal(trigger.disabled, false)
        trigger.onClick()
        await settle()
      },
      submitButton: () => render()[1].children.footer()[1].props,
      result: () => render()[1].children.default()[0].children[0],
      async poll(expected = 1) {
        assert.equal(timers.size, expected)
        for (const fn of [...timers]) {
          timers.delete(fn)
          await fn()
        }
        await settle()
      }
    }
  }
  return mount(vue.reactive({ datasourceId: '11', datasourceName: 'demo', kind: 'RELATION' }))
}

const latest = { id: 'old', status: 'FAILED', owned: true, diagnosticId: '19' }
const available = async () => ({ data: [{ tableName: 'A' }, { tableName: 'B' }] })
const denied = code =>
  new errors.DataEaseError({ status: 403, headers: {}, data: { messageKey: 'i18n_ai_' + code } })

const queued = { id: 'new', status: 'QUEUED', owned: true }
async function startMetadata(drawer) {
  await drawer.open()
  drawer.state.toggleAll()
  await drawer.submitButton().onClick()
}

function relationPanel(context, requests) {
  const file = new URL('../../src/' + datasource + 'DatasourceRelation.vue', import.meta.url)
  const { descriptor } = parse(readFileSync(file, 'utf8'))
  const { content } = compileScript(descriptor, { id: 'relation' })
  const component = evaluate(content, {
    vue: { ...vue, onMounted: noop, useModel: () => vue.ref('') },
    '@/assets/svg/icon_edit_outlined.svg': {},
    '@/assets/svg/icon_delete-trash_outlined.svg': {},
    '@/utils/emptyStateIcons': { emptyStateIcons: {} },
    'element-plus-secondary': { ElMessageBox: { confirm: noop } },
    '@/views/visualized/data/dataset/form/util': {},
    '@/components/grid-table/src/GridTable.vue': {},
    './DatasourceMetadataAi.vue': {},
    '@/hooks/web/useI18n': { useI18n: () => ({ t: key => key }) },
    '@/api/datasource': {
      listDatasourceTables: () => requests.shift().promise,
      getTableField: async () => ({ data: [] })
    },
    '@/api/datasourceRelation': {
      listDatasourceRelations: async () => ({ data: [] }),
      removeDatasourceRelation: noop
    }
  })
  const scope = vue.effectScope()
  context.after(() => scope.stop())
  return scope.run(() =>
    vue.proxyRefs(
      component.default.setup({ datasourceId: '11', canManage: true }, { expose: noop })
    )
  )
}

test('a metadata refresh keeps a pending add until the latest table list arrives', async context => {
  const manual = Promise.withResolvers()
  const refresh = Promise.withResolvers()
  const panel = relationPanel(context, [manual, refresh])
  void panel.openRelation()
  const loading = panel.load()
  manual.resolve({ data: [{ tableName: 'old' }] })
  await settle()
  assert.equal(panel.drawer, false)
  assert.equal(panel.loadingTables, true)
  refresh.resolve(await available())
  await loading
  assert.equal(panel.drawer, true)
  assert.equal(panel.relation.name, '')
  assert.deepEqual([...panel.tableOptions], ['A', 'B'])
})

test('a metadata refresh opens the selected relation once even if the edit request finishes last', async context => {
  const manual = Promise.withResolvers()
  const refresh = Promise.withResolvers()
  const panel = relationPanel(context, [manual, refresh])
  const row = { ...panel.newRelation(), id: '42', name: 'AB', leftTable: 'A', rightTable: 'B' }
  void panel.openRelation(row)
  const loading = panel.load()
  refresh.resolve(await available())
  await loading
  assert.equal(panel.drawer, true)
  assert.equal(panel.relation.id, row.id)
  assert.deepEqual([...panel.fieldsByTable.keys()], ['A', 'B'])
  panel.drawer = false
  manual.resolve({ data: [{ tableName: 'old' }] })
  await settle()
  assert.equal(panel.drawer, false)
  assert.deepEqual([...panel.tableOptions], ['A', 'B'])
})

test('deleting a relation cancels only the pending edit for that relation', async context => {
  for (const deletedId of ['42', '43']) {
    const manual = Promise.withResolvers()
    const panel = relationPanel(context, [manual, { promise: available() }])
    const row = { ...panel.newRelation(), id: '42', name: 'AB', leftTable: 'A', rightTable: 'B' }
    panel.openRelation(row)
    await panel.removeRelation({ ...row, id: deletedId })
    const keepEditing = deletedId !== row.id
    assert.deepEqual([...panel.tableOptions], ['A', 'B'])
    assert.equal(panel.drawer, keepEditing)
    if (keepEditing) assert.equal(panel.relation.id, row.id)

    manual.resolve({ data: [{ tableName: 'old' }] })
    await settle()
    assert.equal(panel.drawer, keepEditing)
    assert.deepEqual([...panel.tableOptions], ['A', 'B'])
  }
})

test('a failed metadata table refresh clears the pending open before a retry', async context => {
  const manual = Promise.withResolvers()
  const refresh = Promise.withResolvers()
  const panel = relationPanel(context, [manual, refresh, { promise: available() }])
  void panel.openRelation()
  const loading = panel.load()
  refresh.reject(new Error('table list unavailable'))
  await loading
  manual.resolve(await available())
  await settle()
  assert.equal(panel.loadFailed, true)
  assert.equal(panel.drawer, false)
  await panel.load()
  assert.equal(panel.loadFailed, false)
  assert.equal(panel.drawer, false)
})

test('metadata polling pauses on datasource change and resumes immediately on return', async context => {
  const polls = []
  const drawer = await metadataDrawer(
    context,
    async (source, kind, id) => {
      if (!id) return { data: null }
      polls.push([source, kind, id])
      return { data: { id, owned: true, status: source === '11' ? 'SUCCESS' : 'FAILED' } }
    },
    available,
    async source => ({ ...queued, id: 'task-' + source })
  )
  await startMetadata(drawer)
  Object.assign(drawer.props, { datasourceId: '22', datasourceName: 'second' })
  await settle()
  await startMetadata(drawer)
  assert.equal(drawer.timers.size, 1)
  await drawer.poll()
  assert.deepEqual(polls, [['22', 'RELATION', 'task-22']])
  Object.assign(drawer.props, { datasourceId: '11', datasourceName: 'demo' })
  await settle()
  assert.deepEqual(polls, [
    ['22', 'RELATION', 'task-22'],
    ['11', 'RELATION', 'task-11']
  ])
  assert.deepEqual(
    drawer.messages.map(({ message }) => message),
    [
      'second · discover · aiStatusFAILED · aiRelationResult',
      'demo · discover · aiStatusSUCCESS · aiRelationResult'
    ]
  )
  assert.deepEqual(drawer.events, ['refresh', 'refresh'])
  assert.equal(drawer.state.task.id, 'task-11')
  assert.equal(drawer.timers.size, 0)
})

test('metadata polling survives tab changes without duplicate polling on return', async context => {
  const drawer = await metadataDrawer(
    context,
    async (_, kind, id) => ({
      data: id ? { id, owned: true, status: kind === 'SEMANTIC' ? 'PARTIAL' : 'SUCCESS' } : null
    }),
    available,
    async (_, kind) => ({ ...queued, id: kind })
  )
  await startMetadata(drawer)
  const semantic = await drawer.switchTab('SEMANTIC')
  semantic.props.semanticTables = (await available()).data
  await startMetadata(semantic)
  const back = await semantic.switchTab('RELATION')
  assert.equal(back.state.task?.id, 'RELATION')
  await back.poll(2)
  assert.deepEqual(back.messages.map(({ message, type }) => [message, type]).sort(), [
    ['demo · complete · aiStatusPARTIAL · aiSemanticResult', 'warning'],
    ['demo · discover · aiStatusSUCCESS · aiRelationResult', 'success']
  ])
  assert.deepEqual(drawer.events, [])
  assert.deepEqual(semantic.events, [])
  assert.deepEqual(back.events, ['refresh'])
  assert.equal(back.timers.size, 0)
})

test('a late metadata receipt still belongs to its original tab', async context => {
  let accept
  const drawer = await metadataDrawer(
    context,
    async (_, __, id) => ({ data: id ? { ...latest, id } : null }),
    available,
    () => new Promise(resolve => (accept = resolve))
  )
  await drawer.open()
  drawer.state.toggleAll()
  const pending = drawer.submitButton().onClick()
  const next = await drawer.switchTab('SEMANTIC')
  accept(queued)
  await pending
  await next.poll()
  assert.equal(next.messages[0].message, 'demo · discover · aiStatusFAILED · aiRelationResult')
  assert.deepEqual(next.events, [])
  assert.deepEqual(drawer.events, [])
})

test('a reattached metadata drawer can select tables again after a late refusal', async context => {
  let refuse
  const drawer = await metadataDrawer(
    context,
    async () => ({ data: null }),
    available,
    (id, kind, tables, key, current, checking) => {
      assert.ok(current())
      checking()
      return new Promise((_, reject) => (refuse = reject))
    }
  )
  await drawer.open()
  drawer.state.toggleAll()
  const pending = drawer.submitButton().onClick()
  const other = await drawer.switchTab('SEMANTIC')
  const back = await other.switchTab('RELATION')
  await back.open()
  assert.ok(back.state.checking)
  refuse(
    new errors.DataEaseError({
      status: 409,
      headers: {},
      data: { messageKey: 'i18n_ai_task_queue_full', data: { admission: 'REJECTED' } }
    })
  )
  await pending
  await settle()
  assert.ok(back.state.submissionError.rejected)
  assert.equal(back.state.options.length, 2)
  assert.equal(back.state.busy, false)
  assert.deepEqual(back.messages, [])
})

test('metadata tracking stops on user change, revoked access or page exit', async context => {
  for (const stop of ['user', 'workspace', 'proxy', 'denied', 'leave']) {
    let respond
    const drawer = await metadataDrawer(
      context,
      async (_, __, id) => {
        if (!id) return { data: null }
        if (stop === 'denied') throw denied('forbidden')
        return new Promise(resolve => (respond = resolve))
      },
      available,
      async () => queued
    )
    await startMetadata(drawer)
    const next = await drawer.switchTab('SEMANTIC')
    assert.equal(next.timers.size, 1)
    if (['user', 'workspace', 'proxy'].includes(stop)) {
      const pending = next.poll()
      if (stop === 'user') next.user.uid = '2'
      if (stop === 'workspace') next.user.oid = '2'
      if (stop === 'proxy') next.user.proxyInfo = { proxy: true, proxyOid: '2' }
      respond({ data: { ...queued, status: 'SUCCESS' } })
      await pending
    }
    if (stop === 'denied') await next.poll()
    if (stop === 'leave') next.leave()
    await settle()
    assert.equal(next.timers.size, 0)
    assert.deepEqual(next.messages, [])
    assert.deepEqual(next.events, [])
  }
})

test('a shared metadata task ending refreshes the list without announcing another result', async context => {
  for (const history of [null, latest]) {
    const statuses = [{ id: 'shared', status: 'RUNNING', owned: false }, history]
    const drawer = await metadataDrawer(
      context,
      async () => ({ data: statuses.shift() }),
      available
    )
    await drawer.open()
    assert.equal(statuses.length, 1)
    await drawer.poll()
    assert.deepEqual(drawer.events, ['refresh'])
    assert.deepEqual(drawer.messages, [])
    assert.equal(drawer.state.task?.id, history?.id)
    assert.equal(drawer.state.options.length, 2)
  }
})

test('a running metadata task can be reopened without restarting the poll or submitting again', async context => {
  let submissions = 0
  const ids = []
  const drawer = await metadataDrawer(
    context,
    async (_, __, id) => {
      ids.push(id)
      return { data: id ? { ...latest, id } : null }
    },
    available,
    async () => {
      submissions++
      return { ...queued, summary: 'analysis', preview: 'A ↔ B' }
    }
  )
  await drawer.open()
  drawer.state.toggleAll()
  await drawer.submitButton().onClick()
  await drawer.open()
  assert.equal(drawer.submitButton(), null)
  await drawer.state.submit()
  assert.equal(submissions, 1)
  await drawer.poll()
  assert.deepEqual(ids, [undefined, undefined, 'new'])
  assert.deepEqual(drawer.events, ['refresh'])
  assert.equal(drawer.messages.length, 1)
  assert.equal(drawer.state.reviewing, true)
  assert.equal(drawer.state.task.summary, 'analysis')
  assert.equal(drawer.state.task.preview, 'A ↔ B')
  await drawer.submitButton().onClick()
  await settle()
  assert.equal(drawer.state.reviewing, false)
  assert.equal(drawer.submitButton().disabled, true)
  drawer.state.toggleAll()
  assert.equal(drawer.submitButton().disabled, false)
})

test('a temporary table failure preserves the latest metadata result until permission is denied', async context => {
  let failure = new Error('temporary')
  const drawer = await metadataDrawer(
    context,
    async () => ({ data: latest }),
    async () => {
      throw failure
    }
  )
  await drawer.open()
  assert.equal(drawer.state.task.diagnosticId, '19')
  assert.equal(drawer.result().type, vue.Comment)
  assert.equal(drawer.state.loadError, 'loadFailed')
  assert.equal(drawer.submitButton(), null)
  failure = denied('forbidden')
  drawer.state.refreshKey++
  await settle()
  assert.equal(drawer.state.task, null)
  assert.equal(drawer.result().type, vue.Comment)
  assert.equal(drawer.state.loadError, 'ai_conversation.operation_forbidden')
  assert.equal(drawer.submitButton(), null)
})

test('a late table response cannot restore access after reopening the drawer', async context => {
  let respond
  let allowed = true
  const drawer = await metadataDrawer(
    context,
    async () => {
      if (!allowed) throw denied('organization_disabled')
      return { data: latest }
    },
    () =>
      new Promise(resolve => {
        respond = resolve
      })
  )
  await drawer.open()
  drawer.state.open = false
  await settle()
  allowed = false
  await drawer.open()
  respond(await available())
  await settle()
  assert.equal(drawer.state.loadError, 'ai_service.failure_organization_disabled')
  assert.equal(drawer.state.task, null)
  assert.equal(drawer.state.options.length, 0)
})

test('metadata reads and submissions distinguish service policy and permission errors', async context => {
  for (const code of ['disabled', 'organization_disabled', 'permission_unconfirmed', 'forbidden']) {
    const reason =
      code === 'forbidden' ? 'ai_conversation.operation_forbidden' : 'ai_service.failure_' + code
    const reject = async () => {
      throw denied(code)
    }
    const drawer = await metadataDrawer(context, async () => ({ data: latest }), available, reject)
    await drawer.open()
    drawer.state.toggleAll()
    await drawer.state.submit()
    assert.equal(drawer.state.submissionError.reason, reason)
    assert.equal(drawer.state.task, null)
    assert.equal(drawer.state.options.length, 0)
    const blocked = await metadataDrawer(context, reject, () => assert.fail('cannot list tables'))
    await blocked.open()
    assert.equal(blocked.state.loadError, reason)
    assert.equal(blocked.submitButton(), null)
  }
})

function page(
  baseUrl,
  desktop = false,
  allowSocket = () => true,
  respond = () => ({ data: {} }),
  timers = { setTimeout, clearTimeout }
) {
  const route = load('config/axios/conversationRoute')
  const requests = []
  const bodies = []
  const request = load('config/axios/index', {
    './config': load('config/axios/config'),
    './configurationTransport': load('config/axios/configurationTransport'),
    './conversationRoute': route,
    './service': {
      service: async config => {
        bodies.push(config.data)
        requests.push(new URL(axios.getUri({ ...config, baseURL: baseUrl + 'de2api' })))
        return respond(config)
      }
    }
  })
  const api = {
    ...load('api/aiConversation', { '@/config/axios': request }),
    ...load('api/aiService', { '@/config/axios': request, '@/config/axios/error': errors })
  }
  const sockets = []
  const notices = []
  let tick
  const cache = new Map([
    ['user.uid', '42'],
    ['user.token', 'sample+/='],
    ['app.desktop', desktop]
  ])
  class FakeSockJS {
    constructor(url, _protocols, options) {
      this.transports = options?.transports
      this.url = new URL(url)
      if (!allowSocket(this.url)) throw new Error('transport unavailable')
      this.readyState = 0
      sockets.push(this)
    }
    close() {
      this.readyState = 3
    }
  }
  class FakeClient {
    connected = false
    topics = new Map()
    constructor(socket) {
      this.ws = socket
      socket.client = this
    }
    connect(_headers, success, error) {
      this.accept = () => {
        this.connected = true
        this.ws.readyState = 1
        success()
      }
      this.fail = () => {
        this.connected = false
        this.ws.close()
        error()
      }
    }
    subscribe(topic, receive) {
      const callbacks = this.topics.get(topic) ?? new Set()
      this.topics.set(topic, callbacks)
      callbacks.add(receive)
      return { unsubscribe: () => callbacks.delete(receive) }
    }
    sent = []
    send(topic, _headers, body) {
      this.sent.push([topic, JSON.parse(body)])
    }
    deliver(topic, body) {
      for (const receive of this.topics.get(topic) ?? []) receive({ body })
    }
    disconnect() {
      this.connected = false
      this.ws.close()
    }
  }
  const connection = load(
    'websocket/connection',
    {
      '@/hooks/web/useCache': { useCache: () => ({ wsCache: cache }) },
      '../../config/dev': {},
      'sockjs-client/dist/sockjs.min.js': FakeSockJS,
      stompjs: { over: socket => new FakeClient(socket) }
    },
    {
      window: { DataEaseBi: { baseUrl } },
      WebSocket: { CLOSING: 2 },
      URLSearchParams
    }
  )
  const conversation = load(
    'websocket/conversation',
    { '@/config/axios/conversationRoute': route },
    { queueMicrotask }
  )
  load(
    'websocket/index',
    {
      './connection': connection,
      './conversation': conversation,
      '@/hooks/web/useEmitt': {
        useEmitt: () => ({ emitter: { emit: (...event) => notices.push(event) } })
      }
    },
    { setInterval: callback => (tick = callback) }
  ).default.install()
  const delivery = load(
    'api/aiConversationDelivery',
    {
      './aiConversation': api,
      './aiService': api,
      '@/websocket/conversation': conversation,
      '@/config/axios/error': errors
    },
    { window: timers, AbortController, Date: timers.Date ?? Date }
  )
  return {
    editor: delivery.createEditorConnection,
    submit: delivery.submitEditorExecution,
    followAnswer: delivery.followConversationSocket,
    recoverAnswer: delivery.followConversation,
    api,
    request,
    requests,
    bodies,
    sockets,
    notices,
    cache,
    follow: (receive = () => undefined, dropped = () => undefined) =>
      conversation.subscribeConversationSocket(receive, dropped),
    tick: () => tick()
  }
}

function assistantSetup(context, name, api = {}, dependencies = {}) {
  const folder = 'views/visualized/data/dataset/form/'
  const file = new URL('../../src/' + folder + name + '.vue', import.meta.url)
  const { content, imports } = compileScript(parse(readFileSync(file, 'utf8')).descriptor, {
    id: name
  })
  const views = {}
  for (const { source } of Object.values(imports)) {
    if (/\.(svg|vue|png)$/.test(source)) views[source] = {}
  }
  const component = evaluate(
    content,
    {
      ...views,
      vue: { ...vue, onMounted: noop, onBeforeUnmount: noop, inject: (_, fallback) => fallback },
      'vue-uuid': { uuid: { v4: () => 'key' } },
      'vue-clipboard3': () => ({}),
      'element-plus-secondary': {},
      '@/components/icon-custom': {},
      '@/utils/emptyStateIcons': { emptyStateIcons: {} },
      '@/views/common/ai-visualization/datasetHandoff': load(
        'views/common/ai-visualization/datasetHandoff'
      ),
      '@/hooks/web/useI18n': { useI18n: () => ({ t: key => key }) },
      '@/hooks/web/useCache': { useCache: () => ({ wsCache: new Map() }) },
      '@/store/modules/user': { useUserStoreWithOut: () => ({}) },
      '@/config/axios/error': errors,
      '@/api/aiService': api,
      '@/api/dataset': {},
      '@/api/aiConversation': api,
      '@/api/aiConversationDelivery': {
        createEditorConnection: () => ({ connect: () => true, bind: () => false })
      },
      './assistantFailure': {},
      './assistantProcess': load(folder + 'assistantProcess'),
      './assistantDataset': { useAssistantDataset: noop },
      ...dependencies
    },
    { AbortController }
  )
  const scope = vue.effectScope()
  context.after(() => scope.stop())
  return props =>
    scope.run(() => vue.proxyRefs(component.default.setup(props, { emit: noop, expose: noop })))
}

test('SQL cards and steps distinguish skipped conditions and empty previews in each locale', context => {
  const { outcomeLabel } = assistantSetup(context, 'AssistantProcess')({})
  const { validationLabel, canApplySuggestion } = assistantSetup(
    context,
    'DatasetEditorAssistant'
  )({})
  const locales = ['zh-CN', 'tw', 'en'].map(loadLocale)
  for (const [outcome, key, reason] of [
    ['PREVIEW_PASS', 'sql_preview_pass', 'unexpected driver message'],
    ['NO_PREVIEW_ROWS', 'sql_preview_empty'],
    ['PREVIEW_PASS', 'sql_preview_pass_parameters_skipped', 'parameters_skipped'],
    ['NO_PREVIEW_ROWS', 'sql_preview_empty_parameters_skipped', 'parameters_skipped']
  ]) {
    const card = { sqlValidation: outcome, sqlValidationReason: reason }
    const result = JSON.stringify({ status: outcome, reason })
    const label = 'ai_conversation.' + key
    assert.equal(validationLabel(card), label)
    assert.ok(canApplySuggestion(card))
    assert.equal(outcomeLabel({ name: 'propose_sql', status: 'SUCCEEDED', result }), label)
    for (const locale of locales) assert.ok(locale.ai_conversation[key], key)
  }
})

test('unknown validation never passes while unrun SQL and empty formula previews retain their labels', context => {
  const { outcomeLabel } = assistantSetup(context, 'AssistantProcess')({})
  const { validationLabel, canApplySuggestion } = assistantSetup(
    context,
    'DatasetEditorAssistant'
  )({})
  const sql = { name: 'propose_sql', status: 'SUCCEEDED' }
  const formula = { ...sql, name: 'propose_calc_field' }
  for (const card of [{ sqlValidation: 'UNKNOWN' }, { calcField: { validation: 'UNKNOWN' } }]) {
    assert.equal(validationLabel(card), 'ai_conversation.validation_unknown')
    assert.equal(canApplySuggestion(card), false)
  }
  for (const tool of [sql, formula])
    assert.equal(
      outcomeLabel({ ...tool, outcome: 'UNKNOWN' }),
      'ai_conversation.validation_unknown'
    )
  assert.equal(validationLabel({}), 'ai_conversation.suggested_sql')
  assert.ok(canApplySuggestion({}))
  assert.equal(outcomeLabel({ ...sql, outcome: 'NOT_RUN' }), 'ai_conversation.unrun_sql')
  assert.equal(outcomeLabel({ ...sql, outcome: 'INVALID' }), 'ai_conversation.validation_rejected')
  assert.ok(canApplySuggestion({ calcField: { validation: 'NO_PREVIEW_ROWS' } }))
  assert.equal(
    outcomeLabel({ ...formula, outcome: 'NO_PREVIEW_ROWS' }),
    'ai_conversation.empty_preview'
  )
})

test('the editor sends SQL parameters only for the current draft or a matching preview', async context => {
  const { api, bodies } = page('https://example.invalid/')
  const setup = assistantSetup(context, 'DatasetEditorAssistant', api)
  const sqlVariableDetails = JSON.stringify([{ variableName: 'minimum', defaultValue: '2' }])
  const sql = 'select ${minimum}'
  const preview = {
    resourceId: '1',
    isCross: false,
    revision: 2,
    sql,
    executedSql: sql,
    outcome: 'SUCCESS'
  }
  const open = async props => {
    const editor = setup({
      resourceId: '1',
      isCross: false,
      draftRevision: 2,
      sqlVariableDetails,
      systemVariableNames: [],
      readDraft: () => sql,
      ...props
    })
    editor.available = true
    editor.input = 'check'
    editor.selectedBasis = props.preview ? 'preview' : 'draft'
    await editor.send()
    return bodies.pop()
  }
  const draft = await open({})
  assert.equal(draft.sql, sql)
  assert.equal(draft.sqlVariableDetails, sqlVariableDetails)
  assert.equal(draft.systemVariableIds, undefined)
  const systemVariableNames = [...Array.from({ length: 64 }, (_, i) => 'v' + i), 'minimum']
  const systemVariableIds = Object.fromEntries(
    systemVariableNames.map((name, i) => [name, String(i)])
  )
  const variables = { systemVariableNames, systemVariableIds }
  const opening = await open(variables)
  assert.equal(opening.systemVariableNames.length, 64)
  assert.equal(opening.systemVariableIds.minimum, '64')
  assert.deepEqual(
    Object.keys(opening.systemVariableIds).sort(),
    [...opening.systemVariableNames].sort()
  )
  assert.equal((await open({ preview })).sqlVariableDetails, sqlVariableDetails)
  assert.equal((await open({ preview, draftRevision: 3 })).sqlVariableDetails, undefined)
  assert.equal((await open({ preview, resourceId: '2' })).sqlVariableDetails, undefined)
  assert.equal((await open({ preview, isCross: true })).sqlVariableDetails, undefined)
  const formula = await open({
    ...variables,
    calcFieldDraft: () => ({ dataset: { id: '3', allFields: [] } })
  })
  assert.equal(formula.scene, 'dataset-calc-field')
  assert.equal(formula.sqlVariableDetails, undefined)
  assert.equal(formula.systemVariableNames, undefined)
  assert.equal(formula.systemVariableIds, undefined)
})

test('SQL and formula opens share a draft only until the first dataset save', async context => {
  const { api, bodies, request, requests } = page('https://example.invalid/')
  const provided = new Map()
  const dataset = load('views/visualized/data/dataset/form/assistantDataset', {
    vue: { provide: (key, value) => provided.set(key, value), inject: key => provided.get(key) }
  })
  const setup = assistantSetup(context, 'DatasetEditorAssistant', api, {
    './assistantDataset': dataset
  })
  const saveDialog = assistantSetup(
    context,
    'CreatDsGroup',
    {},
    {
      './assistantDataset': dataset,
      '@/api/dataset': load('api/dataset', {
        '@/config/axios': request,
        '@/utils/utils': { nameTrim: noop },
        '@/utils/CalculateFields': { originNameHandle: noop },
        'lodash-es': { cloneDeep: structuredClone }
      }),
      '@/utils/treeSortUtils': {},
      '@/utils/utils': {},
      'lodash-es': {},
      'element-plus-secondary': { ElMessage: { success: noop } }
    }
  )
  let id = ''
  const save = async () => {
    const dialog = saveDialog({})
    dialog.nodeType = 'dataset'
    dialog.dataset = { validate: done => done(true), resetFields: noop }
    dialog.saveDataset()
    await settle()
    assert.equal(requests.at(-1).pathname, '/de2api/datasetTree/create')
    return bodies.pop()
  }
  const open = async formula => {
    const editor = setup({
      resourceId: '11',
      isCross: false,
      draftRevision: 1,
      systemVariableNames: [],
      readDraft: () => '',
      calcFieldDraft: formula
        ? () => ({ dataset: { id: id || null, pid: '2', allFields: [] } })
        : undefined
    })
    editor.available = true
    editor.input = 'check'
    await editor.send()
    assert.equal(requests.at(-1).pathname, '/de2api/ai/conversations')
    return bodies.pop()
  }

  dataset.provideAssistantDataset(() => id)
  assert.equal((await save()).aiDatasetDraftId, undefined)
  dataset.provideAssistantDataset(() => id)
  const sql = await open(false)
  assert.ok(sql.datasetDraftId)
  assert.equal(sql.datasetId, undefined)
  const formula = await open(true)
  assert.equal(formula.datasetDraftId, sql.datasetDraftId)
  assert.equal(formula.calcField.dataset.id, null)
  assert.equal((await save()).aiDatasetDraftId, sql.datasetDraftId)
  id = '9223372036854775806'
  const savedSql = await open(false)
  assert.equal(savedSql.datasetId, id)
  assert.equal(savedSql.datasetDraftId, undefined)
  const savedFormula = await open(true)
  assert.equal(savedFormula.calcField.dataset.id, id)
  assert.equal(savedFormula.datasetId, undefined)
  assert.equal(savedFormula.datasetDraftId, undefined)
  dataset.provideAssistantDataset(() => '')
  assert.notEqual((await open(false)).datasetDraftId, sql.datasetDraftId)
})

test('both editors keep their socket route across opens, requests, catch-up and reconnection', async () => {
  const base = 'https://example.invalid/prefix/'
  const { api, requests, sockets, follow } = page(base)
  const first = follow()
  const key = sockets[1].url.searchParams.get('de_ai_route')
  assert.match(key, /^[\da-f]{8}-[\da-f]{4}-4[\da-f]{3}-[89ab][\da-f]{3}-[\da-f]{12}$/)
  await api.openConversation({ scene: 'dataset-sql' })
  await api.openConversation({ scene: 'dataset-calc-field' })
  await api.startConversationExecution('s', 'v', 'question', 'operation')
  await api.bindConversationSubscription({ sessionId: 's', editorId: 'ed' }, 'e', 'subscription', 7)
  await api.getConversationEvents('s', 'e', 7)
  await api.getConversationToolDetail('s', 'e', 3)
  await api.stopConversationExecution('s', 'e')
  await api.retryConversationExecution('s', 'e', 'attempt', 'retry')
  await api.checkSqlApplication('s', 'e', 'v', 'draft')
  await api.closeConversation('s')
  await api.cancelConversationOpening('lost')
  assert.equal(requests.at(-1).pathname, '/prefix/de2api/ai/conversations/openings/lost')
  assert.equal(requests[4].searchParams.get('after'), '7')
  assert.ok(requests.every(url => url.pathname.startsWith('/prefix/de2api/ai/conversations')))
  assert.ok(requests.every(url => url.searchParams.get('de_ai_route') === key))
  sockets[1].client.fail()
  first.close()
  const resumed = follow()
  assert.equal(sockets.length, 3)
  for (const { url: socket } of sockets.slice(1)) {
    assert.equal(socket.pathname, '/prefix/websocket')
    assert.equal(socket.searchParams.get('token'), 'sample+/=')
    for (const path of ['/info', '/000/test/websocket', '/000/test/xhr', '/000/test/xhr_send']) {
      const transport = require('sockjs-client/lib/utils/url').addPath(socket.href, path)
      assert.equal(new URL(transport).searchParams.get('de_ai_route'), key)
    }
  }
  resumed.close()
  const sibling = page(base)
  sibling.follow()
  assert.ok(sibling.sockets[1].url.searchParams.has('de_ai_route'))
  assert.notEqual(sibling.sockets[1].url.searchParams.get('de_ai_route'), key)
  const desktop = page(base, true)
  desktop.follow()
  for (const socket of desktop.sockets) assert.equal(socket.url.searchParams.get('userId'), '1')
})

test('only task requests accessing the original conversation share its route', async () => {
  const { api, request, requests, sockets } = page('https://embed.example.invalid/')
  const http = request.default
  const origin = { sessionId: 's', contextVersion: 'v' }
  await http.post({ url: '/ai/tasks', data: { origin } })
  await http.post({ url: '/ai/tasks/123/conversation', data: origin })
  await http.post({ url: '/ai/tasks', data: {} })
  await http.get({ url: '/ai/tasks' })
  await http.get({ url: '/ai/tasks/123' })
  await api.getAiAvailability()
  assert.equal(sockets.length, 1)
  assert.equal(sockets[0].url.searchParams.has('de_ai_route'), false)
  assert.equal(requests[1].pathname, '/de2api/ai/tasks/123/conversation')
  const key = requests[0].searchParams.get('de_ai_route')
  assert.ok(key)
  assert.deepEqual(
    requests.map(url => url.searchParams.get('de_ai_route')),
    [key, key, null, null, null, null]
  )
})

test('notification delivery and reconnection are independent of an unavailable AI upstream', () => {
  const { sockets, notices, follow, tick } = page('https://example.invalid/')
  const [notifications] = sockets
  assert.equal(sockets.length, 1)
  assert.equal(notifications.url.searchParams.has('de_ai_route'), false)
  const emitNotices = client => {
    client.deliver('/user/42/task-export-topic', 'export complete')
    client.deliver('/user/42/report-notice', 'report ready')
    assert.deepEqual(notices.splice(0), [
      ['task-export-topic-call', 'export complete'],
      ['report-notice-call', 'report ready']
    ])
  }
  notifications.client.accept()
  emitNotices(notifications.client)
  let drops = 0
  follow(
    () => undefined,
    () => drops++
  )
  assert.ok(sockets[1].url.searchParams.has('de_ai_route'))
  sockets[1].client.fail()
  assert.equal(drops, 1)
  tick()
  assert.equal(sockets.length, 2)
  emitNotices(notifications.client)
  notifications.client.fail()
  tick()
  assert.equal(sockets.length, 3)
  assert.equal(sockets[2].url.searchParams.has('de_ai_route'), false)
  sockets[2].client.accept()
  emitNotices(sockets[2].client)
})

test('concurrent editors share only the routed socket until the last subscriber leaves', () => {
  const { sockets, follow, cache, tick } = page('https://example.invalid/')
  const received = []
  const first = follow(body => received.push('first:' + body))
  const second = follow(body => received.push('second:' + body))
  assert.equal(sockets.length, 2)
  const ai = sockets[1].client
  ai.accept()
  ai.deliver('/app/ai/conversation', 'first frame')
  first.close()
  assert.ok(ai.connected)
  ai.deliver('/app/ai/conversation', 'second frame')
  assert.deepEqual(received, ['first:first frame', 'second:first frame', 'second:second frame'])
  second.close()
  assert.equal(ai.ws.readyState, 3)
  tick()
  assert.equal(sockets.length, 2)
  let dropped = 0
  follow(
    () => undefined,
    () => dropped++
  )
  const previous = sockets[2]
  cache.set('user.token', 'new login')
  tick()
  assert.equal(dropped, 1)
  assert.equal(previous.readyState, 3)
  previous.client.accept()
  assert.equal(previous.client.topics.size, 0)
  const replacement = follow()
  assert.equal(sockets.at(-1).url.searchParams.get('token'), 'new login')
  assert.equal(
    sockets.at(-1).url.searchParams.get('de_ai_route'),
    ai.ws.url.searchParams.get('de_ai_route')
  )
  replacement.close()
  assert.equal(sockets.at(-1).readyState, 3)
})

test('only the AI socket requires WebSocket when HTTP fallback is available', () => {
  const { sockets, follow } = page('https://example.invalid/')
  const answer = follow()
  assert.equal(sockets[0].transports, undefined)
  assert.deepEqual(Array.from(sockets[1].transports ?? []), ['websocket'])
  answer.close()
})

test('an unavailable routed transport immediately leaves HTTP recovery available', () => {
  const { follow, sockets, tick } = page(
    'https://example.invalid/',
    false,
    url => !url.searchParams.has('de_ai_route')
  )
  assert.equal(follow(), undefined)
  tick()
  assert.equal(sockets.length, 1)
  assert.equal(sockets[0].url.searchParams.has('de_ai_route'), false)
})

test('an editor waits for its private challenge, can retry a failed handshake and releases the socket', async () => {
  const { editor, sockets } = page('https://example.invalid/')
  const sql = editor()
  assert.equal(sockets.length, 1)
  const failed = sql.connect()
  sockets[1].client.fail()
  assert.equal(await failed, false)
  const ready = sql.connect()
  const socket = sockets[2].client
  socket.accept()
  socket.deliver('/app/ai/conversation/session', JSON.stringify({ subscription: 'private' }))
  assert.equal(await ready, true)
  sql.close()
  assert.equal(socket.ws.readyState, 3)
})

test('each editor binds and acknowledges its own session while answer subscriptions come and go', async () => {
  const { editor, sockets, requests, bodies, follow } = page('https://example.invalid/')
  const sql = editor()
  const calc = editor()
  const ready = Promise.all([sql.connect(), calc.connect()])
  const socket = sockets[1].client
  socket.accept()
  const topic = '/app/ai/conversation/session'
  const [first, second] = socket.topics.get(topic)
  first({ body: '{"subscription":"sql-key"}' })
  second({ body: '{"subscription":"calc-key"}' })
  await ready
  try {
    await sql.bind({ sessionId: 's1', editorId: 'sql' })
    await calc.bind({ sessionId: 's2', editorId: 'calc' })
    assert.equal(sql.subscription, 'sql-key')
    assert.equal(calc.subscription, 'calc-key')
    assert.deepEqual(
      requests.map(url => url.pathname),
      ['/de2api/ai/conversations/s1/subscriptions', '/de2api/ai/conversations/s2/subscriptions']
    )
    assert.ok(
      requests.every(
        url => url.searchParams.get('de_ai_route') === socket.ws.url.searchParams.get('de_ai_route')
      )
    )
    assert.deepEqual(JSON.parse(JSON.stringify(bodies)), [
      { subscription: 'sql-key', editorId: 'sql' },
      { subscription: 'calc-key', editorId: 'calc' }
    ])
    follow().close()
    sql.close()
    first({ body: '{"heartbeat":true}' })
    socket.deliver(topic, '{"heartbeat":true}')
    assert.deepEqual(socket.sent.at(-1), [
      '/app/ai/conversation/received',
      { subscription: 'calc-key' }
    ])
    assert.equal(socket.sent.filter(([_, receipt]) => receipt.subscription === 'sql-key').length, 0)
    assert.equal(socket.connected, true)
  } finally {
    sql.close()
    calc.close()
  }
  assert.equal(socket.ws.readyState, 3)
})

test('token rotation promptly rebinds active editors on one authenticated socket', async () => {
  const { editor, sockets, requests, bodies, cache, tick } = page('https://example.invalid/')
  const changes = []
  const sql = editor(online => changes.push(online))
  const calc = editor()
  const topic = '/app/ai/conversation/session'
  try {
    const ready = Promise.all([sql.connect(), calc.connect()])
    const old = sockets[1].client
    old.accept()
    const [oldSql, oldCalc] = old.topics.get(topic)
    oldSql({ body: '{"subscription":"old-sql"}' })
    oldCalc({ body: '{"subscription":"old-calc"}' })
    await ready
    await sql.bind({ sessionId: 's', editorId: 'sql' })
    await calc.bind({ sessionId: 'c', editorId: 'calc' })
    cache.set('user.token', 'renewed')
    tick()
    assert.equal(old.connected, false)
    assert.equal(changes.at(-1), false)
    assert.equal(sql.subscription, undefined)
    assert.equal(calc.subscription, undefined)
    await new Promise(resolve => setTimeout(resolve, 0))
    const replacements = sockets.slice(2)
    assert.equal(replacements.length, 2, 'notification and assistant sockets should both renew')
    const fresh = replacements.find(socket => socket.url.searchParams.has('de_ai_route'))
    assert.equal(fresh.url.searchParams.get('token'), 'renewed')
    assert.equal(
      fresh.url.searchParams.get('de_ai_route'),
      old.ws.url.searchParams.get('de_ai_route')
    )
    fresh.client.accept()
    const [first, second] = fresh.client.topics.get(topic)
    first({ body: '{"subscription":"new-sql"}' })
    second({ body: '{"subscription":"new-calc"}' })
    old.deliver(topic, '{"denied":true}')
    assert.equal(sql.subscription, undefined)
    await new Promise(resolve => setImmediate(resolve))
    assert.equal(sql.subscription, 'new-sql')
    assert.equal(calc.subscription, 'new-calc')
    assert.equal(changes.at(-1), true)
    assert.deepEqual(
      requests.slice(2).map(url => url.pathname),
      ['/de2api/ai/conversations/s/subscriptions', '/de2api/ai/conversations/c/subscriptions']
    )
    assert.deepEqual(
      bodies.slice(2).map(body => [body.editorId, body.subscription]),
      [
        ['sql', 'new-sql'],
        ['calc', 'new-calc']
      ]
    )
  } finally {
    sql.close()
    calc.close()
  }
})

test('closing cancels renewal and failed handshakes or changed users keep the retry delay', async () => {
  const pending = new Set()
  const timers = {
    setTimeout(callback, delay) {
      const timer = { callback, delay }
      pending.add(timer)
      return timer
    },
    clearTimeout: timer => pending.delete(timer)
  }
  const retry = delay => {
    const timer = [...pending].find(item => item.delay === delay)
    assert.ok(timer)
    pending.delete(timer)
    timer.callback()
  }
  const { editor, sockets, cache, tick } = page(
    'https://example.invalid/',
    false,
    undefined,
    undefined,
    timers
  )
  const sql = editor()
  const ready = sql.connect()
  sockets[1].client.accept()
  sockets[1].client.deliver('/app/ai/conversation/session', '{"subscription":"original"}')
  await ready
  cache.set('user.token', 'renewed')
  tick()
  retry(0)
  sockets.at(-1).client.fail()
  retry(2000)
  cache.set('user.uid', '43')
  cache.set('user.token', 'other')
  tick()
  retry(2000)
  cache.set('user.token', 'next')
  tick()
  assert.ok([...pending].some(timer => timer.delay === 0))
  sql.close()
  assert.equal(pending.size, 0)
})

test('a restored editor uses its new challenge for admission and ignores the old socket', async () => {
  const { editor, api, sockets, bodies } = page('https://example.invalid/')
  const sql = editor()
  const topic = '/app/ai/conversation/session'
  const first = sql.connect()
  sockets[1].client.accept()
  const [stale] = sockets[1].client.topics.get(topic)
  stale({ body: '{"subscription":"old"}' })
  await first
  try {
    await sql.bind({ sessionId: 's', editorId: 'sql' })
    sockets[1].client.fail()
    assert.equal(sql.subscription, undefined)
    const resumed = sql.connect()
    sockets[2].client.accept()
    sockets[2].client.deliver(topic, '{"subscription":"new"}')
    stale({ body: '{"denied":true}' })
    assert.equal(await resumed, true)
    assert.equal(sql.subscription, 'new')
    assert.equal(bodies.at(-1).editorId, 'sql')
    assert.equal(bodies.at(-1).subscription, 'new')
    await api.startConversationExecution('s', 'v', 'question', 'key', undefined, sql.subscription)
    await api.retryConversationExecution('s', 'e', 'attempt', 'retry', sql.subscription)
    assert.deepEqual(
      bodies.slice(-2).map(body => body.subscription),
      ['new', 'new']
    )
  } finally {
    sql.close()
  }
})

test('a rejected binding reconnects once and a late rejection cannot remove its replacement', async () => {
  const { editor, sockets } = page('https://example.invalid/')
  const sql = editor()
  const topic = '/app/ai/conversation/session'
  const open = async key => {
    const ready = sql.connect()
    const client = sockets.at(-1).client
    client.accept()
    client.deliver(topic, JSON.stringify({ subscription: key }))
    assert.equal(await ready, true)
  }
  try {
    await open('expired')
    await sql.bind({ sessionId: 's', editorId: 'sql' })
    sql.rejected('expired')
    assert.equal(sql.subscription, undefined)
    await open('replacement')
    sql.rejected('expired')
    assert.equal(sql.subscription, 'replacement')
    assert.equal(sockets.length, 3)
  } finally {
    sql.close()
  }
})

test('an unavailable route can reconnect, but a confirmed end or lost access retires only the affected binding', async () => {
  for (const [status, messageKey] of [
    [404, 'i18n_ai_editor_ended'],
    [403, 'i18n_ai_forbidden'],
    [500, 'i18n_ai_scope_changed']
  ]) {
    let failure
    const { editor, sockets } = page('https://example.invalid/', false, undefined, () => {
      if (failure) throw failure
      return { data: {} }
    })
    const changes = []
    const sql = editor((online, error) => changes.push([online, error]))
    const topic = '/app/ai/conversation/session'
    const open = key => {
      const ready = sql.connect()
      const socket = sockets.at(-1).client
      socket.accept()
      socket.deliver(topic, JSON.stringify({ subscription: key }))
      return ready
    }
    try {
      await open('first')
      await sql.bind({ sessionId: 's', editorId: 'sql' })
      sockets.at(-1).client.fail()
      for (const [code, key] of [
        [502, 'i18n_ai_execution_route_unavailable'],
        [404, undefined]
      ]) {
        failure = new errors.DataEaseError({ status: code, data: { messageKey: key }, headers: {} })
        assert.equal(await open('unverified'), false)
        assert.deepEqual(changes.at(-1), [false, failure])
      }
      failure = undefined
      assert.equal(await open('same-editor'), true)
      assert.equal(sql.subscription, 'same-editor')
      sockets.at(-1).client.fail()
      failure = new errors.DataEaseError({ status, data: { messageKey }, headers: {} })
      assert.equal(await open('terminal'), false)
      assert.deepEqual(changes.at(-1), [false, failure])
      const count = sockets.length
      const again = sql.connect()
      assert.equal(sockets.length, count)
      assert.equal(await again, false)
    } finally {
      sql.close()
    }
  }
})

test('a lost acknowledgement is recovered by HTTP with the same key and no authority to start again', async () => {
  let checks = 0
  const { editor, submit, api, sockets, bodies } = page(
    'https://example.invalid/',
    false,
    undefined,
    config => {
      if (!config.url.endsWith('/executions')) return { data: {} }
      const failure = [
        [503, undefined],
        [500, 'i18n_error_internal'],
        [404, 'i18n_error_not_found'],
        [504, 'gateway_timeout']
      ][checks++]
      if (failure) {
        const [status, messageKey] = failure
        throw new errors.DataEaseError({ status, data: { messageKey }, headers: {} })
      }
      return { data: { executionId: 'original' } }
    }
  )
  const sql = editor()
  try {
    const ready = sql.connect()
    sockets[1].client.accept()
    sockets[1].client.deliver('/app/ai/conversation/session', '{"subscription":"first"}')
    await ready
    await sql.bind({ sessionId: 's', editorId: 'sql' })
    let unknown = false
    const run = await submit(
      sql,
      subscription =>
        api.startConversationExecution('s', 'v', 'question', 'same', undefined, subscription),
      () => true,
      () => {
        unknown = true
        sockets[1].client.fail()
      }
    )
    assert.ok(unknown)
    assert.equal(run.executionId, 'original')
    assert.deepEqual(
      bodies.slice(1).map(b => [b.submissionKey, b.subscription]),
      [
        ['same', 'first'],
        ['same', undefined],
        ['same', undefined],
        ['same', undefined],
        ['same', undefined]
      ]
    )
  } finally {
    sql.close()
  }
})

test('an explicit admission refusal settles the submission without a second request', async () => {
  for (const code of [
    'key_unavailable',
    'configuration_unavailable',
    'policy_blocked',
    'input_limit'
  ]) {
    const failure = new errors.DataEaseError({
      status: 500,
      data: { code: 500, messageKey: 'i18n_ai_' + code },
      headers: {}
    })
    const { submit, api, bodies } = page('https://example.invalid/', false, undefined, () => {
      throw failure
    })
    await assert.rejects(
      submit(
        { subscription: 'bound' },
        key => api.startConversationExecution('s', 'v', 'question', 'same', undefined, key),
        () => true,
        () => assert.fail('Admission already refused')
      ),
      error => error === failure
    )
    assert.equal(bodies.length, 1)
  }
})

test('a lookup that overtakes admission survives a temporary permission conflict and returns the original retry', async () => {
  const { submit, api, bodies } = page('https://example.invalid/', false, undefined, () => {
    const refusal = [[502], [409, 'i18n_ai_editor_disconnected'], [409, 'i18n_error_conflict']][
      bodies.length - 1
    ]
    if (!refusal) return { data: { executionId: 'accepted', attemptId: 'retry', deadline: 123 } }
    const [status, messageKey] = refusal
    throw new errors.DataEaseError({ status, data: { messageKey }, headers: {} })
  })
  const run = await submit(
    { subscription: 'original', rejected: () => undefined },
    key => api.retryConversationExecution('s', 'e', 'a', 'same', key),
    () => true,
    () => undefined
  )
  assert.deepEqual(run, { executionId: 'accepted', attemptId: 'retry', deadline: 123 })
  assert.deepEqual(
    bodies.map(b => [b.retryKey, b.expectedAttemptId, b.subscription]),
    ['original', undefined, undefined, undefined].map(key => ['same', 'a', key])
  )
})

test('a lookup that confirms the original refusal ends recovery even when the service is disabled', async () => {
  const { submit } = page('https://example.invalid/')
  const refusal = new errors.DataEaseError({
    status: 403,
    data: {
      messageKey: 'i18n_ai_disabled',
      data: { admission: 'REJECTED', diagnosticId: 'f'.repeat(32) }
    },
    headers: {}
  })
  let attempts = 0
  await assert.rejects(
    submit(
      { subscription: 'first' },
      async key => {
        attempts++
        if (key) throw new errors.DataEaseError({ status: 502, headers: {} })
        if (attempts === 2) throw refusal
        assert.fail('A retained refusal cannot be retried')
      },
      () => true,
      () => undefined,
      error => error === refusal
    ),
    error => error === refusal
  )
  assert.equal(attempts, 2)
})

test('a disabled response to a lookup does not prove that the original was refused', async () => {
  const { submit } = page('https://example.invalid/')
  const disabled = new errors.DataEaseError({
    status: 403,
    data: { messageKey: 'i18n_ai_disabled' },
    headers: {}
  })
  const keys = []
  let disabledSeen = false
  const run = await submit(
    { subscription: 'first' },
    async key => {
      keys.push(key)
      if (key) throw new errors.DataEaseError({ status: 502, headers: {} })
      if (keys.length === 2) throw disabled
      return { executionId: 'accepted' }
    },
    () => true,
    () => undefined,
    error => (disabledSeen = error === disabled)
  )
  assert.ok(disabledSeen)
  assert.equal(run.executionId, 'accepted')
  assert.deepEqual(keys, ['first', undefined, undefined])
})

test('leaving the original identity prevents another lookup and discards a late receipt', async () => {
  const { submit } = page('https://example.invalid/')
  for (const leaveDuringLookup of [false, true]) {
    let current = true
    const keys = []
    const run = await submit(
      { subscription: 'first' },
      async key => {
        keys.push(key)
        if (key) throw new errors.DataEaseError({ status: 502, headers: {} })
        current = false
        return { executionId: 'old' }
      },
      () => current,
      () => {
        if (!leaveDuringLookup) current = false
      }
    )
    assert.equal(run, undefined)
    assert.deepEqual(keys, leaveDuringLookup ? ['first', undefined] : ['first'])
  }
})

test('an explicit editor end terminates same-key reconciliation', async () => {
  const { submit } = page('https://example.invalid/')
  const ended = new errors.DataEaseError({
    status: 404,
    data: { messageKey: 'i18n_ai_editor_ended' },
    headers: {}
  })
  const subscriptions = []
  await assert.rejects(
    submit(
      { subscription: 'first' },
      async subscription => {
        subscriptions.push(subscription)
        if (subscriptions.length === 1) throw new errors.DataEaseError({ status: 502, headers: {} })
        if (subscriptions.length === 2) throw ended
        throw new Error('must not retry a confirmed end')
      },
      () => true,
      () => undefined
    ),
    error => error === ended
  )
  assert.deepEqual(subscriptions, ['first', undefined])
})

test('a missing retry is unconfirmed until a replacement binding excludes a late original admission', async () => {
  let checks = 0
  let missing
  const observed = new Promise(resolve => (missing = resolve))
  const { editor, submit, api, sockets, bodies } = page(
    'https://example.invalid/',
    false,
    undefined,
    config => {
      if (!config.url.endsWith('/retry')) return { data: {} }
      if (++checks === 1) throw new errors.DataEaseError({ status: 503, headers: {} })
      missing()
      throw new errors.DataEaseError({
        status: 409,
        data: { messageKey: 'i18n_ai_editor_disconnected' },
        headers: {}
      })
    }
  )
  const sql = editor()
  const connect = async subscription => {
    const ready = sql.connect()
    const client = sockets.at(-1).client
    client.accept()
    client.deliver('/app/ai/conversation/session', JSON.stringify({ subscription }))
    assert.equal(await ready, true)
  }
  const read = new AbortController()
  try {
    await connect('old')
    await sql.bind({ sessionId: 's', editorId: 'sql' })
    const result = submit(
      sql,
      key => api.retryConversationExecution('s', 'e', 'a', 'same', key),
      () => !read.signal.aborted,
      () => undefined
    )
    await observed
    await new Promise(resolve => setImmediate(resolve))
    assert.equal(sql.subscription, undefined)
    await connect('replacement')
    assert.equal(await result, undefined)
    assert.equal(sql.subscription, 'replacement')
    assert.deepEqual(
      bodies.filter(b => b.retryKey).map(b => [b.retryKey, b.subscription]),
      [
        ['same', 'old'],
        ['same', undefined],
        ['same', undefined]
      ]
    )
  } finally {
    read.abort()
    sql.close()
  }
})

test('a queued subscription follows promotion, orders text, ignores repeats and reads missing events', async () => {
  const session = { sessionId: 's', editorId: 'sql', contextVersion: 'v' }
  const frame = { ...session, executionId: 'e', attemptId: 'a', status: 'RUNNING' }
  const terminal = {
    ...frame,
    status: 'COMPLETED',
    cursor: 5,
    events: [
      { sequence: 4, type: 'TOOL', tool: { status: 'SUCCEEDED' } },
      { sequence: 5, type: 'COMPLETED' }
    ]
  }
  const { followAnswer, sockets, requests } = page(
    'https://example.invalid/',
    false,
    undefined,
    config => ({ data: config.url.endsWith('/events') ? terminal : {} })
  )
  const seen = []
  let cursor = 0
  const states = []
  const done = followAnswer({
    session,
    executionId: 'e',
    signal: new AbortController().signal,
    cursor: () => cursor,
    update: batch => {
      cursor = batch.cursor
      if (batch.status !== states.at(-1)) states.push(batch.status)
      seen.push(...batch.events.map(event => event.text ?? event.tool?.status ?? event.type))
    }
  })
  const client = sockets[1].client
  client.accept()
  const send = body => client.deliver('/app/ai/conversation', JSON.stringify(body))
  send({ subscription: 'answer' })
  send({ ...frame, status: 'QUEUED', cursor: 1, events: [{ sequence: 1, type: 'QUEUED' }] })
  const first = { sequence: 2, type: 'TEXT', text: '星河' }
  const second = { sequence: 3, type: 'TEXT', text: '继续' }
  send({ ...frame, cursor: 3, events: [second, first, first] })
  send({ ...frame, cursor: 3, events: [first, second] })
  send({ ...frame, executionId: 'another', cursor: 4, events: [{ sequence: 4, text: 'other' }] })
  send({ ...terminal, events: [terminal.events[1]] })
  assert.equal(await done, true)
  assert.deepEqual(states, ['QUEUED', 'RUNNING', 'COMPLETED'])
  assert.deepEqual(seen, ['QUEUED', '星河', '继续', 'SUCCEEDED', 'COMPLETED'])
  assert.ok(client.sent.some(([, body]) => body.subscription === 'answer'))
  assert.deepEqual(
    requests
      .filter(url => url.pathname.endsWith('/events'))
      .map(url => [url.pathname, url.searchParams.get('after')]),
    [['/de2api/ai/conversations/s/executions/e/events', '3']]
  )
})

// Advance wall time independently of timers to exercise background tabs and delayed replies.
async function disconnectedEditor(respond = () => ({ data: {} })) {
  let now = 0
  let next = 0
  const timers = new Map()
  const probes = [],
    attempts = [],
    changes = []
  const { editor, sockets } = page(
    'https://example.invalid/',
    false,
    undefined,
    config => {
      if (config.url.endsWith('/status')) probes.push({ time: now, ...config })
      return respond(config)
    },
    {
      Date: { now: () => now },
      setTimeout(fn, ms) {
        timers.set(++next, { at: now + ms, fn })
        return next
      },
      clearTimeout: id => timers.delete(id)
    }
  )
  const channel = editor(
    (online, error) => changes.push(error?.messageKey ?? online),
    () => changes.push('timeout')
  )
  const handshake = () => {
    const client = sockets.at(-1).client
    client.accept()
    client.deliver('/app/ai/conversation/session', JSON.stringify({ subscription: 'key-' + now }))
  }
  const ready = channel.connect()
  handshake()
  await ready
  await channel.bind({ sessionId: 'original', editorId: 'sql' })
  const disconnect = () => sockets.at(-1).client.fail()
  disconnect()
  const advance = async (until, onAttempt = disconnect) => {
    for (;;) {
      const entry = [...timers].sort((a, b) => a[1].at - b[1].at)[0]
      if (!entry || entry[1].at > until) break
      const [id, { at, fn }] = entry
      timers.delete(id)
      now = Math.max(now, at)
      const count = sockets.length
      fn()
      if (sockets.length !== count) {
        attempts.push(now)
        onAttempt()
      }
      await new Promise(resolve => setImmediate(resolve))
    }
    now = until
  }
  return {
    channel,
    timers,
    attempts,
    changes,
    probes,
    advance,
    handshake,
    disconnect,
    sockets,
    sleepUntil: time => (now = time)
  }
}

test('WebSocket failures slow down, probe the same editor at most five times and stop at five minutes', async () => {
  const r = await disconnectedEditor(config => {
    if (config.url.endsWith('/status') && r.probes.length % 2)
      throw new errors.DataEaseError({ status: 502, headers: {} })
    return { data: {} }
  })
  await r.advance(299999)
  assert.deepEqual(
    r.attempts.slice(0, 14),
    [2000, 4000, 6000, 8000, 10000, 15000, 20000, 25000, 30000, 40000, 50000, 60000, 75000, 90000]
  )
  assert.deepEqual(
    r.probes.map(p => p.time),
    [5000, 60000, 120000, 180000, 240000]
  )
  for (const probe of r.probes) {
    assert.equal(probe.url, '/ai/conversations/original/status')
    assert.equal(probe.params.editorId, 'sql')
    assert.equal(probe.params.de_ai_route, r.sockets[1].url.searchParams.get('de_ai_route'))
  }
  assert.equal(r.changes.at(-1), false)
  await r.advance(300000)
  assert.equal(r.changes.at(-1), 'timeout')
  assert.equal(r.timers.size, 0)
  assert.equal(await r.channel.connect(), false)
})

test('an authenticated end or denial stops recovery, a plain gateway 404 does not', async () => {
  for (const [status, messageKey] of [
    [404, 'i18n_ai_editor_ended'],
    [403, 'i18n_ai_forbidden']
  ]) {
    const r = await disconnectedEditor(config => {
      if (!config.url.endsWith('/status')) return { data: {} }
      if (r.probes.length === 1) throw new errors.DataEaseError({ status: 404, headers: {} })
      throw new errors.DataEaseError({ status, data: { messageKey }, headers: {} })
    })
    await r.advance(60000)
    assert.equal(r.changes.at(-1), messageKey)
    assert.equal(r.timers.size, 0)
    assert.equal(await r.channel.connect(), false)
  }
})

test('only a successful binding resets recovery and invalidates a late status response', async () => {
  let rejectProbe
  const r = await disconnectedEditor(config => {
    if (config.url.endsWith('/status')) return new Promise((_, reject) => (rejectProbe = reject))
    return { data: {} }
  })
  await r.advance(5000)
  r.channel.wake()
  r.handshake()
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(r.changes.at(-1), true)
  assert.equal(r.probes[0].signal.aborted, true)
  rejectProbe(
    new errors.DataEaseError({
      status: 404,
      data: { messageKey: 'i18n_ai_editor_ended' },
      headers: {}
    })
  )
  await new Promise(resolve => setImmediate(resolve))
  assert.equal(r.channel.subscription, 'key-5000')
  r.disconnect()
  await r.advance(300000)
  assert.equal(r.changes.at(-1), false)
  await r.advance(305000)
  assert.equal(r.changes.at(-1), 'timeout')
  assert.equal(r.timers.size, 0)
})

test('handshakes with failed bindings and successful answer reads do not renew the editor', async () => {
  let first = true
  const r = await disconnectedEditor(config => {
    if (config.url.endsWith('/subscriptions') && !first)
      throw new errors.DataEaseError({ status: 502, headers: {} })
    first = false
    return { data: {} }
  })
  await r.advance(4000, r.handshake)
  r.channel.receivedEvents('original')
  await r.advance(300000, r.handshake)
  assert.deepEqual(
    r.probes.map(p => p.time),
    [60000, 120000, 180000, 240000]
  )
  assert.equal(r.changes.at(-1), 'timeout')
  assert.equal(r.timers.size, 0)
})

test('a suspended tab checks the deadline before reconnecting or accepting a late binding', async () => {
  for (const lateBind of [false, true]) {
    let accept
    const r = await disconnectedEditor(config => {
      if (config.data.subscription !== 'key-0') return new Promise(resolve => (accept = resolve))
      return { data: {} }
    })
    if (lateBind) await r.advance(2000, r.handshake)
    const count = r.sockets.length
    r.sleepUntil(310000)
    if (lateBind) accept({ data: {} })
    else r.channel.wake()
    await new Promise(resolve => setImmediate(resolve))
    assert.equal(r.changes.at(-1), 'timeout')
    assert.equal(r.sockets.length, count)
    assert.equal(r.channel.subscription, undefined)
    assert.equal(r.timers.size, 0)
  }
})

test('closing during a status check cancels it and prevents later recovery or timeout', async () => {
  let rejectProbe
  const r = await disconnectedEditor(config => {
    if (config.url.endsWith('/status')) return new Promise((_, reject) => (rejectProbe = reject))
    return { data: {} }
  })
  await r.advance(5000)
  const changes = [...r.changes]
  r.channel.close()
  assert.equal(r.probes[0].signal.aborted, true)
  rejectProbe(new errors.DataEaseError({ status: 403, headers: {} }))
  await new Promise(resolve => setImmediate(resolve))
  r.channel.wake()
  assert.equal(r.timers.size, 0)
  assert.deepEqual(r.changes, changes)
})

test('an offline editor can finish the answer by HTTP without opening another socket', async () => {
  const result = { status: 'COMPLETED', cursor: 3, events: [] }
  const { recoverAnswer, requests, sockets } = page(
    'https://example.invalid/',
    false,
    undefined,
    () => ({ data: result })
  )
  const updates = []
  const done = await recoverAnswer({
    session: { sessionId: 's' },
    executionId: 'e',
    signal: new AbortController().signal,
    cursor: () => 2,
    update: page => updates.push(page),
    canSubscribe: () => false,
    readFirst: false,
    recovering: () => undefined,
    terminalReadError: () => false
  })
  assert.equal(done, true)
  assert.deepEqual(updates, [result])
  assert.equal(requests.length, 1)
  assert.equal(requests[0].searchParams.get('after'), '2')
  assert.equal(sockets.length, 1, 'only the platform notification socket is open')
})

test('a denied subscription, denied catch-up or rejected context stops delivery without another read', async () => {
  for (const [status, frame] of [
    [401, { subscription: 'answer' }],
    [403, { denied: true }],
    [200, { read: true, executionId: 'e' }]
  ]) {
    const failure =
      status === 200
        ? new Error('scope_changed')
        : new errors.DataEaseError({ status, headers: {} })
    const { recoverAnswer, sockets, requests } = page(
      'https://example.invalid/',
      false,
      undefined,
      () => {
        if (status !== 200) throw failure
        return {
          data: { sessionId: 's', executionId: 'e', contextVersion: 'other', cursor: 3, events: [] }
        }
      }
    )
    const done = recoverAnswer({
      session: { sessionId: 's', editorId: 'editor', contextVersion: 'v' },
      executionId: 'e',
      signal: new AbortController().signal,
      cursor: () => 2,
      update: batch => {
        if (batch.contextVersion !== 'v') throw failure
      },
      canSubscribe: () => true,
      readFirst: false,
      recovering: () => undefined,
      terminalReadError: error => error === failure
    })
    const client = sockets[1].client
    client.accept()
    client.deliver('/app/ai/conversation', JSON.stringify(frame))
    await assert.rejects(done, error => error === failure)
    assert.equal(requests.length, 1)
    assert.equal(client.connected, false)
  }
})

test('HTTP recovery follows promotion past the original queue deadline without resubmitting', async () => {
  let now = 1000
  const replies = [
    { status: 'QUEUED', acceptedAt: 1000, deadline: 2000, cursor: 1 },
    { status: 'RUNNING', acceptedAt: 1000, deadline: 602000, cursor: 2 },
    null,
    { status: 'COMPLETED', cursor: 3 }
  ]
  const { recoverAnswer, requests } = page(
    'https://example.invalid/',
    false,
    undefined,
    () => {
      const data = replies.shift()
      if (!data) throw new Error('temporary disconnect')
      return { data }
    },
    {
      Date: { now: () => now },
      setTimeout(fn, ms) {
        if (ms < 2500) {
          now += ms
          queueMicrotask(fn)
        }
      },
      clearTimeout: () => undefined
    }
  )
  const states = []
  const done = await recoverAnswer({
    session: { sessionId: 's' },
    executionId: 'e',
    signal: new AbortController().signal,
    cursor: () => states.length,
    update: batch => states.push(batch.status),
    phaseDeadline: 2000,
    canSubscribe: () => false,
    readFirst: true,
    recovering: () => undefined,
    terminalReadError: () => false
  })
  assert.equal(done, true)
  assert.deepEqual(states, ['QUEUED', 'RUNNING', 'COMPLETED'])
  assert.deepEqual(
    requests.map(url => url.searchParams.get('after')),
    ['0', '1', '2', '2']
  )
})

test('admin probes allow a longer timeout and event reads use the default', async () => {
  const timeouts = []
  const { api } = page('https://example.invalid/', false, undefined, config => {
    timeouts.push(config.timeout)
    return { data: {} }
  })
  await api.testSavedAiModel('m')
  await api.getConversationEvents('s', 'e', 0)
  assert.ok(timeouts[0] > 60000)
  assert.equal(timeouts[1], undefined)
})

function failureLabels(locale) {
  const service = load('api/aiService', { '@/config/axios': {}, '@/config/axios/error': errors })
  const messages = loadLocale(locale)
  const dependencies = {
    '@/api/aiService': service,
    '@/hooks/web/useI18n': {
      useI18n: () => ({
        t: key => key.split('.').reduce((value, part) => value?.[part], messages)
      })
    }
  }
  const editor = load('views/visualized/data/dataset/form/assistantFailure', dependencies)
  const { useAuditLabels } = load('views/system/ai-records/auditLabels', dependencies)
  return { service, messages, ...editor, ...useAuditLabels() }
}

test('audit records retain localized labels for retired assistant scenes', () => {
  for (const locale of ['zh-CN', 'tw', 'en']) {
    const { messages, featureLabel } = failureLabels(locale)
    for (const [feature, scene, label] of [
      ['development-assistant', 'sql', messages.ai_records.feature_sql_demo],
      ['background-assistance', 'structure-mutex', messages.ai_records.feature_structure]
    ]) {
      assert.ok(label)
      assert.equal(
        featureLabel({ feature, resourceReference: scene + ':11', taskId: '1', attemptId: '2' }),
        label
      )
    }
  }
})

test('metadata outcomes separate writes, table results and relationship counts in each locale', () => {
  for (const locale of ['zh-CN', 'tw', 'en']) {
    const { service, messages, executionReason } = failureLabels(locale)
    const { useMetadataAiResult } = load('views/visualized/data/datasource/metadataAiResult', {
      '@/api/aiService': service,
      '@/hooks/web/useI18n': {
        useI18n: () => ({
          t: (key, args = {}) =>
            key
              .split('.')
              .reduce((value, part) => value[part], messages)
              .replace(/\{(\w+)\}/g, (_, name) => args[name])
        })
      }
    })
    const { summary, details, failure } = useMetadataAiResult()
    assert.equal(failure('invalid'), messages.ai_conversation.unknown_failure)
    assert.equal(
      failure('metadata_parse_failed'),
      messages.ai_service.failure_metadata_parse_failed
    )
    assert.equal(failure('unrecognized-code'), messages.ai_conversation.unknown_failure)
    const result = {
      kind: 'RELATION',
      written: 3,
      completed: 3,
      partial: 0,
      skipped: 2,
      changed: 1,
      failed: 4,
      unprocessed: [],
      details: [{ index: 7, reason: 'invalid_field' }]
    }
    assert.match(summary(result), /3.*2.*1.*4/)
    assert.match(summary(result), /刷新|重新整理|refresh/i)
    assert.match(details(result)[0], /7.*(字段|欄位|field)/i)
    const interrupted = {
      ...result,
      written: 0,
      completed: 0,
      skipped: 0,
      changed: 0,
      failed: 0,
      unprocessedCount: 2,
      details: [{ index: 8, reason: 'unprocessed' }]
    }
    assert.match(summary(interrupted, false), /2.*(未处理|未處理|not processed)/i)
    assert.match(details(interrupted)[0], /8.*(未处理|未處理|not processed)/i)
    assert.match(
      summary({ ...interrupted, failed: 1 }, false),
      /1.*2.*(未处理|未處理|not processed)/i
    )
    assert.match(
      summary({ ...result, written: 0, skipped: 0, changed: 0, failed: 0 }),
      /未發現|未发现|no new/i
    )
    const semantic = {
      ...result,
      kind: 'SEMANTIC',
      written: 2,
      completed: 0,
      partial: 1,
      failed: 0,
      skipped: 0,
      changed: 0,
      unprocessed: ['Notes'],
      details: [{ table: 'Orders', field: 'Id', reason: 'invalid_content' }]
    }
    assert.match(summary(semantic), /2.*0.*1.*0.*0.*0.*1/)
    const pending = {
      ...semantic,
      written: 0,
      partial: 0,
      unprocessed: [],
      unprocessedCount: 3,
      details: []
    }
    assert.match(summary(pending), /0.*0.*0.*0.*0.*0.*3/)
    assert.equal(details(pending).length, 0)
    assert.match(details(semantic).join(' '), /Orders.*Id.*Notes/)
    const reason = executionReason({
      status: 'PARTIAL',
      feature: 'background-assistance',
      failureCode: 'metadata_invalid',
      taskDiagnostics: {
        metadata: semantic,
        failedItems: [{ item: 'Orders', errorCode: 'metadata_invalid' }]
      }
    })
    assert.equal(reason, messages.ai_service.failure_metadata_invalid)
    assert.equal(
      executionReason({
        status: 'PARTIAL',
        feature: 'background-assistance',
        resourceReference: 'datasource-semantics:11',
        failureCode: 'invalid'
      }),
      messages.ai_records.failure_unconfirmed
    )
  }
})

test('diagnostic numbers require explicit retained evidence, even on legacy errors', () => {
  const { service, messages } = failureLabels('zh-CN')
  const id = 'a'.repeat(32)
  const refusal = data =>
    service.rejectedAdmission(
      new errors.DataEaseError({
        status: 403,
        data: { requestId: id, messageKey: 'i18n_ai_forbidden', data },
        headers: { 'x-de-ai-audit-request': '1', 'x-de-request-id': id }
      })
    )
  assert.equal(refusal(), undefined)
  assert.equal(refusal({ diagnosticId: id }), undefined)
  assert.equal(refusal({ admission: 'REJECTED', diagnosticId: 'invalid' }).diagnosticId, undefined)
  assert.equal(refusal({ admission: 'REJECTED', diagnosticId: id }).diagnosticId, id)
  assert.equal(messages.ai_conversation.copy_number, '复制排查编号')
})

test('refusal summaries name the entry, stage, reason and status in each supported locale', () => {
  for (const [locale, title] of [
    ['zh-CN', '请求未受理'],
    ['tw', '請求未受理'],
    ['en', 'Request not accepted']
  ]) {
    const { messages, statusLabel, stageLabel, executionReason, featureLabel } =
      failureLabels(locale)
    assert.equal(statusLabel('REJECTED'), title)
    const draft = {
      status: 'REJECTED',
      feature: 'dataset-calc-field',
      failureCode: 'calc_join_invalid',
      taskDiagnostics: { stage: 'OPEN' }
    }
    assert.match(executionReason(draft), /关联|關聯|join/i)
    assert.match(executionReason({ ...draft, failureCode: 'request_input_limit' }), /30,000/)
    const stages = ['OPEN', 'START', 'RETRY'].map(stageLabel)
    assert.equal(new Set(stages).size, 3)
    assert.ok(stages.every(Boolean))
    for (const feature of ['dataset-sql', 'dataset-calc-field']) {
      const row = {
        feature,
        status: 'REJECTED',
        failureCode: 'forbidden',
        taskDiagnostics: { stage: 'START' }
      }
      assert.notEqual(featureLabel(row), feature)
      assert.equal(executionReason(row), messages.ai_conversation.operation_forbidden)
    }
  }
})

test('editor and audit messages distinguish draft, permission and metadata failures in all locales', () => {
  for (const locale of ['zh-CN', 'tw', 'en']) {
    const { executionReason, terminalFailure } = failureLabels(locale)
    const reason = (failureCode, feature = 'dataset-calc-field') =>
      executionReason({ status: 'REJECTED', feature, failureCode })
    assert.match(reason('calc_parameter_conflict'), /默认值|預設值|default/i)
    assert.match(reason('calc_parameter_duplicate'), /重复|重複|duplicate/i)
    assert.match(reason('calc_parameter_invalid'), /数字|數字|numeric/i)
    assert.match(reason('calc_field_selection_mismatch'), /勾选|勾選|select/i)
    assert.match(reason('calc_field_type_mismatch'), /类型|類型|type/i)
    assert.match(reason('sql_preview_invalid', 'dataset-sql'), /预览|預覽|preview/i)
    assert.match(reason('cross_unsupported'), /跨源|cross-source/i)
    assert.equal(reason('cross_unsupported', 'dataset-sql'), reason('cross_unsupported'))
    assert.match(reason('permission_unconfirmed'), /暂时无法|暫時無法|could not be verified/i)
    assert.match(reason('calc_table_invalid'), /重新选择|重新選擇|select the table again/i)
    assert.match(
      reason('conversation_turn_limit', 'dataset-sql'),
      /50.*(新对话|新對話|new conversation)/i
    )
    const fields = terminalFailure({ error: 'physical_fields_incomplete' }, 'TOOL')
    assert.equal(fields.step, 'tool_step')
    assert.match(fields.reason, /字段|欄位|column/i)
    assert.equal(fields.reason, reason('physical_fields_incomplete'))
  }
})

test('queue and execution failures have distinct public reasons in each supported locale', () => {
  for (const locale of ['zh-CN', 'tw', 'en']) {
    const { messages, terminalFailure } = failureLabels(locale)
    const reasons = [
      'interactive_queue_full',
      'interactive_queue_timeout',
      'execution_timeout',
      'model_idle_timeout',
      'step_limit'
    ].map(error => terminalFailure({ error }, 'MODEL').reason)
    assert.ok(reasons.every(Boolean))
    assert.equal(new Set(reasons).size, reasons.length)
    assert.equal(terminalFailure({ error: 'execution_timeout' }, 'TOOL').step, 'execution_step')
    const refusal = terminalFailure({ error: 'model_refusal' }, 'MODEL')
    const filter = terminalFailure({ error: 'content_filter' }, 'MODEL')
    const legacy = terminalFailure({ error: 'legacy_function_call' }, 'MODEL')
    const mixed = terminalFailure({ error: 'mixed_tool_protocols' }, 'MODEL')
    const [refusalTitle, filterTitle, rephrase, contact] = {
      'zh-CN': ['模型拒答', '内容过滤', /调整提问/, /联系管理员检查模型配置/],
      tw: ['模型拒答', '內容過濾', /調整提問/, /聯絡管理員檢查模型設定/],
      en: ['Model refusal', 'Content filter', /rephrase/i, /administrator.+model configuration/i]
    }[locale]
    assert.equal(messages.ai_conversation[refusal.step], refusalTitle)
    assert.equal(messages.ai_conversation[filter.step], filterTitle)
    assert.notEqual(refusal.reason, filter.reason)
    assert.match(refusal.reason, rephrase)
    assert.match(filter.reason, rephrase)
    assert.equal(legacy.step, 'model_step')
    assert.equal(mixed.step, 'model_step')
    assert.match(legacy.reason, contact)
    assert.equal(mixed.reason, legacy.reason)
    assert.equal(
      terminalFailure({ error: 'private_provider_detail' }).reason,
      messages.ai_conversation.unknown_failure
    )
  }
})

test('a missing stream has an actionable reason in each editor and administrator locale', () => {
  for (const [locale, expected] of [
    ['zh-CN', '未收到预期的流式响应，请联系管理员检查模型服务配置。'],
    ['tw', '未收到預期的串流回應，請聯絡管理員檢查模型服務設定。'],
    [
      'en',
      'The expected streaming response was not received. Ask an administrator to check the model service configuration.'
    ]
  ]) {
    const { messages, terminalFailure, executionReason, stageLabel } = failureLabels(locale)
    const failure = terminalFailure({ error: 'response_not_stream' }, 'MODEL')
    assert.equal(failure.step, 'model_step')
    assert.equal(failure.reason, expected)
    assert.equal(
      executionReason({ status: 'FAILED', failureCode: 'response_not_stream' }),
      expected
    )
    assert.ok(stageLabel('RESPONSE'))
    assert.ok(messages.ai_records.response_type)
  }
})

test('the editor keeps response details private and separates unknown failures from configuration and old audits', () => {
  for (const locale of ['zh-CN', 'tw', 'en']) {
    const {
      service,
      messages,
      terminalFailure,
      conversationFailureReason,
      executionReason,
      stageLabel
    } = failureLabels(locale)
    const group = [
      [
        'model_not_configured',
        'model_disabled',
        'model_unverified',
        'model_unavailable',
        'disabled',
        'organization_disabled'
      ],
      [
        'dns_failed',
        'connection_failed',
        'tls_failed',
        'timeout',
        'model_idle_timeout',
        'provider_gateway_timeout',
        'provider_request_timeout',
        'execution_timeout'
      ],
      [
        'provider_authentication',
        'provider_balance',
        'provider_rate_limit',
        'provider_unavailable',
        'provider_rejected',
        'max_tokens_unsupported',
        'provider_unsupported',
        'provider_failed'
      ],
      [
        'response_invalid',
        'response_empty',
        'response_content_invalid',
        'response_not_stream',
        'response_incomplete',
        'response_finish_invalid',
        'response_limit',
        'response_truncated',
        'response_service_error'
      ]
    ]
    for (const codes of group) {
      const reasons = codes.map(code => conversationFailureReason(code))
      assert.ok(
        reasons.every(value => value && value !== messages.ai_conversation.unknown_failure),
        locale + ' ' + codes
      )
      assert.equal(new Set(reasons).size, codes.length)
      assert.doesNotMatch(
        reasons.join(' '),
        /HTTP|API Key|max_tokens|delta\.|tool_calls|unsupported_parameter/i
      )
    }
    const tools = {
      tool_protocol_step: [
        'tool_call_invalid',
        'tool_order_invalid',
        'tool_arguments_incomplete',
        'tool_unavailable',
        'tool_combination_invalid',
        'tool_arguments_invalid',
        'tool_batch_limit',
        'duplicate_tool_call'
      ],
      tool_step: [
        'tool_execution_failed',
        'outcome_unknown',
        'tool_configuration_invalid',
        'tool_datasource_required'
      ],
      tool_result_step: ['tool_result_invalid', 'tool_result_limit'],
      validation_step: ['table_outside_task', 'invalid_formula', 'formula_execution_failed'],
      sql_validation_step: [
        'sql_read_query_required',
        'sql_references_unverified',
        'sql_unsupported_shape',
        'sql_validation_failed'
      ]
    }
    for (const [step, codes] of Object.entries(tools)) {
      const reasons = new Set()
      for (const error of codes) {
        const issue = terminalFailure({ error }, 'MODEL', undefined, true)
        assert.equal(issue.step, step, locale + ' ' + error)
        assert.ok(messages.ai_conversation[step] && issue.incomplete && issue.reason)
        assert.doesNotMatch(issue.reason, /delta\.|tool_calls|followUp|function\.arguments/i)
        assert.equal(executionReason({ status: 'FAILED', failureCode: error }), issue.reason)
        reasons.add(issue.reason)
      }
      assert.equal(reasons.size, codes.length)
    }
    for (const error of ['invalid_formula', 'formula_execution_failed']) {
      assert.equal(terminalFailure({ error }, 'TOOL').reason, messages.ai_conversation[error])
    }
    for (const stage of ['TOOL_VALIDATION', 'AUTHORIZATION', 'TOOL_RESULT']) {
      assert.ok(stageLabel(stage))
    }
    assert.equal(
      terminalFailure({ error: 'tool_combination_invalid' }, 'MODEL').reason,
      {
        'zh-CN': '模型同时请求了无法一起执行的操作，请重试。',
        tw: '模型同時要求執行無法一起進行的操作，請重試。',
        en: 'The model requested operations that cannot run together. Please try again.'
      }[locale]
    )
    assert.equal(
      executionReason({
        status: 'CANCELLED',
        cancellationReason: 'SESSION_INVALIDATED',
        failureCode: 'forbidden',
        taskDiagnostics: { stage: 'AUTHORIZATION' }
      }),
      messages.ai_conversation.operation_forbidden
    )
    const unknown = terminalFailure({ error: 'unsupported' }, 'MODEL')
    assert.equal(unknown.step, 'model_interrupted')
    assert.equal(
      terminalFailure({ error: 'unsupported' }, null, { status: 'FAILED' }).step,
      'execution_step'
    )
    assert.equal(
      terminalFailure({ error: 'response_content_invalid' }, 'MODEL', undefined, true).incomplete,
      true
    )
    assert.equal(terminalFailure({ error: 'response_content_invalid' }, 'MODEL').incomplete, false)
    assert.equal(unknown.reason, messages.ai_conversation.model_failure_unconfirmed)
    assert.equal(
      terminalFailure({ error: 'unsupported' }, 'TOOL').reason,
      messages.ai_conversation.tool_failure_unconfirmed
    )
    assert.equal(conversationFailureReason('unsupported'), messages.ai_conversation.unknown_failure)
    assert.equal(
      executionReason({ status: 'FAILED', failureCode: 'unsupported' }),
      messages.ai_records.failure_unrecorded
    )
    assert.equal(
      executionReason({ status: 'FAILED', failureCode: 'future_code' }),
      messages.ai_records.failure_unconfirmed
    )
    assert.equal(executionReason({ status: 'FAILED' }), messages.ai_records.failure_unrecorded)
    assert.equal(executionReason({ status: 'COMPLETED' }), '')
    assert.equal(service.aiFailureKey(null), 'test_failed')
    assert.equal(service.aiFailureKey('unsupported'), 'test_failed')
    assert.equal(service.aiFailureKey('upstream_failed'), 'test_failed')
    assert.equal(service.aiFailureKey('unsupported', 'modelTest'), 'failure_unsupported')
    assert.equal(service.aiFailureKey(null, 'modelTest'), 'test_failed')
    assert.equal(service.aiFailureKey('upstream_failed', 'modelTest'), 'test_failed')
    assert.ok(messages.ai_service.failure_unsupported)
    for (const key of ['field_path', 'expected_type', 'actual_type', 'diagnostic_reason'])
      assert.ok(messages.ai_records[key])
  }
})
