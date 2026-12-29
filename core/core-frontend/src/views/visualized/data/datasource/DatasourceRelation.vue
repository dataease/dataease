<script setup lang="ts">
import { emptyStateIcons } from '@/utils/emptyStateIcons'
import icon_edit_outlined from '@/assets/svg/icon_edit_outlined.svg'
import icon_delete_trash_outlined from '@/assets/svg/icon_delete-trash_outlined.svg'
import icon_add_outlined from '@/assets/svg/icon_add_outlined.svg'
import { computed, h, onMounted, reactive, ref, watch } from 'vue'
import { ElMessageBox } from 'element-plus-secondary'
import { timestampFormatDate } from '@/views/visualized/data/dataset/form/util'
import GridTable from '@/components/grid-table/src/GridTable.vue'
import DatasourceMetadataAi from './DatasourceMetadataAi.vue'
import { useI18n } from '@/hooks/web/useI18n'
import {
  getTableField,
  listDatasourceTables,
  type PhysicalField,
  type PhysicalTable
} from '@/api/datasource'
import {
  listDatasourceRelations,
  removeDatasourceRelation,
  saveDatasourceRelation,
  type Relation
} from '@/api/datasourceRelation'

const props = defineProps<{ datasourceId: string; datasourceName: string; canManage: boolean }>()
const tableFilter = defineModel<string>('tableFilter', { required: true })
const { t } = useI18n()
const { t: tr } = useI18n('datasourceMetadata')

const relations = ref<Relation[]>([])
const tables = ref<PhysicalTable[]>([])
const fieldsByTable = reactive(new Map<string, PhysicalField[]>())
const loadingFields = reactive(new Set<string>())
const loading = ref(false)
const loadFailed = ref(false)
const saving = ref(false)
const drawer = ref(false)
const query = ref('')
const statusFilter = ref('')
const currentPage = ref(1)
const pageSize = ref(10)
const loadingTables = ref(false)

const cardinalities = ['ONE_TO_ONE', 'ONE_TO_MANY', 'MANY_TO_ONE', 'MANY_TO_MANY'] as const
const joinTypes = ['LEFT', 'INNER', 'RIGHT', 'FULL'] as const
const newRelation = (): Relation => ({
  name: '',
  leftTable: '',
  rightTable: '',
  conditions: [{ leftField: '', rightField: '' }],
  cardinality: 'MANY_TO_ONE',
  joinType: 'LEFT',
  description: '',
  confirmed: true,
  valid: true,
  missingReferences: []
})
const relation = ref(newRelation())
const linked = (row: Relation, table: string) => row.leftTable === table || row.rightTable === table
const filteredRelations = computed(() => {
  const keyword = query.value.trim().toLowerCase()
  return relations.value.filter(
    row =>
      (!tableFilter.value || linked(row, tableFilter.value)) &&
      (!statusFilter.value || row.confirmed === (statusFilter.value === 'confirmed')) &&
      [row.name, row.leftTable, row.rightTable].some(value => value.toLowerCase().includes(keyword))
  )
})
const pagination = computed(() => ({
  currentPage: currentPage.value,
  pageSize: pageSize.value,
  total: filteredRelations.value.length
}))
const pagedRelations = computed(() => {
  const start = (currentPage.value - 1) * pageSize.value
  return filteredRelations.value.slice(start, start + pageSize.value)
})

watch([query, tableFilter, statusFilter, pageSize], () => {
  currentPage.value = 1
})
watch(
  () => filteredRelations.value.length,
  total => {
    currentPage.value = Math.min(currentPage.value, Math.max(1, Math.ceil(total / pageSize.value)))
  }
)

const tableOptions = computed(() => Array.from(new Set(tables.value.map(table => table.tableName))))
const relationValid = computed(() => {
  const { name, leftTable, rightTable, conditions } = relation.value
  const leftFields = fieldsByTable.get(leftTable)
  const rightFields = fieldsByTable.get(rightTable)
  return (
    !!name.trim() &&
    !!leftFields &&
    !!rightFields &&
    conditions.length > 0 &&
    conditions.every(
      condition =>
        leftFields.some(field => field.originName === condition.leftField) &&
        rightFields.some(field => field.originName === condition.rightField)
    )
  )
})

