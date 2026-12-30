<script setup lang="ts">
import { computed, ref, shallowRef, watch } from 'vue'
import { cloneDeep, isEqual } from 'lodash-es'
import { useI18n } from '@/hooks/web/useI18n'
import type { AuthoringDataset, AuthoringPlan } from '@/api/visualization/authoringTypes'
import { aggregationsFor } from '@/views/common/ai-visualization/creationPlan'
import { type SingleChartChoice, validSingleChartChoice } from './singleChartChoice'

const props = defineProps<{
  choice: SingleChartChoice
  initialDatasetId?: string
  datasets: AuthoringDataset[]
  directory?: Pick<AuthoringDataset, 'id' | 'name'>[]
  loadDataset?: (id: string) => Promise<AuthoringDataset | undefined>
  plan: AuthoringPlan
  disabled?: boolean
  dark?: boolean
  fixedDataset?: boolean
}>()
const emit = defineEmits<{ confirm: [choice: SingleChartChoice]; cancel: [] }>()
const { t } = useI18n('ai_authoring')
const { t: tr } = useI18n()
const draft = ref(cloneDeep(props.choice))
const choices = computed(() => props.directory ?? props.datasets)
const selected = computed(() => choices.value.find(item => item.id === draft.value.datasetId))
const bound = computed(() => props.datasets.find(item => item.id === selected.value?.id))
const loaded = shallowRef<AuthoringDataset>()
const status = ref<'loading' | 'failed'>()
const retry = ref(0)
const dataset = computed(() => {
  if (!selected.value) return
  return bound.value ?? (loaded.value?.id === selected.value.id ? loaded.value : undefined)
})
const fields = computed(() => dataset.value?.fields || [])
const dimensions = computed(() => fields.value.filter(f => !f.agg && f.id !== '-1'))
const metrics = computed(() => fields.value.filter(f => aggregationsFor(f).length))
const fieldFor = (id: string) => fields.value.find(field => field.id === id)
const changed = computed(() => !isEqual(draft.value, props.choice))
const valid = computed(() =>
  validSingleChartChoice(
    draft.value,
    dataset.value,
    props.plan,
    props.fixedDataset ? props.choice.type : undefined
  )
)
const effect = computed(() => (props.dark ? 'dark' : 'light'))
const dates = ['y', 'y_Q', 'y_M', 'y_M_d', 'y_M_d_h', 'y_M_d_h_m', 'y_M_d_h_m_s']

function selectDataset(id: string) {
  if (!props.fixedDataset && draft.value.datasetId !== id)
    draft.value = { type: draft.value.type, datasetId: id, dimensions: [], metrics: [] }
}
if (props.initialDatasetId) selectDataset(props.initialDatasetId)
// The preview already has its bound fields. Other sources are authorized on demand.
watch(
  [() => selected.value?.id, bound, retry],
  async ([id, existing], _, onCleanup) => {
    loaded.value = undefined
    status.value = undefined
    if (!id || existing || !props.loadDataset) return
    let current = true
    onCleanup(() => (current = false))
    status.value = 'loading'
    try {
      const result = await props.loadDataset(id)
      if (!current) return
      if (result?.id === id) loaded.value = result
      status.value = undefined
    } catch {
      if (current) status.value = 'failed'
    }
  },
  { immediate: true }
)
function selectDimension(index: number, id: string) {
  draft.value.dimensions[index] = {
    fieldId: id,
    ...(fieldFor(id)?.deType === 1 && { dateStyle: 'y_M_d' })
  }
}
function selectMetric(index: number, id: string) {
  draft.value.metrics[index] = { fieldId: id, aggregation: aggregationsFor(fieldFor(id))[0] }
}
function confirm() {
  if (!props.disabled && changed.value && valid.value) emit('confirm', cloneDeep(draft.value))
}
</script>

