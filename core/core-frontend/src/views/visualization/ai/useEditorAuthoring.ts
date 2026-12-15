import { computed, provide, ref, shallowRef, watch } from 'vue'
import { uuid } from 'vue-uuid'
import { getAiAvailability } from '@/api/aiConversation'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { useUserStoreWithOut } from '@/store/modules/user'
import { useAppStoreWithOut } from '@/store/modules/app'
import { chartQueryRetryKey } from '@/hooks/web/useChartDataLoader'
import router from '@/router'

export function useEditorAuthoring() {
  const store = dvMainStoreWithOut()
  const user = useUserStoreWithOut()
  const app = useAppStoreWithOut()
  const ready = ref(false)
  const open = ref(false)
  const mounted = ref(false)
  const unsaved = shallowRef<{ resourceId: string; isCurrent: () => boolean }>()
  function bindUnsavedCanvas(pid: unknown, isCurrent: () => boolean) {
    const folder = String(pid ?? '0')
    unsaved.value = /^(0|[1-9][0-9]{0,18})$/.test(folder)
      ? { resourceId: `new:${folder}:${uuid.v4()}`, isCurrent }
      : undefined
  }
  const resourceId = computed(() => {
    if (store.dvInfo?.id) return String(store.dvInfo.id)
    return unsaved.value?.isCurrent() ? unsaved.value.resourceId : ''
  })
  const key = computed(() =>
    JSON.stringify([
      resourceId.value,
      user.uid,
      user.oid,
      user.proxyInfo?.proxy,
      user.proxyInfo?.proxyOid
    ])
  )
  const eligible = computed(
    () =>
      !!resourceId.value &&
      store.editMode === 'edit' &&
      !app.getIsDataEaseBi &&
      !app.getIsIframe &&
      !store.mobileInPc &&
      !store.batchOptStatus
  )
  provide(
    chartQueryRetryKey,
    computed(() => {
      if (!eligible.value || store.fullscreenFlag || String(store.dvInfo?.status) !== '0') {
        return false
      }
      const { path, query } = router.currentRoute.value
      const currentId =
        path === '/dvCanvas' ? query.dvId : path === '/dashboard' ? query.resourceId : undefined
      return currentId === resourceId.value && query.aiDraft === resourceId.value
    })
  )
  watch(
    [key, eligible],
    async (_value, _old, onCleanup) => {
      const abort = new AbortController()
      onCleanup(() => abort.abort())
      open.value = mounted.value = ready.value = false
      if (!eligible.value) return
      try {
        const res = await getAiAvailability(abort.signal)
        if (!abort.signal.aborted) ready.value = res.available
      } catch {
        if (!abort.signal.aborted) ready.value = false
      }
    },
    { immediate: true }
  )
  // Receive a one-time, verified proposal only in a freshly created native copy.
  watch(
    () => [store.dataPrepareState, store.dvInfo?.optType, resourceId.value],
    async () => {
      const { query, path } = router.currentRoute.value
      if (
        !store.dataPrepareState ||
        store.dvInfo?.optType !== 'copy' ||
        query.opt !== 'copy' ||
        typeof query.aiReuse !== 'string' ||
        !window.opener ||
        (path !== '/dashboard' && path !== '/dvCanvas')
      )
        return
      const id = resourceId.value
      const { receiveReboundCopy } = await import('./reboundCopy')
      void receiveReboundCopy(path === '/dashboard' ? 'dashboard' : 'dataV', id, query.aiReuse)
    },
    { immediate: true, flush: 'post' }
  )
  function toggle() {
    if (!ready.value) return
    mounted.value = true
    open.value = !open.value
  }
  return { ready, open, mounted, key, resourceId, bindUnsavedCanvas, toggle }
}
