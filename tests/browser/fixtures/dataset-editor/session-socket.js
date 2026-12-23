// HTTP-only editor scenarios stub STOMP at the transport boundary. The transport
// suite installs the real socket plugin and exercises both kinds of subscription.
import { installConversationSocket } from '@/websocket/conversation'

let sequence = 0
let offline = false
window.setEditorSocketOffline = value => {
  offline = value
  if (offline) window.dropEditorConnection()
}
installConversationSocket(({ needed, connected, disconnected }) => {
  let client
  return () => {
    if (!needed()) {
      if (client) {
        client.connected = false
        client = undefined
        disconnected()
      }
      return false
    }
    if (offline) return false
    if (client) return true
    client = {
      connected: true,
      send() {},
      subscribe(topic, receive) {
        if (topic !== '/app/ai/conversation/session')
          throw Error('Use HTTP event delivery')
        const subscription = 'fixture-' + ++sequence
        queueMicrotask(() =>
          receive({ body: JSON.stringify({ subscription }) })
        )
        window.dropEditorConnection = () => receive({ body: '{"denied":true}' })
        const timer = setInterval(
          () => receive({ body: '{"heartbeat":true}' }),
          4000
        )
        return { unsubscribe: () => clearInterval(timer) }
      }
    }
    const current = client
    queueMicrotask(() => current.connected && connected(current, '1'))
    return true
  }
})
