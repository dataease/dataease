<script setup lang="ts">
import { inject, type ComputedRef } from 'vue'

defineProps<{ modelValue?: string }>()
const emit = defineEmits<{ change: [value: string] }>()
const effect = inject<ComputedRef<'dark' | 'light'>>('metric-board-effect')
</script>

<template>
  <!-- 保留清空按钮以恢复继承，选色时立即更新，点击面板外也能保留颜色 -->
  <el-color-picker
    is-custom
    size="small"
    show-alpha
    show-confirm
    :effect="effect"
    :model-value="modelValue"
    @active-change="value => value && emit('change', value)"
    @change="value => emit('change', value || '')"
  />
</template>
