import type { AiConversationEvents } from '@/api/aiConversation'
import { rejectedAdmission } from '@/api/aiService'
import { isRequestError } from '@/config/axios/error'
import {
  editorSessionFailure,
  temporaryReadConflict,
  uncertainResponse
} from '@/api/aiConversationDelivery'

export type VisualizationRecovery = 'reconnect' | 'retry' | 'serviceRetry'

const delays = [400, 1100, 2200]

export function waitForRecovery(delay: number, signal: AbortSignal) {
  return new Promise<void>((resolve, reject) => {
    const abort = () => {
      window.clearTimeout(timer)
      reject(new DOMException('Aborted', 'AbortError'))
    }
    const timer = window.setTimeout(() => {
      signal.removeEventListener('abort', abort)
      resolve()
    }, delay)
    if (signal.aborted) abort()
    else signal.addEventListener('abort', abort, { once: true })
  })
}

// A previous reviewer may still be releasing its session. Only an explicit
// rejection of the opening request proves no execution was admitted.
function capacityRejected(error: unknown) {
  return (
    isRequestError(error) &&
    error.response?.status === 409 &&
    'messageKey' in error &&
    error.messageKey === 'i18n_ai_session_capacity' &&
    !!rejectedAdmission(error)
  )
}

// Only for reads or opening the exact same editor snapshot with its original openKey.
// Never replay an execution POST, apply to the canvas or create a material from here.
export async function recoverVisualizationRequest<T>(
  operation: () => Promise<T>,
  signal: AbortSignal,
  reconnect: () => void,
  operationType: 'read' | 'referenceOpen' = 'read'
): Promise<T> {
  for (let attempt = 0; ; attempt++) {
    signal.throwIfAborted()
    try {
      const result = await operation()
      signal.throwIfAborted()
      return result
    } catch (error) {
      if (
        signal.aborted ||
        attempt >= delays.length ||
        editorSessionFailure(error) ||
        !(
          uncertainResponse(error) ||
          temporaryReadConflict(error) ||
          (operationType === 'referenceOpen' && capacityRejected(error))
        )
      )
        throw error
      reconnect()
      await waitForRecovery(delays[attempt], signal)
    }
  }
}

export function failureCode(page?: AiConversationEvents) {
  return (
    page?.events
      .slice()
      .reverse()
      .find(event => !!event.error)?.error ?? page?.recovery?.reason
  )
}

// The runtime owns provider backoff. An incomplete reply can be restarted once and
// an invalid proposal corrected twice, always within the shared turn budget.
export function recoverableProposal(page: AiConversationEvents, retries: number) {
  if (page.status !== 'FAILED' || !page.retryEligible || !page.attemptId) return
  switch (failureCode(page)) {
    case 'response_invalid':
      return retries < 2 ? 'retry' : undefined
    case 'response_empty':
    case 'response_incomplete':
      return retries === 0 ? 'serviceRetry' : undefined
  }
}
