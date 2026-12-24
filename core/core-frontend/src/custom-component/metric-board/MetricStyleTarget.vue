<script setup lang="ts">
import { computed, inject, type ComputedRef } from 'vue'
import { ElMessageBox } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import Control from './MetricControl.vue'
import { label, styleFields, uid, type MetricScope, type Appearance, type BoardAttr } from './model'

const props = defineProps<{
  modelValue: string
  fields: Axis[]
  scopeId: MetricScope
  config: BoardAttr
  section: keyof Appearance
  part?: string
}>()
const emit = defineEmits(['update:modelValue', 'reset'])
const { t } = useI18n()
const tr = (key: string) => t('chart.mb.' + key)
const effect = inject<ComputedRef<'dark' | 'light'>>('metric-board-effect')
const scope = computed(() => props.modelValue === props.scopeId)
const scopeLabel = computed(() =>
  tr(props.scopeId === 'all' ? 'all' : props.scopeId === 'main' ? 'allMain' : 'allSub')
)
const selectedFields = computed(() => styleFields(props.fields, props.modelValue))
const custom = computed(() =>
  selectedFields.value.map(uid).filter(id => {
    const item = props.config.overrides?.[id]
    if (props.section === 'comparison' && props.part !== 'comparison')
      return !!item?.comparison?.[props.part]
    // 旧看板仅设置过字体时，正文跟随系统字体，不提示单独样式
    return Object.keys(item?.[props.section] || {}).some(key => key !== 'font')
  })
)
async function reset() {
  const ids = custom.value
  if (scope.value) {
    const ok = await ElMessageBox.confirm(
      t('chart.mb.resetConfirm', {
        count: ids.length,
        scope: scopeLabel.value,
        section:
          props.section === 'comparison' && props.part !== 'comparison'
            ? t('chart.' + props.part)
            : tr(props.section)
      }),
      tr('resetAll'),
      {
        type: 'warning',
        confirmButtonText: t('chart.confirm'),
        cancelButtonText: t('chart.cancel')
      }
    ).then(
      () => true,
      () => false
    )
    if (!ok || custom.value !== ids) return
  }
  emit('reset', ids)
}
</script>
<template>
  <control label="target">
    <el-select
      :effect="effect"
      :model-value="modelValue"
      filterable
      size="small"
      @change="v => emit('update:modelValue', v)"
    >
      <el-option :value="scopeId" :label="scopeLabel" />
      <el-option v-for="f in fields" :key="uid(f)" :value="uid(f)" :label="label(f)" />
    </el-select>
  </control>
  <div v-if="custom.length" class="mb-status">
    <el-button link type="primary" size="small" @click="reset">
      {{ tr(scope ? 'resetAll' : 'reset') }}
    </el-button>
  </div>
</template>
<style scoped lang="less">
.mb-status {
  display: flex;
  justify-content: flex-end;
}
</style>
