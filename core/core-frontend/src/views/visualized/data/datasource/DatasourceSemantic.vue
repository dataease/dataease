<script setup lang="ts">
import { emptyStateIcons } from '@/utils/emptyStateIcons'
import icon_edit_outlined from '@/assets/svg/icon_edit_outlined.svg'
import icon_delete_trash_outlined from '@/assets/svg/icon_delete-trash_outlined.svg'
import icon_refresh_outlined from '@/assets/svg/icon_refresh_outlined.svg'
import icon_describe_outlined from '@/assets/svg/icon_describe_outlined.svg'
import { computed, h, nextTick, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus-secondary'
import FixedSizeList from 'element-plus-secondary/es/components/virtual-list/src/components/fixed-size-list.mjs'
import { timestampFormatDate } from '@/views/visualized/data/dataset/form/util'
import GridTable from '@/components/grid-table/src/GridTable.vue'
import icon_searchOutline_outlined from '@/assets/svg/icon_search-outline_outlined.svg'
import DatasourceMetadataAi from './DatasourceMetadataAi.vue'
import { useI18n } from '@/hooks/web/useI18n'
import { listDatasourceTables, type PhysicalTable } from '@/api/datasource'
import { listDatasourceRelations } from '@/api/datasourceRelation'
import {
  addDatasourceSemanticTables,
  getDatasourceSemantics,
  getDatasourceSemanticDetails,
  refreshDatasourceSemanticTable,
  removeDatasourceSemanticTable,
  saveDatasourceFieldSemantic,
  saveDatasourceTableSemantic,
  type DatasourceSemantics,
  type FieldSemantic,
  type TableSemantic,
  type TableSemanticDetails
} from '@/api/datasourceSemantic'

const props = defineProps<{ datasourceId: string; datasourceName: string; canManage: boolean }>()
const emit = defineEmits<{ 'show-relations': [tableName: string] }>()
const { t } = useI18n()
const { t: tr } = useI18n('datasourceMetadata')

const semantics = ref<DatasourceSemantics>({ tables: [] })
const tables = ref<PhysicalTable[]>([])
const relationCounts = ref(new Map<string, number>())
const loading = ref(false)
const loadFailed = ref(false)
const saving = ref(false)
const drawer = ref<'table' | 'field' | 'membership' | ''>('')
const selectedTable = defineModel<string>('selectedTable', { required: true })
const pendingTableNames = ref(new Set<string>())
const membershipSearch = ref('')
const onlySelected = ref(false)
const membershipList = ref<{ scrollTo: (offset: number) => void }>()
const maxTablesPerAdd = 100
const membershipRowHeight = 62
const loadingTables = ref(false)

const tableForm = ref<TableSemantic>()
const fieldForm = ref<FieldSemantic>()
const editingField = ref<TableSemanticDetails['fields'][number]>()

const activeTables = computed(() => semantics.value.tables.filter(table => table.active))
const currentTable = computed(() =>
  activeTables.value.find(table => table.tableName === selectedTable.value)
)
const descriptionRef = ref<HTMLElement>()
const descriptionExpanded = ref(false)
const descriptionOverflowing = ref(false)
const syncDescriptionOverflow = () => {
  descriptionExpanded.value = false
  nextTick(() => {
    const el = descriptionRef.value
    descriptionOverflowing.value = !!el && el.scrollHeight > el.clientHeight + 1
  })
}
const activeTableNames = computed(() => new Set(activeTables.value.map(table => table.tableName)))
const membershipOptions = computed(() => {
  const options = new Map(tables.value.map(table => [table.tableName, table]))
  for (const table of activeTables.value) {
    if (!options.has(table.tableName)) {
      options.set(table.tableName, {
        tableName: table.tableName,
        name: table.physicalLabel ?? undefined
      })
    }
  }
  return Array.from(options.values())
})
const tableComment = (table: PhysicalTable) => (table.name !== table.tableName ? table.name : '')
const filteredMembershipOptions = computed(() => {
  const keyword = membershipSearch.value.trim().toLowerCase()
  return membershipOptions.value.filter(
    table =>
      (!onlySelected.value ||
        activeTableNames.value.has(table.tableName) ||
        pendingTableNames.value.has(table.tableName)) &&
      (!keyword ||
        table.tableName.toLowerCase().includes(keyword) ||
        tableComment(table)?.toLowerCase().includes(keyword))
  )
})
const selectableResults = computed(() =>
  filteredMembershipOptions.value
    .map(table => table.tableName)
    .filter(name => !activeTableNames.value.has(name))
)
const canSelectResults = computed(() =>
  selectableResults.value.some(name => !pendingTableNames.value.has(name))
)
const canClearResults = computed(() =>
  selectableResults.value.some(name => pendingTableNames.value.has(name))
)

watch([membershipSearch, onlySelected], () => membershipList.value?.scrollTo(0), { flush: 'post' })

const setTableSelected = (tableName: string, selected: boolean) => {
  if (saving.value || activeTableNames.value.has(tableName)) return
  if (selected) {
    if (
      !pendingTableNames.value.has(tableName) &&
      pendingTableNames.value.size >= maxTablesPerAdd
    ) {
      ElMessage.warning(tr('addTablesLimit', { limit: maxTablesPerAdd }))
      return
    }
    pendingTableNames.value.add(tableName)
  } else {
    pendingTableNames.value.delete(tableName)
  }
}

const setResultsSelected = (selected: boolean) => {
  if (selected) {
    const count = new Set([...pendingTableNames.value, ...selectableResults.value]).size
    if (count > maxTablesPerAdd) {
      ElMessage.warning(tr('addTablesLimit', { limit: maxTablesPerAdd }))
      return
    }
  }
  for (const name of selectableResults.value) setTableSelected(name, selected)
}

const detail = ref<TableSemanticDetails>()
const detailLoading = ref(false)
const detailFailed = ref(false)
let detailRequest = 0

const loadDetail = async () => {
  const request = ++detailRequest
  const tableId = currentTable.value?.id
  detail.value = undefined
  detailFailed.value = false
  detailLoading.value = !!tableId
  if (!tableId) return
  try {
    const { data } = await getDatasourceSemanticDetails(props.datasourceId, tableId)
    if (request === detailRequest) detail.value = data
  } catch {
    if (request === detailRequest) detailFailed.value = true
  } finally {
    if (request === detailRequest) detailLoading.value = false
  }
}

watch(currentTable, loadDetail)

const fields = computed(() => detail.value?.fields ?? [])
const completedCount = computed(
  () =>
    fields.value.filter(
      field =>
        field.confirmed ||
        field.businessName?.trim() ||
        field.description?.trim() ||
        field.aliases?.trim() ||
        field.valueReferences?.length
    ).length
)
// Returning to a running task can start a refresh before the initial list request settles.
let listRequest = 0
const refreshSemantics = async (request: number) => {
  const [{ data }, { data: relations }] = await Promise.all([
    getDatasourceSemantics(props.datasourceId),
    listDatasourceRelations(props.datasourceId)
  ])
  if (request !== listRequest) return
  const counts = new Map<string, number>()
  for (const relation of relations) {
    for (const table of new Set([relation.leftTable, relation.rightTable])) {
      counts.set(table, (counts.get(table) ?? 0) + 1)
    }
  }
  relationCounts.value = counts
  semantics.value = data
  if (!currentTable.value) selectedTable.value = activeTables.value[0]?.tableName ?? ''
}

const load = async () => {
  const request = ++listRequest
  loading.value = true
  loadFailed.value = false
  try {
    await refreshSemantics(request)
  } catch {
    if (request === listRequest) loadFailed.value = true
  } finally {
    if (request === listRequest) loading.value = false
  }
}

onMounted(load)

const loadTables = async () => {
  loadingTables.value = true
  try {
    const { data } = await listDatasourceTables({ datasourceId: props.datasourceId })
    tables.value = data
    return true
  } catch {
    return false
  } finally {
    loadingTables.value = false
  }
}

const runSave = async (action: () => Promise<unknown>) => {
  if (saving.value) return
  saving.value = true
  try {
    await action()
    drawer.value = ''
    await load()
  } catch {
    // The shared request interceptor displays the error.
  } finally {
    saving.value = false
  }
}

const openMembership = async () => {
  if (!(await loadTables())) return
  pendingTableNames.value.clear()
  membershipSearch.value = ''
  onlySelected.value = false
  drawer.value = 'membership'
}

const addTables = () =>
  runSave(async () => {
    const selected = [...pendingTableNames.value]
    if (!selected.length) return
    if (selected.length > maxTablesPerAdd) {
      ElMessage.warning(tr('addTablesLimit', { limit: maxTablesPerAdd }))
      return
    }
    await addDatasourceSemanticTables(props.datasourceId, selected)
    selectedTable.value = selected[0]
  })

const removeTable = async (tableName: string) => {
  try {
    await ElMessageBox.confirm(
      h(
        'span',
        { style: { display: 'inline-block', marginTop: '8px' } },
        tr('removeTablePrompt', { name: tableName })
      ),
      tr('remove'),
      {
        type: 'warning',
        confirmButtonText: tr('remove'),
        cancelButtonText: t('common.cancel')
      }
    )
  } catch {
    return
  }
  await runSave(() => removeDatasourceSemanticTable(props.datasourceId, tableName))
}

const refreshTable = async (tableName: string) => {
  try {
    await ElMessageBox.confirm(
      h(
        'span',
        { style: { display: 'inline-block', marginTop: '8px' } },
        tr('refreshTablePrompt', { name: tableName })
      ),
      tr('refreshTable'),
      {
        type: 'warning',
        confirmButtonText: tr('refreshTable'),
        cancelButtonText: t('common.cancel')
      }
    )
  } catch {
    return
  }
  await runSave(async () => {
    const { data: available } = await refreshDatasourceSemanticTable(props.datasourceId, tableName)
    if (!available) ElMessage.warning(tr('tableUnavailableNamed', { table: tableName }))
  })
}

const openTable = () => {
  if (!currentTable.value) return
  tableForm.value = {
    ...currentTable.value,
    description: currentTable.value.description ?? ''
  }
  drawer.value = 'table'
}

const saveTable = (form: TableSemantic) =>
  runSave(() => saveDatasourceTableSemantic(props.datasourceId, form))

const openField = (semantic: TableSemanticDetails['fields'][number]) => {
  editingField.value = semantic
  fieldForm.value = {
    tableName: semantic.tableName,
    fieldName: semantic.fieldName,
    businessName: semantic.businessName ?? '',
    description: semantic.description ?? '',
    aliases: semantic.aliases ?? '',
    valueReferences: (semantic.valueReferences ?? []).map(item => ({ ...item }))
  }
  drawer.value = 'field'
}

const saveField = (form: FieldSemantic) =>
  runSave(() => saveDatasourceFieldSemantic(props.datasourceId, form))

const showRelations = (row: TableSemantic) => emit('show-relations', row.tableName)

const tableLabel = (table: TableSemantic) =>
  table.physicalLabel !== table.tableName ? table.physicalLabel?.trim() : ''
const fieldColumns = computed(() => [
  { key: 'fieldName', title: tr('fieldAndType'), width: 135, flexGrow: 1 },
  { key: 'businessName', title: tr('businessName'), width: 120, flexGrow: 1 },
  { key: 'description', title: tr('description'), width: 190, flexGrow: 2 },
  { key: 'valueReferences', title: tr('valueReferences'), width: 160 },
  { key: 'status', title: tr('semanticSource'), width: 100 },
  ...(props.canManage ? [{ key: 'actions', title: tr('actions'), width: 180 }] : [])
])
const fieldsVisible = ref(false)
watch([currentTable, fieldsVisible], syncDescriptionOverflow)
const currentPage = ref(1)
const pageSize = ref(10)
const tableSearch = ref('')
const sourceFilter = ref('')
const filteredTables = computed(() => {
  const keyword = tableSearch.value.trim().toLowerCase()
  return activeTables.value.filter(table => {
    const source = table.confirmed
      ? 'confirmed'
      : table.description?.trim()
      ? 'pending'
      : 'incomplete'
    return (
      table.tableName.toLowerCase().includes(keyword) &&
      (!sourceFilter.value || source === sourceFilter.value)
    )
  })
})
watch([tableSearch, sourceFilter], () => {
  currentPage.value = 1
})
const pagination = computed(() => ({
  currentPage: currentPage.value,
  pageSize: pageSize.value,
  total: filteredTables.value.length
}))
const pagedTables = computed(() =>
  filteredTables.value.slice(
    (currentPage.value - 1) * pageSize.value,
    currentPage.value * pageSize.value
  )
)
watch([() => filteredTables.value.length, pageSize], () => {
  currentPage.value = Math.min(
    currentPage.value,
    Math.max(1, Math.ceil(filteredTables.value.length / pageSize.value))
  )
})
const showFields = (row: TableSemantic) => {
  selectedTable.value = row.tableName
  fieldsVisible.value = true
}
const editTable = (row: TableSemantic) => {
  selectedTable.value = row.tableName
  openTable()
}

const fieldLabel = (field: TableSemanticDetails['fields'][number]) =>
  [`${field.tableName}.${field.fieldName}`, field.physicalType].filter(Boolean).join('·')
</script>

<template>
  <section v-loading="loading" class="metadata-panel metadata-semantic-panel">
    <el-empty
      v-if="loadFailed"
      :image="emptyStateIcons['load-failed']"
      :description="tr('loadFailed')"
    >
      <el-button @click="load">{{ tr('retry') }}</el-button>
    </el-empty>
    <template v-else>
      <div class="metadata-list-toolbar">
        <el-input
          v-model="tableSearch"
          clearable
          :placeholder="tr('searchPhysicalTableName')"
          class="metadata-table-search"
        >
          <template #prefix
            ><el-icon><icon_searchOutline_outlined class="svg-icon" /></el-icon
          ></template>
        </el-input>
        <el-select
          v-model="sourceFilter"
          clearable
          :placeholder="tr('allSources')"
          class="metadata-source-filter"
        >
          <el-option :label="tr('confirmed')" value="confirmed" />
          <el-option :label="tr('pending')" value="pending" />
          <el-option :label="tr('incomplete')" value="incomplete" />
        </el-select>
        <div v-if="canManage" class="metadata-table-actions">
          <el-button :disabled="saving || loadingTables" @click="openMembership">{{
            tr('addTables')
          }}</el-button>
          <DatasourceMetadataAi
            :datasource-id="datasourceId"
            :datasource-name="datasourceName"
            kind="SEMANTIC"
            :semantic-tables="
              activeTables
                .filter(table => table.available)
                .map(table => ({ tableName: table.tableName, name: table.physicalLabel }))
            "
            @refresh="load"
          />
        </div>
      </div>
      <div class="metadata-list-table">
        <grid-table
          :pagination="pagination"
          :table-data="pagedTables"
          :is-search="!!(tableSearch.trim() || sourceFilter)"
          :empty-desc="tr('noSemanticTables')"
          @current-change="currentPage = $event"
          @size-change="pageSize = $event"
        >
          <el-table-column prop="tableName" :label="tr('physicalTable')" min-width="180">
            <template #default="{ row }"
              ><el-tooltip
                effect="dark"
                placement="top"
                popper-class="metadata-content-tooltip"
                :content="
                  [row.tableName, tableLabel(row), !row.available ? tr('tableUnavailable') : '']
                    .filter(Boolean)
                    .join('\n')
                "
                ><div class="metadata-fixed-cell">
                  <strong>{{ row.tableName }}</strong>
                  <div class="metadata-secondary">{{ tableLabel(row) }}</div>
                  <el-tag v-if="!row.available" type="danger">{{ tr('tableUnavailable') }}</el-tag>
                </div></el-tooltip
              ></template
            >
          </el-table-column>
          <el-table-column prop="description" :label="tr('description')" min-width="240">
            <template #default="{ row }"
              ><el-tooltip
                effect="dark"
                placement="top"
                popper-class="metadata-content-tooltip"
                :disabled="!row.description?.trim()"
                ><template #content
                  ><div class="metadata-tooltip-scroll">{{ row.description }}</div></template
                >
                <div class="metadata-list-description">{{ row.description }}</div></el-tooltip
              ></template
            >
          </el-table-column>
          <el-table-column :label="tr('semanticSource')" min-width="110"
            ><template #default="{ row }"
              ><el-tag
                :type="row.confirmed ? 'success' : row.description?.trim() ? 'warning' : 'info'"
                >{{
                  tr(
                    row.confirmed ? 'confirmed' : row.description?.trim() ? 'pending' : 'incomplete'
                  )
                }}</el-tag
              ></template
            ></el-table-column
          >
          <el-table-column :label="tr('completion')" min-width="160"
            ><template #default="{ row }">{{
              row.confirmedFieldCount + ' / ' + row.fieldCount
            }}</template></el-table-column
          >
          <el-table-column :label="tr('relationCount')" min-width="110">
            <template #default="{ row }">
              <el-button
                v-if="relationCounts.get(row.tableName)"
                class="metadata-relation-count"
                text
                type="primary"
                @click="showRelations(row)"
              >
                {{ relationCounts.get(row.tableName) }}
              </el-button>
              <span v-else class="metadata-relation-count">0</span>
            </template>
          </el-table-column>
          <el-table-column :label="tr('updateTime')" min-width="170">
            <template #default="{ row }">{{
              row.updateTime ? timestampFormatDate(row.updateTime) : '-'
            }}</template>
          </el-table-column>
          <el-table-column :label="tr('actions')" width="180"
            ><template #default="{ row }">
              <el-tooltip effect="dark" :content="tr('fieldSemantics')" placement="top"
                ><el-button
                  text
                  type="primary"
                  @click="showFields(row)"
                  :aria-label="tr('fieldSemantics')"
                  ><template #icon
                    ><Icon name="icon_describe_outlined"
                      ><icon_describe_outlined class="svg-icon" /></Icon></template></el-button
              ></el-tooltip>
              <template v-if="canManage">
                <el-tooltip effect="dark" :content="tr('edit')" placement="top"
                  ><el-button
                    text
                    type="primary"
                    :disabled="saving"
                    @click="editTable(row)"
                    :aria-label="tr('edit')"
                    ><template #icon
                      ><Icon name="icon_edit_outlined"
                        ><icon_edit_outlined class="svg-icon" /></Icon></template></el-button
                ></el-tooltip>
                <el-tooltip effect="dark" :content="tr('refreshTable')" placement="top"
                  ><el-button
                    text
                    type="primary"
                    :disabled="saving"
                    @click="refreshTable(row.tableName)"
                    :aria-label="tr('refreshTable')"
                    ><template #icon
                      ><Icon name="icon_refresh_outlined"
                        ><icon_refresh_outlined class="svg-icon" /></Icon></template></el-button
                ></el-tooltip>
                <el-tooltip effect="dark" :content="tr('remove')" placement="top"
                  ><el-button
                    text
                    type="primary"
                    :disabled="saving"
                    @click="removeTable(row.tableName)"
                    :aria-label="tr('remove')"
                    ><template #icon
                      ><Icon name="icon_delete-trash_outlined"
                        ><icon_delete_trash_outlined
                          class="svg-icon" /></Icon></template></el-button
                ></el-tooltip>
              </template> </template
          ></el-table-column>
        </grid-table>
      </div>
    </template>
    <el-drawer
      v-model="fieldsVisible"
      :title="tr('fieldSemantics')"
      size="min(1100px, 100%)"
      append-to-body
    >
      <div v-if="currentTable" class="metadata-field-pane">
        <div class="metadata-overview">
          <div class="metadata-heading metadata-detail-header">
            <strong>{{ currentTable.tableName }}</strong>
            <span v-if="tableLabel(currentTable)" class="metadata-secondary">{{
              tableLabel(currentTable)
            }}</span>
          </div>
          <div class="metadata-secondary metadata-section">{{ tr('description') }}</div>
          <div
            ref="descriptionRef"
            class="metadata-label metadata-description"
            :class="{ 'metadata-description-collapsed': !descriptionExpanded }"
          >
            {{ currentTable.description || tr('noDescription') }}
          </div>
          <el-button
            v-if="descriptionOverflowing"
            class="metadata-description-toggle"
            link
            type="primary"
            :aria-expanded="descriptionExpanded"
            @click="descriptionExpanded = !descriptionExpanded"
            >{{
              descriptionExpanded ? tr('collapseDescription') : tr('expandDescription')
            }}</el-button
          >
          <div class="metadata-secondary metadata-section">
            <el-tag
              :type="
                currentTable.confirmed
                  ? 'success'
                  : currentTable.description?.trim()
                  ? 'warning'
                  : 'info'
              "
              size="small"
            >
              {{
                tr(
                  currentTable.confirmed
                    ? 'confirmed'
                    : currentTable.description?.trim()
                    ? 'pending'
                    : 'incomplete'
                )
              }}
            </el-tag>
          </div>
        </div>
        <div class="metadata-field-header">
          <div class="metadata-heading metadata-field-heading">
            <strong class="metadata-label"
              >{{ tr('fieldSemantics') }} {{ detail ? fields.length : '' }}</strong
            >
          </div>
          <el-alert
            v-if="!currentTable.available"
            :title="tr('tableUnavailable')"
            type="warning"
            :closable="false"
          />
          <div v-if="detail" class="metadata-secondary metadata-section">
            {{ tr('progress', { confirmed: completedCount, total: fields.length }) }}
          </div>
        </div>
        <div v-loading="detailLoading" class="metadata-virtual-list">
          <el-empty
            v-if="detailFailed"
            :image="emptyStateIcons['load-failed']"
            :description="tr('loadFailed')"
            :image-size="64"
          >
            <el-button @click="loadDetail">{{ tr('retry') }}</el-button>
          </el-empty>
          <el-auto-resizer v-else-if="detail">
            <template #default="{ height, width }">
              <el-table-v2
                v-if="height > 0 && width > 0"
                :key="selectedTable"
                :columns="fieldColumns"
                :data="fields"
                :width="width"
                :height="height"
                :row-height="56"
                row-key="fieldName"
              >
                <template #cell="{ column, rowData: row }">
                  <el-tooltip
                    v-if="column.key === 'fieldName'"
                    effect="dark"
                    placement="top"
                    popper-class="metadata-content-tooltip"
                    :content="[row.fieldName, row.physicalType].filter(Boolean).join('\n')"
                    ><div class="metadata-description">
                      <div>{{ row.fieldName }}</div>
                      <div class="metadata-secondary">{{ row.physicalType }}</div>
                    </div></el-tooltip
                  >
                  <el-tooltip
                    v-else-if="column.key === 'businessName'"
                    effect="dark"
                    placement="top"
                    popper-class="metadata-content-tooltip"
                    ><template #content
                      ><div class="metadata-tooltip-scroll">
                        {{ row.businessName || tr('incomplete') }}
                      </div></template
                    >
                    <div class="metadata-description">
                      <div v-if="row.businessName?.trim()">{{ row.businessName }}</div>
                      <div v-else class="metadata-physical-comment">{{ tr('incomplete') }}</div>
                    </div></el-tooltip
                  >
                  <el-tooltip
                    v-else-if="column.key === 'description'"
                    effect="dark"
                    placement="top"
                    popper-class="metadata-content-tooltip"
                    ><template #content
                      ><div class="metadata-tooltip-scroll">
                        {{
                          [row.description, row.aliases ? tr('aliases') + ' · ' + row.aliases : '']
                            .filter(Boolean)
                            .join('\n')
                        }}
                      </div></template
                    >
                    <div class="metadata-description">
                      <div v-if="row.description?.trim()">{{ row.description }}</div>
                      <div v-if="row.aliases" class="metadata-secondary">
                        {{ tr('aliases') }} · {{ row.aliases }}
                      </div>
                    </div></el-tooltip
                  >
                  <el-tooltip
                    v-else-if="column.key === 'valueReferences'"
                    effect="dark"
                    placement="top"
                    popper-class="metadata-content-tooltip"
                    ><template #content
                      ><div class="metadata-tooltip-scroll">
                        {{
                          (row.valueReferences ?? [])
                            .map(item =>
                              item.meaning ? `${item.value} → ${item.meaning}` : item.value
                            )
                            .join('、') || '-'
                        }}
                      </div></template
                    >
                    <div
                      class="metadata-description"
                      :class="{ 'metadata-empty-reference': !row.valueReferences?.length }"
                    >
                      {{
                        (row.valueReferences ?? [])
                          .map(item =>
                            item.meaning ? `${item.value} → ${item.meaning}` : item.value
                          )
                          .join('、') || '-'
                      }}
                    </div></el-tooltip
                  >
                  <el-tag
                    v-else-if="column.key === 'status'"
                    :type="
                      row.confirmed
                        ? 'success'
                        : row.businessName?.trim() ||
                          row.description?.trim() ||
                          row.aliases?.trim() ||
                          row.valueReferences?.length
                        ? 'warning'
                        : 'info'
                    "
                  >
                    {{
                      tr(
                        row.confirmed
                          ? 'confirmed'
                          : row.businessName?.trim() ||
                            row.description?.trim() ||
                            row.aliases?.trim() ||
                            row.valueReferences?.length
                          ? 'pending'
                          : 'incomplete'
                      )
                    }}
                  </el-tag>
                  <template v-else>
                    <el-tooltip effect="dark" :content="tr('edit')" placement="top">
                      <el-button
                        text
                        type="primary"
                        :aria-label="tr('edit')"
                        :disabled="saving || !currentTable.available"
                        @click="openField(row)"
                      >
                        <template #icon>
                          <Icon name="icon_edit_outlined">
                            <icon_edit_outlined class="svg-icon" />
                          </Icon>
                        </template>
                      </el-button>
                    </el-tooltip>
                  </template>
                </template>
                <template #empty>
                  <el-empty
                    :image="emptyStateIcons['no-data']"
                    :description="tr('noFields')"
                    :image-size="64"
                  />
                </template>
              </el-table-v2>
            </template>
          </el-auto-resizer>
        </div>
      </div>
    </el-drawer>

    <el-drawer
      :model-value="!!drawer"
      :title="tr(drawer === 'membership' ? 'addTables' : drawer || 'table')"
      :size="drawer === 'membership' ? 'min(760px, 100%)' : 'min(720px, 100%)'"
      :close-on-click-modal="!saving"
      :close-on-press-escape="!saving"
      :show-close="!saving"
      @update:model-value="
        visible => {
          if (!visible) drawer = ''
        }
      "
    >
      <div v-if="drawer === 'membership'" class="metadata-membership">
        <el-alert :title="tr('addTablesHint')" type="info" show-icon :closable="false" />
        <el-input
          v-model="membershipSearch"
          clearable
          :disabled="saving"
          :placeholder="tr('searchPhysicalTables')"
          :aria-label="tr('searchPhysicalTables')"
        >
          <template #prefix>
            <Icon name="icon_search-outline_outlined">
              <icon_searchOutline_outlined class="svg-icon metadata-membership-search-icon" />
            </Icon>
          </template>
        </el-input>
        <div class="metadata-membership-actions">
          <el-checkbox v-model="onlySelected" :disabled="saving">{{
            tr('onlySelectedTables')
          }}</el-checkbox>
          <div class="metadata-actions">
            <el-button
              link
              type="primary"
              :disabled="saving || !canSelectResults"
              @click="setResultsSelected(true)"
            >
              {{ tr('selectTableResults') }}
            </el-button>
            <el-button
              link
              type="primary"
              :disabled="saving || !canClearResults"
              @click="setResultsSelected(false)"
            >
              {{ tr('clearTableResults') }}
            </el-button>
          </div>
        </div>
        <div class="metadata-membership-grid metadata-membership-header">
          <span>{{ tr('tableNameAndComment') }}</span>
          <span>{{ tr('status') }}</span>
        </div>
        <div v-if="filteredMembershipOptions.length" class="metadata-membership-list">
          <el-auto-resizer>
            <template #default="{ height, width }">
              <FixedSizeList
                v-if="height && width"
                ref="membershipList"
                :data="filteredMembershipOptions"
                :total="filteredMembershipOptions.length"
                :item-size="membershipRowHeight"
                :height="height"
                :width="width"
              >
                <template #default="{ data, index, style }">
                  <div class="metadata-membership-grid metadata-membership-row" :style="style">
                    <el-checkbox
                      :model-value="
                        activeTableNames.has(data[index].tableName) ||
                        pendingTableNames.has(data[index].tableName)
                      "
                      :disabled="saving || activeTableNames.has(data[index].tableName)"
                      :aria-label="data[index].tableName"
                      @change="value => setTableSelected(data[index].tableName, value === true)"
                    />
                    <div class="metadata-membership-name">
                      <div :title="data[index].tableName">{{ data[index].tableName }}</div>
                      <div
                        v-if="tableComment(data[index])"
                        class="metadata-secondary"
                        :title="tableComment(data[index])"
                      >
                        {{ tableComment(data[index]) }}
                      </div>
                    </div>
                    <div>
                      <el-tag v-if="activeTableNames.has(data[index].tableName)" size="small">
                        {{ tr('tableAlreadyAdded') }}
                      </el-tag>
                      <span v-else class="metadata-secondary">{{ tr('physicalTableOnly') }}</span>
                    </div>
                  </div>
                </template>
              </FixedSizeList>
            </template>
          </el-auto-resizer>
        </div>
        <el-empty
          v-else
          :image="emptyStateIcons[membershipOptions.length ? 'no-results' : 'no-data']"
          :image-size="72"
          :description="
            tr(membershipOptions.length ? 'noMatchingPhysicalTables' : 'noPhysicalTables')
          "
        />
      </div>

      <el-form
        v-else-if="drawer === 'table' && tableForm"
        label-position="top"
        :disabled="saving"
        @submit.prevent
      >
        <p class="metadata-label">{{ tableForm.tableName }}</p>
        <el-form-item :label="tr('description')">
          <el-input
            v-model="tableForm.description"
            :placeholder="tr('fillIn', { label: tr('description') })"
            type="textarea"
            :rows="5"
            maxlength="4000"
          />
        </el-form-item>
      </el-form>

      <el-form
        v-else-if="drawer === 'field' && fieldForm && editingField"
        label-position="top"
        :disabled="saving"
        @submit.prevent
      >
        <p class="metadata-label">{{ fieldLabel(editingField) }}</p>
        <el-form-item :label="tr('businessName')">
          <el-input
            v-model="fieldForm.businessName"
            :placeholder="tr('businessNamePlaceholder')"
            maxlength="255"
          />
        </el-form-item>
        <el-form-item :label="tr('description')">
          <el-input
            v-model="fieldForm.description"
            type="textarea"
            :rows="5"
            maxlength="4000"
            :placeholder="tr('fillIn', { label: tr('description') })"
          />
        </el-form-item>
        <el-form-item :label="tr('aliases')">
          <el-input
            v-model="fieldForm.aliases"
            maxlength="1000"
            :placeholder="tr('aliasesExample')"
          />
        </el-form-item>
        <el-form-item :label="tr('valueReferences')">
          <div class="metadata-value-references">
            <div
              v-for="(reference, index) in fieldForm.valueReferences"
              :key="index"
              class="metadata-value-reference"
            >
              <el-input
                v-model="reference.value"
                :placeholder="tr('referenceValue')"
                maxlength="255"
              />
              <el-input
                v-model="reference.meaning"
                :placeholder="tr('referenceMeaning')"
                maxlength="255"
              />
              <el-button text @click="fieldForm.valueReferences.splice(index, 1)">{{
                tr('removeReference')
              }}</el-button>
            </div>
            <el-button
              :disabled="fieldForm.valueReferences.length >= 20"
              @click="fieldForm.valueReferences.push({ value: '', meaning: '' })"
              >{{ tr('addReference') }}</el-button
            >
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <span v-if="drawer === 'membership'" class="metadata-membership-count metadata-secondary">
          {{
            tr('tableSelectionCount', {
              total: activeTableNames.size + pendingTableNames.size,
              added: pendingTableNames.size
            })
          }}
        </span>
        <el-button secondary :disabled="saving" @click="drawer = ''">{{
          t('common.cancel')
        }}</el-button>
        <el-button
          v-if="drawer === 'membership'"
          type="primary"
          :disabled="!pendingTableNames.size"
          :loading="saving"
          @click="addTables"
        >
          {{ t('common.sure') }}
        </el-button>
        <el-button
          v-else-if="drawer === 'table' && tableForm"
          type="primary"
          :loading="saving"
          @click="saveTable(tableForm)"
        >
          {{ t('common.save') }}
        </el-button>
        <el-button
          v-else-if="drawer === 'field' && fieldForm"
          type="primary"
          :disabled="fieldForm.valueReferences.some(item => !item.value.trim())"
          :loading="saving"
          @click="saveField(fieldForm)"
        >
          {{ t('common.save') }}
        </el-button>
      </template>
    </el-drawer>
  </section>
