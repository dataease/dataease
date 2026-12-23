import { inject, onBeforeUnmount, provide, ref, watch, type InjectionKey } from 'vue'
import { ElMessage } from 'element-plus-secondary'
import { useCache } from '@/hooks/web/useCache'
import { useI18n } from '@/hooks/web/useI18n'
import { useUserStoreWithOut } from '@/store/modules/user'
import {
  getMetadataAiTask,
  metadataReadInterrupted,
  submitMetadataAiTask,
  type MetadataAiKind,
  type MetadataAiTask
} from '@/api/datasourceMetadataAi'
import { useMetadataAiResult } from './metadataAiResult'

interface Source {
  datasourceId: string
  datasourceName: string
  kind: MetadataAiKind
}

interface Drawer {
  pending: (checking: boolean) => void
  display: (data: MetadataAiTask | null, refresh: boolean) => void
  failed: (error: unknown, submitting: boolean) => void
}

interface Run {
  drawer?: Drawer
  task?: MetadataAiTask
  checking: boolean
  timer?: ReturnType<typeof setTimeout>
}

export const isMetadataRunning = (data?: MetadataAiTask | null) =>
  data?.status === 'QUEUED' || data?.status === 'RUNNING'

const keyOf = (source: Source) => source.datasourceId + ':' + source.kind

function createMetadataAiTasks() {
  const { wsCache } = useCache()
  const user = useUserStoreWithOut()
  const { t: tr } = useI18n('datasourceMetadata')
  const result = useMetadataAiResult()
  // A datasource can have one active task per kind. Only the mounted drawer receives updates.
  const runs = new Map<string, Run>()

  // A change in another tab can precede the store update.
  const identity = () => {
    const proxy = wsCache.get('user.proxyInfo')
    return JSON.stringify([
      user.uid,
      user.oid,
      user.proxyInfo?.proxy,
      user.proxyInfo?.proxyOid,
      wsCache.get('user.uid'),
      wsCache.get('user.oid'),
      proxy?.proxy,
      proxy?.proxyOid
    ])
  }
  const owner = ref(identity())
  const sameIdentity = () => owner.value === identity()
  const clear = () => {
    for (const run of runs.values()) clearTimeout(run.timer)
    runs.clear()
  }
  const checkIdentity = () => {
    const next = identity()
    if (owner.value === next) return
    clear()
    owner.value = next
  }
  // setUser updates Pinia and its cache in sequence. Read both after the action's synchronous writes.
  watch(identity, checkIdentity)
  window.addEventListener('storage', checkIdentity)
  onBeforeUnmount(() => {
    clear()
    window.removeEventListener('storage', checkIdentity)
  })

  const resume = (source: Source, drawer: Drawer) => {
    const run = runs.get(keyOf(source))
    if (!run || !sameIdentity()) return false
    run.drawer = drawer
    if (run.task) drawer.display(run.task, false)
    else drawer.pending(run.checking)
    return true
  }

  const detach = (drawer: Drawer) => {
    for (const [key, run] of runs) {
      if (run.drawer !== drawer) continue
      run.drawer = undefined
      // Another manager's task only controls the availability of the visible action.
      if (run.task && !run.task.owned) {
        clearTimeout(run.timer)
        runs.delete(key)
      }
    }
  }

  const track = async (
    source: Source,
    drawer: Drawer,
    start: MetadataAiTask | { tables: string[]; submissionKey: string }
  ) => {
    if (!sameIdentity() || resume(source, drawer)) return
    const { datasourceId, datasourceName, kind } = source
    const key = keyOf(source)
    const run: Run = { drawer, checking: false }
    runs.set(key, run)
    const current = () => runs.get(key) === run && sameIdentity()

    const failed = (error: unknown) => {
      if (!current()) return
      runs.delete(key)
      run.drawer?.failed(error, !run.task)
    }

    const update = (data: MetadataAiTask | null) => {
      if (!current()) return
      const previous = run.task
      // A task-specific read must never adopt a different task or its result.
      if (previous?.owned && data && (previous.id !== data.id || !data.owned)) {
        runs.delete(key)
        run.drawer?.display(null, false)
        return
      }
      if (data && isMetadataRunning(data)) {
        run.task = data
        run.drawer?.display(data, false)
        run.timer = setTimeout(async () => {
          if (!current()) return
          try {
            const response = await getMetadataAiTask(
              datasourceId,
              kind,
              data.owned ? data.id : undefined
            )
            update(response.data)
          } catch (error) {
            if (metadataReadInterrupted(error)) update(data)
            else failed(error)
          }
        }, 1800)
        return
      }

      runs.delete(key)
      const shared = previous?.owned === false
      run.drawer?.display(data, shared || !!data?.owned)
      if (shared || !data?.owned) return
      ElMessage({
        message: [
          datasourceName,
          tr(kind === 'RELATION' ? 'discover' : 'complete'),
          tr('aiStatus' + data.status),
          result.message(kind, data)
        ]
          .filter(Boolean)
          .join(' · '),
        type:
          data.status === 'FAILED'
            ? 'error'
            : ['PARTIAL', 'CANCELLED'].includes(data.status)
            ? 'warning'
            : 'success',
        showClose: true,
        duration: 6000
      })
    }

    if ('id' in start) return update(start)
    drawer.pending(false)
    try {
      const task = await submitMetadataAiTask(
        datasourceId,
        kind,
        start.tables,
        start.submissionKey,
        current,
        () => {
          if (!current()) return
          run.checking = true
          run.drawer?.pending(true)
        }
      )
      if (task) update(task)
    } catch (error) {
      failed(error)
    }
  }
  return { owner, sameIdentity, resume, detach, track }
}

const tasksKey: InjectionKey<ReturnType<typeof createMetadataAiTasks>> = Symbol('metadataAiTasks')

export function provideMetadataAiTasks() {
  provide(tasksKey, createMetadataAiTasks())
}

export function useMetadataAiTasks() {
  return inject(tasksKey)!
}
