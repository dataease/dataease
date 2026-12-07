import { onBeforeUnmount, onMounted, provide, ref, type InjectionKey, type Ref } from 'vue'

import { uuid } from 'vue-uuid'
import router from '@/router'

export const authoringSqlQuestion: InjectionKey<Ref<string>> = Symbol('authoringSqlQuestion')
export const datasetHandoffChannel = (key: string) => 'de-ai-authoring-' + key

// Only the originating same-origin tab knows this one-time channel. The URL contains no prompt or dataset contents.
export function useAuthoringDatasetHandoff(key: unknown) {
  const enabled =
    typeof key === 'string' &&
    /^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(key) &&
    typeof BroadcastChannel !== 'undefined'
  const purpose = ref('')
  const saved = ref(false)
  let channel: BroadcastChannel | undefined
  if (enabled) provide(authoringSqlQuestion, purpose)
  onMounted(() => {
    if (!enabled) return
    channel = new BroadcastChannel(datasetHandoffChannel(key as string))
    channel.onmessage = ({ data }) => {
      if (data?.event === 'purpose' && typeof data.text === 'string')
        purpose.value = data.text.slice(0, 1000)
    }
    channel.postMessage({ event: 'ready' })
  })
  onBeforeUnmount(() => channel?.close())
  function finish(id: string | number) {
    if (!channel || !id) return
    saved.value = true
    channel.postMessage({ event: 'saved', id: String(id) })
  }
  function returnToWizard() {
    if (enabled && saved.value) window.close()
  }
  return { enabled, saved, finish, returnToWizard }
}

export function useDatasetPreparation(purpose: () => string, onSaved: (id: string) => void) {
  const key = uuid.v4()
  let channel: BroadcastChannel | undefined
  let tab: Window | null
  onBeforeUnmount(() => channel?.close())
  return () => {
    if (tab && !tab.closed) {
      tab.focus()
      return
    }
    if (!channel && typeof BroadcastChannel !== 'undefined') {
      channel = new BroadcastChannel(datasetHandoffChannel(key))
      channel.onmessage = ({ data }) => {
        if (data?.event === 'ready') channel?.postMessage({ event: 'purpose', text: purpose() })
        if (data?.event === 'saved' && /^\d+$/.test(String(data.id))) onSaved(String(data.id))
      }
    }
    tab = window.open(
      router.resolve({ path: '/dataset-form', query: { aiAuthoring: key } }).href,
      '_blank'
    )
    if (tab) tab.opener = null
  }
}
