<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { Icon } from '@/components/icon-custom'
import referenceTable from '@/assets/svg/reference-table.svg'
import icon_sql_outlined_1 from '@/assets/svg/icon_sql_outlined_1.svg'
import icon_searchOutline_outlined from '@/assets/svg/icon_search-outline_outlined.svg'
import { emptyStateIcons } from '@/utils/emptyStateIcons'
import { cloneDeep } from 'lodash-es'
import { getPreviewData, getSqlOutputFields, getTableField } from '@/api/dataset'
import type { SqlOutputEvidence } from '@/api/dataset'
import { useLatestQuery } from '@/hooks/web/useQueryScope'
const fieldsQuery = useLatestQuery('node-fields')
const previewQuery = useLatestQuery('node-preview')
import { useI18n } from '@/hooks/web/useI18n'
import type { CascaderOption, CascaderValue } from 'element-plus-secondary'
import UnionFieldList from './UnionFieldList.vue'
import DatasetSemanticEditor from './DatasetSemanticEditor.vue'
import DatasetNodeMenu from './DatasetNodeMenu.vue'
import DatasetPanelFullscreen from './DatasetPanelFullscreen.vue'
import FieldTypeDriftTip from './FieldTypeDriftTip.vue'
import icon_warning_colorful from '@/assets/svg/icon_warning_colorful.svg'
import type { Field, Node } from './util'
import { matchesNodeFieldLookup, nodeFieldLookup } from './nodeFieldLookup'

type FieldTypePath = (number | string)[]
type DatasetField = Field & { dateFormatType?: string; deTypeArr?: FieldTypePath }
const props = defineProps<{
  nodes: Node[]
  isCross: boolean
  fullscreen: boolean
  allFields: DatasetField[]
  fieldOptions: CascaderOption[]
  fieldOptionsText: CascaderOption[]
  applyFields: (node: Node, fields: Field[]) => Promise<boolean>
  fieldTypeDrift?: (field: Field) => number | null
  fieldTypeBaseline?: (field: Field) => number | null
  datasetPid?: string | number
}>()
const emit = defineEmits<{
  select: [id: string]
  command: [node: Node, command: string]
  toggleFullscreen: []
  fieldName: [id: string, value: string]
  fieldType: [id: string, value: FieldTypePath, confirmDrift?: boolean]
  keepFieldType: [id: string]
  sqlOutputFields: [nodeId: string, evidence?: SqlOutputEvidence | null]
  semanticChange: [nodeId: string, value: Partial<Node & Field>, fieldId?: string]
}>()
const { t } = useI18n()
const fieldSemanticLabel = (field: {
  semanticBusinessName?: string
  semanticDescription?: string
}) => field.semanticBusinessName || field.semanticDescription

const updateSemantic = (row: Field, value: Partial<Field>) => {
  Object.assign(row, value)
  fieldDrafts.value[row.originName] = { ...fieldDrafts.value[row.originName], semantic: value }
  for (const field of [...(selectedNode.value?.currentDsFields ?? []), ...props.allFields]) {
    if (field.id && field.id === row.id) Object.assign(field, value)
  }
  if (selectedNode.value && row.id) emit('semanticChange', selectedNode.value.id, value, row.id)
}
const search = ref('')
const fieldSearch = ref('')
const selectedId = ref('')
const activeTab = ref('fields')
const fields = ref<Field[]>([])
const selectedFields = ref<Field[]>([])
const loading = ref(false)
const applying = ref(false)
const fieldsLoaded = ref(false)
const previewLoading = ref(false)
const previewFields = ref<{ dataeaseName: string; name: string }[]>([])
const previewRows = ref<Record<string, unknown>[]>([])
let fieldRequest = 0
let previewRequest = 0
const nodeList = computed(() => {
  const result: Node[] = []
  const visit = (nodes: Node[]) => {
    nodes.forEach(node => {
      if (!node.isShadow) result.push(node)
      visit(node.children || [])
    })
  }
  visit(props.nodes)
  return result
})
const filteredNodes = computed(() =>
  nodeList.value.filter(node =>
    node.tableName.toLowerCase().includes(search.value.trim().toLowerCase())
  )
)
const selectedNode = computed(() => nodeList.value.find(node => node.id === selectedId.value))
const dirty = computed(() => {
  const saved = selectedNode.value?.currentDsFields.map(field => field.originName) || []
  return (
    saved.length !== selectedFields.value.length ||
    selectedFields.value.some(field => !saved.includes(field.originName))
  )
})

