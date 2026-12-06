import SockJS from 'sockjs-client/dist/sockjs.min.js'
import Stomp from 'stompjs'
import { useCache } from '@/hooks/web/useCache'
import dev from '../../config/dev'

const { wsCache } = useCache()
const env = import.meta.env

function socketUrl(query: URLSearchParams) {
  let prefix = window.DataEaseBi?.baseUrl || location.origin + location.pathname
  if (!window.DataEaseBi?.baseUrl && env.MODE === 'dev') {
    prefix = dev.server.proxy[env.VITE_API_BASEPATH].target
  }
  return prefix + (prefix.endsWith('/') ? '' : '/') + 'websocket?' + query
}

type SocketOptions = {
  connected: (client: Stomp.Client, userId: string | number) => void
  disconnected?: (tokenRenewed: boolean) => void
  needed?: () => boolean
  transports?: string[]
  params?: () => Record<string, string>
}

// Each transport owns its client and rejects callbacks from an earlier identity or connection.
export function socketConnection(options: SocketOptions) {
  let active: Stomp.Client | undefined
  let owner: { userId: string; token: string } | undefined
  function disconnect(tokenRenewed = false) {
    const client = active
    if (!client) return
    active = undefined
    owner = undefined
    if (client.ws.readyState < WebSocket.CLOSING) {
      if (client.connected) client.disconnect(() => undefined)
      else client.ws.close()
    }
    options.disconnected?.(tokenRenewed)
  }
  return () => {
    if (options.needed?.() === false) {
      disconnect()
      return false
    }
    const desktop = wsCache.get('app.desktop')
    const userId = desktop ? 1 : wsCache.get('user.uid')
    const token = desktop ? '' : wsCache.get('user.token')
    if (!desktop && (!userId || !token)) {
      disconnect()
      return false
    }
    const identity = { userId: String(userId), token }
    if (owner && (identity.userId !== owner.userId || token !== owner.token)) {
      const tokenRenewed = identity.userId === owner.userId && !!owner.token && !!token
      disconnect(tokenRenewed)
      if (options.needed?.() === false) return false
    }
    if (active) return true
    const query = new URLSearchParams(options.params?.())
    if (desktop) query.set('userId', String(userId))
    else query.set('token', token)
    let client: Stomp.Client
    try {
      client = Stomp.over(
        new SockJS(socketUrl(query), undefined, { transports: options.transports })
      )
    } catch {
      // The browser can reject a transport before its handshake callbacks are registered.
      return false
    }
    client.debug = () => undefined
    active = client
    owner = identity
    client.connect(
      { userId },
      () => {
        if (active === client) options.connected(client, userId)
      },
      () => {
        if (active === client) disconnect()
      }
    )
    return true
  }
}
