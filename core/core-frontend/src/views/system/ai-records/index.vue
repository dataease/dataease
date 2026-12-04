<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import {
  listAiAudit,
  type AiAuditFilterOptions,
  type AiAuditFilterValues,
  type AiAuditSearch,
  type AiAuditSummary
} from '@/api/aiAudit'
import AiAuditFilters from './AiAuditFilters.vue'
import SettingPageHeader from '@/views/system/common/SettingPageHeader.vue'
import AiAuditDiagnosticSearch from './AiAuditDiagnosticSearch.vue'
import AiAuditSummaryDrawer from './AiAuditSummaryDrawer.vue'
import { useAuditLabels } from './auditLabels'

const { t } = useI18n()
const {
  formatTime,
  formatDuration,
  formatTokenUsage,
  statusLabel,
  statusType,
  featureLabel,
  missing
} = useAuditLabels()
const tr = (key: string) => t(`ai_records.${key}`)

type DateRange = [Date, Date]

const recentWeek = (): DateRange => {
  const today = new Date()
  const first = new Date(today)
  first.setDate(first.getDate() - 6)
  return [first, today]
}

const dateBounds = ([first, last]: DateRange) => {
  const start = new Date(first.getFullYear(), first.getMonth(), first.getDate())
  const end = new Date(last.getFullYear(), last.getMonth(), last.getDate() + 1)
  return { startedFrom: start.getTime(), startedBefore: end.getTime() }
}

type AuditSort = Required<Pick<AiAuditSearch, 'sortBy' | 'sortDirection'>>
const defaultSort: AuditSort = { sortBy: 'time', sortDirection: 'desc' }
const emptyOptions: AiAuditFilterOptions = {
  organizations: [],
  features: [],
  models: [],
  statuses: []
}

const table = ref<{ sort: (prop: string, order: string) => void }>()
const filters = ref<AiAuditFilterValues>({})
const appliedFilters = shallowRef<AiAuditFilterValues>({})
const options = shallowRef(emptyOptions)
const sorting = shallowRef<AuditSort>(defaultSort)
const dateRange = ref<DateRange | null>(recentWeek())
const appliedDates = shallowRef(dateBounds(dateRange.value ?? recentWeek()))
const page = ref(1)
const pageSize = ref(20)
const total = ref(0)
const rows = shallowRef<AiAuditSummary[]>([])
const loading = ref(false)
const failed = ref(false)
const activeExecution = ref('')
let request: AbortController | undefined

const load = async () => {
  request?.abort()
  const current = new AbortController()
  request = current
  loading.value = true
  failed.value = false
  try {
    const result = await listAiAudit(
      {
        page: page.value,
        pageSize: pageSize.value,
        ...appliedDates.value,
        ...appliedFilters.value,
        ...sorting.value
      },
      current.signal
    )
    if (current.signal.aborted) return
    rows.value = result.items
    options.value = result.options
    total.value = result.total
    const lastPage = Math.max(1, Math.ceil(result.total / pageSize.value))
    if (page.value > lastPage) {
      page.value = lastPage
      void load()
    }
  } catch {
    if (current.signal.aborted) return
    rows.value = []
    options.value = emptyOptions
    failed.value = true
  } finally {
    if (!current.signal.aborted) loading.value = false
  }
}

const query = () => {
  appliedDates.value = dateBounds((dateRange.value ??= recentWeek()))
  appliedFilters.value = { ...filters.value }
  page.value = 1
  void load()
}

const reset = () => {
  dateRange.value = recentWeek()
  filters.value = {}
  sorting.value = defaultSort
  table.value?.sort('startedAt', 'descending')
  query()
}

const changeSort = ({ prop, order }: { prop: string; order: string }) => {
  const next: AuditSort = {
    sortBy: prop === 'durationMillis' ? 'duration' : 'time',
    sortDirection: order === 'ascending' ? 'asc' : 'desc'
  }
  if (next.sortBy === sorting.value.sortBy && next.sortDirection === sorting.value.sortDirection) {
    return
  }
  sorting.value = next
  page.value = 1
  void load()
}

const changePage = (next: number) => {
  if (page.value === next) return
  page.value = next
  void load()
}

const changePageSize = (next: number) => {
  pageSize.value = next
  page.value = 1
  void load()
}

onMounted(load)
onBeforeUnmount(() => request?.abort())
</script>