// typeTouched 区分"用户在面板里主动选过类型"与"取消勾选时自动记录的类型"：后者只是为了让字段
// 重新勾选后能还原已配置类型，不能当作对待确认状态的确认。
type FieldDraft = {
  name?: string
  typePath?: FieldTypePath
  typeTouched?: boolean
  semantic?: Partial<Field>
}
const nodeFieldDrafts = new Map<string, Record<string, FieldDraft>>()
const fieldDrafts = ref<Record<string, FieldDraft>>({})
const getDatasetField = (field: Field) =>
  props.allFields.find(item => field.id && item.id === field.id) || field
const getDatasetFieldName = (field: Field) =>
  fieldDrafts.value[field.originName]?.name ?? getDatasetField(field).name
const needsFieldName = (field: Field) => field.checked && !getDatasetFieldName(field)?.trim()
const getDatasetFieldType = (field: Field): FieldTypePath => {
  const draft = fieldDrafts.value[field.originName]?.typePath
  if (draft) return normalizeFieldType(field, draft)
  const saved = getDatasetField(field) as DatasetField
  return normalizeFieldType(field, saved.deTypeArr?.length ? saved.deTypeArr : [saved.deType])
}
const getConfiguredFieldType = (field: Field) => {
  const [deType] = getDatasetFieldType(field)
  return Number(deType)
}
const getFieldTypeOptions = (field: Field) => {
  // 类型待确认期间沿用上一次保存 SQL 的检测类型选择选项集：
  // 否则 deExtractType 从时间变成文本时，时间节点会突然带出格式子项，
  // 把已配置的 [1]（时间）显示成默认的 yyyy-MM-dd。
  const extractType =
    getDrift(field) !== null ? getDriftBaseline(field) : getDatasetField(field).deExtractType
  const options = extractType === 0 ? props.fieldOptions : props.fieldOptionsText
  return field.checked
    ? options
    : options.map(option => ({
        ...option,
        children: option.children?.map(child =>
          child.value === 'custom' ? { ...child, disabled: true } : child
        )
      }))
}
// 时间类型的模型值必须是带格式的完整路径：只给到 [1] 时，选项里的时间节点是带子项的父节点，
// 匹配不到叶子项，下拉框会回显成“请选择”。草稿和已存类型都可能只剩 [1]（格式为空），
// 这里按当前可选项补齐，保证回显和选项一致。
const normalizeFieldType = (field: Field, path: FieldTypePath): FieldTypePath => {
  if (Number(path[0]) !== 1) return path
  const timeOption = getFieldTypeOptions(field).find(option => option.value === 1)
  if (!timeOption?.children?.length) return [1]
  const format = path[1]
  if (typeof format === 'string' && format) return [1, format]
  return [1, (getDatasetField(field) as DatasetField).dateFormatType || 'yyyy-MM-dd']
}
const changeFieldName = (field: Field, value: string) => {
  if (field.checked && field.id) emit('fieldName', field.id, value)
  else fieldDrafts.value[field.originName] = { ...fieldDrafts.value[field.originName], name: value }
}
const changeFieldType = (field: Field, value: CascaderValue = []) => {
  if (!Array.isArray(value) || !value.length) return
  const path = value.filter(
    (part): part is number | string => typeof part === 'number' || typeof part === 'string'
  )
  if (path.length !== value.length) return
  if (field.checked && field.id) emit('fieldType', field.id, path)
  else
    fieldDrafts.value[field.originName] = {
      ...fieldDrafts.value[field.originName],
      typePath: path,
      typeTouched: true
    }
}
const sourceTableName = computed(() => {
  const node = selectedNode.value
  if (!node) return ''
  if (node.type === 'sql') return t('data_set.custom_sql')
  try {
    return JSON.parse(node.info)?.table || node.tableName
  } catch {
    return node.tableName
  }
})
const hasPendingChanges = computed(() => fieldsLoaded.value && dirty.value)
const getDrift = (field: Field) => {
  if (!props.fieldTypeDrift) return null
  const datasetTableId = (field as Field & { datasetTableId?: string }).datasetTableId
  return props.fieldTypeDrift(
    datasetTableId ? field : ({ ...field, datasetTableId: selectedNode.value?.id } as Field)
  )
}
const getDriftBaseline = (field: Field) => {
  if (!props.fieldTypeBaseline) return getConfiguredFieldType(field)
  const datasetTableId = (field as Field & { datasetTableId?: string }).datasetTableId
  return (
    props.fieldTypeBaseline(
      datasetTableId ? field : ({ ...field, datasetTableId: selectedNode.value?.id } as Field)
    ) ?? getConfiguredFieldType(field)
  )
}
const driftCount = computed(() => fields.value.filter(field => getDrift(field) !== null).length)
const semanticSnapshot = (field: Field) => ({
  semanticBusinessName: field.semanticBusinessName ?? '',
  semanticDescription: field.semanticDescription ?? '',
  semanticAliases: field.semanticAliases ?? '',
  semanticValueReferences: field.semanticValueReferences ?? '[]',
  semanticConfirmed: field.semanticConfirmed ?? false
})
const resetFields = () => {
  const savedFields = selectedNode.value?.currentDsFields || []
  fields.value = fields.value.map(field => {
    const saved = savedFields.find(item => item.originName === field.originName)
    return {
      ...field,
      ...(saved ? { ...saved, ...semanticSnapshot(saved) } : {}),
      id: saved?.id,
      checked: !!saved
    }
  })
  selectedFields.value = fields.value.filter(field => field.checked)
}

