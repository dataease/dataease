<script setup lang="ts">
import { computed } from 'vue'
import type { AiAuditFilterOptions, AiAuditFilterValues } from '@/api/aiAudit'
import { useI18n } from '@/hooks/web/useI18n'
import { useAuditLabels } from './auditLabels'

const props = defineProps<{ options: AiAuditFilterOptions; showAdvanced: boolean }>()
const filters = defineModel<AiAuditFilterValues>({ required: true })
const { t } = useI18n()
const { statusLabel, featureName } = useAuditLabels()
const tr = (key: string) => t(`ai_records.${key}`)

const modelOptions = computed(() =>
  props.options.models.map(({ id, label, modelIdentifier, deleted }) => {
    const model = label ?? id
    return {
      id,
      label: deleted ? t('ai_records.deleted_model', { model }) : model,
      searchLabel: modelIdentifier ? `${model} ${modelIdentifier}` : model
    }
  })
)
const selectedModelLabel = computed(
  () =>
    modelOptions.value.find(option => option.id === filters.value.modelId)?.label ??
    filters.value.modelId
)

const textFields = ['actorName', 'actorAccount', 'resourceName', 'resourceId'] as const
const textLabels = {
  actorName: 'actor_name',
  actorAccount: 'actor_account',
  resourceName: 'resource_name',
  resourceId: 'resource_id'
} as const
</script>

<template>
  <div class="audit-filter-row">
    <div class="audit-filter-date">
      <span class="audit-date-label">{{ tr('date') }}</span>
      <slot name="date" />
    </div>
    <el-select
      v-model="filters.feature"
      :aria-label="tr('feature')"
      :placeholder="tr('all_features')"
      clearable
      filterable
    >
      <el-option
        v-for="feature in options.features"
        :key="feature"
        :label="featureName(feature)"
        :value="feature"
      />
    </el-select>
    <el-select
      v-model="filters.modelId"
      :aria-label="tr('model')"
      :placeholder="tr('all_models')"
      clearable
      filterable
    >
      <template #label>
        <span>{{ selectedModelLabel }}</span>
      </template>
      <el-option
        v-for="option in modelOptions"
        :key="option.id"
        :label="option.searchLabel"
        :value="option.id"
      >
        <span>{{ option.label }}</span>
      </el-option>
    </el-select>
    <el-select
      v-model="filters.status"
      :aria-label="tr('status')"
      :placeholder="tr('all_statuses')"
      clearable
    >
      <el-option
        v-for="status in options.statuses"
        :key="status"
        :label="statusLabel(status)"
        :value="status"
      />
    </el-select>
    <div v-show="showAdvanced" id="ai-audit-more-filters" class="audit-filter-advanced">
      <el-input
        v-for="field in textFields"
        :key="field"
        v-model="filters[field]"
        :aria-label="tr(textLabels[field])"
        :placeholder="tr(textLabels[field])"
        :maxlength="field === 'resourceId' ? 24 : 256"
        clearable
      />
      <el-select
        v-if="options.organizations.length || filters.organizationId"
        v-model="filters.organizationId"
        :aria-label="tr('workspace')"
        :placeholder="tr('all_workspaces')"
        clearable
        filterable
      >
        <el-option
          v-for="option in options.organizations"
          :key="option.id"
          :label="option.id === 'global' ? tr('global_workspace') : option.label ?? option.id"
          :value="option.id"
        />
      </el-select>
    </div>
    <div class="audit-filter-actions">
      <slot name="actions" />
    </div>
  </div>
</template>

<style scoped>
.audit-filter-row {
  display: grid;
  grid-template-columns: clamp(326px, 25%, 366px) 1fr 1.35fr 0.85fr max-content;
  align-items: center;
  gap: 12px;
}

.audit-filter-date {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.audit-date-label {
  flex: none;
  font-size: 14px;
  color: var(--ed-text-color-regular);
}

.audit-filter-row :deep(.ed-select),
.audit-filter-advanced > :deep(.ed-input) {
  width: 100%;
  min-width: 0;
}

.audit-filter-actions {
  grid-area: 1 / 5;
}

.audit-filter-advanced {
  display: grid;
  grid-column: 1 / -1;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 144px), 1fr));
  gap: 12px;
}

@container (width < 1240px) {
  .audit-filter-row {
    grid-template-columns: minmax(236px, 1.5fr) 1fr 1.15fr 0.8fr max-content;
    gap: 8px;
  }

  .audit-date-label {
    display: none;
  }
}

@container (width < 960px) {
  .audit-filter-row {
    grid-template-columns: minmax(244px, 1.4fr) minmax(0, 1fr) minmax(0, 1.2fr) minmax(0, 0.9fr);
    gap: 12px;
  }

  .audit-filter-actions {
    grid-area: auto / 1 / auto / -1;
    justify-self: end;
    max-width: 100%;
  }
}

@container (width < 680px) {
  .audit-filter-row {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .audit-filter-date {
    grid-column: 1 / -1;
  }
}

@container (width < 400px) {
  .audit-filter-row {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
