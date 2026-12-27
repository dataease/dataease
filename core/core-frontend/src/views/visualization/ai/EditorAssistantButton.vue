<script setup lang="ts">
import AssistantMark from '@/assets/svg/icon_ai_filled.svg'
import { useI18n } from '@/hooks/web/useI18n'

defineProps<{ expanded: boolean; controls?: string }>()
const emit = defineEmits<{ click: [] }>()
const { t } = useI18n()
</script>

<template>
  <button
    class="editor-assistant-button"
    :aria-label="t('ai_authoring.assistant')"
    type="button"
    :aria-expanded="expanded"
    :aria-controls="controls"
    :title="t('ai_authoring.assistant')"
    @click="emit('click')"
  >
    <AssistantMark width="20" height="20" aria-hidden="true" />
  </button>
</template>

<style lang="less" scoped>
.editor-assistant-button {
  display: inline-flex;
  flex: none;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  margin-right: 12px;
  padding: 0;
  border: none;
  border-radius: 6px;
  background: transparent;
  cursor: pointer;

  &:hover,
  &:focus-visible,
  &[aria-expanded='true'] {
    background: rgb(255 255 255 / 12%);
  }
}
</style>