const containmentHints = computed(() => {
  if (!relationValid.value) return []
  const draft = relation.value
  const pairs = (row: Relation, reverse = false) =>
    new Map(
      row.conditions.map(condition => {
        const left = reverse ? condition.rightField : condition.leftField
        const right = reverse ? condition.leftField : condition.rightField
        return [
          JSON.stringify([left, right]),
          `${draft.leftTable}.${left} = ${draft.rightTable}.${right}`
        ]
      })
    )
  const current = pairs(draft)
  return relations.value.flatMap(row => {
    if (row.id === draft.id) return []
    const same = row.leftTable === draft.leftTable && row.rightTable === draft.rightTable
    const reversed = row.leftTable === draft.rightTable && row.rightTable === draft.leftTable
    if (!same && !reversed) return []
    const existing = pairs(row, !same)
    if (existing.size === current.size) return []
    const more = current.size > existing.size
    const larger = more ? current : existing
    const smaller = more ? existing : current
    if (![...smaller.keys()].every(key => larger.has(key))) return []
    const extra = [...larger].filter(([key]) => !smaller.has(key)).map(([, label]) => label)
    return [
      tr(more ? 'moreConditions' : 'fewerConditions', {
        name: row.name,
        pairs: extra.join(' AND ')
      })
    ]
  })
})

// Returning to a running task can start a refresh before the initial list request settles.
let listRequest = 0
const refreshRelations = async (request: number) => {
  const { data } = await listDatasourceRelations(props.datasourceId)
  if (request === listRequest) relations.value = data
}

const load = async () => {
  const request = ++listRequest
  loading.value = true
  loadFailed.value = false
  try {
    const [, tablesLoaded] = await Promise.all([refreshRelations(request), loadTables()])
    if (request === listRequest && !tablesLoaded) loadFailed.value = true
  } catch {
    if (request === listRequest) loadFailed.value = true
  } finally {
    if (request === listRequest) loading.value = false
  }
}

const loadFields = async (tableName: string) => {
  if (
    !tableName ||
    fieldsByTable.has(tableName) ||
    loadingFields.has(tableName) ||
    !tables.value.some(table => table.tableName === tableName)
  )
    return
  loadingFields.add(tableName)
  try {
    const { data } = await getTableField({ datasourceId: props.datasourceId, tableName })
    fieldsByTable.set(tableName, data)
  } catch {
    // The shared request interceptor displays the error.
  } finally {
    loadingFields.delete(tableName)
  }
}

onMounted(load)

// An AI refresh can replace the table request while the user is opening the drawer.
let pendingRelation: Relation | undefined
const loadTables = async () => {
  const request = listRequest
  loadingTables.value = true
  try {
    const { data } = await listDatasourceTables({ datasourceId: props.datasourceId })
    if (request !== listRequest) return false
    tables.value = data
    if (pendingRelation) showRelation(pendingRelation)
    return true
  } catch {
    return false
  } finally {
    if (request === listRequest) {
      pendingRelation = undefined
      loadingTables.value = false
    }
  }
}

const runSave = async (action: () => Promise<unknown>) => {
  if (saving.value) return
  saving.value = true
  try {
    await action()
    drawer.value = false
    await load()
  } catch {
    // The shared request interceptor displays the error.
  } finally {
    saving.value = false
  }
}

const openRelation = (row?: Relation) => {
  if (loadingTables.value || saving.value) return
  pendingRelation = row
    ? { ...row, conditions: row.conditions.map(condition => ({ ...condition })) }
    : newRelation()
  void loadTables()
}

const showRelation = (draft: Relation) => {
  fieldsByTable.clear()
  relation.value = draft
  drawer.value = true
  void loadFields(relation.value.leftTable)
  void loadFields(relation.value.rightTable)
}

