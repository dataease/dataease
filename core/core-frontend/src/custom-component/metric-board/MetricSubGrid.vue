<script setup lang="ts">
import { computed, ref, type CSSProperties } from 'vue'
import { useElementSize } from '@vueuse/core'
import { metricTracks } from './model'

const props = defineProps<{
  count: number
  length: number
  direction: string
  gap: number
  scale: number
  inlineName: boolean
}>()
const grid = ref<HTMLElement>()
const { width } = useElementSize(
  computed(() => (props.count || props.length === 1 ? null : grid.value))
)
const tracks = computed<CSSProperties>(() => {
  const gap = props.gap * props.scale
  const step = (props.inlineName ? 180 : 90) * props.scale + gap
  const capacity = Math.floor((width.value + gap) / step)
  return {
    ...metricTracks(props.length, props.direction === 'column', props.count, capacity),
    gap: gap + 'px',
    '--inner-offset': -gap / 2 + 'px',
    // 跟随内容时，先给容器一个与方向无关的自然宽度，避免行列数反过来影响测量
    ...(props.count || props.length === 1
      ? {}
      : {
          contain: 'inline-size',
          containIntrinsicInlineSize: props.length * step - gap + 'px'
        })
  }
})
</script>
<template>
  <div ref="grid" class="mb-sub" :style="tracks">
    <slot />
  </div>
</template>