const loadFields = async () => {
  const request = ++fieldRequest
  fieldsQuery.invalidate()
  previewQuery.invalidate()
  const node = selectedNode.value
  fieldsLoaded.value = false
  fieldSearch.value = ''
  const draftKey = JSON.stringify([node?.id, node?.info])
  fieldDrafts.value = nodeFieldDrafts.get(draftKey) || {}
  nodeFieldDrafts.set(draftKey, fieldDrafts.value)
  fields.value = []
  selectedFields.value = []
  previewFields.value = []
  previewRows.value = []
  ++previewRequest
  previewLoading.value = false
  if (!node) {
    loading.value = false
    return
  }
  loading.value = true
  const query = fieldsQuery.start()
  try {
    const lookup = nodeFieldLookup(node, props.isCross)
    const result =
      lookup.type === 'sql'
        ? await getSqlOutputFields({ ...lookup, type: 'sql' }, query)
        : { fields: (await getTableField(lookup, query)) as unknown as Field[] }
    if (
      request !== fieldRequest ||
      !query.isCurrent() ||
      !matchesNodeFieldLookup(lookup, selectedNode.value, props.isCross)
    )
      return
    if ('evidence' in result) emit('sqlOutputFields', lookup.id, result.evidence)
    fields.value = result.fields.map(field => {
      const saved = selectedNode.value?.currentDsFields.find(
        item => item.originName === field.originName
      )
      return {
        ...field,
        ...(saved ? { ...saved, ...semanticSnapshot(saved) } : {}),
        ...fieldDrafts.value[field.originName]?.semantic,
        checked: !!saved
      }
    })
    selectedFields.value = fields.value.filter(field => field.checked)
    fieldsLoaded.value = true
  } catch {
    // API errors are reported by the shared request interceptor. Keep edits blocked until retry.
  } finally {
    query.finish()
    if (request === fieldRequest && query.isCurrent()) loading.value = false
  }
}

