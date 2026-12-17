<script setup lang="ts">
import { computed, type CSSProperties } from 'vue'
import { authenticatedImageUrl } from '@/utils/resourceImages'
import { uid, isGroupPosition, type Decoration } from './model'
import { symbols, iconColorFor } from './symbols'

const props = defineProps<{
  icon: Decoration
  chart: ChartObj
  field: Axis
  rowIndex: number
  secondary?: boolean
  images?: Record<string, string>
  scale: number
}>()
const image = computed(() =>
  authenticatedImageUrl(
    props.images?.[uid(props.field)] || props.images?.[props.secondary ? 'secondary' : 'main'] || ''
  )
)
const iconStyle = computed<CSSProperties>(() => {
  const { icon, chart, field, scale } = props
  const color = iconColorFor(chart, icon, field, props.rowIndex)
  return {
    width: icon.size * scale + 'px',
    height: icon.size * scale + 'px',
    padding:
      isGroupPosition(icon.position) && icon.shape !== 'plain' && icon.kind !== 'image'
        ? icon.size * scale * 0.21 + 'px'
        : undefined,
    alignSelf: icon.align,
    color: icon.shape === 'solid' ? '#fff' : color,
    borderRadius: icon.radius * scale + 'px',
    background:
      icon.shape === 'solid'
        ? color
        : icon.shape === 'tint'
        ? 'color-mix(in srgb, ' + color + ' 14%, transparent)'
        : icon.background,
    order: ['right', 'nameRight', 'valueRight', 'groupRight'].includes(icon.position) ? 1 : -1
  }
})
</script>
<template>
  <i :style="iconStyle">
    <img v-if="icon.kind === 'image' && image" :src="image" />
    <component v-else :is="symbols[icon.kind]" />
  </i>
</template>
<style scoped lang="less">
i {
  box-sizing: border-box;
  display: flex;
  flex: none;
  align-items: center;
  justify-content: center;
}
img,
svg {
  width: 100%;
  height: 100%;
  object-fit: contain;
  border-radius: inherit;
}
svg {
  fill: currentColor;
}
</style>
