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

function page(baseUrl, desktop = false) {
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
  let disconnected, tick
  const cache = new Map([
    ['user.uid', '42'],
    ['user.token', 'sample+/='],
    ['app.desktop', desktop]
  ])
  load(
    'websocket/index',
    {
      '@/config/axios/conversationRoute': route,
      '@/hooks/web/useCache': { useCache: () => ({ wsCache: cache }) },
      '@/hooks/web/useEmitt': {},
      './conversation': { setConversationSocket: () => undefined },
      '../../config/dev': {},
      'sockjs-client/dist/sockjs.min.js': class {
        constructor(url) {
          sockets.push(new URL(url))
        }
      },
      stompjs: {
        over: () => ({
          ws: { readyState: 3 },
          connect: (_headers, _success, error) => (disconnected = error)
        })
      }
    },
    {
      window: { DataEaseBi: { baseUrl } },
      WebSocket: { CLOSING: 2 },
      URLSearchParams,
      setInterval: fn => (tick = fn)
    }
  ).default.install()
  return {
    api,
    requests,
    sockets,
    reconnect: () => {
      disconnected()
      tick()
    }
  }
}

test('both editors keep their socket route across opens, requests, catch-up and reconnection', async () => {
  const base = 'https://example.invalid/prefix/'
  const { api, requests, sockets, reconnect } = page(base)
  const key = sockets[0].searchParams.get('de_ai_route')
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
  reconnect()
  assert.equal(sockets.length, 2)
  for (const socket of sockets) {
    assert.equal(socket.pathname, '/prefix/websocket')
    assert.equal(socket.searchParams.get('token'), 'sample+/=')
    for (const path of ['/info', '/000/test/websocket', '/000/test/xhr', '/000/test/xhr_send']) {
      const transport = require('sockjs-client/lib/utils/url').addPath(socket.href, path)
      assert.equal(new URL(transport).searchParams.get('de_ai_route'), key)
    }
  }
  const sibling = page(base).sockets[0]
  assert.notEqual(sibling.searchParams.get('de_ai_route'), key)
  const desktop = page(base, true).sockets[0]
  assert.equal(desktop.searchParams.get('userId'), '1')
})

test('only task requests accessing the original conversation share its route', async () => {
  const { api, requests, sockets } = page('https://embed.example.invalid/')
  const origin = { sessionId: 's', contextVersion: 'v' }
  await api.submitAiTask({ origin })
  await api.deliverAiTaskConversation('task', origin)
  await api.submitAiTask({})
  await api.activeAiTasks()
  await api.getAiTask('task')
  await api.getAiAvailability()
  const key = sockets[0].searchParams.get('de_ai_route')
  assert.deepEqual(
    requests.map(url => url.searchParams.get('de_ai_route')),
    [key, key, null, null, null, null]
  )
})
