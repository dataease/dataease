<script setup lang="ts">
import { useI18n } from '@/hooks/web/useI18n'
import DatasetMark from '@/assets/svg/ai-authoring-dataset.svg'
import ChartMark from '@/assets/svg/ai-authoring-chart.svg'
import CloseIcon from '@/assets/svg/icon_close_outlined.svg'

defineProps<{ kind: 'chart' | 'dataset'; label: string; removable?: boolean }>()
const emit = defineEmits<{ remove: [] }>()
const { t } = useI18n('ai_authoring')
</script>

<template>
  <span class="context-chip" :title="label">
    <component :is="kind === 'dataset' ? DatasetMark : ChartMark" aria-hidden="true" />
    <span>{{ label }}</span>
    <button
      v-if="removable"
      type="button"
      :aria-label="t('chat.remove', { name: label })"
      @click="emit('remove')"
    >
      <CloseIcon aria-hidden="true" />
    </button>
  </span>
</template>

<style scoped lang="less">
.context-chip {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  max-width: 100%;
  min-width: 0;
  height: 24px;
  padding: 0 6px;
  margin-right: 4px;
  border-radius: 6px;
  background: var(--chip-bg, rgb(31 35 41 / 10%));
  color: var(--text);
  font-weight: 400;
  line-height: 22px;
  vertical-align: middle;

  > span {
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }

  svg {
    flex: none;
    width: 14px;
    height: 14px;
  }

  button {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    padding: 1px;
    cursor: pointer;
    border: 0;
    border-radius: 4px;
    background: transparent;
    color: var(--muted);

    &:hover,
    &:focus-visible {
      background: var(--control-hover, rgb(31 35 41 / 12%));
    }

    svg {
      width: 12px;
      height: 12px;
      fill: currentColor;
    }
  }
}
</style>
