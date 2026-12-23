<script setup lang="ts">
import { computed } from 'vue'
import type { AiAuditFilterOptions, AiAuditFilterValues } from '@/api/aiAudit'
import { useI18n } from '@/hooks/web/useI18n'
import { useAuditLabels } from './auditLabels'

const props = defineProps<{ options: AiAuditFilterOptions }>()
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
</script>

<template>
  <div class="audit-filter-fields">
    <div class="audit-filter-field">
      <span class="audit-filter-label">{{ tr('feature') }}</span>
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
    </div>
    <div class="audit-filter-field">
      <span class="audit-filter-label">{{ tr('model') }}</span>
      <el-select
        v-model="filters.modelId"
        :aria-label="tr('model')"
        :placeholder="tr('all_models')"
        clearable
        filterable
      >
        <template #label>
          <span
            :title="[selectedModel?.label, selectedModel?.detail].filter(Boolean).join(' · ')"
            >{{ selectedModel?.label ?? filters.modelId }}</span
          >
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
    </div>
    <div class="audit-filter-field">
      <span class="audit-filter-label">{{ tr('status') }}</span>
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
    </div>
    <div class="audit-filter-field">
      <span class="audit-filter-label">{{ t('ai_service.identifier') }}</span>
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
    </div>
    <div v-if="options.organizations.length || filters.organizationId" class="audit-filter-field">
      <span class="audit-filter-label">{{ tr('workspace') }}</span>
      <el-select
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
  </div>
</template>

<style scoped>
.audit-filter-fields {
  display: grid;
  gap: 16px;
}

.audit-filter-field {
  display: grid;
  gap: 8px;
  min-width: 0;
}

.audit-filter-label {
  color: var(--ed-text-color-regular);
  font-size: 14px;
  line-height: 22px;
}

.audit-filter-fields :deep(.ed-select) {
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
</style>
