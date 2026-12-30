<script setup lang="ts">
import { computed, inject, type ComputedRef } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import MetricColor from './MetricColor.vue'
import Control from './MetricControl.vue'
import { defaults, type BoardAttr, type MetricFrame } from './model'

const props = defineProps<{
  styleConfig: BoardAttr
  section: 'layout' | 'primary' | 'sub'
  frame: MetricFrame
  grouped?: boolean
}>()
const emit = defineEmits(['render'])
const { t } = useI18n()
const effect = inject<ComputedRef<'dark' | 'light'>>('metric-board-effect')
const isCard = computed(() => props.section === 'layout')
const paddingCaption = computed(() => {
  if (isCard.value) return 'cardPadding'
  if (props.section === 'sub') return 'subPadding'
  return props.grouped ? 'mainPadding' : 'metricPadding'
})
const filled = computed(() => !!props.frame.background)
// 关闭填充时画布背景为空，面板仍需回显已保存的颜色
const fillColor = computed(
  () =>
    props.frame.background ||
    props.styleConfig[props.section]?.background ||
    (isCard.value ? props.styleConfig.layout?.savedBackground : undefined)
)
function change(
  key: 'padding' | 'radius' | 'background' | 'backgroundEnabled',
  value: number | string | boolean
) {
  const config = props.styleConfig
  const section = props.section
  const raw = (config[section] ??= {})
  // 旧看板仅在有背景时默认留白，首次编辑填充前固定原来的布局
  if (section === 'sub' && (key === 'background' || key === 'backgroundEnabled'))
    raw.padding ??= props.frame.padding
  if (section === 'layout' && key === 'backgroundEnabled') {
    const layout = config.layout
    if (value && !layout.background) layout.radius ??= defaults.layout.radius
    if (layout.savedBackground) {
      layout.background ||= layout.savedBackground
      delete layout.savedBackground
    }
  }
  if (key === 'background' && value === '') {
    delete raw.background
    raw.backgroundEnabled = true
  } else Object.assign(raw, { [key]: value })
  emit('render')
}
</script>
<template>
  <el-form
    class="mb-decoration"
    :class="{ 'is-disabled': !filled }"
    :disabled="!filled"
    size="small"
    @submit.prevent
  >
    <div class="mb-fill-color">
      <el-checkbox
        :effect="effect"
        size="small"
        :disabled="false"
        :model-value="filled"
        @change="v => change('backgroundEnabled', !!v)"
        >{{ t(isCard ? 'chart.mb.cardBackground' : 'chart.mb.background') }}</el-checkbox
      >
      <metric-color :model-value="fillColor" @change="v => change('background', v)" />
    </div>
    <!-- 数字输入框仅在挂载时设置 aria-disabled，切换填充时同步刷新圆角控件 -->
    <control
      :key="filled ? 'enabled' : 'disabled'"
      label="radius"
      kind="slider"
      :max="32"
      :value="frame.radius"
      @change="v => change('radius', v)"
    />
  </el-form>
  <control
    label="padding"
    :caption="paddingCaption"
    kind="slider"
    :max="32"
    :value="frame.padding"
    @change="v => change('padding', v)"
  />
</template>
<style scoped lang="less">
.mb-decoration {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  gap: 8px 12px;
  .mb-line {
    flex: 1 0 120px;
  }
  :deep(.ed-slider) {
    order: 1;
    margin-right: 5px;
    margin-left: 0;
  }
  &.is-disabled :deep(.ed-form-item__label) {
    color: var(--ed-disabled-text-color, #8f959e) !important;
  }
}
.mb-fill-color {
  display: grid;
  justify-items: start;
  gap: 8px;
  .ed-checkbox {
    margin-right: 0;
  }
  :deep(.ed-color-picker) {
    margin-left: 22px;
  }
}
</style>
