<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { listAiAudit, type AiAuditSummary } from '@/api/aiAudit'
import SettingPageHeader from '@/views/system/common/SettingPageHeader.vue'
import AiAuditDiagnosticSearch from './AiAuditDiagnosticSearch.vue'
import AiAuditSummaryDrawer from './AiAuditSummaryDrawer.vue'
import { useAuditLabels } from './auditLabels'

const { t } = useI18n()
const { formatTime, formatDuration, statusLabel, statusType, featureLabel, missing } =
  useAuditLabels()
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

const dateRange = ref<DateRange>(recentWeek())
const appliedDates = shallowRef(dateBounds(dateRange.value))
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
      { page: page.value, pageSize: pageSize.value, ...appliedDates.value },
      current.signal
    )
    if (current.signal.aborted) return
    rows.value = result.items
    total.value = result.total
    const lastPage = Math.max(1, Math.ceil(result.total / pageSize.value))
    if (page.value > lastPage) {
      page.value = lastPage
      void load()
    }
  } catch {
    if (current.signal.aborted) return
    rows.value = []
    failed.value = true
  } finally {
    if (!current.signal.aborted) loading.value = false
  }
}

const query = () => {
  appliedDates.value = dateBounds(dateRange.value)
  page.value = 1
  void load()
}

const reset = () => {
  dateRange.value = recentWeek()
  query()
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
        <el-button type="primary" native-type="submit">{{ tr('query') }}</el-button>
        <el-button @click="reset">{{ tr('reset') }}</el-button>
      </form>

      <AiAuditDiagnosticSearch @open="activeExecution = $event" />

      <div v-if="failed" class="ai-records-feedback" role="alert">
        <p>{{ tr('list_failed') }}</p>
        <el-button @click="load">{{ tr('try_again') }}</el-button>
      </div>
      <template v-else>
        <el-table
          v-loading="loading"
          :data="rows"
          row-key="executionId"
          height="100%"
          :empty-text="loading ? tr('loading') : tr('empty')"
        >
          <el-table-column :label="tr('called_at')" min-width="165">
            <template #default="{ row }">{{
              formatTime(row.startedAt ?? row.finishedAt)
            }}</template>
          </el-table-column>
          <el-table-column :label="tr('actor')" min-width="130" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.actorId ?? missing }}
              <div v-if="row.organizationId" class="ai-records-secondary">
                {{ tr('workspace') }} {{ row.organizationId }}
              </div>
            </template>
          </el-table-column>
          <el-table-column :label="tr('feature')" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">
              {{ featureLabel(row) }}
              <div v-if="row.resourceReference" class="ai-records-secondary">
                {{ row.resourceReference }}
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
          <el-table-column :label="tr('duration')" min-width="100">
            <template #default="{ row }">{{ formatDuration(row) }}</template>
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

.ai-records-filters,
.ai-records-date {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.ai-records-filters {
  :deep(.ed-button + .ed-button) {
    margin-left: 0;
  }
}

.ai-records-date {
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