let pendingCommit: Promise<boolean> | undefined
const commit = (): Promise<boolean> => {
  if (pendingCommit) return pendingCommit
  if (loading.value || !fieldsLoaded.value) return Promise.resolve(!selectedNode.value)
  if (!selectedNode.value || !dirty.value) return Promise.resolve(true)
  applying.value = true
  pendingCommit = (async () => {
    try {
      const applied = await props.applyFields(selectedNode.value, selectedFields.value)
      await nextTick()
      resetFields()
      if (!applied)
        fields.value
          .filter(field => field.checked)
          .forEach(field => delete fieldDrafts.value[field.originName])
      if (applied) {
        fields.value
          .filter(field => field.checked)
          .forEach(field => {
            const draft = fieldDrafts.value[field.originName]
            if (!draft || !field.id) return
            if (draft.name !== undefined) emit('fieldName', field.id, draft.name)
            if (draft.typePath)
              emit('fieldType', field.id, draft.typePath, draft.typeTouched === true)
            delete fieldDrafts.value[field.originName]
          })
        ++previewRequest
        previewQuery.invalidate()
        previewFields.value = []
        previewRows.value = []
        previewLoading.value = false
      }
      return applied
    } finally {
      applying.value = false
      pendingCommit = undefined
    }
  })()
  return pendingCommit
}
// 草稿保存已配置类型，不使用用于下拉回显的 normalizeFieldType 结果，
// 避免把 [1]（时间）写成默认的 [1, 'yyyy-MM-dd'] 后在重新勾选时丢时间部分。
const getConfiguredFieldTypePath = (field: Field): FieldTypePath => {
  const saved = getDatasetField(field) as DatasetField
  return saved.deTypeArr?.length ? [...saved.deTypeArr] : [saved.deType]
}
const changeFields = (value: Field[]) => {
  if (applying.value || !fieldsLoaded.value) return
  selectedFields.value
    .filter(field => !value.some(item => item.originName === field.originName))
    .forEach(field => {
      fieldDrafts.value[field.originName] = {
        name: getDatasetFieldName(field),
        typePath: getConfiguredFieldTypePath(field)
      }
    })
  selectedFields.value = value
  if (dirty.value) void commit()
}
const selectNode = async (id: string) => {
  if (id !== selectedId.value && fieldsLoaded.value && !(await commit())) {
    emit('select', selectedId.value)
    return
  }
  selectedId.value = id
  activeTab.value = 'fields'
  emit('select', id)
}
const handleNodeCommand = async (node: Node, command: string) => {
  if ((applying.value || hasPendingChanges.value) && !(await commit())) return
  emit('command', node, command)
}
const preview = async () => {
  if (!(await commit())) {
    activeTab.value = 'fields'
    return
  }
  const node = selectedNode.value
  if (!node || !node.currentDsFields.length) return
  const request = ++previewRequest
  const query = previewQuery.start()
  previewLoading.value = true
  previewFields.value = []
  previewRows.value = []
  try {
    const { sqlVariableDetails, tableName, type, datasourceId, id, info, currentDsFields } =
      cloneDeep(node)
    const result = await getPreviewData(
      {
        union: [
          {
            currentDs: { sqlVariableDetails, tableName, type, datasourceId, id, info },
            currentDsFields,
            childrenDs: [],
            unionToParent: { unionType: 'left', unionFields: [] }
          }
        ],
        allFields: cloneDeep(currentDsFields.map(field => getDatasetField(field))),
        isCross: props.isCross,
        pid: props.datasetPid || undefined
      },
      query
    )
    if (request !== previewRequest || !query.isCurrent()) return
    previewFields.value = result.data.fields || []
    previewRows.value = result.data.data || []
  } catch {
    // Leave the preview empty after a failed request instead of showing another node's data.
  } finally {
    query.finish()
    if (request === previewRequest && query.isCurrent()) previewLoading.value = false
  }
}
// Drag previews replace the cloned node tree without changing the field query inputs.
const fieldSourceKey = computed(() => {
  const node = selectedNode.value
  return node ? JSON.stringify(nodeFieldLookup(node, props.isCross)) : ''
})
watch(fieldSourceKey, () => {
  void loadFields()
})
watch(
  nodeList,
  nodes => {
    if (!nodes.some(node => node.id === selectedId.value)) {
      selectedId.value = nodes[0]?.id || ''
      emit('select', selectedId.value)
    }
  },
  { immediate: true }
)
watch(
  () => selectedNode.value?.currentDsFields,
  () => {
    if (fieldsLoaded.value && !applying.value) resetFields()
  }
)
watch([activeTab, fieldsLoaded], ([tab, loaded]) => {
  if (tab === 'preview' && loaded) void preview()
})
onBeforeUnmount(() => {
  ++fieldRequest
  ++previewRequest
})
defineExpose({ commit, selectNode, hasPendingChanges })
</script>

