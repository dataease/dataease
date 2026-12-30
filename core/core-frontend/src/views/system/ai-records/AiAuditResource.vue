<script setup lang="ts">
import { computed } from 'vue'
import type { AiAuditResource } from '@/api/aiAudit'
import iconDataset from '@/assets/svg/icon_dataset.svg'
import iconDatabase from '@/assets/svg/icon_database.svg'
import { useI18n } from '@/hooks/web/useI18n'

const props = defineProps<{ type: 'dataset' | 'datasource'; resource: AiAuditResource }>()
const { t } = useI18n()
const prefix = computed(() =>
  props.resource.status === 'UNSAVED'
    ? ''
    : t('ai_records.resource_prefix', { type: t(`auth.${props.type}`) })
)
const label = computed(() => {
  const { status, id, path } = props.resource
  const identifier = id ?? '—'
  switch (status) {
    case 'AVAILABLE':
      return path || identifier
    case 'UNSAVED':
      return t('ai_records.unsaved_dataset')
    case 'DELETED':
      return t('ai_records.deleted_resource', { id: identifier })
    case 'FORBIDDEN':
      return t('ai_records.forbidden_resource', { id: identifier })
    default:
      return identifier
  }
})
</script>

<template>
  <div class="ai-audit-resource" :title="prefix + label">
    <component
      :is="type === 'dataset' ? iconDataset : iconDatabase"
      class="ai-audit-resource-icon"
      viewBox="0 0 24 24"
      aria-hidden="true"
    />
    <span v-if="prefix" class="ai-audit-resource-prefix">{{ prefix }}</span>
    <!-- 从左侧省略目录，保留末级名称和路径原有的字符顺序。 -->
    <span class="ai-audit-resource-path" dir="rtl"
      ><bdi dir="ltr">{{ label }}</bdi></span
    >
  </div>
</template>

<style scoped lang="less">
.ai-audit-resource {
  display: flex;
  max-width: 100%;
  min-width: 0;
  align-items: center;
}

.ai-audit-resource-icon {
  width: 16px;
  height: 16px;
  margin-right: 4px;
  flex: none;
}

.ai-audit-resource-prefix {
  white-space: pre;
}

.ai-audit-resource-path {
  overflow: hidden;
  text-align: left;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
