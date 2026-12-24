<script setup lang="ts">
import { computed } from 'vue'

const props = defineProps<{ colors: string[] }>()
const labels = computed(() =>
  props.colors.map(color => (color.endsWith('ff') ? color.slice(0, 7) : color))
)
</script>

<template>
  <span v-if="colors.length" class="color-value">
    <span class="color-strip" role="img" :aria-label="labels.join(', ')">
      <span
        v-for="(color, index) in colors"
        :key="index"
        class="color-slot"
        :title="labels[index]"
        :style="{ '--swatch': color }"
      />
    </span>
    <span v-if="colors.length === 1" aria-hidden="true" class="color-code">{{ labels[0] }}</span>
  </span>
</template>

<style scoped lang="less">
.color-value {
  display: inline-flex;
  max-width: 100%;
  flex-wrap: wrap;
  align-items: center;
  gap: 5px;
  vertical-align: middle;
}
.color-strip {
  display: inline-flex;
  max-width: 100%;
  flex-wrap: wrap;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 3px;
}
.color-slot {
  width: 20px;
  height: 18px;
  background: linear-gradient(var(--swatch), var(--swatch)),
    repeating-conic-gradient(#d7d9de 0 25%, white 0 50%) 0 / 8px 8px;
  forced-color-adjust: none;
}
.color-code {
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  color: var(--text);
}
</style>