<template>
  <div class="dataset-node-details">
    <aside class="node-list">
      <el-input
        class="node-search"
        v-model="search"
        :placeholder="t('deDataset.by_table_name')"
        clearable
      >
        <template #prefix>
          <el-icon
            ><Icon><icon_searchOutline_outlined class="svg-icon" /></Icon
          ></el-icon>
        </template>
      </el-input>
      <div class="node-items">
        <div v-if="!filteredNodes.length" class="node-empty">
          <img :src="search.trim() ? emptyStateIcons['no-results'] : emptyStateIcons['no-data']" />
          <span>{{
            search.trim() ? t('data_set.relevant_content_found') : t('data_set.no_data')
          }}</span>
        </div>
        <div
          v-for="node in filteredNodes"
          :key="node.id"
          class="node-item list-item_primary"
          :class="{ active: node.id === selectedId }"
        >
          <button type="button" :title="node.tableName" @click="selectNode(node.id)">
            <el-icon class="node-icon" aria-hidden="true">
              <Icon
                ><component
                  class="svg-icon"
                  :is="node.type === 'sql' ? icon_sql_outlined_1 : referenceTable"
              /></Icon>
            </el-icon>
            <span class="label">{{ node.tableName }}</span>
          </button>
          <dataset-node-menu
            :node-type="node.type"
            @command="command => handleNodeCommand(node, command)"
          />
        </div>
      </div>
    </aside>
    <section v-loading="loading || applying" class="node-content">
      <template v-if="selectedNode">
        <div class="node-title">
          <span class="ellipsis" :title="selectedNode.tableName">{{ selectedNode.tableName }}</span>
          <dataset-panel-fullscreen
            class="details-fullscreen"
            :fullscreen="fullscreen"
            :label="t('dataset.node_details_fullscreen')"
            @toggle="emit('toggleFullscreen')"
          />
        </div>
        <div v-if="false" class="semantic-summary">
          <div v-if="selectedNode.semanticDescription">{{ selectedNode.semanticDescription }}</div>
        </div>
        <div class="node-tabs-row">
          <el-tabs v-model="activeTab" class="node-tabs">
            <el-tab-pane
              :label="`${t('dataset.field_select')}(${selectedFields.length}/${fields.length})`"
              name="fields"
            />
            <el-tab-pane :label="t('chart.data_preview')" name="preview" />
          </el-tabs>
          <el-input
            v-show="activeTab === 'fields'"
            v-model="fieldSearch"
            class="node-field-search"
            :placeholder="t('auth.search_by_field')"
            clearable
          >
            <template #prefix>
              <el-icon
                ><Icon><icon_searchOutline_outlined class="svg-icon" /></Icon
              ></el-icon>
            </template>
          </el-input>
          <el-button
            v-show="activeTab === 'preview'"
            class="node-preview-refresh"
            :disabled="!fieldsLoaded || !selectedNode.currentDsFields.length"
            :loading="previewLoading"
            secondary
            @click="preview"
            >{{ t('data_set.refresh_data') }}</el-button
          >
        </div>
        <div v-show="activeTab === 'fields'" class="node-fields">
          <div v-if="driftCount" class="node-review" role="status">
            <el-icon
              ><Icon><icon_warning_colorful class="svg-icon" /></Icon
            ></el-icon>
            <span>{{ t('dataset.type_change_pending', { count: driftCount }) }}</span>
          </div>
          <el-button v-if="!fieldsLoaded && !loading" secondary @click="loadFields">{{
            t('data_set.refresh_data')
          }}</el-button>
          <union-field-list
            v-if="fieldsLoaded"
            :key="selectedNode.id"
            v-model:search="fieldSearch"
            :show-toolbar="false"
            detailed
            :field-list="fields"
            :node="selectedNode"
            :disabled="applying"
            @checked-fields="changeFields"
          >
            <template #columns>
              <el-table-column :label="t('dataset.dataset_field_name')" min-width="180">
                <template #default="{ row }">
                  <el-input
                    class="field-editor"
                    :model-value="getDatasetFieldName(row)"
                    :disabled="applying"
                    :aria-label="`${t('dataset.dataset_field_name')} ${row.originName}`"
                    :aria-invalid="needsFieldName(row)"
                    maxlength="100"
                    @update:model-value="value => changeFieldName(row, value)"
                  />
                  <p v-if="needsFieldName(row)" class="field-name-error">
                    {{ t('dataset.input_edit_name') }}
                  </p>
                </template>
              </el-table-column>
              <el-table-column :label="t('dataset.dataset_field_type')" min-width="160">
                <template #default="{ row }">
                  <div class="field-type-cell">
                    <div class="field-type-control">
                      <el-cascader
                        class="field-editor field-type-editor"
                        :class="{ 'is-type-drift': getDrift(row) !== null }"
                        :model-value="getDatasetFieldType(row)"
                        :disabled="applying"
                        :aria-label="`${t('dataset.dataset_field_type')} ${row.originName}`"
                        :options="getFieldTypeOptions(row)"
                        :show-all-levels="false"
                        @change="value => changeFieldType(row, value)"
                      />
                      <field-type-drift-tip
                        v-if="getDrift(row) !== null"
                        :active="activeTab === 'fields'"
                        :current-type="getDriftBaseline(row)"
                        :detected-type="getDrift(row)"
                        @keep="emit('keepFieldType', row.id)"
                      />
                    </div>
                  </div>
                </template>
              </el-table-column>
              <el-table-column
                :label="t('dataset.source_physical_table')"
                min-width="160"
                show-overflow-tooltip
              >
                <template #default
                  ><span class="source-table-name">{{ sourceTableName }}</span></template
                >
              </el-table-column>
              <el-table-column
                :label="t('dataset.field_remark')"
                min-width="160"
                show-overflow-tooltip
              >
                <template #default="{ row }"
                  ><span class="field-remark">{{ row.description }}</span></template
                >
              </el-table-column>
              <el-table-column
                v-if="false"
                class-name="dataset-semantic-cell"
                :label="t('datasourceMetadata.fieldSemantics')"
                min-width="200"
              >
                <template #default="{ row }">
                  <span v-if="row.semanticBusinessName || row.semanticDescription">{{
                    fieldSemanticLabel(row)
                  }}</span>
                  <span v-else class="semantic-empty">-</span>
                  <dataset-semantic-editor
                    :target="row"
                    @change="value => updateSemantic(row, value)"
                  />
                </template>
              </el-table-column>
            </template>
          </union-field-list>
        </div>
        <div v-show="activeTab === 'preview'" v-loading="previewLoading" class="node-preview">
          <el-table :data="previewRows" height="100%" border>
            <el-table-column
              v-for="field in previewFields"
              :key="field.dataeaseName"
              :prop="field.dataeaseName"
              :label="field.name"
              min-width="150"
            />
          </el-table>
        </div>
      </template>
      <el-empty
        v-else
        :image="emptyStateIcons['select-left-resource']"
        :description="t('dataset.pls_slc_tbl_left')"
      />
    </section>
  </div>
