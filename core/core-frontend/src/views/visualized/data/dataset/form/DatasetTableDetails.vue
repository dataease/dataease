<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { getPreviewData, getTableField, type Table } from '@/api/dataset'
import { useLatestQuery } from '@/hooks/web/useQueryScope'
const fieldsQuery = useLatestQuery('table-fields')
const previewQuery = useLatestQuery('table-preview')
import { useI18n } from '@/hooks/web/useI18n'
import { guid, type Field } from './util'
import { iconFieldMap } from '@/components/icon-group/field-list'
import { Icon } from '@/components/icon-custom'
import { fieldType } from '@/utils/attr'
import iconSearch from '@/assets/svg/icon_search-outline_outlined.svg'
import iconRefresh from '@/assets/svg/icon_refresh_outlined.svg'

type SourceField = Field & { description?: string; dataeaseName?: string }
const props = defineProps<{
  datasetId?: string | number
  datasetPid?: string | number
}>()
const { t } = useI18n()
const visible = ref(false)
const table = ref<Table>()
const tableComment = computed(() => {
  const comment = table.value?.name?.trim()
  return comment && comment !== table.value?.tableName ? comment : ''
})
const activeTab = ref('preview')
const search = ref('')
const fields = ref<SourceField[]>([])
const previewFields = ref<SourceField[]>([])
const rows = ref<Record<string, unknown>[]>([])
const loading = ref(false)
let requestId = 0
const filteredFields = computed(() => {
  const keyword = search.value.trim().toLocaleLowerCase()
  return fields.value.filter(field => field.originName.toLocaleLowerCase().includes(keyword))
})
const load = async () => {
  const source = table.value
  if (!source) return
  const request = ++requestId
  previewQuery.invalidate()
  const query = fieldsQuery.start()
  loading.value = true
  fields.value = []
  previewFields.value = []
  rows.value = []
  const currentDs = {
    id: guid(),
    datasourceId: source.datasourceId,
    tableName: source.tableName,
    type: source.type,
    info: JSON.stringify({ table: source.tableName, sql: '' })
  }
  try {
    const result = await getTableField({ ...currentDs, isCross: false }, query)
    if (request !== requestId) return
    fields.value = ((result as unknown as SourceField[]) || []).map(field => ({
      ...field,
      id: guid(),
      checked: true,
      datasetTableId: currentDs.id,
      datasourceId: currentDs.datasourceId
    }))
    if (!fields.value.length) return
    const previewRequest = previewQuery.start()
    const preview = await getPreviewData(
      {
        union: [
          {
            currentDs,
            currentDsFields: fields.value,
            childrenDs: [],
            unionToParent: { unionType: 'left', unionFields: [] }
          }
        ],
        allFields: fields.value,
        isCross: false,
        id: props.datasetId || undefined,
        pid: props.datasetPid || undefined
      },
      previewRequest
    ).finally(previewRequest.finish)
    if (request !== requestId || !previewRequest.isCurrent()) return
    previewFields.value = preview?.data?.fields || []
    rows.value = preview?.data?.data || []
  } catch {
    // The shared request interceptor reports errors; keep failed previews empty.
  } finally {
    query.finish()
    if (request === requestId) loading.value = false
  }
}
const open = (source: Table) => {
  table.value = { ...source }
  search.value = ''
  activeTab.value = 'preview'
  visible.value = true
  void load()
}
watch(visible, value => {
  if (!value) {
    ++requestId
    fieldsQuery.invalidate()
    previewQuery.invalidate()
    loading.value = false
  }
})
onBeforeUnmount(() => ++requestId)
defineExpose({ open })
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="table?.tableName"
    width="800px"
    destroy-on-close
    append-to-body
    class="dataset-table-details"
  >
    <template #header="{ titleId, titleClass }">
      <div :id="titleId" :class="titleClass">{{ table?.tableName }}</div>
      <p v-if="tableComment" class="table-details-comment">
        <span>{{ t('datasource.table_description') }}</span>
        <span>{{ tableComment }}</span>
      </p>
    </template>
    <div class="table-details-toolbar">
      <el-tabs v-model="activeTab">
        <el-tab-pane :label="t('chart.data_preview')" name="preview" />
        <el-tab-pane :label="t('dataset.field_details')" name="fields" />
      </el-tabs>
      <el-input
        v-if="activeTab === 'fields'"
        v-model="search"
        :placeholder="t('deDataset.search_fields')"
        clearable
      >
        <template #prefix
          ><el-icon><iconSearch /></el-icon
        ></template>
      </el-input>
      <el-button :loading="loading" secondary @click="load">
        <template #icon>
          <el-icon size="16">
            <Icon name="icon_refresh_outlined"><iconRefresh class="svg-icon" /></Icon>
          </el-icon>
        </template>
        {{ t('common.refresh') }}
      </el-button>
    </div>
    <div v-loading="loading" class="table-details-content">
      <el-table
        v-if="activeTab === 'fields'"
        :data="filteredFields"
        height="400"
        show-overflow-tooltip
      >
        <el-table-column prop="originName" :label="t('data_set.field_name')" min-width="200">
          <template #default="{ row }">
            <span class="source-field-name">
              <el-icon :class="`field-icon-${fieldType[row.deType]}`">
                <component :is="iconFieldMap[fieldType[row.deType]]" />
              </el-icon>
              {{ row.originName }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="type" :label="t('data_set.field_type')" min-width="150" />
        <el-table-column prop="description" :label="t('data_set.field_notes')" min-width="240" />
      </el-table>
      <el-table v-else :data="rows" height="400" show-overflow-tooltip>
        <el-table-column
          v-for="field in previewFields"
          :key="field.dataeaseName || field.id"
          :prop="field.dataeaseName || field.id"
          :label="field.originName || field.name"
          min-width="150"
        />
      </el-table>
    </div>
  </el-dialog>
</template>

<style scoped lang="less">
.table-details-comment {
  display: flex;
  gap: 8px;
  margin: 8px 0 0;
  max-height: 96px;
  overflow-y: auto;
  color: var(--ed-text-color-secondary);
  font-size: 14px;
  line-height: 22px;

  span:first-child {
    flex-shrink: 0;
  }

  span:last-child {
    overflow-wrap: anywhere;
    white-space: pre-wrap;
  }
}

.table-details-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  height: 56px;
  /* 抵消表头增高的 10px，保持分割线相对位置不变。 */
  margin-top: -10px;
  box-sizing: border-box;
  border-bottom: 1px solid rgba(31, 35, 41, 0.15);

  .ed-tabs {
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

    :deep(.ed-tabs__item) {
      font-size: 14px;
    }

    :deep(.ed-tabs__nav-wrap::after) {
      content: none;
    }
  }

  .ed-input {
    width: 200px;
  }
}

.table-details-content {
  min-height: 400px;
  margin-top: 16px;

  :deep(.ed-table__header-wrapper) {
    border-top: none;
  }

  :deep(.ed-table .cell) {
    font-size: 14px;
  }
}

.source-field-name {
  display: flex;
  align-items: center;
  gap: 6px;
}
</style>
