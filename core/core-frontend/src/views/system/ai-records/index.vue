<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import iconClose from '@/assets/svg/icon_close_filled.svg'
import iconInfo from '@/assets/svg/icon_info_filled.svg'
import iconRunning from '@/assets/svg/icon_replace_outlined.svg'
import iconSucceed from '@/assets/svg/icon_succeed_filled.svg'
import iconLogs from '@/assets/svg/icon_sync_logs_outlined.svg'
import iconSearch from '@/assets/svg/icon_search-outline_outlined.svg'
import iconChevron from '@/assets/svg/icon_down_outlined.svg'
import iconNumber from '@/assets/svg/icon_number_outlined.svg'
import { useI18n } from '@/hooks/web/useI18n'
import EmptyBackground from '@/components/empty-background/src/EmptyBackground.vue'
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
import AiAuditResource from './AiAuditResource.vue'
import AiAuditSummaryDrawer from './AiAuditSummaryDrawer.vue'
import { useAuditLabels } from './auditLabels'

const { t } = useI18n()
const {
  formatTime,
  formatDuration,
  formatTokenUsage,
  modelLabel,
  secondaryIdentifier,
  statusLabel,
  statusType,
  stageLabel,
  executionReason,
  featureLabel,
  missing
} = useAuditLabels()
const tr = (key: string) => t(`ai_records.${key}`)

const statusIcons = {
  success: iconSucceed,
  danger: iconClose,
  primary: iconRunning,
  warning: iconInfo,
  info: iconInfo
}
const actorContext = (row: AiAuditSummary) =>
  [row.actorName && row.actorAccount, row.organizationName ?? row.organizationId]
    .filter(Boolean)
    .join(' · ')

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
  modelIdentifiers: [],
  statuses: []
}

const table = ref<{ sort: (prop: string, order: string) => void }>()
const filters = ref<AiAuditFilterValues>({})
const appliedFilters = shallowRef<AiAuditFilterValues>({})
const showAdvanced = ref(false)
const showLookup = ref(false)
const advancedFields = [
  'modelIdentifier',
  'actorName',
  'actorAccount',
  'resourceName',
  'resourceId',
  'organizationId'
] as const
const filterFields = ['feature', 'modelId', 'status', ...advancedFields] as const
const appliedAdvancedCount = computed(
  () => advancedFields.filter(field => appliedFilters.value[field]?.trim()).length
)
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

const openExecution = (id: string) => {
  showLookup.value = false
  activeExecution.value = id
}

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
  const dates = dateBounds((dateRange.value ??= recentWeek()))
  const changed =
    dates.startedFrom !== appliedDates.value.startedFrom ||
    dates.startedBefore !== appliedDates.value.startedBefore ||
    filterFields.some(key => (filters.value[key] || '') !== (appliedFilters.value[key] || ''))
  if (changed) page.value = 1
  appliedDates.value = dates
  appliedFilters.value = { ...filters.value }
  void load()
}

