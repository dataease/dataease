import { computed, onScopeDispose, ref, shallowRef, watch, type Ref } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { useVisualizationConversation } from '@/views/common/ai-visualization/useVisualizationConversation'
import type {
  AuthoringCanvasType,
  CreativeContext,
  DesignProfile,
  PageDirection
} from '@/api/visualization/authoringTypes'
import type { useArtPreference } from './artPreference'
import { cleanStyle, useDesignCollection } from './designCollection'
import { analyseReference } from './referenceAnalysis'
import {
  allFeatures,
  effectiveReferenceMode,
  type ReferenceChoice,
  type ReferenceSelection
} from './referenceSelection'

interface Options {
  active: Ref<boolean>
  referenceActive: Ref<boolean>
  revision: Ref<string>
  canvas: Ref<AuthoringCanvasType>
  resource: Ref<string>
  datasets: Ref<string[]>
  selecting: Ref<boolean>
  draft: Ref<string>
  art: ReturnType<typeof useArtPreference>
}

type Task = 'recommend' | 'expand' | 'reference'
type Request = Task | 'palette'

export function usePageGuidance(opts: Options) {
  const { t } = useI18n('ai_authoring')
  const { active, revision, canvas, resource, datasets, selecting, draft, art } = opts
  // Optional work never holds a receipt on the conversation that applies a page.
  const service = useVisualizationConversation()
  const library = useDesignCollection(art.scope)
  const directions = ref<PageDirection[]>([])
  const pending = ref<Task>()
  const error = ref<Task>()
  const choice = shallowRef<ReferenceChoice>('off')
  const features = ref<ReferenceSelection['features']>([...allFeatures])
  const treatment = ref<ReferenceSelection['mode']>('layout')
  const reference = ref<DesignProfile>()
  const mode = ref<'image' | 'palette'>()
  const revisionText = ref<{ before: string; after: string; supplement: string }>()
  let skipped: string[] = []
  let controller: AbortController | undefined
  let timer: number | undefined
  const style = computed(() => reference.value ?? library.current.value?.style)

  function stop() {
    window.clearTimeout(timer)
    controller?.abort()
    controller = undefined
    service.close()
    pending.value = undefined
  }
  function start(task: Task) {
    stop()
    error.value = undefined
    pending.value = task
    controller = new AbortController()
    return controller.signal
  }
  function finish(signal: AbortSignal) {
    if (!signal.aborted) stop()
  }
  function base(): CreativeContext {
    const choice = library.current.value
    const profile = style.value
    return {
      designCase: choice?.designCase,
      style: profile ? cleanStyle(profile) : undefined
    }
  }
  function creation(direction?: PageDirection, automatic = false): CreativeContext | undefined {
    const result = base()
    if (automatic) result.automatic = true
    if (direction) {
      result.designCase ??= direction.designCase
      result.topic = direction.title
      result.emphasis = direction.focus
      result.recommendedFields = direction.recommendedFields?.map(field => ({ ...field }))
    }
    if (revisionText.value && revisionText.value.after === draft.value)
      result.supplement = revisionText.value.supplement
    return Object.values(result).some(Boolean) ? result : undefined
  }
  const ask = (purpose: Request, creative: CreativeContext, text = t('planning.' + purpose)) =>
    service.generate(
      {
        action: 'guide',
        purpose,
        canvasType: canvas.value,
        resourceId: resource.value,
        draftRevision: revision.value,
        components: [],
        creative,
        datasetIds: purpose === 'recommend' || purpose === 'expand' ? [...datasets.value] : []
      },
      text
    )

  async function recommend(more = false) {
    if (!active.value || selecting.value || !datasets.value.length) return
    const signal = start('recommend')
    if (more) skipped = [...new Set([...skipped, ...directions.value.map(d => d.title)])].slice(-12)
    try {
      const reply = await ask('recommend', { ...base(), excluded: [...skipped] })
      if (signal.aborted) return
      const options = reply.plan.guidance?.directions
      if (!options?.length) throw Error()
      directions.value = options
    } catch {
      if (!signal.aborted) error.value = 'recommend'
    } finally {
      finish(signal)
    }
  }

  async function expand() {
    const before = draft.value
    if (!active.value || selecting.value || !before.trim() || revisionText.value) return
    const signal = start('expand')
    try {
      const reply = await ask('expand', base(), before.trim())
      if (signal.aborted || before !== draft.value) return
      const suggestion = reply.plan.guidance?.expansion?.trim()
      if (!suggestion) throw Error()
      const after = before.trimEnd() + '\n' + suggestion
      if (after.length > 2000) throw Error()
      revisionText.value = { before, after, supplement: suggestion }
      draft.value = after
    } catch {
      if (!signal.aborted) error.value = 'expand'
    } finally {
      finish(signal)
    }
  }
  function undo() {
    const prior = revisionText.value
    if (prior && prior.after === draft.value) draft.value = prior.before
    revisionText.value = undefined
  }

  function removeReference() {
    if (pending.value === 'reference') stop()
    art.reference.value = undefined
    choice.value = 'off'
    mode.value = reference.value = undefined
  }

  function chooseTemplate(value: ReferenceChoice) {
    removeReference()
    library.follow()
    choice.value = value
  }

  function selection(): ReferenceSelection {
    const image = typeof choice.value === 'object' && 'picture' in choice.value
    return {
      choice: choice.value,
      mode: image ? treatment.value : 'layout',
      features: image ? [...features.value] : [...allFeatures]
    }
  }

  async function readImage(file: Blob, source: 'file' | 'material' = 'file') {
    if (!opts.referenceActive.value) return
    const signal = start('reference')
    try {
      const image = await analyseReference(
        file,
        { canvasType: canvas.value, resourceId: resource.value, draftRevision: revision.value },
        service,
        signal,
        effectiveReferenceMode(selection())
      )
      signal.throwIfAborted()
      reference.value = image.profile
      art.reference.value = image.profile.palette
      choice.value = { source, ...image }
      mode.value = image.recognized ? 'image' : 'palette'
    } catch {
      if (!signal.aborted) error.value = 'reference'
    } finally {
      finish(signal)
    }
  }

  function reset() {
    stop()
    removeReference()
    library.clearChoice()
    treatment.value = 'layout'
    features.value = [...allFeatures]
    revisionText.value = undefined
    directions.value = []
    skipped = []
    error.value = undefined
  }

  watch([resource, canvas], reset, { flush: 'sync' })
  watch(() => JSON.stringify(datasets.value), undo, { flush: 'sync' })
  watch(art.scope, reset, { flush: 'sync' })
  watch(
    art.reference,
    colors => {
      if (!colors) {
        if (typeof choice.value === 'object' && 'picture' in choice.value) choice.value = 'off'
        if (pending.value === 'reference') stop()
        mode.value = reference.value = undefined
      }
    },
    { flush: 'sync' }
  )
  watch(
    draft,
    value => {
      if (value !== revisionText.value?.after) revisionText.value = undefined
      if (!revisionText.value && pending.value === 'expand') stop()
      if (error.value === 'expand') error.value = undefined
    },
    { flush: 'sync' }
  )
  watch(
    [
      active,
      opts.referenceActive,
      revision,
      resource,
      canvas,
      selecting,
      () => JSON.stringify(datasets.value)
    ],
    () => {
      // Changing the data selection cannot cancel an independent picture analysis.
      if (opts.referenceActive.value && pending.value === 'reference') return
      stop()
      error.value = undefined
      directions.value = []
      skipped = []
      if (active.value && datasets.value.length && !selecting.value) {
        timer = window.setTimeout(() => void recommend(), 650)
      }
    },
    { immediate: true, flush: 'sync' }
  )
  onScopeDispose(stop)
  return {
    library,
    canvas,
    choice,
    selectReference: chooseTemplate,
    selection,
    features,
    treatment,
    directions,
    pending,
    error,
    reference,
    mode,
    revisionText,
    creation,
    recommend,
    expand,
    undo,
    readImage,
    removeReference,
    reset,
    stop
  }
}
