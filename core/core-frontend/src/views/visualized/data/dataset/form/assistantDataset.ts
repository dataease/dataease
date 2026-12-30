import { inject, provide, type InjectionKey } from 'vue'
import { uuid } from 'vue-uuid'

const datasetKey: InjectionKey<{
  forConversation: () => { datasetId: string } | { datasetDraftId: string }
  readonly draftId?: string
}> = Symbol('assistantDataset')

export function provideAssistantDataset(readId: () => string) {
  // The form outlives both assistant drawers and their individual conversations.
  let draftId: string | undefined
  provide(datasetKey, {
    forConversation() {
      const datasetId = readId()
      if (datasetId) return { datasetId }
      draftId ??= uuid.v4()
      return { datasetDraftId: draftId }
    },
    get draftId() {
      return readId() ? undefined : draftId
    }
  })
}

export const useAssistantDataset = () => inject(datasetKey, undefined)
