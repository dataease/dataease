import type { IWorkbookData } from '@univerjs/core'
import { useI18n } from '@/hooks/web/useI18n'
import type { BusiTreeNode } from '@/models/tree/TreeNode'
import { findById, tree, SpreadsheetPublishStatus } from '@/views/menu/spreadsheet/api'
import { findOuterParams } from '@/views/menu/spreadsheet/api/outer-params'
import { getSqlParameterErrors } from '@/views/menu/spreadsheet/plugins/DataEaseFilterPlugin/utils/sql-parameters'
import { loadSpreadsheetBindingContext } from '@/views/menu/spreadsheet/utils/binding-context'
import type {
  SpreadsheetFilterConfig,
  TablePluginConfig
} from '@/views/menu/spreadsheet/types/plugin'
import {
  extractPluginInstancesFromWorkbook,
  FILTER_PLUGIN_RESOURCE_NAME
} from '@/views/menu/spreadsheet/utils/plugin-resource'

export interface SpreadsheetJumpTreeNode extends BusiTreeNode {
  status?: SpreadsheetPublishStatus
  disabled: boolean
  children?: SpreadsheetJumpTreeNode[]
}

export interface SpreadsheetJumpTarget {
  id: string
  title: string
  type: 'table-info' | 'table-pivot' | 'filter' | 'outerParams'
  disabled: boolean
  fields: Array<{ id: string; name: string; deType?: number }>
}

export const loadSpreadsheetJumpTree = async (): Promise<SpreadsheetJumpTreeNode[]> => {
  const nodes = await tree({ busiFlag: 'spreadsheet' })
  const filterPublished = (items: BusiTreeNode[]): SpreadsheetJumpTreeNode[] => {
    const result: SpreadsheetJumpTreeNode[] = []
    for (const item of items) {
      const node = item as SpreadsheetJumpTreeNode
      const status = node.status ?? node.extraFlag1 ?? SpreadsheetPublishStatus.Unpublished
      // 发布后有未发布修改的资源仍可跳转到正式版本。
      if (node.leaf && status === SpreadsheetPublishStatus.Unpublished) continue
      const children = node.children ? filterPublished(node.children) : undefined
      if (!node.leaf && !children?.length) continue
      result.push({
        ...node,
        disabled: !node.weight,
        children
      })
    }
    return result
  }
  return filterPublished(nodes as BusiTreeNode[])
}

export const loadSpreadsheetJumpTargets = async (
  id: string | number
): Promise<SpreadsheetJumpTarget[]> => {
  const { t } = useI18n()
  const spreadsheet = await findById(id)
  if (!spreadsheet || !spreadsheet.sheetData) {
    throw new Error(t('spreadsheet.load_error'))
  }
  if (
    (spreadsheet.status ?? SpreadsheetPublishStatus.Unpublished) ===
    SpreadsheetPublishStatus.Unpublished
  ) {
    throw new Error(t('spreadsheet.unpublished'))
  }
  const workbook = JSON.parse(spreadsheet.sheetData) as IWorkbookData
  const [context, outerParams] = await Promise.all([
    loadSpreadsheetBindingContext(workbook, true),
    findOuterParams(String(id))
  ])
  const regions = new Map(
    extractPluginInstancesFromWorkbook(workbook)
      .filter((plugin): plugin is TablePluginConfig => ['detail', 'pivot'].includes(plugin.type))
      .filter(plugin => !!workbook.sheets?.[plugin.placement?.sheetId])
      .map(plugin => [plugin.id, plugin] as const)
  )
  const selectableConditions = new Set<string>()
  const parameterTargets = context.dataAreas.map(area => ({
    pluginId: area.id,
    datasetId: area.datasetId,
    fields: area.sqlParameters || []
  }))
  for (const resource of workbook.resources || []) {
    if (resource.name !== FILTER_PLUGIN_RESOURCE_NAME || !resource.data) continue
    const config = JSON.parse(resource.data) as SpreadsheetFilterConfig
    if (!config.visible) continue
    // 发布版也要按编辑器的规则校验参数类型、重复绑定和区间配对。
    const parameterErrors = getSqlParameterErrors(config.conditions, parameterTargets)
    for (const condition of config.conditions) {
      if (parameterErrors.has(condition.id)) continue
      const linkedFields =
        condition.displayType === 'treeSelect'
          ? (condition.treeLevelMappings || []).flatMap(mapping => mapping.linkedFields || [])
          : condition.linkedFields || []
      // 隐藏查询栏或已失效的关联不能让跳转悄悄退化成无条件查询。
      const valid =
        linkedFields.length > 0 &&
        linkedFields.every(field => {
          const area = context.dataAreas.find(item => item.id === field.pluginId)
          if (!area || !regions.has(area.id)) return false
          if (field.datasetId != null && String(field.datasetId) !== area.datasetId) return false
          if (field.groupType === 'p') return condition.displayType !== 'treeSelect'
          return area.fields.some(item => item.id === String(field.fieldId))
        })
      if (valid) selectableConditions.add(condition.id)
    }
  }
  // 跳转直接绑定已发布的数据区域及查询条件，不要求目标先配置外参。
  const targets: SpreadsheetJumpTarget[] = [
    ...context.dataAreas.map<SpreadsheetJumpTarget>(area => {
      const region = regions.get(area.id)
      let usedFields = region?.data?.zones?.fields || []
      if (region?.type === 'pivot') {
        usedFields = [...(region.data?.zones?.rows || []), ...(region.data?.zones?.columns || [])]
      }
      // 只关联实例已拖入的字段，候选元数据仍沿用权限及副本归属校验结果。
      const usedFieldIds = new Set(usedFields.map(field => String(field.id)))
      const fields = area.fields.filter(field => usedFieldIds.has(field.id))
      return {
        id: area.id,
        title: area.name,
        type: area.pluginType === 'detail' ? 'table-info' : 'table-pivot',
        disabled: !fields.length,
        fields
      }
    }),
    ...context.conditions.map(condition => ({
      id: condition.id,
      title: condition.name,
      type: 'filter' as const,
      disabled: !selectableConditions.has(condition.id),
      fields: [{ id: '1000001', name: t('visualization.filter_no_select') }]
    }))
  ]
  if (new Set(targets.map(target => target.id)).size !== targets.length) {
    throw new Error(t('spreadsheet.binding_ambiguous_targets'))
  }
  // 外参按发布版的参数 ID 绑定，参数重命名不会使已保存的跳转失效。
  if (outerParams.checked) {
    for (const param of outerParams.outerParamsInfoArray) {
      if (!param.checked || !param.paramsInfoId) continue
      targets.push({
        id: String(param.paramsInfoId),
        title: param.paramName,
        type: 'outerParams',
        disabled: false,
        fields: [{ id: '1000001', name: t('visualization.out_params_no_select') }]
      })
    }
  }
  return targets
}
