import type Stomp from 'stompjs'
import { conversationRouteParams } from '@/config/axios/conversationRoute'
import type { socketConnection } from './connection'

type Follower = {
  subscribe: (client: Stomp.Client) => void
  disconnected: (tokenRenewed: boolean) => void
}
const followers = new Set<Follower>()
let connection: Stomp.Client | undefined
let syncSocket: (() => boolean) | undefined

export function installConversationSocket(createConnection: typeof socketConnection) {
  syncSocket = createConnection({
    params: conversationRouteParams,
    transports: ['websocket'],
    needed: () => followers.size > 0,
    connected(client) {
      connection = client
      for (const follower of followers) follower.subscribe(client)
    },
    disconnected(tokenRenewed) {
      connection = undefined
      const dropped = [...followers]
      followers.clear()
      for (const follower of dropped) follower.disconnected(tokenRenewed)
    }
  })
  return syncSocket
}

export function subscribeConversationSocket(
  receive: (body: string) => void,
  disconnected: Follower['disconnected'],
  destination = '/app/ai/conversation'
) {
  if (!syncSocket) return
  let subscription: Stomp.Subscription | undefined
  let socket: Stomp.Client | undefined
  const follower: Follower = {
    subscribe(client) {
      socket = client
      try {
        subscription = client.subscribe(destination, message => receive(message.body))
      } catch {
        queueMicrotask(() => disconnected(false))
      }
    },
    disconnected
  }
  // Drop subscriptions for an old login before registering a new one.
  syncSocket()
  followers.add(follower)
  if (connection?.connected) follower.subscribe(connection)
  else if (!syncSocket()) {
    followers.delete(follower)
    return
  }
  return {
    received(binding: string) {
      if (socket?.connected)
        socket.send(
          '/app/ai/conversation/received',
          { 'content-type': 'application/json' },
          JSON.stringify({ subscription: binding })
        )
    },
    close() {
      if (!followers.delete(follower)) return
      try {
        if (socket?.connected) subscription?.unsubscribe()
      } catch {
        // The transport can close before STOMP has observed the disconnect.
      }
      if (!followers.size) syncSocket?.()
    }
  }
}
