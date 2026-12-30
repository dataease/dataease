<script setup lang="ts">
import type { InteractionRow } from './interactionSummary'

defineProps<{ rows: InteractionRow[] }>()
</script>

<template>
  <ul class="interaction-summary">
    <li v-for="(row, index) in rows" :key="index">
      <strong>{{ row.title }}</strong>
      <p v-if="row.description">{{ row.description }}</p>
      <p v-for="(mapping, i) in row.mappings" :key="i">{{ mapping }}</p>
      <p v-if="row.note" class="scope-note">{{ row.note }}</p>
    </li>
  </ul>
</template>

<style scoped lang="less">
.interaction-summary {
  list-style: none;
  margin: 8px 0;
  padding: 0;
  overflow-wrap: anywhere;
  font-size: 12px;
  line-height: 1.6;

  li {
    border-inline-start: 2px solid var(--ed-color-primary);
    padding-inline-start: 10px;
  }

  li + li {
    margin-top: 10px;
  }

  p {
    margin: 2px 0;
  }

  .scope-note {
    opacity: 0.75;
  }
}
</style>
