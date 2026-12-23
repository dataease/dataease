import { useEmitt } from '@/hooks/web/useEmitt'
import { socketConnection } from './connection'
import { installConversationSocket } from './conversation'

export default {
  install() {
    const notifications = socketConnection({
      connected(client, userId) {
        for (const topic of ['task-export-topic', 'report-notice']) {
          client.subscribe(`/user/${userId}/${topic}`, res => {
            if (res?.body) useEmitt().emitter.emit(`${topic}-call`, res.body)
          })
        }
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
