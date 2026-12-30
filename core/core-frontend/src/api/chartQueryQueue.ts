import { CanceledError } from 'axios'
import type { QueryRequest } from '@/config/axios/queryScope'

interface Lane {
  active: number
  waiting: Set<() => void>
}
const lanes = new Map<number, Lane>()
const limitPerCanvas = 4

/** Separate canvases can load independently. A superseded filter never starts a queued query. */
export function queueChartQuery<T>(request: QueryRequest | undefined, load: () => Promise<T>) {
  if (!request) return load()
  const aborted = () => new CanceledError('Obsolete chart query')
  if (!request.isCurrent()) return Promise.reject<T>(aborted())
  const lane = lanes.get(request.scopeId) || { active: 0, waiting: new Set<() => void>() }
  lanes.set(request.scopeId, lane)
  return new Promise<T>((resolve, reject) => {
    const cancel = () => {
      lane.waiting.delete(start)
      reject(aborted())
    }
    const start = () => {
      request.signal.removeEventListener('abort', cancel)
      lane.waiting.delete(start)
      lane.active++
      Promise.resolve()
        .then(() => {
          if (!request.isCurrent()) throw aborted()
          return load()
        })
        .then(resolve, reject)
        .finally(() => {
          lane.active--
          const next = lane.waiting.values().next().value
          if (next) next()
          else if (!lane.active) lanes.delete(request.scopeId)
        })
    }
    if (lane.active < limitPerCanvas) start()
    else {
      lane.waiting.add(start)
      request.signal.addEventListener('abort', cancel, { once: true })
    }
  })
}
