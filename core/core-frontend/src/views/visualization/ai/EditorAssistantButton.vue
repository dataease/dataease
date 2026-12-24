<script setup lang="ts">
import AssistantMark from '@/assets/svg/icon_ai_filled.svg'
import aiIcon from '@/assets/svg/dv-ai.svg'
import { useI18n } from '@/hooks/web/useI18n'

defineProps<{ expanded: boolean; controls?: string; compact?: boolean }>()
const emit = defineEmits<{ click: [] }>()
const { t } = useI18n()
</script>

<template>
  <button
    class="editor-assistant-button"
    :class="{ compact }"
    :aria-label="t('ai_authoring.assistant')"
    type="button"
    :aria-expanded="expanded"
    :aria-controls="controls"
    :title="t('ai_authoring.assistant')"
    @click="emit('click')"
  >
    <AssistantMark v-if="compact" width="20" height="20" aria-hidden="true" />
    <template v-else>
      <ai-icon class="assistant-icon" aria-hidden="true" />
      {{ t('ai_authoring.assistant') }}
    </template>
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

  &.compact {
    flex: none;
    width: 28px;
    height: 28px;
    margin-right: 12px;
    padding: 0;
    border: none;
    border-radius: 6px;
    background: transparent;

    &:hover,
    &:focus-visible {
      background: rgb(255 255 255 / 12%);
    }
  }

  &:hover,
  &:focus-visible {
    border-color: #82a8ff;
    background: #1c2940;
  }

  &:not(.compact)[aria-expanded='true'] {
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
