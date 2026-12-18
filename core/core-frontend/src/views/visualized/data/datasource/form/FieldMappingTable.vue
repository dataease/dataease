<script lang="tsx" setup>
import { computed } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'

const props = defineProps<{
  targetFields: string[]
  sourceColumns: string[]
  mapping: Record<string, string>
  fieldTypes?: Record<string, string>
}>()

const emit = defineEmits(['change'])

const { t } = useI18n()

const rows = computed(() =>
  (props.targetFields || []).map(name => ({ name, source: props.mapping?.[name] || '' }))
)

const usedByOther = (source: string, target: string) => {
  return Object.entries(props.mapping || {}).some(
    ([key, value]) => key !== target && value === source
  )
}

const statusLabel = (row: { name: string; source: string }) => {
  if (!row.source) return t('data_source.append_unmatched')
  return row.source === row.name
    ? t('data_source.append_same_match')
    : t('data_source.append_confirmed_mapping')
}

const statusClass = (row: { name: string; source: string }) => {
  if (!row.source) return 'error'
  return row.source === row.name ? '' : 'info'
}

const setSource = (name: string, val: string) => {
  emit('change', name, val || '')
}
</script>

<template>
  <div class="mapping-table-scroll">
    <table class="mapping-table">
      <thead>
        <tr>
          <th>{{ t('data_source.append_target_field') }}</th>
          <th>{{ t('data_source.append_field_type') }}</th>
          <th>{{ t('data_source.append_source_column') }}</th>
          <th>{{ t('data_source.append_match_result') }}</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.name" :class="{ 'row-error': !row.source }">
          <td>{{ row.name }}</td>
          <td class="field-type">{{ fieldTypes?.[row.name] || '' }}</td>
          <td class="select-cell">
            <el-select
              :model-value="row.source"
              :placeholder="t('data_source.append_select_source')"
              clearable
              filterable
              size="small"
              class="mapping-select"
              @update:model-value="val => setSource(row.name, val)"
            >
              <el-option
                v-for="col in sourceColumns"
                :key="col"
                :label="col"
                :value="col"
                :disabled="usedByOther(col, row.name)"
              />
            </el-select>
          </td>
          <td>
            <span class="field-status" :class="statusClass(row)">
              {{ statusLabel(row) }}
            </span>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style lang="less" scoped>
.mapping-table-scroll {
  max-height: 320px;
  border: 1px solid #dee0e3;
  border-radius: 4px;
  overflow: auto;
  scrollbar-gutter: stable;
}

.mapping-table {
  border-collapse: separate;
  border-spacing: 0;
  width: 100%;
  white-space: nowrap;
  text-align: left;
  font-size: 13px;
}

.mapping-table th {
  position: sticky;
  top: 0;
  z-index: 1;
  background: #f5f6f7;
  color: #646a73;
  font-weight: 400;
  padding: 10px 12px;
  border-bottom: 1px solid #dee0e3;
}

.mapping-table td {
  padding: 9px 12px;
  height: 40px;
  border-bottom: 1px solid #dee0e3;
}

.mapping-table td:nth-child(3) {
  width: 38%;
  min-width: 250px;
}

.mapping-select {
  width: 100%;
}

.field-type {
  color: #1f2329;
}

.row-error .field-type,
.row-error td:first-child {
  color: #d83931;
}

.field-status {
  color: #8f959e;
  font-size: 13px;
}

.field-status.error {
  color: #d83931;
}

.field-status.info {
  color: #3370ff;
}
</style>
