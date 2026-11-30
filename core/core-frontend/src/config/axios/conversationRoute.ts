import { uuid } from 'vue-uuid'

// One page shares its socket across editors. Its routing key must exist before the first session.
let pageRoute: string
export const conversationRouteParams = () => ({ de_ai_route: (pageRoute ??= uuid.v4()) })

export const needsConversationRoute = (url: string, method: string, data?: { origin?: unknown }) =>
  url === '/ai/conversations' ||
  url.startsWith('/ai/conversations/') ||
  (method === 'post' &&
    ((url === '/ai/tasks' && Boolean(data?.origin)) ||
      /^\/ai\/tasks\/[^/]+\/conversation$/.test(url)))
