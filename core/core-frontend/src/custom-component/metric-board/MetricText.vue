<script setup lang="ts">
import { inject, type ComputedRef } from 'vue'
import Bold from '@/assets/svg/icon_bold_outlined.svg'
import Italic from '@/assets/svg/icon_italic_outlined.svg'
import { useI18n } from '@/hooks/web/useI18n'
import type { TextStyle } from './model'
defineProps<{
  text: TextStyle
  italic?: boolean
  hideColor?: boolean
  labelOnly?: boolean
  max?: number
}>()
const emit = defineEmits(['change'])
const { t } = useI18n()
const effect = inject<ComputedRef<'dark' | 'light'>>('metric-board-effect')
</script>
<template>
  <div class="mb-buttons mb-text">
    <el-color-picker
      v-if="!hideColor"
      :effect="effect"
      is-custom
      :trigger-width="52"
      size="small"
      show-alpha
      :model-value="text.color"
      @change="v => emit('change', 'color', v || '')"
    />
    <el-input-number
      :effect="effect"
      size="small"
      controls-position="right"
      :precision="0"
      :min="8"
      :max="max || 60"
      :model-value="text.size"
      @change="v => emit('change', 'size', v ?? text.size)"
    />
    <button
      v-if="!labelOnly"
      type="button"
      :aria-label="t('chart.mb.bold')"
      :title="t('chart.mb.bold')"
      :aria-pressed="!!text.bold"
      @click="emit('change', 'bold', !text.bold)"
    >
      <Bold class="svg-icon" />
    </button>
    <button
      v-if="italic"
      type="button"
      :aria-label="t('chart.mb.italic')"
      :title="t('chart.mb.italic')"
      :aria-pressed="!!text.italic"
      @click="emit('change', 'italic', !text.italic)"
    >
      <Italic class="svg-icon" />
    </button>
  </div>
</template>
<style scoped lang="less">
.mb-text .ed-input-number {
  flex: 1;
  min-width: 0;
  :deep(.ed-input__wrapper) {
    padding-right: 30px;
    padding-left: 4px;
  }
  :deep(.ed-input__inner) {
    padding: 0;
  }
}
</style>
