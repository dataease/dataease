<script setup lang="ts">
import { computed } from 'vue'
import { swatches, type DesignRecipe } from './designCollection'
import type { DesignCase } from '@/api/visualization/authoringTypes'

const props = defineProps<{ recipe: DesignRecipe }>()
const colors = computed(() => {
  const { designCase, style } = props.recipe
  return swatches[designCase].map((color, i) => style?.palette?.[i] ?? color)
})
// Small diagrams describe hierarchy. The actual panels are always planned from current fields.
const arrangements: Record<DesignCase, number[][]> = {
  civic: [
    [1, 1, 1, 1, 1, 1],
    [3, 5, 3],
    [3, 2]
  ],
  executive: [
    [1, 1, 1, 1],
    [5, 3],
    [3, 3, 3]
  ],
  command: [
    [1, 1, 1],
    [2, 5, 2],
    [1, 1, 1]
  ],
  regions: [
    [2, 1, 1],
    [3, 2],
    [2, 3]
  ],
  showcase: [
    [1, 2],
    [1, 1, 1],
    [3, 2]
  ],
  concise: [[1, 1, 1], [1, 1], [1]],
  analytical: [
    [1, 1, 1, 1],
    [1, 1, 1],
    [1, 1, 1]
  ]
}
const rows = computed(() => {
  const { designCase, style } = props.recipe
  if (!style?.bands?.length) return arrangements[designCase]
  return style.bands
    .slice(0, 4)
    .map(n => (n === style.widths?.length ? style.widths : Array(n).fill(1)))
})
</script>

<template>
  <span aria-hidden="true" class="sample" :style="{ background: colors[0] }">
    <span class="mast" :style="{ background: colors[1] }"></span>
    <span
      v-for="(row, r) in rows"
      :key="r"
      class="sample-band"
      :style="{ flex: r === 1 ? 2.8 : r === 2 ? 1.8 : 1 }"
    >
      <span
        v-for="(w, c) in row"
        :key="c"
        class="sample-tile"
        :style="{ flex: w, color: colors[1 + ((r + c) % 3)] }"
      >
        <svg v-if="r === 1 && c === 0" viewBox="0 0 22 12">
          <circle
            cx="11"
            cy="6"
            r="4"
            fill="none"
            stroke="currentColor"
            stroke-width="2.6"
            stroke-dasharray="19 3"
          />
        </svg>
        <svg v-else-if="r && c === 1" viewBox="0 0 22 12">
          <path d="M1 9 6 6 10 8 16 3 21 5" fill="none" stroke="currentColor" stroke-width="1.8" />
        </svg>
        <svg v-else-if="r" viewBox="0 0 22 12">
          <path
            d="M3 11V6M8 11V2M13 11V7M18 11V4"
            fill="none"
            stroke="currentColor"
            stroke-width="3"
          />
        </svg>
      </span>
    </span>
  </span>
</template>

<style scoped lang="less">
.sample {
  display: flex;
  flex-direction: column;
  gap: 3px;
  width: 100%;
  aspect-ratio: 1.62;
  padding: 6%;
  border-radius: 6px;
  box-sizing: border-box;
  .mast {
    width: 46%;
    height: 6%;
    border-radius: 1px;
  }
  .sample-band {
    display: flex;
    gap: 2px;
    min-height: 0;
  }
  .sample-tile {
    display: grid;
    place-items: center;
    min-width: 0;
    border-radius: 1px;
    background: color-mix(in srgb, currentColor 22%, transparent);
  }
  svg {
    width: 88%;
    max-height: 85%;
    height: 100%;
  }
}
</style>
