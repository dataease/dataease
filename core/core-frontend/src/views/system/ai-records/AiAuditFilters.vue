<script setup lang="ts">
import { computed } from 'vue'
import type { AiAuditFilterOptions, AiAuditFilterValues } from '@/api/aiAudit'
import { useI18n } from '@/hooks/web/useI18n'
import { useAuditLabels } from './auditLabels'

const props = defineProps<{ options: AiAuditFilterOptions; showAdvanced: boolean }>()
const filters = defineModel<AiAuditFilterValues>({ required: true })
const { t } = useI18n()
const { statusLabel, featureName, formatTime } = useAuditLabels()
const tr = (key: string) => t(`ai_records.${key}`)

const modelOptions = computed(() => {
  const deletionTimes = new Map<string, string[]>()
  for (const { label, deleted, deletedAt } of props.options.models) {
    if (!deleted || !label) continue
    const times = deletionTimes.get(label) ?? []
    times.push(deletedAt ? formatTime(deletedAt) : '')
    deletionTimes.set(label, times)
  }
  return props.options.models.map(({ id, label, modelIdentifier, deleted, deletedAt }) => {
    const model = label ?? id
    const suffix = deleted ? tr('deleted_model_suffix') : ''
    const times = deletionTimes.get(model)
    let detail = ''
    if (deleted && times?.length > 1) {
      const time = deletedAt ? formatTime(deletedAt) : ''
      detail =
        time && times.indexOf(time) === times.lastIndexOf(time)
          ? t('ai_records.deleted_at', { time })
          : `ID ${id}`
    }
    return {
      id,
      model,
      suffix,
      label: model + suffix,
      modelIdentifier: modelIdentifier !== model ? modelIdentifier : null,
      detail,
      searchLabel: modelIdentifier ? `${model} ${modelIdentifier}` : model
    }
  })
})
const selectedModel = computed(() =>
  modelOptions.value.find(option => option.id === filters.value.modelId)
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
        <span :title="[selectedModel?.label, selectedModel?.detail].filter(Boolean).join(' · ')">{{
          selectedModel?.label ?? filters.modelId
        }}</span>
      </template>
      <el-option
        v-for="option in modelOptions"
        :key="option.id"
        class="audit-model-option"
        :label="option.searchLabel"
        :value="option.id"
      >
        <span class="audit-model-line" :title="option.label">
          <span>{{ option.model }}</span
          >{{ option.suffix }}
        </span>
        <span
          v-if="option.modelIdentifier || option.detail"
          class="audit-model-line audit-model-detail"
        >
          <span v-if="option.modelIdentifier" :title="option.modelIdentifier">{{
            option.modelIdentifier
          }}</span>
          <span v-if="option.detail" class="audit-model-time">{{ option.detail }}</span>
        </span>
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
      <el-select
        v-model="filters.modelIdentifier"
        :aria-label="t('ai_service.identifier')"
        :placeholder="t('ai_service.identifier')"
        clearable
        filterable
      >
        <el-option
          v-for="identifier in options.modelIdentifiers"
          :key="identifier"
          :label="identifier"
          :value="identifier"
          :title="identifier"
          class="audit-identifier-option"
        />
      </el-select>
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

.audit-model-option {
  height: auto;
  padding-block: 6px;
  line-height: 20px;
}

.audit-model-line {
  display: flex;
  max-width: min(360px, 75vw);
}

.audit-model-line > span,
.audit-identifier-option {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.audit-identifier-option {
  max-width: min(400px, 90vw);
}

.audit-model-detail {
  gap: 8px;
  font-size: 12px;
  color: var(--ed-text-color-secondary);
}

.audit-model-time {
  flex: none;
}

.audit-filter-actions {
  grid-area: 1 / 5;
}

.audit-filter-advanced {
  display: grid;
  grid-column: 1 / -1;
  grid-template-columns: minmax(0, 1.3fr) repeat(2, minmax(0, 0.8fr)) repeat(2, minmax(0, 1.4fr));
  grid-auto-flow: column;
  grid-auto-columns: minmax(0, 1fr);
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
  .audit-filter-advanced {
    grid-template-columns: repeat(3, minmax(0, 1fr));
    grid-auto-flow: row;
  }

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
  .audit-filter-advanced {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .audit-filter-row {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .audit-filter-date {
    grid-column: 1 / -1;
  }
}

@container (width < 400px) {
  .audit-filter-row,
  .audit-filter-advanced {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