</template>

<style scoped lang="less">
.semantic-empty {
  color: var(--ed-text-color-secondary);
}

@import '@/style/mixin.less';

.node-tabs-row {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-shrink: 0;
  /* 表头高对齐数据集预览页：控件 32px + 上下各 12px；负 margin 抵消加高，分割线保持原位 */
  height: 56px;
  margin-top: -10px;
  margin-bottom: 16px;
  box-sizing: border-box;
  border-bottom: 1px solid rgba(31, 35, 41, 0.15);
}
.node-tabs {
  flex: 1;
  min-width: 0;
  align-self: stretch;
  :deep(.ed-tabs__header),
  :deep(.ed-tabs__nav-wrap),
  :deep(.ed-tabs__nav-scroll),
  :deep(.ed-tabs__nav),
  :deep(.ed-tabs__item) {
    height: 100%;
  }
  :deep(.ed-tabs__header) {
    margin-bottom: 0;
    align-items: stretch;
  }
  :deep(.ed-tabs__nav-wrap::after) {
    content: none;
  }
  :deep(.ed-tabs__item) {
    font-size: 14px;
  }
}
.details-fullscreen {
  flex-shrink: 0;
}
.node-field-search,
.node-preview-refresh {
  flex-shrink: 0;
}
.node-field-search {
  width: 240px;
}

