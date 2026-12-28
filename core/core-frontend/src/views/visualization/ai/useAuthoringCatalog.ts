import { computed, onScopeDispose, ref, shallowRef } from 'vue'
import { ElMessage } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import {
  getVisualizationDirectory,
  getVisualizationFields,
  type DatasetEntry,
  type VisualizationScope
} from '@/api/aiVisualization'
import type { AuthoringPlan } from '@/api/visualization/authoringTypes'
import { forEachCanvasComponent } from '@/utils/canvasComponentTree'
import type { NativeCanvasSnapshot } from './nativeCanvas'

// The picker is scoped to this editor instance. Do not cache field permissions across turns.
export function useAuthoringCatalog(context: VisualizationScope) {
  const { t } = useI18n('ai_authoring')
  const catalog = shallowRef<DatasetEntry[]>([])
  const catalogReady = ref(false)
  const loadError = ref(false)
  const pending = ref(new Set<string>())
  const unavailable = ref(new Set<string>())
  const datasetIds = ref<string[]>([])
  const choices = computed(() => catalog.value.filter(item => !unavailable.value.has(item.id)))
  const selecting = computed(() => datasetIds.value.some(id => pending.value.has(id)))
  let cursor = '0'
  let ticket = 0
  let active = true
  onScopeDispose(() => {
    active = false
    ticket++
  })

  async function loadCatalog(resume = false) {
    const request = ++ticket
    catalogReady.value = false
    loadError.value = false
    if (!resume) {
      cursor = '0'
      catalog.value = []
      unavailable.value.clear()
    }
    const entries = new Map(catalog.value.map(item => [item.id, item]))
    try {
      for (;;) {
        const page = await getVisualizationDirectory(context, cursor)
        if (request !== ticket) return
        for (const entry of page.items) entries.set(entry.id, entry)
        catalog.value = [...entries.values()]
        if (!page.nextAfterId) break
        if (page.nextAfterId === cursor) throw Error(t('editor.retry_access'))
        cursor = page.nextAfterId
      }
      catalogReady.value = true
    } catch (error) {
      if (request === ticket) loadError.value = true
      throw error
    }
  }
  function refreshCatalog() {
    void loadCatalog(loadError.value).catch(() => undefined)
  }
  async function loadDataset(id: string) {
    const [dataset] = await getVisualizationFields(context, [id])
    return dataset?.id === id && dataset.fields.length ? dataset : undefined
  }

  // Validate only newly checked leaves. A late failure must not reset the rest of the selection.
  function selectDatasets(ids: string[]) {
    const previous = new Set(datasetIds.value)
    datasetIds.value = ids
    for (const id of ids) {
      if (previous.has(id) || pending.value.has(id)) continue
      pending.value.add(id)
      const name = catalog.value.find(item => item.id === id)?.name
      void loadDataset(id)
        .then(dataset => {
          if (dataset || !active || !datasetIds.value.includes(id)) return
          unavailable.value.add(id)
          datasetIds.value = datasetIds.value.filter(value => value !== id)
          ElMessage.warning(t('chat.datasetSkipped', { name }))
        })
        .catch(() => {
          if (!active || !datasetIds.value.includes(id)) return
          datasetIds.value = datasetIds.value.filter(value => value !== id)
          ElMessage.warning(t('editor.retry_access'))
        })
        .finally(() => pending.value.delete(id))
    }
  }

  refreshCatalog()
  return {
    catalog,
    catalogReady,
    loadError,
    choices,
    unavailable,
    datasetIds,
    selecting,
    refreshCatalog,
    selectDatasets,
    loadDataset
  }
}

// Fetch approved fields only for datasets referenced by the delivered proposal. A new
// canvas is an editor resource, not the destination folder used by the create action.
export function proposalDatasets(
  context: VisualizationScope,
  plan: AuthoringPlan,
  target?: string
) {
  const ids = new Set([...plan.charts, ...plan.queries].map(item => item.datasetId))
  if (target) ids.add(target)
  for (const change of plan.changes || []) {
    if (change.op === 'addComponent' || change.op === 'reviseChart') {
      const id = change.values['/bindings']?.datasetId
      if (id) ids.add(id)
    }
  }
  return getVisualizationFields({ ...context, action: 'add' }, ids)
}

export function inspectionDatasets(context: VisualizationScope, canvas: NativeCanvasSnapshot) {
  const ids = new Set<string>()
  function include(value: unknown) {
    if (/^[1-9]\d{0,18}$/.test(String(value))) ids.add(String(value))
  }
  forEachCanvasComponent(canvas.componentData, item => {
    if (item.component === 'UserView') include(canvas.canvasViewInfo[String(item.id)]?.tableId)
    if (item.component === 'VQuery' && Array.isArray(item.propValue)) {
      for (const condition of item.propValue) include(condition?.dataset?.id)
    }
  })
  return getVisualizationFields(context, ids)
}
