<script setup lang="ts">
import type { AiAuditFilterOptions, AiAuditFilterValues } from '@/api/aiAudit'
import { useI18n } from '@/hooks/web/useI18n'
import { useAuditLabels } from './auditLabels'

defineProps<{ options: AiAuditFilterOptions }>()
const filters = defineModel<AiAuditFilterValues>({ required: true })
const { t } = useI18n()
const { statusLabel, featureName } = useAuditLabels()
const tr = (key: string) => t(`ai_records.${key}`)

const textFilters = ['actorName', 'actorAccount', 'resourceName', 'resourceId'] as const
const textLabels = {
  actorName: 'actor_name',
  actorAccount: 'actor_account',
  resourceName: 'resource_name',
  resourceId: 'resource_id'
} as const
</script>

<template>
  <label v-for="field in textFilters" :key="field" class="audit-filter">
    <span>{{ tr(textLabels[field]) }}</span>
    <el-input
      v-model="filters[field]"
      :aria-label="tr(textLabels[field])"
      :maxlength="field === 'resourceId' ? 24 : 256"
      clearable
    />
  </label>
  <label v-if="options.organizations.length || filters.organizationId" class="audit-filter">
    <span>{{ tr('workspace') }}</span>
    <el-select v-model="filters.organizationId" :aria-label="tr('workspace')" clearable filterable>
      <el-option
        v-for="option in options.organizations"
        :key="option.id"
        :label="option.id === 'global' ? tr('global_workspace') : option.label ?? option.id"
        :value="option.id"
      />
    </el-select>
  </label>
  <label class="audit-filter">
    <span>{{ tr('feature') }}</span>
    <el-select v-model="filters.feature" :aria-label="tr('feature')" clearable filterable>
      <el-option
        v-for="feature in options.features"
        :key="feature"
        :label="featureName(feature)"
        :value="feature"
      />
    </el-select>
  </label>
  <label class="audit-filter">
    <span>{{ tr('model') }}</span>
    <el-select v-model="filters.modelId" :aria-label="tr('model')" clearable filterable>
      <el-option
        v-for="option in options.models"
        :key="option.id"
        :label="option.label ?? option.id"
        :value="option.id"
      />
    </el-select>
  </label>
  <label class="audit-filter">
    <span>{{ tr('status') }}</span>
    <el-select v-model="filters.status" :aria-label="tr('status')" clearable>
      <el-option
        v-for="status in options.statuses"
        :key="status"
        :label="statusLabel(status)"
        :value="status"
      />
    </el-select>
  </label>
</template>

<style scoped>
.audit-filter {
  display: grid;
  width: min(152px, 100%);
  gap: 6px;
  font-size: 14px;
}
</style>
