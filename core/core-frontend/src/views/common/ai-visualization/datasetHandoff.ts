import type { AuthoringDataset } from '@/api/visualization/authoringTypes'
import { onBeforeUnmount, onMounted, provide, ref, type InjectionKey, type Ref } from 'vue'

export const authoringSqlQuestion: InjectionKey<Ref<string>> = Symbol('authoringSqlQuestion')
export const authoringCalcQuestion: InjectionKey<Ref<string>> = Symbol('authoringCalcQuestion')

// A page opened directly or by a different origin never receives or executes a preparation task.
export function useAuthoringDatasetHandoff(key: unknown, datasetId: unknown) {
  const enabled =
    window.parent !== window &&
    typeof key === 'string' &&
    /^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(key)
  const calculation =
    enabled && typeof datasetId === 'string' && /^[1-9][0-9]{0,18}$/.test(datasetId)
  const purpose = ref('')
  const saved = ref(false)
  let accepted = false
  if (enabled) provide(calculation ? authoringCalcQuestion : authoringSqlQuestion, purpose)
  const post = (event: string, id?: string) =>
    window.parent.postMessage({ key, event, id }, window.location.origin)
  function receive({ source, origin, data }: MessageEvent) {
    if (
      accepted ||
      source !== window.parent ||
      origin !== window.location.origin ||
      data?.key !== key ||
      data?.event !== 'purpose' ||
      typeof data.text !== 'string' ||
      data.kind !== (calculation ? 'calculation' : 'sql') ||
      (calculation && data.datasetId !== datasetId)
    )
      return
    accepted = true
    purpose.value = data.text.slice(0, 1000)
  }
  onMounted(() => {
    if (!enabled) return
    window.addEventListener('message', receive)
    post('ready')
  })
  onBeforeUnmount(() => window.removeEventListener('message', receive))
  function finish(id: string | number) {
    if (!accepted || !id || saved.value || (calculation && String(id) !== datasetId)) return
    saved.value = true
    post('saved', String(id))
  }
  function returnToWizard() {
    if (saved.value) post('close')
  }
  return { enabled, calculation, purpose, saved, finish, returnToWizard }
}

// Never trust fields, formulas or SQL from the child window. Only use the saved ID after
// re-reading the authorized dataset and seeing a new field in that catalog.
export function preparedDatasetAvailable(
  before: AuthoringDataset[],
  after: AuthoringDataset[],
  id: string
) {
  const existing = new Set(before.find(dataset => dataset.id === id)?.fields.map(field => field.id))
  return (
    after
      .find(dataset => dataset.id === id)
      ?.fields.some(field => field.id !== '-1' && !existing.has(field.id)) ?? false
  )
}
