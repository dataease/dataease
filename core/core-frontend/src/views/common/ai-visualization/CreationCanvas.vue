<script setup lang="ts">
import { computed, reactive, ref, watch, type CSSProperties } from 'vue'
import { useElementSize } from '@vueuse/core'
import { getComponentBackgroundStyle } from '@/utils/backgroundStyleUtils'
import { useI18n } from '@/hooks/web/useI18n'
import type {
  AuthoringDataset,
  AuthoringPlan,
  AuthoringQuery
} from '@/api/visualization/authoringTypes'
import type { createQueryView } from '@/views/chart/components/editor/util/newChartView'
import type { materializePage } from '@/views/visualization/ai/nativeCanvas'
import { sampleOptions } from '@/views/visualization/ai/demoData'
import { queryInputDate, validQueryDates } from './creationPlan'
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
const dashboardGap = computed(() => {
  const { gap, gapSize } = props.page.canvasStyleData.dashboard
  return !props.screen && gap === 'yes' ? gapSize : 0
})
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
type QueryView = ReturnType<typeof createQueryView>
interface QueryCondition {
  id: string
  name: string
  visible: boolean
  placeholder?: string
  queryConditionWidth?: number
}
const queryBar = computed(() => {
  const component = props.page.componentData.find(c => c.component === 'VQuery')
  if (!component || !Array.isArray(component.propValue)) return
  const view = props.page.canvasViewInfo[component.id] as unknown as QueryView
  const config = view.customStyle.component
  const specs = new Map(props.plan.queries.map(q => [props.page.componentIds[q.key], q]))
  const fields = (component.propValue as QueryCondition[]).flatMap(condition => {
    const q = specs.get(condition.id)
    if (!q || !condition.visible) return []
    return [
      {
        q,
        condition,
        width: config.placeholderShow
          ? condition.queryConditionWidth ?? config.queryConditionWidth
          : 227,
        placeholder: (config.placeholderShow && condition.placeholder) || ' '
      }
    ]
  })
  return { config, fields }
})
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
  input[key] = v.some(Boolean) ? v : []
}
function apply() {
  for (const q of props.plan.queries) {
    const v = input[q.key] || []
    if (q.control === 'date-range' && !validQueryDates(v)) {
      error.value = t('invalid_range')
      return
    }
  }
  error.value = ''
  for (const q of props.plan.queries) applied[q.key] = [...(input[q.key] || [])].filter(Boolean)
}
function reset() {
  error.value = ''
  for (const q of props.plan.queries) {
    input[q.key] = [...q.defaults]
    applied[q.key] = [...q.defaults]
  }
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
type PreviewComponent = ReturnType<typeof materializePage>['componentData'][number]
function titleStyle(id: string): CSSProperties {
  const text = props.page.canvasViewInfo[id]?.customStyle?.text
  return {
    color: text?.color,
    fontSize: text?.fontSize && text.fontSize + 'px',
    fontFamily: text?.fontFamily,
    fontWeight: text?.isBolder ? 'bold' : 'normal',
    fontStyle: text?.isItalic ? 'italic' : undefined,
    textAlign: text?.hPosition as CSSProperties['textAlign']
  }
}
function rect(c: PreviewComponent) {
  const s = c.style
  return {
    ...getComponentBackgroundStyle(c.commonBackground, { isUserView: c.component === 'UserView' }),
    border: dashboardGap.value + 'px solid transparent',
    backgroundClip: 'padding-box',
    left: s.left + 'px',
    top: s.top + 'px',
    width: s.width + 'px',
    height: s.height + 'px'
  }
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
          :style="{
            backgroundColor: page.canvasStyleData.backgroundColor,
            color: page.canvasStyleData.color,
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
              <h4
                v-if="page.canvasViewInfo[c.id]?.customStyle?.text?.show"
                :style="titleStyle(c.id)"
              >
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
            <article
              v-else-if="c.component === 'VQuery' && queryBar"
              class="query-card"
              :style="rect(c)"
            >
              <div
                class="query-fields"
                :class="{
                  vertical: queryBar.config.labelShow && queryBar.config.layout === 'vertical'
                }"
                :style="{
                  '--label-gap': queryBar.config.nameboxSpacing + 'px',
                  '--field-gap': queryBar.config.queryConditionSpacing + 'px',
                  '--field-height': queryBar.config.queryConditionHeight + 'px',
                  '--field-font': queryBar.config.placeholderSize + 'px',
                  '--button-font': queryBar.config.fontSizeBtn + 'px',
                  '--button-color': queryBar.config.btnColor,
                  '--field-bg': queryBar.config.bgColor,
                  '--field-color': queryBar.config.color,
                  '--field-border': queryBar.config.borderColor
                }"
              >
                <div
                  v-for="{ q, condition, width: fieldWidth, placeholder } in queryBar.fields"
                  :key="q.key"
                  class="query-control"
                  :class="{ selected: selected === q.key }"
                >
                  <button
                    class="q-title"
                    :class="{ 'hidden-title': !queryBar.config.labelShow }"
                    :style="{
                      fontSize: queryBar.config.fontSize + 'px',
                      color: queryBar.config.labelColor,
                      fontWeight: queryBar.config.fontWeight,
                      fontStyle: queryBar.config.fontStyle
                    }"
                    :aria-label="t('component_settings') + ' ' + condition.name"
                    :title="t('component_settings') + ' ' + condition.name"
                    @click="emit('select', q.key)"
                  >
                    {{ condition.name }}
                  </button>
                  <div class="query-input" :style="{ width: fieldWidth + 'px' }">
                    <div v-if="q.control === 'date-range'" class="dates">
                      <input
                        v-for="idx in [0, 1]"
                        :key="idx"
                        type="date"
                        :aria-label="q.title + ' ' + t(idx ? 'date_end' : 'date_start')"
                        :value="queryInputDate(input[q.key]?.[idx])"
                        @change="changeDate(q.key, idx, ($event.target as HTMLInputElement).value)"
                      />
                    </div>
                    <el-input
                      v-else-if="q.control === 'text'"
                      :aria-label="q.title"
                      :placeholder="placeholder"
                      clearable
                      :model-value="input[q.key]?.[0] || ''"
                      @update:model-value="v => (input[q.key] = v ? [v] : [])"
                    />
                    <el-select
                      v-else
                      :key="q.control"
                      :aria-label="q.title"
                      :placeholder="placeholder"
                      :multiple="q.control === 'multiple'"
                      collapse-tags
                      clearable
                      :model-value="
                        q.control === 'multiple' ? input[q.key] : input[q.key]?.[0] || ''
                      "
                      @change="v => (input[q.key] = Array.isArray(v) ? v : v ? [v] : [])"
                      ><el-option v-for="v in options(q)" :key="v" :value="v" :label="v"
                    /></el-select>
                  </div>
                </div>
                <div v-if="queryBar.fields.length" class="query-buttons">
                  <el-button
                    v-if="queryBar.config.btnList.includes('reset')"
                    plain
                    @click="reset"
                    >{{ t('reset') }}</el-button
                  >
                  <el-button
                    v-if="queryBar.config.btnList.includes('sure')"
                    class="query-submit"
                    type="primary"
                    :color="queryBar.config.btnColor"
                    :style="{ color: queryBar.config.labelColorBtn }"
                    @click="apply"
                    >{{ t('query') }}</el-button
                  >
                </div>
                <div v-if="error" role="alert" class="error">{{ error }}</div>
              </div>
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