</template>

<style scoped lang="less">
@import './datasource-metadata.less';

.metadata-relation-count {
  box-sizing: border-box;
  display: inline-flex;
  align-items: center;
  height: 32px;
  padding-inline: 12px;
}

.metadata-empty-reference {
  color: var(--ed-text-color-secondary);
}

.metadata-value-references {
  width: 100%;
}
.metadata-value-reference {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}

.metadata-heading {
  display: flex;
  align-items: center;
  gap: 12px;
}

.metadata-semantic-panel {
  overflow: hidden;
}

.metadata-table-search {
  width: 280px;
}

.metadata-source-filter {
  width: 160px;
}

.metadata-list-toolbar {
  gap: 12px;
  display: flex;
  align-items: center;
  margin-bottom: 16px;
}

.metadata-semantics {
  display: flex;
  height: 100%;
}

.metadata-field-pane {
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.metadata-overview {
  flex-shrink: 0;
  max-height: 40%;
  overflow: auto;

  > .metadata-description {
    line-height: 22px;
  }
}

.metadata-description-collapsed {
  max-height: 66px;
  overflow: hidden;
}

.metadata-description-toggle {
  height: 22px;
  padding: 0;
  margin-top: 4px;
}

.metadata-field-header {
  flex-shrink: 0;
}

.metadata-virtual-list {
  flex: 1;
  min-height: 0;

  :deep(.ed-table-v2__row-cell .metadata-description) {
    min-width: 0;
    width: fit-content;
    max-width: 100%;
    max-height: 40px;
    overflow: hidden;
    line-height: 20px;
    white-space: nowrap;
    text-overflow: ellipsis;

    > div {
      overflow: hidden;
      white-space: nowrap;
      text-overflow: ellipsis;
    }
  }
}

.metadata-sidebar {
  display: flex;
  flex: 0 0 248px;
  flex-direction: column;
  gap: 8px;
  padding-right: 16px;
  border-right: 1px solid var(--ed-border-color);

  .metadata-heading {
    justify-content: space-between;
  }
}

.metadata-table-row {
  box-sizing: border-box;
  padding-bottom: 4px;
}

.metadata-table-button > * {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.metadata-remove-table {
  position: absolute;
  top: 6px;
  right: 6px;
  display: grid;
  width: 18px;
  height: 18px;
  padding: 0;
  color: var(--ed-color-danger);
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 4px;
  place-items: center;

  &:hover:not(:disabled),
  &:focus-visible {
    background: var(--ed-color-danger-light-9);
  }

  &:disabled {
    cursor: not-allowed;
  }

  .svg-icon {
    width: 12px;
    height: 12px;
  }
}

@media (hover: hover) {
  .metadata-remove-table {
    opacity: 0;
    pointer-events: none;
  }

  .metadata-table-row:hover .metadata-remove-table,
  .metadata-table-row:focus-within .metadata-remove-table {
    opacity: 1;
    pointer-events: auto;
  }
}

.metadata-detail-header,
.metadata-table-actions {
  flex-wrap: wrap;
}

.metadata-table-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  margin-inline-start: auto;

  > .ed-button + .ed-button {
    margin-left: 0;
  }
}

.metadata-membership {
  font-size: 14px;
  line-height: 22px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: 100%;

  > :not(.metadata-membership-list) {
    flex-shrink: 0;
  }
}

.metadata-membership-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 12px;
}

