import { computed, ref, shallowRef } from 'vue'
import { getDsDetailsWithPerm } from '@/api/dataset'
import { getFieldByDQ, type Field } from '@/api/chart'
import { presentError } from '@/config/axios/errorPresenter'
import { loadSpreadsheetSqlParameters } from '../../plugins/DataEaseFilterPlugin/utils/sql-parameters'
import type {
  DatasetIdentity,
  DatasetMapping,
  DatasetReplacementScope,
  ReplacementDraft,
  ReplacementField,
  ReplacementResult
} from '../../plugins/DataEaseDatasetReplacementPlugin/types'
import { SpreadsheetDatasetReplacementService } from '../../plugins/DataEaseDatasetReplacementPlugin/services/spreadsheet-dataset-replacement.service'

const normalizeField = (field: Field): ReplacementField => ({
  ...field,
  id: String(field.id),
  name: field.name,
  dataeaseName: (field as any).dataeaseName,
  groupType: field.groupType === 'q' ? 'q' : 'd',
  deType: field.deType,
  extField: field.extField,
  type: (field as any).type
})

const loadDataset = async (datasetId: string, fieldOwnerIds: string[] = []): Promise<{
  dataset: DatasetIdentity
  fields: ReplacementField[]
}> => {
  const response = await getDsDetailsWithPerm([datasetId])
  const detail = response?.[0] as any
  if (!detail) {
    throw new Error(`Dataset ${datasetId} is unavailable`)
  }
  // 无副本时也用图表字段接口补全聚合计算字段；有副本时按归属补全元数据。
  const queryOwnerIds = fieldOwnerIds.length ? fieldOwnerIds : ['0']
  const fieldLists = await Promise.all(queryOwnerIds.map(async ownerId => {
    const result = await getFieldByDQ(datasetId, ownerId, {})
    return result as unknown as {
      dimensionList: Field[]
      quotaList: Field[]
    }
  }))
  const allFields = fieldLists.flatMap(items => [
    ...(items.dimensionList || []),
    ...(items.quotaList || [])
  ])
  return {
    dataset: {
      id: datasetId,
      name: detail.name || detail.tableName || datasetId
    },
    fields: Array.from(new Map(allFields.map(field => [String(field.id), field])).values())
      .map(normalizeField)
  }
}

export const useDatasetReplacementDraft = () => {
  const loading = ref(false)
  const pendingParameters = ref(0)
  const submitting = ref(false)
  const error = ref('')
  const draft = ref<ReplacementDraft>()
  const service = shallowRef<SpreadsheetDatasetReplacementService>()
  const unitId = ref('')

  const complete = computed(() =>
    Boolean(!pendingParameters.value && draft.value && service.value?.isComplete(draft.value))
  )

  const initialize = async (
    univerInstance: any,
    univerApi: any,
    scope: DatasetReplacementScope,
    componentId?: string
  ): Promise<void> => {
    loading.value = true
    error.value = ''
    draft.value = undefined
    try {
      const injector = univerInstance?.univer?.__getInjector?.()
      const workbook = univerApi?.getActiveWorkbook?.()
      unitId.value = String(workbook?.getId?.() || workbook?.getUnitId?.() || '')
      if (!injector || !unitId.value) {
        throw new Error('Spreadsheet replacement service is not ready')
      }

      service.value = injector.get(SpreadsheetDatasetReplacementService)
      const usages = service.value.collectUsage(unitId.value, componentId)
      const hydratedUsages = await Promise.all(usages.map(async usage => {
        const detail = await loadDataset(usage.dataset.id, usage.fieldOwnerIds)
        return service.value!.hydrateUsage(usage, detail.dataset, detail.fields)
      }))
      draft.value = service.value.createDraft(scope, hydratedUsages, componentId)
    } catch (e) {
      error.value = e instanceof Error ? e.message : String(e)
    } finally {
      loading.value = false
    }
  }

  const selectTargetDataset = async (
    mapping: DatasetMapping,
    dataset: DatasetIdentity,
    fields: ReplacementField[]
  ): Promise<void> => {
    if (!mapping.source.fields.some(field => field.groupType === 'p')) {
      service.value?.setTargetDataset(mapping, dataset, fields)
      return
    }
    // 等待目标参数时撤销旧映射，快速切换或清空后忽略过期响应。
    service.value?.clearTargetDataset(mapping)
    const pendingFields = mapping.fields
    pendingParameters.value++
    try {
      const parameters = await loadSpreadsheetSqlParameters([dataset.id])
      if (mapping.fields !== pendingFields) return
      const candidates = (parameters.get(dataset.id) || []).map<ReplacementField>(parameter => ({
        id: String(parameter.fieldId),
        name: parameter.fieldName,
        groupType: 'p',
        deType: parameter.deType,
        parameterType: parameter.parameterType
      }))
      service.value?.setTargetDataset(mapping, dataset, [...fields, ...candidates])
    } catch (e) {
      if (mapping.fields === pendingFields) presentError(e)
    } finally {
      pendingParameters.value--
    }
  }

  const selectTargetField = (
    mapping: DatasetMapping,
    fieldKey: string,
    target: ReplacementField
  ): void => {
    service.value?.setTargetField(mapping, fieldKey, target)
  }

  const clearTargetDataset = (mapping: DatasetMapping): void => {
    service.value?.clearTargetDataset(mapping)
  }

  const submit = async (): Promise<ReplacementResult> => {
    if (!service.value || !draft.value || !unitId.value) {
      throw new Error('Spreadsheet replacement service is not ready')
    }
    submitting.value = true
    try {
      return await service.value.replace(unitId.value, draft.value)
    } finally {
      submitting.value = false
    }
  }

  return {
    loading: computed(() => loading.value || pendingParameters.value > 0),
    submitting,
    error,
    draft,
    complete,
    initialize,
    selectTargetDataset,
    selectTargetField,
    clearTargetDataset,
    submit
  }
}