const reset = () => {
  page.value = 1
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
        <AiAuditFilters v-model="filters" :options="options" :show-advanced="showAdvanced">
          <template #date>
            <el-date-picker
              v-model="dateRange"
              class="ai-records-date"
              :aria-label="tr('date')"
              type="daterange"
              :clearable="false"
              unlink-panels
              :start-placeholder="tr('start_date')"
              :end-placeholder="tr('end_date')"
            />
          </template>
          <template #actions>
            <div class="ai-records-filter-actions">
              <el-button type="primary" native-type="submit" :loading="loading">
                <template #icon><iconSearch fill="currentColor" aria-hidden="true" /></template>
                {{ tr('query') }}
              </el-button>
              <el-button @click="reset">{{ tr('reset') }}</el-button>
              <el-button
                link
                type="primary"
                class="ai-records-more"
                :aria-expanded="showAdvanced"
                aria-controls="ai-audit-more-filters"
                @click="showAdvanced = !showAdvanced"
              >
                {{ tr('more_filters') }}
                <span v-if="appliedAdvancedCount" class="ai-records-filter-count">
                  {{ appliedAdvancedCount }}
                </span>
                <el-icon class="ai-records-chevron" aria-hidden="true">
                  <iconChevron fill="currentColor" />
                </el-icon>
              </el-button>
              <div class="ai-records-lookup">
                <el-popover
                  v-model:visible="showLookup"
                  trigger="click"
                  placement="bottom-end"
                  :width="400"
                  :popper-style="{ maxWidth: 'calc(100vw - 24px)' }"
                  :persistent="false"
                >
                  <template #reference>
                    <el-button link type="primary" :aria-expanded="showLookup">
                      <template #icon
                        ><iconNumber fill="currentColor" aria-hidden="true"
                      /></template>
                      {{ t('ai_audit_diagnostic.lookup') }}
                    </el-button>
                  </template>
                  <AiAuditDiagnosticSearch @open="openExecution" />
                </el-popover>
              </div>
            </div>
          </template>
        </AiAuditFilters>
      </form>

      <div v-if="failed" class="ai-records-feedback" role="alert">
        <p>{{ tr('list_failed') }}</p>
        <el-button @click="load">{{ tr('try_again') }}</el-button>
      </div>
      <template v-else>
        <div class="ai-records-table">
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
          >
            <template #empty>
              <span v-if="loading">{{ tr('loading') }}</span>
              <empty-background
                v-else
                :description="t('data_set.relevant_content_found')"
                img-type="no-results"
                :image-size="125"
              />
            </template>
            <el-table-column
              prop="startedAt"
              :label="tr('called_at')"
              min-width="156"
              sortable="custom"
              :sort-orders="['ascending', 'descending']"
            >
              <template #default="{ row }">{{
                formatTime(row.startedAt ?? row.finishedAt)
              }}</template>
            </el-table-column>
            <el-table-column :label="tr('actor_workspace')" min-width="122">
              <template #default="{ row }">
                <div class="ai-records-item">
                  <span :title="row.actorName ?? row.actorAccount ?? row.actorId ?? undefined">
                    {{ row.actorName ?? row.actorAccount ?? row.actorId ?? missing }}
                  </span>
                  <span
                    v-if="actorContext(row)"
                    class="ai-records-secondary"
                    :title="actorContext(row)"
                  >
                    {{ actorContext(row) }}
                  </span>
                </div>
              </template>
            </el-table-column>
            <el-table-column :label="tr('feature_resource')" min-width="240">
              <template #default="{ row }">
                <div class="ai-records-item">
                  <span :title="featureLabel(row)">{{ featureLabel(row) }}</span>
                  <AiAuditResource
                    v-if="row.dataset || row.datasource"
                    class="ai-records-secondary"
                    :type="row.dataset ? 'dataset' : 'datasource'"
                    :resource="row.dataset || row.datasource"
                  />
                  <span
                    v-else-if="row.resourceName || row.resourceId || row.resourceReference"
                    class="ai-records-secondary"
                    :title="row.resourceName ?? row.resourceId ?? row.resourceReference"
                  >
                    {{ row.resourceName ?? row.resourceId ?? row.resourceReference }}
                  </span>
                </div>
              </template>
            </el-table-column>
            <el-table-column prop="modelName" :label="tr('model')" min-width="142">
              <template #default="{ row }">
                <div class="ai-records-item">
                  <span v-if="row.status === 'REJECTED'">{{ tr('no_execution') }}</span>
                  <template v-else>
                    <span :title="modelLabel(row)">{{ modelLabel(row) }}</span>
                    <span
                      v-if="secondaryIdentifier(row)"
                      class="ai-records-secondary"
                      :title="row.modelIdentifier"
                    >
                      {{ row.modelIdentifier }}
                    </span>
                    <span class="ai-records-secondary">
                      {{ t('ai_records.list_tokens', { value: formatTokenUsage(row.tokenUsage) }) }}
                    </span>
                  </template>
                </div>
              </template>
            </el-table-column>
            <el-table-column
              prop="durationMillis"
              :label="tr('result_duration')"
              min-width="210"
              sortable="custom"
              :sort-orders="['ascending', 'descending']"
            >
              <template #default="{ row }">
                <div class="ai-records-item">
                  <span v-if="row.status" class="ai-records-status">
                    <el-icon
                      size="16"
                      :color="`var(--ed-color-${statusType(row.status)})`"
                      aria-hidden="true"
                    >
                      <component :is="statusIcons[statusType(row.status)]" fill="currentColor" />
                    </el-icon>
                    {{ statusLabel(row.status) }}
                  </span>
                  <span v-else>{{ missing }}</span>
                  <span v-if="executionReason(row)" class="ai-records-reason">
                    <template
                      v-if="row.status !== 'PARTIAL' && stageLabel(row.taskDiagnostics?.stage)"
                      >{{ stageLabel(row.taskDiagnostics.stage) }} ·
                    </template>
                    {{ executionReason(row) }}
                  </span>
                  <span
                    v-if="row.status !== 'REJECTED' && row.durationMillis != null"
                    class="ai-records-secondary"
                  >
                    {{ formatDuration(row) }}
                  </span>
                </div>
              </template>
            </el-table-column>
            <el-table-column :label="tr('actions')" width="76" fixed="right">
              <template #default="{ row }">
                <el-tooltip effect="dark" :content="tr('detail')" placement="top">
                  <el-button
                    text
                    :aria-label="tr('detail')"
                    @click="openExecution(row.executionId)"
                  >
                    <template #icon><iconLogs fill="currentColor" aria-hidden="true" /></template>
                  </el-button>
                </el-tooltip>
              </template>
            </el-table-column>
          </el-table>
        </div>
        <el-pagination
          v-if="total > 0"
          class="ai-records-pagination"
          background
          :current-page="page"
          :page-size="pageSize"
          :page-sizes="[10, 20, 50]"
          :total="total"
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
  overflow-y: auto;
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
}