<template>
  <section class="ai-records-page">
    <SettingPageHeader class="ai-records-header">
      <template #title
        ><h1>{{ t('ai_service.records') }}</h1></template
      >
    </SettingPageHeader>

    <div class="ai-records-card" :aria-busy="loading">
      <form class="ai-records-filters" @submit.prevent="query">
        <label class="ai-records-date">
          <span>{{ tr('date') }}</span>
          <el-date-picker
            v-model="dateRange"
            type="daterange"
            :clearable="false"
            unlink-panels
            :start-placeholder="tr('start_date')"
            :end-placeholder="tr('end_date')"
          />
        </label>
        <AiAuditFilters v-model="filters" :options="options" />
        <div class="ai-records-filter-actions">
          <el-button type="primary" native-type="submit">{{ tr('query') }}</el-button>
          <el-button @click="reset">{{ tr('reset') }}</el-button>
        </div>
      </form>

      <AiAuditDiagnosticSearch @open="activeExecution = $event" />

      <div v-if="failed" class="ai-records-feedback" role="alert">
        <p>{{ tr('list_failed') }}</p>
        <el-button @click="load">{{ tr('try_again') }}</el-button>
      </div>
      <template v-else>
        <el-table
          ref="table"
          v-loading="loading"
          :default-sort="{
            prop: sorting.sortBy === 'duration' ? 'durationMillis' : 'startedAt',
            order: sorting.sortDirection === 'asc' ? 'ascending' : 'descending'
          }"
          @sort-change="changeSort"
          :data="rows"
          row-key="executionId"
          height="100%"
          :empty-text="loading ? tr('loading') : tr('empty')"
        >
          <el-table-column
            prop="startedAt"
            :label="tr('called_at')"
            min-width="165"
            sortable="custom"
            :sort-orders="['ascending', 'descending']"
          >
            <template #default="{ row }">{{
              formatTime(row.startedAt ?? row.finishedAt)
            }}</template>
          </el-table-column>
          <el-table-column :label="tr('actor')" min-width="130" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.actorName ?? row.actorAccount ?? row.actorId ?? missing }}
              <div v-if="row.actorName && row.actorAccount" class="ai-records-secondary">
                {{ row.actorAccount }}
              </div>
              <div v-if="row.organizationId" class="ai-records-secondary">
                {{ row.organizationName ?? row.organizationId }}
              </div>
            </template>
          </el-table-column>
          <el-table-column :label="tr('feature')" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">
              {{ featureLabel(row) }}
              <div
                v-if="row.resourceName || row.resourceId || row.resourceReference"
                class="ai-records-secondary"
              >
                {{ row.resourceName ?? row.resourceId ?? row.resourceReference }}
              </div>
            </template>
          </el-table-column>
          <el-table-column
            prop="modelIdentifier"
            :label="tr('model')"
            min-width="130"
            show-overflow-tooltip
          >
            <template #default="{ row }">{{
              row.modelIdentifier ?? row.modelId ?? missing
            }}</template>
          </el-table-column>
          <el-table-column :label="tr('status')" min-width="105">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" effect="light">{{
                statusLabel(row.status)
              }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column
            prop="durationMillis"
            :label="tr('duration')"
            min-width="100"
            sortable="custom"
            :sort-orders="['ascending', 'descending']"
          >
            <template #default="{ row }">{{ formatDuration(row) }}</template>
          </el-table-column>
          <el-table-column :label="tr('tokens')" min-width="115" show-overflow-tooltip>
            <template #default="{ row }">{{ formatTokenUsage(row.tokenUsage) }}</template>
          </el-table-column>
          <el-table-column :label="tr('actions')" width="110" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="activeExecution = row.executionId">{{
                tr('detail')
              }}</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination
          class="ai-records-pagination"
          :current-page="page"
          :page-size="pageSize"
          :page-sizes="[10, 20, 50]"
          :total="total"
          :pager-count="5"
          layout="total, prev, pager, next, sizes"
          @current-change="changePage"
          @size-change="changePageSize"
        />
      </template>
    </div>

    <AiAuditSummaryDrawer
      v-if="activeExecution"
      :key="activeExecution"
      :execution-id="activeExecution"
      @close="activeExecution = ''"
    />
  </section>
</template>

<style scoped lang="less">
@import '@/views/system/common/setting-layout.less';

.ai-records-page {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  min-width: 0;
  gap: 12px;
  background: var(--ed-bg-color-page);
}

.ai-records-header h1 {
  .setting-page-title();
  margin: 0;
}

.ai-records-card {
  .setting-card();
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
  min-width: 0;
  gap: 16px;
}

.ai-records-filters {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px;
}

.ai-records-filter-actions {
  display: flex;
  gap: 8px;

  :deep(.ed-button + .ed-button) {
    margin-left: 0;
  }
}

.ai-records-date {
  display: grid;
  gap: 6px;
  font-size: 14px;
  min-width: 0;
  max-width: 100%;

  :deep(.ed-date-editor) {
    max-width: 100%;
    width: 260px;
  }
}

.ai-records-card :deep(.ed-table) {
  flex: 1;
}

.ai-records-pagination {
  align-self: stretch;
  justify-content: flex-end;
  flex-wrap: wrap;
}

.ai-records-secondary {
  color: var(--ed-text-color-secondary);
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ai-records-feedback {
  align-self: center;
  margin: auto;
  text-align: center;
}
</style>
