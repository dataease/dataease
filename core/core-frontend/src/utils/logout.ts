import { isLink } from '@/utils/utils'
import { useLinkStoreWithOut } from '@/store/modules/link'
import { useEmbedded } from '@/store/modules/embedded'
import { useUserStoreWithOut } from '@/store/modules/user'
import router from '@/router'
import { loginPath } from '@/utils/loginRedirect'
import { usePermissionStoreWithOut } from '@/store/modules/permission'
import { interactiveStoreWithOut } from '@/store/modules/interactive'
import { useCache } from '@/hooks/web/useCache'

const { wsCache } = useCache()
const permissionStore = usePermissionStoreWithOut()
const userStore = useUserStoreWithOut()
const interactiveStore = interactiveStoreWithOut()

const resetPage = (clearShared: boolean) => {
  // 清除 Vue Router 中动态添加的路由
  permissionStore.getAddRouters.forEach(route => {
    route.name && router.removeRoute(route.name)
  })
  if (clearShared) userStore.clear()
  userStore.$reset()
  if (clearShared) permissionStore.clear()
  permissionStore.$reset()
  if (clearShared) interactiveStore.clear()
  interactiveStore.$reset()
}

export const redirectRevokedPage = () => {
  const route = router.currentRoute.value
  if (
    isLink() ||
    useLinkStoreWithOut().getLinkToken ||
    useEmbedded().token ||
    route.path === '/login' ||
    route.path === '/admin-login'
  )
    return false
  resetPage(false)
  router.push(loginPath(route.fullPath || '/workbranch/index'))
  return true
}

export const clearLoginSession = () => {
  resetPage(true)
  removeCache()
}

export const logoutHandler = (justClean?: boolean, save_platform_status = false) => {
  clearLoginSession()
  let queryRedirectPath = '/workbranch/index'
  // 如果redirect参数中有值
  if (router.currentRoute.value.fullPath) {
    queryRedirectPath = router.currentRoute.value.fullPath as string
  }
  let pathname = window.location.pathname
  if (pathname) {
    if (pathname.includes('oidcbi/')) {
      if (save_platform_status) {
        return
      }
      pathname = pathname.replace('oidcbi/', '')
      if (pathname.includes('mobile.html')) {
        pathname = pathname.replace('mobile.html', '')
      }
      pathname = pathname.substring(0, pathname.length - 1)
      window.location.href = pathname + '/oidcbi/oidc/logout'
      return
    } else if (pathname.includes('casbi/')) {
      if (save_platform_status) {
        return
      }
      pathname = pathname.replace('casbi/', '')
      if (pathname.includes('mobile.html')) {
        pathname = pathname.replace('mobile.html', '')
      }
      pathname = pathname.substring(0, pathname.length - 1)
      window.location.href = pathname + '/casbi/cas/logout'
      return
    }
    pathname = pathname.substring(0, pathname.length - 1)
  }
  if (wsCache.get('custom_auth_logout_url')) {
    window.location.href = wsCache.get('custom_auth_logout_url')
  }
  router.push(justClean ? queryRedirectPath : loginPath(queryRedirectPath))
}

const removeCache = () => {
  const keys = Object.keys(wsCache['storage'])
  keys.forEach(key => {
    if (
      key.startsWith('de-plugin-') ||
      key === 'de-platform-client' ||
      key === 'pwd-validity-period' ||
      key === 'xpack-model-distributed'
    ) {
      wsCache.delete(key)
    }
  })
}
