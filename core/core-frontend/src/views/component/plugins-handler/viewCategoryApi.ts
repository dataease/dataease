import request from '@/config/axios'

export interface ViewPluginCategory {
  category: string
  title: string
  render: string
  chartValue: string
  chartTitle: string
  icon: string
  staticMap: object
}

let pending: Promise<ViewPluginCategory[]>

// The native picker and the assistant can open together. Retry a failed lookup
// on the next open instead of leaving all readers waiting on a pending promise.
export function loadViewCategory() {
  if (!pending) {
    pending = request
      .get({ url: '/xpackComponent/viewPlugins' })
      .then(res => (Array.isArray(res.data) ? res.data : []))
      .catch(() => {
        pending = undefined
        return []
      })
  }
  return pending
}
