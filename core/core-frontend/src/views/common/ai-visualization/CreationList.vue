<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import type { AuthoringDataset } from '@/api/visualization/authoringTypes'
import { isChart, itemType, type CreationItem } from './creationPlan'
const props = defineProps<{
  items: CreationItem[]
  catalog: AuthoringDataset[]
  included: Set<string>
  selected: string
}>()
const emit = defineEmits<{
  select: [string]
  include: [string[], boolean]
  move: [string, number]
}>()
const { t } = useI18n('ai_authoring')
const search = ref('')
const kind = ref('all')
const page = ref(1)
const limit = 10
const datasets = computed(() => new Map(props.catalog.map(d => [d.id, d.name])))
const filtered = computed(() =>
  props.items.filter(
    item =>
      (kind.value === 'all' || (kind.value === 'chart') === isChart(item)) &&
      (item.title + ' ' + (datasets.value.get(item.datasetId) || ''))
        .toLocaleLowerCase()
        .includes(search.value.trim().toLocaleLowerCase())
  )
)
const pages = computed(() => Math.max(1, Math.ceil(filtered.value.length / limit)))
const visible = computed(() => filtered.value.slice((page.value - 1) * limit, page.value * limit))
const selectedCount = computed(
  () => filtered.value.filter(item => props.included.has(item.key)).length
)
const dragKey = ref('')
watch([search, kind], () => {
  page.value = 1
})
watch(pages, value => {
  page.value = Math.min(page.value, value)
})
const numberOf = (item: CreationItem) => props.items.findIndex(i => i.key === item.key) + 1
function drop(item: CreationItem) {
  if (dragKey.value) emit('move', dragKey.value, numberOf(item))
  dragKey.value = ''
}
</script>
<template>
  <section class="component-list">
    <header>
      <el-input v-model="search" :placeholder="t('search')" clearable /><el-select
        v-model="kind"
        :aria-label="t('type')"
        ><el-option v-for="k in ['all', 'chart', 'filter']" :key="k" :value="k" :label="t(k)"
      /></el-select>
    </header>
    <div class="table-scroll">
      <table>
        <thead>
          <tr>
            <th>
              <el-checkbox
                :aria-label="t('keep')"
                :model-value="!!filtered.length && selectedCount === filtered.length"
                :indeterminate="selectedCount > 0 && selectedCount < filtered.length"
                @change="
                  emit(
                    'include',
                    filtered.map(i => i.key),
                    !!$event
                  )
                "
              />
            </th>
            <th>{{ t('order') }}</th>
            <th>{{ t('title') }}</th>
            <th>{{ t('type') }}</th>
            <th>{{ t('dataset') }}</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="item in visible"
            :key="item.key"
            :class="{ active: selected === item.key }"
            @click="emit('select', item.key)"
            @dragover.prevent
            @drop.prevent="drop(item)"
          >
            <td @click.stop>
              <el-checkbox
                :aria-label="t('keep') + ' ' + item.title"
                :model-value="included.has(item.key)"
                @change="emit('include', [item.key], !!$event)"
              />
            </td>
            <td draggable="true" @dragstart="dragKey = item.key" @dragend="dragKey = ''">
              {{ numberOf(item) }}
            </td>
            <td>
              <button class="name" @click.stop="emit('select', item.key)">{{ item.title }}</button>
            </td>
            <td>{{ t(itemType(item)) }}</td>
            <td>{{ datasets.get(item.datasetId) || '—' }}</td>
            <td class="move">
              <button
                :aria-label="t('increase') + ' ' + item.title"
                :disabled="numberOf(item) === 1"
                @click.stop="emit('move', item.key, numberOf(item) - 1)"
              >
                ↑</button
              ><button
                :aria-label="t('decrease') + ' ' + item.title"
                :disabled="numberOf(item) === items.length"
                @click.stop="emit('move', item.key, numberOf(item) + 1)"
              >
                ↓
              </button>
            </td>
          </tr>
        </tbody>
      </table>
      <el-empty v-if="!filtered.length" :description="t('none')" />
    </div>
    <footer>
      <span>{{ t('result_count', { count: filtered.length }) }}</span>
      <div>
        <el-button :aria-label="t('prev_page')" :disabled="page === 1" @click="page--">‹</el-button>
        {{ page }} / {{ pages }}
        <el-button :aria-label="t('next_page')" :disabled="page === pages" @click="page++"
          >›</el-button
        >
      </div>
    </footer>
  </section>
</template>
<style scoped>
.component-list {
  display: flex;
  min-width: 0;
  min-height: 0;
  background: white;
  flex-direction: column;
  flex: 1;
}

header,
footer {
  display: flex;
  gap: 12px;
  align-items: center;
  padding: 12px 16px;
}

header :deep(.ed-select) {
  width: 130px;
  flex: none;
}

footer {
  justify-content: space-between;
  border-top: 1px solid #dee0e3;
}

.table-scroll {
  overflow: auto;
  flex: 1;
}

table {
  width: 100%;
  font-size: 13px;
  text-align: left;
  border-collapse: collapse;
}

th,
td {
  padding: 8px;
  border-bottom: 1px solid #eee;
}

th {
  position: sticky;
  top: 0;
  z-index: 1;
  white-space: nowrap;
  background: #f5f6f7;
}

tr.active {
  background: #edf4ff;
}

button.name,
td.move button {
  color: inherit;
  text-align: left;
  cursor: pointer;
  background: transparent;
  border: 0;
}

td[draggable] {
  cursor: grab;
}

.move {
  white-space: nowrap;
}

.move button:disabled {
  opacity: 0.3;
}

.name:hover {
  color: #3370ff;
}
</style>