const changeRelationTable = (side: 'left' | 'right') => {
  const fieldKey = side === 'left' ? 'leftField' : 'rightField'
  relation.value.conditions.forEach(condition => (condition[fieldKey] = ''))
  void loadFields(side === 'left' ? relation.value.leftTable : relation.value.rightTable)
}

const saveRelation = (row: Relation) =>
  runSave(() => saveDatasourceRelation(props.datasourceId, row))

const removeRelation = async (row: Relation) => {
  if (!row.id) return
  const id = row.id
  try {
    await ElMessageBox.confirm(
      h(
        'span',
        { style: { display: 'inline-block', marginTop: '8px' } },
        tr('removeRelationPrompt', { name: row.name })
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
  await runSave(async () => {
    await removeDatasourceRelation(props.datasourceId, id)
    if (pendingRelation?.id === id) pendingRelation = undefined
  })
}

const fieldType = (field: PhysicalField) => field.fieldType || field.type
const fieldLabel = (field: PhysicalField) =>
  [field.originName, fieldType(field)].filter(Boolean).join(' · ')
</script>

<template>
  <section v-loading="loading" class="metadata-panel">
    <el-empty
      v-if="loadFailed"
      :image="emptyStateIcons['load-failed']"
      :description="tr('loadFailed')"
    >
      <el-button @click="load">{{ tr('retry') }}</el-button>
    </el-empty>
    <template v-else>
      <div class="metadata-toolbar">
        <el-input v-model="query" clearable :placeholder="tr('search')" />
        <el-select v-model="tableFilter" clearable filterable :placeholder="tr('allTables')">
          <el-option v-for="table in tableOptions" :key="table" :label="table" :value="table" />
        </el-select>
        <el-select v-model="statusFilter" clearable :placeholder="tr('allSources')">
          <el-option :label="tr('confirmed')" value="confirmed" />
          <el-option :label="tr('pending')" value="pending" />
        </el-select>
        <div v-if="canManage" class="metadata-actions">
          <el-button secondary :disabled="saving" :loading="loadingTables" @click="openRelation()">
            {{ tr('addRelation') }}
          </el-button>
          <DatasourceMetadataAi
            :datasource-id="datasourceId"
            :datasource-name="datasourceName"
            kind="RELATION"
            @refresh="load"
          />
        </div>
      </div>
      <div class="metadata-list-table">
        <grid-table
          :pagination="pagination"
          :table-data="pagedRelations"
          :empty-desc="tr('noRelations')"
          :is-search="!!(query.trim() || tableFilter || statusFilter)"
          @current-change="currentPage = $event"
          @size-change="pageSize = $event"
        >
          <el-table-column :label="tr('relationName')" min-width="150">
            <template #default="{ row }"
              ><el-tooltip
                effect="dark"
                placement="top"
                popper-class="metadata-content-tooltip"
                :content="[row.name, row.description].filter(Boolean).join('\n')"
                ><div class="metadata-fixed-cell">
                  <strong>{{ row.name }}</strong>
                  <div class="metadata-secondary">{{ row.description }}</div>
                </div></el-tooltip
              ></template
            >
          </el-table-column>
          <el-table-column :label="tr('tables')" min-width="135">
            <template #default="{ row }"
              ><el-tooltip
                effect="dark"
                placement="top"
                popper-class="metadata-content-tooltip"
                :content="[row.leftTable, row.rightTable].join('\n')"
                ><div class="metadata-fixed-cell">
                  <div>{{ row.leftTable }}</div>
                  <div class="metadata-secondary">{{ row.rightTable }}</div>
                </div></el-tooltip
              ></template
            >
          </el-table-column>
          <el-table-column :label="tr('conditions')" min-width="160">
            <template #default="{ row }"
              ><el-tooltip
                effect="dark"
                placement="top"
                popper-class="metadata-content-tooltip"
                :content="
                  row.conditions.map(item => item.leftField + ' = ' + item.rightField).join(' AND ')
                "
                ><div class="metadata-fixed-cell">
                  {{
                    row.conditions
                      .map(item => item.leftField + ' = ' + item.rightField)
                      .join(' AND ')
                  }}
                </div></el-tooltip
              ></template
            >
          </el-table-column>
          <el-table-column :label="tr('cardinalityAndJoin')" min-width="140">
            <template #default="{ row }"
              ><div class="metadata-fixed-cell">
                <div>{{ tr(row.cardinality) }}</div>
                <div class="metadata-secondary">{{ tr(row.joinType) }}</div>
              </div></template
            >
          </el-table-column>
          <el-table-column :label="tr('relationSource')" min-width="140">
            <template #default="{ row }"
              ><div class="metadata-fixed-cell">
                <el-tag :type="row.confirmed ? 'success' : 'warning'">
                  {{ tr(row.confirmed ? 'confirmed' : 'pending') }}
                </el-tag>
                <div v-if="!row.valid" class="metadata-relation-status">
                  <el-tag type="danger">{{ tr('invalidRelation') }}</el-tag>
                  <div
                    v-for="missing in row.missingReferences"
                    :key="JSON.stringify(missing)"
                    class="metadata-secondary metadata-description"
                  >
                    {{
                      tr(missing.fieldName ? 'missingField' : 'missingTable', {
                        table: missing.tableName,
                        field: missing.fieldName || ''
                      })
                    }}
                  </div>
                </div>
              </div></template
            >
          </el-table-column>
          <el-table-column :label="tr('updateTime')" min-width="170">
            <template #default="{ row }">{{
              row.updateTime ? timestampFormatDate(row.updateTime) : '-'
            }}</template>
          </el-table-column>
          <el-table-column v-if="canManage" :label="tr('actions')" width="100">
            <template #default="{ row }">
              <el-tooltip effect="dark" :content="tr('edit')" placement="top"
                ><el-button
                  text
                  type="primary"
                  :disabled="saving || loadingTables"
                  @click="openRelation(row)"
                  :aria-label="tr('edit')"
                  ><template #icon
                    ><Icon name="icon_edit_outlined"
                      ><icon_edit_outlined class="svg-icon" /></Icon></template></el-button
              ></el-tooltip>
              <el-tooltip effect="dark" :content="tr('remove')" placement="top"
                ><el-button
                  text
                  type="primary"
                  :disabled="saving"
                  @click="removeRelation(row)"
                  :aria-label="tr('remove')"
                  ><template #icon
                    ><Icon name="icon_delete-trash_outlined"
                      ><icon_delete_trash_outlined class="svg-icon" /></Icon></template></el-button
              ></el-tooltip>
            </template>
          </el-table-column>
        </grid-table>
      </div>
    </template>

    <el-drawer
      :model-value="drawer"
      :title="tr(relation.id ? 'relation' : 'addRelation')"
      size="min(720px, 100%)"
      :close-on-click-modal="!saving"
      :close-on-press-escape="!saving"
      :show-close="!saving"
      @update:model-value="
        visible => {
          if (!visible) drawer = false
        }
      "
    >
      <el-form label-position="top" :disabled="saving" @submit.prevent>
        <el-form-item :label="tr('relationName')" required>
          <el-input
            v-model="relation.name"
            :placeholder="tr('fillIn', { label: tr('relationName') })"
            maxlength="255"
          />
        </el-form-item>
        <div class="metadata-columns">
          <el-form-item :label="tr('leftTable')" required>
            <el-select
              v-model="relation.leftTable"
              filterable
              @change="changeRelationTable('left')"
            >
              <el-option v-for="table in tables" :key="table.tableName" :value="table.tableName" />
            </el-select>
          </el-form-item>
          <el-form-item :label="tr('rightTable')" required>
            <el-select
              v-model="relation.rightTable"
              filterable
              @change="changeRelationTable('right')"
            >
              <el-option v-for="table in tables" :key="table.tableName" :value="table.tableName" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item :label="tr('conditions')" required>
          <div
            v-for="(condition, index) in relation.conditions"
            :key="index"
            class="metadata-condition"
          >
            <el-select
              v-model="condition.leftField"
              filterable
              :placeholder="tr('leftField')"
              :loading="loadingFields.has(relation.leftTable)"
              @visible-change="visible => visible && loadFields(relation.leftTable)"
            >
              <el-option
                v-for="field in fieldsByTable.get(relation.leftTable)"
                :key="field.originName"
                :value="field.originName"
                :label="fieldLabel(field)"
              />
            </el-select>
            <span>=</span>
            <el-select
              v-model="condition.rightField"
              filterable
              :placeholder="tr('rightField')"
              :loading="loadingFields.has(relation.rightTable)"
              @visible-change="visible => visible && loadFields(relation.rightTable)"
            >
              <el-option
                v-for="field in fieldsByTable.get(relation.rightTable)"
                :key="field.originName"
                :value="field.originName"
                :label="fieldLabel(field)"
              />
            </el-select>
            <el-tooltip effect="dark" :content="tr('remove')" placement="top">
              <el-button
                text
                :disabled="relation.conditions.length === 1"
                :aria-label="tr('remove')"
                @click="relation.conditions.splice(index, 1)"
                ><template #icon
                  ><Icon name="icon_delete-trash_outlined"
                    ><icon_delete_trash_outlined class="svg-icon" /></Icon
                ></template>
              </el-button>
            </el-tooltip>
          </div>
          <el-button
            text
            type="primary"
            :disabled="relation.conditions.length >= 100"
            @click="relation.conditions.push({ leftField: '', rightField: '' })"
          >
            <template #icon>
              <Icon name="icon_add_outlined"><icon_add_outlined class="svg-icon" /></Icon>
            </template>
            {{ tr('addCondition') }}
          </el-button>
        </el-form-item>
        <el-alert
          v-for="(hint, index) in containmentHints"
          :key="index"
          :title="hint"
          type="warning"
          :closable="false"
          style="margin-bottom: 16px; overflow-wrap: anywhere"
        />
        <div class="metadata-columns">
          <el-form-item :label="tr('cardinality')" required>
            <el-select v-model="relation.cardinality">
              <el-option
                v-for="value in cardinalities"
                :key="value"
                :value="value"
                :label="tr(value)"
              />
            </el-select>
          </el-form-item>
          <el-form-item :label="tr('joinType')" required>
            <el-select v-model="relation.joinType">
              <el-option
                v-for="value in joinTypes"
                :key="value"
                :value="value"
                :label="tr(value)"
              />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item :label="tr('description')">
          <el-input
            v-model="relation.description"
            :placeholder="tr('fillIn', { label: tr('description') })"
            type="textarea"
            :rows="3"
            maxlength="4000"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button secondary :disabled="saving" @click="drawer = false">{{
          t('common.cancel')
        }}</el-button>
        <el-button
          type="primary"
          :disabled="!relationValid"
          :loading="saving"
          @click="saveRelation(relation)"
        >
          {{ t('common.save') }}
        </el-button>
      </template>
    </el-drawer>
  </section>
</template>

<style scoped lang="less">
@import './datasource-metadata.less';

.metadata-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
}

.metadata-condition {
  display: flex;
  align-items: center;
  gap: 8px;

  > span {
    flex: none;
    color: var(--N600, #646a73);
    font-size: 14px;
    line-height: 22px;
  }

  :deep(.ed-select) {
    flex: 1 1 0;
    min-width: 0;
  }
}

.metadata-toolbar {
  flex-wrap: wrap;
  margin-bottom: 16px;

  > .ed-input,
  > .ed-select {
    width: 160px;
  }
}

.metadata-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  margin-inline-start: auto;
}

.metadata-columns {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.metadata-condition {
  width: 100%;
  margin-bottom: 8px;
}

.metadata-relation-status {
  margin-top: 4px;
}
</style>
