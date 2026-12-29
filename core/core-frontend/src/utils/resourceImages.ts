import { computed, effectScope, reactive, ref, watch } from 'vue'
import { getActivePinia } from 'pinia'
import { useCache } from '@/hooks/web/useCache'
import { useEmbedded } from '@/store/modules/embedded'
import { useLinkStoreWithOut } from '@/store/modules/link'
import { useUserStoreWithOut } from '@/store/modules/user'
import { clearResourceImages, resourceImage } from './resourceImageCache'

const importPreviews = new Map<string, string>()
let previewOwner: string | undefined
const isPageActive = ref(true)
export const registerMaterialPreviews = (bundle?: {
  files: { reference: string; format: string; content: string }[]
}) => {
  initialize()
  importPreviews.clear()
  previewOwner = bundle?.files.length ? identityScope(true) : undefined
  bundle?.files.forEach(file => {
    const mime =
      file.format === 'svg'
        ? 'image/svg+xml'
        : file.format === 'jpg'
        ? 'image/jpeg'
        : 'image/' + file.format
    importPreviews.set(file.reference, 'data:' + mime + ';base64,' + file.content)
  })
}
export const clearMaterialPreviews = () => {
  importPreviews.clear()
  previewOwner = undefined
}
let initialized = false
const { wsCache } = useCache()
const identityScope = (localBundle = false) => {
  const user = useUserStoreWithOut()
  const embedded = useEmbedded()
  // A local template belongs to a login session. Its embedded files cannot be
  // fetched again when credentials are renewed. Remote resources (and legacy
  // sessions without an epoch) must still be invalidated on every token change.
  const epoch = wsCache.get('user.sessionEpoch')
  const sessionBound = localBundle && Boolean(epoch)
  return JSON.stringify([
    epoch,
    sessionBound ? Boolean(user.getToken) : user.getToken,
    sessionBound ? Boolean(wsCache.get('user.token')) : wsCache.get('user.token'),
    wsCache.get('user.uid'),
    wsCache.get('user.oid'),
    user.getUid,
    user.getOid,
    user.getProxyInfo,
    wsCache.get('user.proxyInfo'),
    useLinkStoreWithOut().getLinkToken,
    embedded.token,
    embedded.baseUrl,
    wsCache.get('app.desktop')
  ])
}
const imageScope = () => {
  const canvas = getActivePinia()?.state.value.dataVisualization
  return JSON.stringify([
    identityScope(),
    window.location.hash,
    canvas?.dvInfo?.id,
    canvas?.dvInfo?.materialSourceTemplateId,
    canvas?.editMode
  ])
}

const initialize = () => {
  if (initialized) return
  initialized = true
  let previousIdentity = identityScope()
  const reconcileIdentity = () => {
    const current = identityScope()
    if (current === previousIdentity) return
    previousIdentity = current
    clearResourceImages()
    if (previewOwner && previewOwner !== identityScope(true)) clearMaterialPreviews()
  }
  // Shared by multiple pages/components; must not stop when the first image component unmounts.
  effectScope(true).run(() => watch(identityScope, reconcileIdentity, { flush: 'sync' }))
  window.addEventListener('pagehide', clearMaterialPreviews)
  window.addEventListener('hashchange', clearMaterialPreviews)
  window.addEventListener('popstate', clearMaterialPreviews)
  window.addEventListener('pagehide', () => {
    // Clearing the reactive cache can render image consumers again before the page unloads.
    isPageActive.value = false
    clearResourceImages()
  })
  window.addEventListener('pageshow', () => {
    isPageActive.value = true
  })
  window.addEventListener('hashchange', clearResourceImages)
  window.addEventListener('popstate', clearResourceImages)
  window.addEventListener('storage', event => {
    if (event.storageArea === localStorage) reconcileIdentity()
  })
}

export const authenticatedImageUrl = (url: string): string => {
  if (importPreviews.has(url)) {
    if (previewOwner === identityScope(true)) return importPreviews.get(url)!
    clearMaterialPreviews()
  }
  if (url?.startsWith('material://')) {
    const id = url.slice('material://'.length)
    if (!/^[1-9][0-9]{0,18}$/.test(id)) return ''
    initialize()
    return resourceImage(imageScope(), url, async signal => {
      const { fetchMaterial, materialContext } = await import('@/api/material')
      return fetchMaterial(id, materialContext(), signal)
    })
  }
  if (!url?.startsWith('/static-resource/')) return url
  initialize()
  if (!isPageActive.value) return ''
  const file = url.slice('/static-resource/'.length)
  if (!file || /[/\\?#%]/.test(file) || file.includes('..')) return ''
  const path = '/static-resource/' + encodeURIComponent(file)
  return resourceImage(imageScope(), path, async signal => {
    // Avoid the existing axios -> stores -> router -> image utilities initialization cycle.
    const { fetchResourceImage } = await import('@/api/staticResource')
    return fetchResourceImage(path, signal)
  })
}

// Keep the persisted path available for removal; never save the display URL into component data.
export const imageUploadItem = (sourceUrl: string, name?: string) =>
  reactive({ sourceUrl, name, url: computed(() => authenticatedImageUrl(sourceUrl)) })
