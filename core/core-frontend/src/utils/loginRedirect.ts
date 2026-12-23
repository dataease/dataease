import type { RouteLocationNormalizedLoaded } from 'vue-router_2'

export const loginPath = (returnPath: string) => '/login?redirect=' + encodeURIComponent(returnPath)

export const loginReturnPath = (
  route: Pick<RouteLocationNormalizedLoaded, 'fullPath' | 'query' | 'hash'>
) => {
  // Older links appended the whole route directly, including its query and fragment.
  const prefix = '/login?redirect='
  const legacy =
    (route.hash || Object.keys(route.query).length > 1) && route.fullPath.startsWith(prefix + '/')
  const target = legacy ? route.fullPath.slice(prefix.length) : route.query.redirect
  return typeof target === 'string' && /^\/(?![\\/])/.test(target) ? target : '/workbranch/index'
}
