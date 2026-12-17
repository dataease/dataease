<script setup lang="ts">
import { inject, type ComputedRef } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import Left from '@/assets/svg/icon_left-alignment_outlined.svg'
import Center from '@/assets/svg/icon_center-alignment_outlined.svg'
import Right from '@/assets/svg/icon_right-alignment_outlined.svg'
import Top from '@/assets/svg/icon_top-align_outlined.svg'
import Middle from '@/assets/svg/icon_vertical-align_outlined.svg'
import Bottom from '@/assets/svg/icon_bottom-align_outlined.svg'
import { metricPositions } from './model'
const props = defineProps<{
  label: string
  caption?: string
  value?: string | number | boolean
  options?: string[]
  kind?: 'radio' | 'count' | 'align' | 'segment' | 'slider' | 'color'
  min?: number
  max?: number
}>()
const emit = defineEmits(['change'])
const { t } = useI18n()
const effect = inject<ComputedRef<'dark' | 'light'>>('metric-board-effect')
const tr = (key: string) => t('chart.mb.' + key)
const horizontal = { start: Left, center: Center, end: Right }
const vertical = { start: Top, center: Middle, end: Bottom }
</script>
<template>
  <div class="mb-line" :data-control="label">
    <span>
      {{ tr(caption || label) }}
    </span>
    <slot>
      <el-radio-group
        :effect="effect"
        v-if="kind === 'radio'"
        :model-value="value"
        size="small"
        @change="v => emit('change', v)"
      >
        <el-radio :effect="effect" v-for="opt in options" :key="opt" :value="opt" :label="opt">{{
          tr(opt)
        }}</el-radio>
      </el-radio-group>
      <el-select
        :effect="effect"
        v-else-if="kind === 'count'"
        size="small"
        :model-value="Number(value)"
        @change="v => emit('change', v)"
      >
        <el-option :value="0" :label="tr('auto')" />
        <el-option
          v-for="n in Math.max(Number(value), max || 6)"
          :key="n"
          :value="n"
          :label="String(n)"
        />
      </el-select>
      <div
        v-else-if="kind === 'align' || kind === 'segment'"
        :class="kind === 'align' ? 'mb-buttons' : 'mb-segments'"
      >
        <button
          v-for="opt in options"
          :key="opt"
          type="button"
          :title="tr(opt)"
          :aria-pressed="value === opt"
          @click="emit('change', opt)"
        >
          <svg
            v-if="opt === 'inherit'"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="2"
            stroke-linecap="round"
          >
            <path d="M10 14l4-4m-6 1L5 14a4 4 0 0 0 5.7 5.7l3-3M16 13l3-3a4 4 0 0 0-5.7-5.7l-3 3" />
          </svg>
          <component
            v-else-if="kind === 'align'"
            :is="(label === 'vertical' ? vertical : horizontal)[opt]"
            class="svg-icon"
          />
          <template v-else>{{ tr(opt) }}</template>
        </button>
      </div>
      <el-select
        v-else-if="options"
        :effect="effect"
        size="small"
        :model-value="value"
        @change="v => emit('change', v)"
      >
        <el-option
          v-for="opt in options"
          :key="opt"
          :label="tr(label === 'position' ? metricPositions[opt] || opt : opt)"
          :value="opt"
        />
      </el-select>
      <el-color-picker
        v-else-if="kind === 'color'"
        :effect="effect"
        size="small"
        is-custom
        :trigger-width="52"
        show-alpha
        :model-value="String(value || '')"
        @change="v => emit('change', v || '')"
      />
      <div v-else-if="max" class="mb-range">
        <el-slider
          :effect="effect"
          v-if="kind === 'slider'"
          :model-value="Number(value)"
          :min="min || 0"
          :max="max"
          size="small"
          @input="v => emit('change', v)"
        />
        <el-input-number
          :effect="effect"
          size="small"
          controls-position="right"
          :model-value="Number(value)"
          :min="min || 0"
          :max="max"
          :precision="0"
          @change="v => emit('change', v ?? props.min ?? 0)"
        />
      </div>
      <el-switch
        :effect="effect"
        v-else
        size="small"
        :model-value="!!value"
        @change="v => emit('change', v)"
      />
    </slot>
  </div>
</template>
<style scoped lang="less">
.mb-line {
  display: grid;
  grid-template-columns: 65px minmax(0, 1fr);
  gap: 6px;
  align-items: center;
  min-height: 28px;
  font-size: 12px;
  line-height: 16px;
  &[data-control='followUnit'],
  &[data-control='innerDivider'],
  &[data-control='bottomDivider'] {
    grid-template-columns: minmax(0, 1fr) auto;
  }
  &[data-control='nameGap'] {
    grid-template-columns: 73px minmax(0, 1fr);
  }
  > span {
    overflow-wrap: anywhere;
  }
  :deep(.ed-switch),
  :deep(.ed-color-picker) {
    justify-self: end;
  }
  :deep(.ed-radio) {
    margin-right: 16px;
  }
  :deep(.ed-radio:last-child) {
    margin-right: 0;
  }
}
.mb-range {
  display: flex;
  align-items: center;
  gap: 12px;
  .ed-slider {
    margin-left: 5px;
    min-width: 0;
  }
  .ed-input-number {
    width: 100%;
    min-width: 0;
  }
  .ed-slider + .ed-input-number {
    flex: 0 0 66px;
  }
}
</style>