.metadata-membership-grid {
  box-sizing: border-box;
  display: grid;
  grid-template-columns: 32px minmax(0, 1fr) minmax(104px, 28%);
  align-items: center;
  gap: 8px;
  padding: 0 12px;
}

.metadata-membership-header {
  font-size: 14px;
  font-weight: 500;
  line-height: 22px;
  min-height: 42px;
  margin-bottom: -12px;
  background: var(--ed-fill-color-light);
  border-bottom: 1px solid var(--ed-border-color);

  > :first-child {
    grid-column: 2;
  }
}

.metadata-membership-list {
  flex: 1;
  min-height: 156px;
}

.metadata-membership-row {
  border-bottom: 1px solid var(--ed-border-color);
}

.metadata-membership-name {
  font-size: 14px;
  line-height: 22px;

  .metadata-secondary {
    font-size: 12px;
    line-height: 18px;
  }
}

.metadata-membership-name > div {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.metadata-membership-search-icon {
  width: 18px;
  height: 18px;
  flex-shrink: 0;
}

.metadata-membership-count {
  float: left;
  line-height: 32px;
}

.metadata-table-button {
  position: relative;
  box-sizing: border-box;
  display: block;
  width: 100%;
  padding: 8px 30px 8px 36px;
  overflow-wrap: anywhere;
  color: inherit;
  text-align: left;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 4px;

  &:hover,
  &.selected {
    color: var(--ed-color-primary);
    background: var(--ed-color-primary-light-9);
  }
}

.metadata-table-button > .metadata-table-icon {
  position: absolute;
  top: 50%;
  left: 12px;
  display: flex;
  align-items: center;
  width: 16px;
  height: 16px;
  transform: translateY(-50%);
}

.metadata-table-button > .metadata-table-summary {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin-right: -22px;
  margin-top: 6px;
}

.metadata-table-comment {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
}

.metadata-table-field-count {
  flex-shrink: 0;
}

.metadata-detail {
  flex: 1;
  min-width: 0;
  padding-left: 24px;
}

.metadata-physical-comment {
  color: var(--ed-text-color-secondary);
}

.metadata-section {
  margin-top: 12px;
  margin-bottom: 8px;
}

.metadata-field-heading {
  margin-top: 20px;
  padding: 12px 0;
  border-top: 1px solid var(--ed-border-color);
  border-bottom: 1px solid var(--ed-border-color);
}

.metadata-label {
  font-size: 14px;
}
</style>
