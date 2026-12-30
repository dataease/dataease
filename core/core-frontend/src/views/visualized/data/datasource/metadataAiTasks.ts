import { inject, onBeforeUnmount, provide, ref, watch, type InjectionKey } from 'vue'
import { ElMessage } from 'element-plus-secondary'
import { useEmitt } from '@/hooks/web/useEmitt'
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
  datasourceId: string
  resumeLookup?: () => void
  drawer?: Drawer
  task?: MetadataAiTask
  checking: boolean
  timer?: ReturnType<typeof setTimeout>
  refresh?: () => void
}

export const isMetadataRunning = (data?: MetadataAiTask | null) =>
  data?.status === 'QUEUED' || data?.status === 'RUNNING'

const keyOf = (source: Source) => source.datasourceId + ':' + source.kind

function createMetadataAiTasks(selectedId: () => string) {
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
  useEmitt({
    name: 'metadata-ai-connection',
    callback: () => {
      if (sameIdentity()) {
        for (const run of runs.values()) run.refresh?.()
      }
    }
  })
  useEmitt({
    name: 'metadata-ai-call',
    callback: (body: string) => {
      if (!sameIdentity()) return
      let update: MetadataAiTask & { finished?: boolean; started?: boolean }
      try {
        update = JSON.parse(body)
      } catch {
        return
      }
      for (const run of runs.values()) {
        const current = run.task
        if (!current?.owned || current.id !== update.id || !isMetadataRunning(current)) continue
        if (update.started && current.status === 'QUEUED') {
          run.task = { ...current, status: 'RUNNING' }
          run.drawer?.display(run.task, false)
          return
        }
        if (update.finished) {
          run.refresh?.()
          return
        }
        if (!(update.revision && update.revision > (current.revision ?? 0))) return
        run.task = {
          ...current,
          status: 'RUNNING',
          revision: update.revision,
          tables: update.tables,
          summary: update.summary,
          preview: update.preview
        }
        run.drawer?.display(run.task, false)
        return
      }
    }
  })
  const clear = () => {
    for (const run of runs.values()) {
      clearTimeout(run.timer)
      run.resumeLookup?.()
    }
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
  watch(
    selectedId,
    id => {
      for (const run of runs.values()) {
        clearTimeout(run.timer)
        if (run.datasourceId !== id) continue
        run.resumeLookup?.()
        run.refresh?.()
      }
    },
    { flush: 'sync' }
  )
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
    const run: Run = { datasourceId, drawer, checking: false }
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
        if (
          previous?.id === data.id &&
          data.owned &&
          (previous.revision ?? 0) > (data.revision ?? 0)
        ) {
          data.revision = previous.revision
          data.tables = previous.tables
          data.summary = previous.summary
          data.preview = previous.preview
        }
        if (previous?.status === 'RUNNING' && data.status === 'QUEUED') data.status = 'RUNNING'
        run.task = data
        run.drawer?.display(data, false)
        // A connected socket can still miss task events, including the terminal notification.
        clearTimeout(run.timer)
        if (selectedId() === datasourceId) run.timer = setTimeout(refresh, 1800)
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

    // A completion can arrive before submit returns, or during an outstanding status read.
    let reading = false
    let refreshPending = false
    const refresh = async () => {
      if (!current() || !run.task || selectedId() !== datasourceId) return
      clearTimeout(run.timer)
      if (reading) {
        refreshPending = true
        return
      }
      reading = true
      const data = run.task
      try {
        const response = await getMetadataAiTask(
          datasourceId,
          kind,
          data.owned ? data.id : undefined
        )
        update(response.data)
      } catch (error) {
        if (metadataReadInterrupted(error) && current()) {
          if (selectedId() === datasourceId) run.timer = setTimeout(refresh, 1800)
        } else failed(error)
      } finally {
        reading = false
        if (refreshPending) {
          refreshPending = false
          void refresh()
        }
      }
    }
    run.refresh = refresh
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
        },
        async () => {
          while (current() && selectedId() !== datasourceId) {
            await new Promise<void>(resolve => {
              run.resumeLookup = resolve
            })
            run.resumeLookup = undefined
          }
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

export function provideMetadataAiTasks(selectedId: () => string) {
  provide(tasksKey, createMetadataAiTasks(selectedId))
}

export function useMetadataAiTasks() {
  return inject(tasksKey)!
}