.chart-card,
.query-card {
  position: absolute;
  overflow: hidden;
  background: transparent;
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
  overflow: auto;
}

.query-fields {
  display: flex;
  align-items: flex-start;
  flex-wrap: wrap;
  height: 100%;
  padding: 16px 4px 4px;
  box-sizing: border-box;
}

.query-control {
  position: relative;
  display: flex;
  max-width: 100%;
  margin: 5px var(--field-gap) 5px 0;
  align-items: center;
  column-gap: var(--label-gap);
}

.q-title {
  max-width: 200px;
  padding: 0;
  overflow: hidden;
  font: inherit;
  line-height: 22px;
  text-overflow: ellipsis;
  white-space: nowrap;
  cursor: pointer;
  background: transparent;
  border: 0;
}

.vertical .query-control {
  flex-direction: column;
  align-items: flex-start;
  padding-top: calc(22px + var(--label-gap));
}

.vertical .q-title,
.hidden-title {
  position: absolute;
  top: 0;
  left: 0;
}

.hidden-title {
  pointer-events: none;
  opacity: 0;
}

.query-control:hover .hidden-title,
.hidden-title:focus-visible {
  z-index: 1;
  pointer-events: auto;
  background: white;
  opacity: 1;
}

.query-input {
  --ed-input-height: var(--field-height);
  --ed-fill-color-blank: var(--field-bg);
  --ed-border-color: var(--field-border);
  --ed-text-color-regular: var(--field-color);
  --ed-text-color-placeholder: var(--field-color);

  max-width: 100%;
  min-width: 0;
}

.query-input :deep([class~='ed-select__wrapper']),
.dates {
  height: var(--field-height);
  font-size: var(--field-font);
}

.query-buttons {
  align-self: flex-end;
  margin: auto 0 5px auto;
  line-height: 40px;
  white-space: nowrap;
}

.query-buttons .ed-button {
  min-width: 80px;
  font-size: var(--button-font);
}

.query-buttons .is-plain {
  color: var(--button-color);
  background: transparent;
  border-color: var(--button-color);
}

.query-buttons .query-submit {
  margin-right: 7px;
}

.dates {
  display: flex;
  gap: 5px;
}

.dates input {
  width: 50%;
  min-width: 0;
  padding: 7px;
  color: var(--field-color);
  background: var(--field-bg);
  border: 1px solid var(--field-border);
  border-radius: 4px;
  box-sizing: border-box;
}

.error {
  width: 100%;
  color: #ad432d;
}
</style>
