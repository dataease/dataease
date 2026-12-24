<script setup lang="ts">
import { useI18n } from '@/hooks/web/useI18n'

const props = defineProps<{ fontSize: number; scaled: boolean }>()
const { t } = useI18n('ai_authoring.check_example')
const amounts = [800000, 1120000, 1440000]
const max = Math.max(...amounts)
function display(amount: number) {
  return props.scaled ? t('amount_wan', { value: amount / 10000 }) : String(amount)
}
</script>

<template>
  <figure class="sample-chart" :aria-label="t('trend')" :style="{ fontSize: `${fontSize}px` }">
    <div v-for="(value, index) in amounts" :key="value" class="sample-column">
      <span>{{ display(value) }}</span>
      <i :style="{ height: `${(value / max) * 46}px` }" aria-hidden="true" />
      <span>{{ t('month', { value: index + 1 }) }}</span>
    </div>
  </figure>
</template>

<style scoped>
.sample-chart {
  display: flex;
  align-items: flex-end;
  justify-content: space-around;
  gap: 4px;
  min-width: 0;
  margin: 8px 0 0;
  font-variant-numeric: tabular-nums;
}

.sample-column {
  display: grid;
  flex: 1;
  justify-items: center;
  gap: 3px;
}

.sample-column i {
  width: min(32px, 60%);
  background-color: var(--accent, #3370ff);
  border-radius: 2px 2px 0 0;
}
</style>
