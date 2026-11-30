import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { test } from 'node:test'
import { runInNewContext } from 'node:vm'
import axios from 'axios'
import { transformSync } from 'esbuild'

const require = createRequire(import.meta.url)
function load(file, dependencies = {}, globals = {}) {
  const source = readFileSync(new URL('../../src/' + file + '.ts', import.meta.url), 'utf8')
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

function page(baseUrl, desktop = false, allowSocket = () => true) {
  const route = load('config/axios/conversationRoute')
  const requests = []
  const request = load('config/axios/index', {
    './config': load('config/axios/config'),
    './configurationTransport': load('config/axios/configurationTransport'),
    './conversationRoute': route,
    './service': {
      service: async config => {
        requests.push(new URL(axios.getUri({ ...config, baseURL: baseUrl + 'de2api' })))
        return { data: {} }
      }
    }
  })
  const api = {
    ...load('api/aiConversation', { '@/config/axios': request }),
    ...load('api/aiTask', { '@/config/axios': request })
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
    constructor(url) {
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
  return {
    api,
    requests,
    sockets,
    notices,
    cache,
    follow: (receive = () => {}, dropped = () => {}) =>
      conversation.subscribeConversationSocket(receive, dropped),
    tick: () => tick()
  }
}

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
  const { api, requests, sockets } = page('https://embed.example.invalid/')
  const origin = { sessionId: 's', contextVersion: 'v' }
  await api.submitAiTask({ origin })
  await api.deliverAiTaskConversation('123', origin)
  await api.submitAiTask({})
  await api.activeAiTasks()
  await api.getAiTask('123')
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
    () => {},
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
    () => {},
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
