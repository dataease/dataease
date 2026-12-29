import { useEmitt } from '@/hooks/web/useEmitt'
import { socketConnection } from './connection'
import { installConversationSocket } from './conversation'

export default {
  install() {
    const notifications = socketConnection({
      connected(client, userId) {
        client.subscribe('/user/metadata-ai', res => {
          if (res?.body) useEmitt().emitter.emit('metadata-ai-call', res.body)
        })
        useEmitt().emitter.emit('metadata-ai-connection')
        for (const topic of ['task-export-topic', 'report-notice']) {
          client.subscribe(`/user/${userId}/${topic}`, res => {
            if (res?.body) useEmitt().emitter.emit(`${topic}-call`, res.body)
          })
        }
      },
      disconnected() {
        useEmitt().emitter.emit('metadata-ai-connection')
      }
    })
    const conversations = installConversationSocket(socketConnection)
    notifications()
    setInterval(() => {
      notifications()
      conversations()
    }, 5000)
  }
}
