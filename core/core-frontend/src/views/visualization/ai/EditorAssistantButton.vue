<script setup lang="ts">
import aiIcon from '@/assets/svg/dv-ai.svg'
import { useI18n } from '@/hooks/web/useI18n'

defineProps<{ expanded: boolean; controls?: string }>()
const emit = defineEmits<{ click: [] }>()
const { t } = useI18n()
</script>

<template>
  <button
    class="editor-assistant-button"
    type="button"
    :aria-expanded="expanded"
    :aria-controls="controls"
    :title="t('ai_authoring.assistant')"
    @click="emit('click')"
  >
    <ai-icon class="assistant-icon" aria-hidden="true" />
    {{ t('ai_authoring.assistant') }}
  </button>
</template>

<style lang="less" scoped>
.editor-assistant-button {
  height: 32px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 0 10px;
  border: 1px solid #6377a0;
  border-radius: 4px;
  background: transparent;
  color: #cfddff;
  font: inherit;
  font-size: 13px;
  white-space: nowrap;
  cursor: pointer;

  &:hover,
  &:focus-visible {
    border-color: #82a8ff;
    background: #1c2940;
  }

  &[aria-expanded='true'] {
    border-color: #82a8ff;
    background: #243d73;
  }
}

.assistant-icon {
  width: 16px;
  height: 16px;
  flex: none;

  :deep(rect) {
    fill: #7456f1;
  }
}
</style>