.dataset-node-details {
  display: flex;
  min-height: 0;
  height: 100%;
  overflow: hidden;
  border-top: 1px solid var(--deCardStrokeColor, #dee0e3);
}
.node-list {
  width: 240px;
  flex-shrink: 0;
  padding: 16px 0;
  font-family: var(--de-custom_font, 'PingFang');
  border-right: 1px solid var(--deCardStrokeColor, #dee0e3);
  display: flex;
  flex-direction: column;
  min-height: 0;
}
.node-items {
  flex: 1;
  overflow: auto;
  margin-top: 12px;
  padding: 0 8px;
  .node-item {
    padding: 8px;
    > :last-child {
      flex-shrink: 0;
    }
  }
  button {
    display: flex;
    align-items: center;
    flex: 1;
    min-width: 0;
    border: 0;
    padding: 0;
    background: transparent;
    color: inherit;
    font: inherit;
    text-align: left;
    cursor: pointer;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    .node-icon {
      flex-shrink: 0;
    }
    .label {
      flex: 1;
      min-width: 0;
    }
  }
  .node-empty {
    display: flex;
    flex-direction: column;
    align-items: center;
    margin-top: 40px;
    img {
      width: 100px;
      height: 100px;
      margin-bottom: 8px;
    }
    span {
      font-size: 14px;
      line-height: 22px;
      color: #646a73;
    }
  }
}
.node-search {
  margin: 0 16px;
  width: calc(100% - 32px);
}
.node-content {
  flex: 1;
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  padding: 16px 24px;
}
.semantic-summary {
  margin-bottom: 8px;
  overflow-wrap: anywhere;
  color: var(--ed-text-color-secondary);
  font-size: 14px;
}
.node-title {
  margin-bottom: 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 24px;
  font-weight: 500;
  flex-shrink: 0;
  > span {
    min-width: 0;
  }
}
.node-fields {
  .node-review {
    display: flex;
    align-items: center;
    gap: 6px;
    margin-bottom: 8px;
    color: #8c5108;
    font-size: 13px;
  }
  .field-type-cell {
    position: relative;
    display: flex;
    align-items: center;
    .field-type-control {
      position: relative;
      flex: 1;
      min-width: 0;
    }
    :deep(.ed-cascader) {
      width: 100%;
    }
    :deep(.field-type-drift-tip) {
      position: absolute;
      right: 38px;
      top: 50%;
      transform: translateY(-50%);
    }
    :deep(.ed-cascader.is-type-drift) {
      .ed-input__wrapper {
        background: #fff7e9;
        box-shadow: 0 0 0 1px #ebc383 inset;
        &:hover,
        &.is-focus {
          box-shadow: 0 0 0 1px #ca8b36 inset;
        }
      }
      .ed-input__inner,
      .ed-input__suffix .ed-input__icon {
        color: #8c5108;
      }
    }
  }
  :deep(.header-cell) {
    padding: 10px 0;
    background-color: #f5f6ff !important;
  }
  :deep(td.ed-table__cell) {
    padding: 8px 0;
  }
  :deep(.field-editor),
  :deep(.ed-cascader) {
    width: 100%;
  }
  :deep(.field-editor .ed-input__wrapper),
  :deep(.ed-cascader .ed-input__wrapper) {
    padding: 0 8px;
    background: transparent;
    box-shadow: none;
    &:hover {
      box-shadow: 0 0 0 1px var(--ed-border-color) inset;
    }
    &.is-focus {
      box-shadow: 0 0 0 1px var(--ed-color-primary) inset;
    }
  }
  .field-remark {
    color: var(--deTextSecondary, #646a73);
  }
  .field-name-error {
    margin: 0;
    padding: 0 8px;
    color: var(--ed-color-danger);
    font-size: 12px;
    line-height: 18px;
  }
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  :deep(.field-block-style) {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
    .field-block-body {
      flex: 1;
      min-height: 0;
      height: auto;
    }
  }
}
.node-preview {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  .ed-table {
    flex: 1;
    min-height: 0;
  }
}
</style>
