<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useElementSize } from '@vueuse/core'
import { useI18n } from '@/hooks/web/useI18n'
import type {
  AuthoringDataset,
  AuthoringPlan,
  AuthoringQuery
} from '@/api/visualization/authoringTypes'
import type { materializePage } from '@/views/visualization/ai/nativeCanvas'
import { sampleOptions } from '@/views/visualization/ai/demoData'
import AiChartPreview from '@/views/visualization/ai/AiChartPreview.vue'
const props = defineProps<{
  plan: AuthoringPlan
  page: ReturnType<typeof materializePage>
  catalog: AuthoringDataset[]
  selected: string
  screen: boolean
}>()
const emit = defineEmits<{ select: [string] }>()
const { t } = useI18n('ai_authoring')
const viewport = ref<HTMLElement>()
const { width } = useElementSize(viewport)
const designWidth = computed(() => Number(props.page.canvasStyleData.width) || 1920)
const designHeight = computed(() =>
  Math.max(
    props.screen ? Number(props.page.canvasStyleData.height) || 1080 : 160,
    ...props.page.componentData.map(c => (Number(c.style.top) || 0) + (Number(c.style.height) || 0))
  )
)
const zoom = ref('fit')
const scale = computed(() =>
  zoom.value === 'fit'
    ? Math.min(1, (width.value || designWidth.value) / designWidth.value)
    : Number(zoom.value)
)
const keyFor = (id: string) =>
  props.plan.charts.find(c => props.page.componentIds[c.key] === String(id))?.key
const fieldFor = (q: AuthoringQuery) =>
  props.catalog.find(d => d.id === q.datasetId)?.fields.find(f => f.id === q.fieldId)
const options = (q: AuthoringQuery) => {
  const field = fieldFor(q)
  return [...new Set([...q.defaults, ...(field ? sampleOptions(field.name, field.deType) : [])])]
}
const input = reactive<Record<string, string[]>>({})
const applied = reactive<Record<string, string[]>>({})
let signatures = new Map<string, string>()
const error = ref('')
watch(
  () => props.plan.queries,
  queries => {
    const next = new Map<string, string>()
    for (const q of queries) {
      const signature = JSON.stringify([q.datasetId, q.fieldId, q.control, q.defaults])
      next.set(q.key, signature)
      if (signatures.get(q.key) !== signature) {
        input[q.key] = [...q.defaults]
        applied[q.key] = [...q.defaults]
      }
    }
    for (const key of signatures.keys()) {
      if (!next.has(key)) {
        delete input[key]
        delete applied[key]
      }
    }
    signatures = next
    error.value = ''
  },
  { immediate: true, deep: true }
)
function changeDate(key: string, index: number, value: string) {
  const v = [...(input[key] || [])]
  v[index] = value
  input[key] = v
}
function apply() {
  for (const q of props.plan.queries) {
    const v = input[q.key] || []
    if (q.control === 'date-range' && v.some(Boolean) && (!v[0] || !v[1] || v[0] > v[1])) {
      error.value = t('invalid_range')
      return
    }
  }
  error.value = ''
  for (const q of props.plan.queries) applied[q.key] = [...(input[q.key] || [])].filter(Boolean)
}
function reset() {
  error.value = ''
  for (const q of props.plan.queries) input[q.key] = [...q.defaults]
}
function filtersFor(key: string) {
  return props.plan.queries
    .filter(q => q.targets.includes(key) && (applied[q.key] || []).length)
    .map(q => ({
      fieldId: q.fieldId,
      fieldName: fieldFor(q)?.name || '',
      deType: fieldFor(q)?.deType ?? 0,
      control: q.control,
      values: applied[q.key]
    }))
}
function rect(c: { style: { left?: number; top?: number; width?: number; height?: number } }) {
  const s = c.style
  return { left: s.left + 'px', top: s.top + 'px', width: s.width + 'px', height: s.height + 'px' }
}
</script>
<template>
  <section class="sample-canvas">
    <div class="sample-label">
      <span>{{ t('sample') }}</span>
      <select v-model="zoom" :aria-label="t('zoom')">
        <option value="fit">{{ t('fit_width') }}</option>
        <option value="0.75">75%</option>
        <option value="1">100%</option>
      </select>
    </div>
    <div ref="viewport" class="viewport">
      <div
        class="scroll-height"
        :style="{ width: designWidth * scale + 'px', height: designHeight * scale + 'px' }"
      >
        <div
          class="design"
          :class="{ teal: plan.theme === 'teal' }"
          :style="{
            width: designWidth + 'px',
            height: designHeight + 'px',
            transform: 'scale(' + scale + ')'
          }"
        >
          <template v-for="c in page.componentData" :key="c.id">
            <article
              v-if="c.component === 'UserView' && keyFor(c.id)"
              class="chart-card"
              :class="{ selected: selected === keyFor(c.id) }"
              :style="rect(c)"
              tabindex="0"
              @click="emit('select', keyFor(c.id)!)"
              @keydown.enter.self="emit('select', keyFor(c.id)!)"
            >
              <h4>
                {{
                  page.canvasViewInfo[c.id]?.title ||
                  plan.charts.find(s => s.key === keyFor(c.id))?.title
                }}
              </h4>
              <div class="chart-area">
                <AiChartPreview
                  v-if="page.canvasViewInfo[c.id]"
                  :view="page.canvasViewInfo[c.id]"
                  :filters="filtersFor(keyFor(c.id)!)"
                />
              </div>
            </article>
            <article v-else-if="c.component === 'VQuery'" class="query-card" :style="rect(c)">
              <div
                v-for="q in plan.queries"
                :key="q.key"
                class="query-control"
                :class="{ selected: selected === q.key }"
              >
                <button
                  class="q-title"
                  :aria-label="t('component_settings') + ' ' + q.title"
                  @click="emit('select', q.key)"
                >
                  {{ q.title }} <span>⌄</span>
                </button>
                <div v-if="q.control === 'date-range'" class="dates">
                  <input
                    v-for="idx in [0, 1]"
                    :key="idx"
                    type="date"
                    :aria-label="q.title + ' ' + t(idx ? 'date_end' : 'date_start')"
                    :value="input[q.key]?.[idx]"
                    @change="changeDate(q.key, idx, ($event.target as HTMLInputElement).value)"
                  />
                </div>
                <el-input
                  v-else-if="q.control === 'text'"
                  :aria-label="q.title"
                  clearable
                  :model-value="input[q.key]?.[0] || ''"
                  @update:model-value="v => (input[q.key] = v ? [v] : [])"
                />
                <el-select
                  v-else
                  :key="q.control"
                  :aria-label="q.title"
                  :multiple="q.control === 'multiple'"
                  collapse-tags
                  clearable
                  :model-value="q.control === 'multiple' ? input[q.key] : input[q.key]?.[0] || ''"
                  @change="v => (input[q.key] = Array.isArray(v) ? v : v ? [v] : [])"
                  ><el-option v-for="v in options(q)" :key="v" :value="v" :label="v"
                /></el-select>
              </div>
              <div class="query-buttons">
                <el-button type="primary" @click="apply">{{ t('query') }}</el-button
                ><el-button @click="reset">{{ t('reset') }}</el-button>
              </div>
              <div v-if="error" role="alert" class="error">{{ error }}</div>
            </article>
          </template>
        </div>
      </div>
    </div>
  </section>
