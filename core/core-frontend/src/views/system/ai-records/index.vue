<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import iconClose from '@/assets/svg/icon_close_filled.svg'
import iconInfo from '@/assets/svg/icon_info_filled.svg'
import iconRunning from '@/assets/svg/icon_replace_outlined.svg'
import iconSucceed from '@/assets/svg/icon_succeed_filled.svg'
import iconLogs from '@/assets/svg/icon_sync_logs_outlined.svg'
import iconSearch from '@/assets/svg/icon_search-outline_outlined.svg'
import iconFilter from '@/assets/svg/icon-filter.svg'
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
type DatePreset = '7d' | '30d' | 'today' | 'custom'

const presetDays: Record<Exclude<DatePreset, 'custom'>, number> = {
  '7d': 7,
  '30d': 30,
  today: 1
}

const presetRange = (days: number): DateRange => {
  const today = new Date()
  const first = new Date(today)
  first.setDate(first.getDate() - (days - 1))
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
const draftFilters = ref<AiAuditFilterValues>({})
const appliedFilters = shallowRef<AiAuditFilterValues>({})
const drawerFields = ['feature', 'modelId', 'status', 'modelIdentifier', 'organizationId'] as const
const appliedFilterCount = computed(
  () => drawerFields.filter(field => appliedFilters.value[field]?.trim()).length
)
const showFilters = ref(false)
const keyword = ref('')
const appliedKeyword = shallowRef('')
const datePreset = ref<DatePreset>('7d')
const dateRange = ref<DateRange>(presetRange(7))
const appliedDates = shallowRef(dateBounds(dateRange.value))
const options = shallowRef(emptyOptions)
const sorting = shallowRef<AuditSort>(defaultSort)
const page = ref(1)
const pageSize = ref(20)
const total = ref(0)
const rows = shallowRef<AiAuditSummary[]>([])
const loading = ref(false)
const failed = ref(false)
const activeExecution = ref('')
let request: AbortController | undefined

const openExecution = (id: string) => {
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
        keyword: appliedKeyword.value || undefined,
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
  const dates = dateBounds(dateRange.value)
  const nextKeyword = keyword.value.trim()
  const changed =
    dates.startedFrom !== appliedDates.value.startedFrom ||
    dates.startedBefore !== appliedDates.value.startedBefore ||
    nextKeyword !== appliedKeyword.value
  if (changed) page.value = 1
  appliedDates.value = dates
  appliedKeyword.value = nextKeyword
  void load()
}

const changePreset = (preset: DatePreset) => {
  datePreset.value = preset
  if (preset === 'custom') return
  dateRange.value = presetRange(presetDays[preset])
  query()
}

const openFilters = () => {
  draftFilters.value = { ...appliedFilters.value }
  showFilters.value = true
}

const applyFilters = () => {
  const next = { ...draftFilters.value }
  const changed = drawerFields.some(
    field => (next[field] || '') !== (appliedFilters.value[field] || '')
  )
  if (changed) page.value = 1
  appliedFilters.value = next
  showFilters.value = false
  query()
}

const reset = () => {
  page.value = 1
  datePreset.value = '7d'
  dateRange.value = presetRange(presetDays['7d'])
  keyword.value = ''
  draftFilters.value = {}
  appliedFilters.value = {}
  sorting.value = defaultSort
  table.value?.sort('startedAt', 'descending')
  showFilters.value = false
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
      <div class="ai-records-filters">
        <el-input
          v-model="keyword"
          class="ai-records-search"
          clearable
          :placeholder="tr('search_placeholder')"
          :aria-label="tr('search_placeholder')"
          @change="query"
        >
          <template #prefix>
            <el-icon><iconSearch fill="currentColor" aria-hidden="true" /></el-icon>
          </template>
        </el-input>
        <el-select
          class="ai-records-date-preset"
          :model-value="datePreset"
          :aria-label="tr('date')"
          @change="changePreset"
        >
          <el-option value="7d" :label="tr('date_preset_7d')" />
          <el-option value="30d" :label="tr('date_preset_30d')" />
          <el-option value="today" :label="tr('date_preset_today')" />
          <el-option value="custom" :label="tr('date_preset_custom')" />
        </el-select>
        <el-date-picker
          v-if="datePreset === 'custom'"
          v-model="dateRange"
          class="ai-records-date"
          :aria-label="tr('date')"
          type="daterange"
          :clearable="false"
          unlink-panels
          :start-placeholder="tr('start_date')"
          :end-placeholder="tr('end_date')"
          @change="query"
        />
        <el-button
          class="ai-records-filter-button"
          :plain="!!appliedFilterCount"
          :secondary="!appliedFilterCount"
          :class="{ 'filter-condition-button': appliedFilterCount }"
          :aria-expanded="showFilters"
          @click="openFilters"
        >
          <template #icon><iconFilter fill="currentColor" aria-hidden="true" /></template>
          {{ t('common.filter') + (appliedFilterCount ? `(${appliedFilterCount})` : '') }}
        </el-button>
      </div>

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
                :description="tr('empty')"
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

    <el-drawer
      v-model="showFilters"
      :title="t('common.filter_condition')"
      size="600px"
      direction="rtl"
      modal-class="ai-records-filter-modal"
    >
      <AiAuditFilters v-model="draftFilters" :options="options" />
      <template #footer>
        <el-button secondary @click="reset">{{ tr('reset') }}</el-button>
        <el-button type="primary" @click="applyFilters">{{ tr('query') }}</el-button>
      </template>
    </el-drawer>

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
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 12px;
  padding-bottom: 16px;
}

.ai-records-search {
  width: min(280px, 100%);
}

.ai-records-date-preset {
  width: 132px;
}

.ai-records-date.ed-date-editor {
  width: min(260px, 100%);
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

<style lang="less">
.ai-records-filter-modal {
  .ed-drawer__body {
    padding: 16px 24px 80px !important;
  }
  .ed-drawer__footer {
    padding: 16px 24px;
    height: 64px;
  }
}
</style>
