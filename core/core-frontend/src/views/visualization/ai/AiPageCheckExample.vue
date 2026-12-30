<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import type { AuthoringCanvasType } from '@/api/visualization/authoringTypes'
import type { Issue } from './editorAuthoring'
import AiPageCheckResults from './AiPageCheckResults.vue'
import AiPageCheckExampleChart from './AiPageCheckExampleChart.vue'

const props = withDefaults(defineProps<{ open: boolean; canvasType?: AuthoringCanvasType }>(), {
  canvasType: 'dashboard'
})
const emit = defineEmits<{ 'update:open': [value: boolean] }>()
const { t } = useI18n('ai_authoring.check_example')
const fontSize = ref(10)
const scaled = ref(false)
const checkedFontSize = ref(10)
const checkedScaled = ref(false)
const selected = ref<string[]>([])
const focused = ref('')
const canvas = ref<HTMLElement>()
const titles = computed(() => ({ trend: t('trend'), region: t('region') }))
const stale = computed(
  () => checkedFontSize.value !== fontSize.value || checkedScaled.value !== scaled.value
)
const issues = computed<Issue[]>(() => {
  const list: Issue[] = []
  if (!checkedScaled.value)
    list.push({
      id: 'trend',
      title: titles.value.trend,
      kind: 'recommended',
      reason: 'unit',
      fix: 'yuan'
    })
  if (checkedFontSize.value < 12)
    list.push({
      id: 'trend',
      title: titles.value.trend,
      kind: 'recommended',
      reason: 'small',
      fix: 'font',
      size: checkedFontSize.value
    })
  list.push(
    { id: 'region', title: titles.value.region, kind: 'required', reason: 'source' },
    { kind: 'unchecked', reason: 'business' }
  )
  return list
})
const selectedFontSize = computed(() =>
  selected.value.includes('small-trend') ? 12 : fontSize.value
)
const selectedScaled = computed(() => selected.value.includes('unit-trend') || scaled.value)
const previews = computed(() => {
  const rows: { label: string; before: string; after: string }[] = []
  if (selectedScaled.value !== scaled.value)
    rows.push({ label: t('unit'), before: t('unset'), after: t('wan') })
  if (selectedFontSize.value !== fontSize.value)
    rows.push({
      label: t('font'),
      before: `${fontSize.value} px`,
      after: `${selectedFontSize.value} px`
    })
  return rows.length ? [{ id: 'trend', title: titles.value.trend, rows }] : []
})

function recheck() {
  checkedFontSize.value = fontSize.value
  checkedScaled.value = scaled.value
  selected.value = []
}
function apply() {
  if (stale.value || !previews.value.length) return
  fontSize.value = selectedFontSize.value
  scaled.value = selectedScaled.value
  selected.value = []
}
function toggle(issue: Issue) {
  if (!issue.fix || stale.value) return
  const key = `${issue.reason}-${issue.id}`
  selected.value = selected.value.includes(key)
    ? selected.value.filter(value => value !== key)
    : [...selected.value, key]
}
async function locate(id: string) {
  if (id !== 'trend' && id !== 'region') return
  focused.value = id
  await nextTick()
  const target = canvas.value?.querySelector<HTMLElement>(`[data-example-chart="${id}"]`)
  target?.focus({ preventScroll: true })
  target?.scrollIntoView({ block: 'nearest' })
}
watch(
  () => props.open,
  () => {
    fontSize.value = 10
    scaled.value = false
    focused.value = ''
    recheck()
  }
)
</script>

<template>
  <details v-if="!open" class="check-example-entry">
    <summary>{{ t('view') }}</summary>
    <ul>
      <li>{{ t('small_example') }}</li>
      <li>{{ t('unit_example') }}</li>
      <li>{{ t('source_example') }}</li>
    </ul>
    <button type="button" class="btn" @click="emit('update:open', true)">{{ t('open') }}</button>
    <small>{{ t('local') }}</small>
  </details>
  <section v-else class="check-example" :aria-label="t('title')">
    <header>
      <strong>{{ t('title') }}</strong>
      <p>{{ t('local') }}</p>
      <button type="button" class="btn" @click="emit('update:open', false)">{{ t('back') }}</button>
    </header>
    <div ref="canvas" class="example-canvas" :aria-label="t('canvas')">
      <div class="example-kpis">
        <div>
          <small>{{ t('sales') }}</small
          ><strong>{{ t('amount_wan', { value: 336 }) }}</strong>
        </div>
        <div>
          <small>{{ t('orders') }}</small
          ><strong>120</strong>
        </div>
        <div>
          <small>{{ t('margin') }}</small
          ><strong>28%</strong>
        </div>
      </div>
      <article data-example-chart="trend" :class="{ focused: focused === 'trend' }" tabindex="-1">
        <strong>{{ titles.trend }}</strong>
        <AiPageCheckExampleChart :font-size="fontSize" :scaled="scaled" />
      </article>
      <article data-example-chart="region" :class="{ focused: focused === 'region' }" tabindex="-1">
        <strong>{{ titles.region }}</strong>
        <p>{{ t('unbound') }}</p>
      </article>
    </div>
    <AiPageCheckResults
      :issues="issues"
      :titles="titles"
      :selected="selected"
      :previews="previews"
      :stale="stale"
      :canvas-type="canvasType"
      :can-publish="undefined"
      @toggle="toggle"
      @locate="locate"
      @apply="apply"
      @recheck="recheck"
    >
      <template #preview>
        <AiPageCheckExampleChart :font-size="selectedFontSize" :scaled="selectedScaled" />
      </template>
    </AiPageCheckResults>
  </section>
</template>

<style scoped>
.check-example-entry button,
.check-example > header button {
  padding: 4px 9px;
  font: inherit;
  color: var(--text);
  cursor: pointer;
  background: transparent;
  border: 1px solid var(--line);
  border-radius: 4px;
}

.check-example-entry,
.check-example > header,
.example-canvas {
  padding: 10px;
  border: 1px solid var(--line);
  border-radius: 6px;
}

.check-example-entry summary {
  cursor: pointer;
}

.check-example-entry ul {
  padding-inline-start: 18px;
}

.check-example-entry small {
  display: block;
  margin-top: 6px;
  color: var(--muted);
}

.check-example,
.example-canvas,
.example-kpis > div {
  display: grid;
  gap: 8px;
}

.check-example p {
  margin: 4px 0 8px;
  color: var(--muted);
}

.example-kpis {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 4px;
}

.example-kpis > div,
.example-canvas > article {
  padding: 6px;
  border: 1px solid var(--line);
  border-radius: 4px;
}

.example-canvas > article.focused {
  outline: 2px solid var(--accent, #3370ff);
}
</style>