</template>
<style scoped>
.sample-canvas {
  display: flex;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
  background: #f5f6f7;
  flex: 1;
  flex-direction: column;
}

.sample-label {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 16px;
  font-size: 13px;
  color: #646a73;
  background: white;
  border-bottom: 1px solid #dee0e3;
}

.sample-label select {
  color: #444a55;
  background: white;
  border: 1px solid #dee0e3;
  border-radius: 4px;
}

.viewport {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.scroll-height {
  position: relative;
  overflow: hidden;
}

.design {
  position: absolute;
  top: 0;
  left: 0;
  background: #f4f6fa;
  transform-origin: top left;
}

.design.teal {
  background: #e9f5f4;
}

.chart-card,
.query-card {
  position: absolute;
  overflow: hidden;
  background: white;
  border: 1px solid #dee0e3;
  border-radius: 7px;
  box-sizing: border-box;
}

.chart-card {
  display: flex;
  cursor: pointer;
  flex-direction: column;
}

.chart-card h4 {
  padding: 12px 16px 4px;
  margin: 0;
  font-size: 18px;
}

.chart-area {
  position: relative;
  min-height: 0;
  flex: 1;
}

.selected {
  outline: 3px solid #3370ff;
  outline-offset: -3px;
}

.query-card {
  display: flex;
  align-items: center;
  align-content: center;
  flex-wrap: wrap;
  gap: 10px 16px;
  padding: 8px 16px;
  overflow: auto;
}

.query-control {
  min-width: 160px;
  flex: 1;
}

.q-title {
  display: block;
  padding: 0;
  margin-bottom: 5px;
  font: inherit;
  font-size: 16px;
  font-weight: 500;
  text-align: left;
  cursor: pointer;
  background: none;
  border: 0;
}

.q-title span {
  color: #3370ff;
}

.dates {
  display: flex;
  gap: 5px;
}

.dates input {
  width: 50%;
  min-width: 0;
  padding: 7px;
  border: 1px solid #bbbfc4;
  border-radius: 4px;
  box-sizing: border-box;
}

.error {
  color: #ad432d;
}
</style>