<template>
  <form class="chart-match-editor" @submit.prevent="confirm">
    <div v-if="fixedDataset" class="field">
      <span>{{ t('dataset') }}</span>
      <strong>{{ selected?.name }}</strong>
    </div>
    <label v-else class="field">
      <span>{{ t('dataset') }}</span>
      <el-select
        :model-value="selected?.id"
        :aria-label="t('dataset')"
        filterable
        :effect="effect"
        :disabled="disabled || choices.length === 0 || (!!selected && choices.length === 1)"
        @change="selectDataset"
      >
        <el-option v-for="d in choices" :key="d.id" :value="d.id" :label="d.name" />
      </el-select>
    </label>
    <p v-if="status === 'loading'" role="status">{{ t('chat.steps.catalog') }}</p>
    <p v-else-if="status === 'failed'" role="status">
      {{ t('editor.retry_access') }}
      <button type="button" class="link" :disabled="disabled" @click="retry++">
        {{ t('retry') }}
      </button>
    </p>
    <p v-else-if="!fields.length" role="status">{{ t('chat.noFields') }}</p>
    <div v-if="fields.length" class="field">
      <span>{{ t('dimension') }}</span>
      <div v-for="(d, index) in draft.dimensions" :key="index" class="binding">
        <el-select
          :model-value="d.fieldId || undefined"
          :aria-label="t('dimension')"
          filterable
          :effect="effect"
          :disabled="disabled"
          @change="selectDimension(index, $event)"
        >
          <el-option
            v-for="f in dimensions"
            :key="f.id"
            :value="f.id"
            :label="f.name"
            :disabled="draft.dimensions.some((other, i) => i !== index && other.fieldId === f.id)"
          />
        </el-select>
        <el-select
          v-if="fieldFor(d.fieldId)?.deType === 1"
          v-model="d.dateStyle"
          :effect="effect"
          :aria-label="t('granularity')"
          :disabled="disabled"
          class="binding-option"
        >
          <el-option v-for="date in dates" :key="date" :value="date" :label="t(date)" />
        </el-select>
        <button
          type="button"
          class="remove"
          :aria-label="t('remove') + ' ' + t('dimension')"
          :disabled="disabled"
          @click="draft.dimensions.splice(index, 1)"
        >
          ×
        </button>
      </div>
      <button
        v-if="draft.dimensions.length < dimensions.length"
        type="button"
        class="link"
        :disabled="disabled || draft.dimensions.some(d => !d.fieldId)"
        @click="draft.dimensions.push({ fieldId: '' })"
      >
        + {{ t('dimension') }}
      </button>
    </div>
    <div v-if="fields.length" class="field">
      <span>{{ t('metric') }}</span>
      <div v-for="(m, index) in draft.metrics" :key="index" class="binding">
        <el-select
          :model-value="m.fieldId || undefined"
          :aria-label="t('metric')"
          filterable
          :effect="effect"
          :disabled="disabled"
          @change="selectMetric(index, $event)"
        >
          <el-option
            v-for="f in metrics"
            :key="f.id"
            :value="f.id"
            :label="f.name"
            :disabled="draft.metrics.some((other, i) => i !== index && other.fieldId === f.id)"
          />
        </el-select>
        <el-select
          v-model="m.aggregation"
          :aria-label="t('aggregate')"
          class="binding-option"
          :disabled="disabled || !m.fieldId"
          :effect="effect"
        >
          <el-option
            v-for="aggregation in aggregationsFor(fieldFor(m.fieldId))"
            :key="aggregation"
            :value="aggregation"
            :label="t(aggregation === 'none' ? 'calculated' : aggregation)"
          />
        </el-select>
        <button
          type="button"
          class="remove"
          :aria-label="t('remove') + ' ' + t('metric')"
          :disabled="disabled"
          @click="draft.metrics.splice(index, 1)"
        >
          ×
        </button>
      </div>
      <button
        v-if="draft.metrics.length < metrics.length"
        type="button"
        class="link"
        :disabled="disabled || draft.metrics.some(m => !m.fieldId)"
        @click="draft.metrics.push({ fieldId: '', aggregation: '' })"
      >
        + {{ t('metric') }}
      </button>
    </div>
    <p v-if="fields.length && changed && !valid" role="status">{{ t('invalid_chart') }}</p>
    <div class="actions">
      <el-button size="small" @click="emit('cancel')">{{ tr('commons.cancel') }}</el-button>
      <el-button
        size="small"
        type="primary"
        native-type="submit"
        :disabled="disabled || !changed || !valid"
      >
        {{ t('editor.update_chart_preview') }}
      </el-button>
    </div>
  </form>
</template>

<style scoped>
.chart-match-editor {
  display: grid;
  gap: 12px;
  margin: 10px 0 14px;
}

.field {
  display: grid;
  gap: 6px;
  min-width: 0;
}

.binding,
.actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.binding :deep(.ed-select) {
  min-width: 0;
  flex: 1;
}

.binding :deep(.binding-option) {
  flex: 0 1 90px;
}

button {
  cursor: pointer;
}

.remove,
.link {
  padding: 2px 4px;
  background: transparent;
  border: 0;
}

.remove {
  font-size: 16px;
  color: var(--muted);
}

.link {
  font-size: 12px;
  color: var(--accent);
  justify-self: start;
}

.actions {
  justify-content: flex-end;
}

p {
  margin: 0;
  color: var(--muted);
}

button:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}
</style>