.ai-records-filters {
  container-type: inline-size;
  display: grid;
  gap: 12px;
  padding-bottom: 16px;
}

.ai-records-filter-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;

  :deep(.ed-button + .ed-button) {
    margin-left: 0;
  }
}

.ai-records-more {
  padding-inline: 4px 0;
}

.ai-records-lookup {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-inline-start: 4px;

  &::before {
    height: 16px;
    border-inline-start: 1px solid var(--ed-border-color);
    content: '';
  }
}

@container (width < 1240px) {
  .ai-records-filter-actions > .ed-button:not(.is-link) {
    min-width: 0;
    padding-inline: 10px;
  }
}

@container (width < 420px) {
  .ai-records-lookup {
    flex-basis: 100%;
    margin-inline-start: 0;

    &::before {
      display: none;
    }
  }
}

.ai-records-chevron {
  margin-inline-start: 4px;
}

.ai-records-more[aria-expanded='false'] .ai-records-chevron {
  transform: rotate(180deg);
}

.ai-records-filter-count {
  min-width: 18px;
  padding: 0 4px;
  margin-inline-start: 6px;
  border-radius: 9px;
  background: var(--ed-color-primary-light-9);
  font-size: 12px;
  line-height: 18px;
  font-variant-numeric: tabular-nums;
}

.ai-records-date.ed-date-editor {
  flex: 1;
  min-width: 0;
  width: 100%;
}

.ai-records-table {
  flex: 1;
  min-height: 192px;
  min-width: 0;
  overflow: hidden;
}

.ai-records-pagination {
  flex-wrap: wrap;
  justify-content: flex-end;
  margin-top: 10px;
}

.ai-records-item > span {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ai-records-item > .ai-records-status {
  display: flex;
  align-items: center;
  gap: 8px;
}

.ai-records-item > .ai-records-reason {
  color: var(--ed-text-color-regular);
  font-size: 12px;
  white-space: normal;
  overflow-wrap: anywhere;
}

.ai-records-secondary {
  color: var(--ed-text-color-secondary);
  font-size: 12px;
}

.ai-records-feedback {
  align-self: center;
  margin: auto;
  text-align: center;
}
</style>
