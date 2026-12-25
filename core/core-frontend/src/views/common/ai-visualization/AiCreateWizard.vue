<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import { cloneDeep } from 'lodash-es'
import { ElMessage } from 'element-plus-secondary'
import { uuid } from 'vue-uuid'
import { useI18n } from '@/hooks/web/useI18n'
import { getVisualizationCatalog } from '@/api/aiVisualization'
import { createAuthoringDraft } from '@/api/visualization/authoringDraft'
import type {
  AuthoringCanvasType,
  AuthoringDataset,
  AuthoringDataPreparation,
  AuthoringPlan,
  AuthoringProof
} from '@/api/visualization/authoringTypes'
import { queryTreeApi } from '@/api/visualization/dataVisualization'
import type { BusiTreeNode } from '@/models/tree/TreeNode'
import { filterFreeFolder } from '@/utils/utils'
import { getErrorMessage } from '@/config/axios/error'
import { materializePage, hydrateAuthoringCatalog } from '@/views/visualization/ai/nativeCanvas'
import AiGenerationTrace from '@/views/visualization/ai/AiGenerationTrace.vue'
import { advance, recordProgress, startProgress } from '@/views/visualization/ai/authoringProgress'
import AiThinkingIndicator from '@/views/common/ai-visualization/AiThinkingIndicator.vue'
import { preparedDatasetAvailable } from './datasetHandoff'
import DatasetPreparationDialog from './DatasetPreparationDialog.vue'
import CreationPurpose from './CreationPurpose.vue'
import CreationCanvas from './CreationCanvas.vue'
import CreationList from './CreationList.vue'
import CreationSettings from './CreationSettings.vue'
import { isChart, issue, itemsOf, retainedPlan, type CreationItem } from './creationPlan'
import {
  useVisualizationConversation,
  type VisualizationContext
} from './useVisualizationConversation'

const props = defineProps<{ canvasType: AuthoringCanvasType; parentId?: string }>()
const emit = defineEmits<{ close: []; created: [id: string] }>()
const { t } = useI18n('ai_authoring')
const { t: i18n } = useI18n()
const progress = shallowRef(startProgress())
const conversation = useVisualizationConversation((action, page) =>
  recordProgress(progress.value, action, page)
)
const preparing = ref(false)
const busy = computed(() => conversation.busy.value || preparing.value)
let generation = 0
const purpose = ref('')
const layout = ref('auto')
const theme = ref('auto')
const pid = ref('')
const folders = ref<{ id: string; name: string }[]>([])
const initPending = ref(true)
const step = ref<1 | 2>(1)
const tab = ref<'preview' | 'list'>('preview')
const side = ref<'assistant' | 'settings'>('assistant')
const suggestion = shallowRef<AuthoringPlan>()
const proof = shallowRef<AuthoringProof>()
const catalog = shallowRef<AuthoringDataset[]>([])
const catalogLoaded = ref(false)
const included = ref(new Set<string>())
const order = ref<string[]>([])
const selected = ref('')
const input = ref('')
const editingName = ref(false)
const draftName = ref('')
const messages = ref<{ user: boolean; text: string }[]>([])
const error = ref('')
const saving = ref(false)
const active = ref(true)
const savedId = ref('')
const viewTitle = computed(() =>
  t(props.canvasType === 'dataV' ? 'create_screen' : 'create_dashboard')
)
const context = (): VisualizationContext => ({
  action: 'create',
  canvasType: props.canvasType,
  resourceId: pid.value,
  ...(layout.value !== 'auto' && { layout: layout.value }),
  ...(theme.value !== 'auto' && { theme: theme.value }),
  ...(step.value === 2 &&
    suggestion.value && {
      plan: cloneDeep(retainedPlan(suggestion.value, new Set(order.value), order.value)),
      targetId: selected.value || undefined
    })
})
let catalogGeneration = 0
let componentIds: Record<string, string> = {}
type SavedSuggestion = {
  plan: AuthoringPlan
  proof: AuthoringProof
  order: string[]
  included: string[]
}
const undo = shallowRef<SavedSuggestion>()
let submission: { source: string; payload: Parameters<typeof createAuthoringDraft>[0] } | undefined
const preparation = shallowRef<{
  task: AuthoringDataPreparation
  ticket: number
  question: string
}>()
function prepareDataset() {
  if (saving.value || busy.value) return
  const task = step.value === 2 && suggestion.value?.dataPreparation
  preparation.value = {
    task: task || { kind: 'sql', purpose: purpose.value.trim() },
    ticket: generation,
    question: task
      ? messages.value.filter(message => message.user).at(-1)?.text || purpose.value
      : purpose.value
  }
}
async function resumeDataset(id: string) {
  const job = preparation.value
  preparation.value = undefined
  if (!job || job.ticket !== generation) return
  const previous = catalog.value
  try {
    await refreshCatalog()
  } catch {
    return
  }
  if (!active.value || generation !== job.ticket) return
  if (!preparedDatasetAvailable(previous, catalog.value, id)) {
    error.value = t('editor.data_missing')
    return
  }
  conversation.close()
  if (!job.question.trim()) return
  const question =
    job.question.trim() === purpose.value.trim()
      ? job.question
      : [purpose.value.trim(), job.question.trim()].filter(Boolean).join('\n')
  purpose.value = question
  step.value = 1
  await generate(id)
}

async function initialize() {
  initPending.value = true
  error.value = ''
  try {
    const nodes = (await queryTreeApi({
      busiFlag: props.canvasType,
      leaf: false,
      weight: 7,
      resourceTable: 'core'
    })) as unknown as BusiTreeNode[]
    if (!active.value) return
    filterFreeFolder(nodes, props.canvasType)
    const dest: { id: string; name: string }[] = []
    const visit = (records: BusiTreeNode[], path: string[]) => {
      for (const n of records) {
        if (n.leaf) continue
        const name =
          n.name === 'root' && String(n.id) === '0' ? i18n('spreadsheet.root_folder') : n.name
        const parts = [...path, name]
        if (n.weight > 0) dest.push({ id: String(n.id), name: parts.join(' / ') })
        if (n.children) visit(n.children, parts)
      }
    }
    visit(nodes, [])
    folders.value = dest
    pid.value = (props.parentId && dest.find(d => d.id === props.parentId)?.id) || dest[0]?.id || ''
    if (!pid.value) error.value = t('no_folders')
  } catch (e) {
    if (active.value) error.value = getErrorMessage(e, t('folder_error'))
  } finally {
    if (active.value) initPending.value = false
  }
}
const refreshCatalog = async (notify = false) => {
  if (!pid.value) return
  const v = ++catalogGeneration
  try {
    const next = await getVisualizationCatalog(context())
    if (!active.value || v !== catalogGeneration) return
    catalog.value = next
    catalogLoaded.value = true
    if (notify) messages.value.push({ user: false, text: t('datasets_changed') })
  } catch (e) {
    if (active.value && v === catalogGeneration)
      error.value = getErrorMessage(e, t('refresh_failed'))
    throw e
  }
}
watch(pid, (_, before) => {
  if (before) {
    ++generation
    preparing.value = false
    conversation.close()
    suggestion.value = proof.value = undo.value = undefined
    submission = undefined
    messages.value = []
    selected.value = ''
    componentIds = {}
    step.value = 1
  }
  catalogLoaded.value = false
  ++catalogGeneration
  catalog.value = []
  error.value = ''
  if (pid.value) void refreshCatalog().catch(() => undefined)
})
function visibleMessage(e: unknown, fallback: string) {
  return e instanceof DOMException && e.name === 'AbortError'
    ? t('stopped')
    : getErrorMessage(e, t(fallback))
}
function snapshot(): SavedSuggestion | undefined {
  if (!suggestion.value || !proof.value) return
  return {
    plan: cloneDeep(suggestion.value),
    proof: proof.value,
    order: [...order.value],
    included: [...included.value]
  }
}
async function generate(preparedId?: string) {
  if (busy.value || saving.value || !pid.value) return
  const initial = step.value === 1
  const question = (initial ? purpose.value : input.value).trim()
  if (!question) return
  error.value = ''
  const before = snapshot()
  const ticket = ++generation
  const current = () => active.value && ticket === generation
  progress.value = startProgress()
  preparing.value = true
  try {
    const ctx = context()
    if (preparedId) ctx.datasetIds = [preparedId]
    const result = await conversation.generate(ctx, question)
    if (!current()) return
    advance(progress.value, 'catalog')
    await refreshCatalog()
    if (!current()) return
    if (before && !initial) undo.value = before
    else undo.value = undefined
    const keys = itemsOf(result.plan).map(i => i.key)
    const oldKeys = new Set(before?.order)
    const kept = new Set(before?.included)
    suggestion.value = result.plan
    proof.value = result.proof
    order.value = keys
    included.value = new Set(keys.filter(key => initial || !oldKeys.has(key) || kept.has(key)))
    if (!keys.includes(selected.value)) selected.value = ''
    const pageQuestions = new Set(result.plan.questions)
    const chartQuestions = result.plan.charts.flatMap(chart =>
      (chart.questions || [])
        .filter(message => !pageQuestions.has(message))
        .map(message => chart.title + ' · ' + message)
    )
    const questions = [...pageQuestions, ...chartQuestions]
    messages.value.push(
      { user: true, text: question },
      {
        user: false,
        text: questions.length ? questions.join('\n') : t('source_ack')
      }
    )
    step.value = 2
    side.value = 'assistant'
    tab.value = 'preview'
    input.value = ''
    submission = undefined
  } catch (e) {
    if (current()) error.value = visibleMessage(e, 'failed')
  } finally {
    if (current()) preparing.value = false
  }
}
function stopGeneration() {
  ++generation
  conversation.stop()
  preparing.value = false
  error.value = t('stopped')
}
function restore() {
  const last = undo.value
  if (!last || busy.value || saving.value) return
  suggestion.value = last.plan
  proof.value = last.proof
  order.value = [...last.order]
  included.value = new Set(last.included)
  undo.value = undefined
  submission = undefined
  error.value = ''
}
const allItems = computed(() => {
  if (!suggestion.value) return []
  const lookup = new Map(itemsOf(suggestion.value).map(i => [i.key, i]))
  return order.value.map(k => lookup.get(k)).filter((i): i is CreationItem => !!i)
})
const item = computed(() => allItems.value.find(i => i.key === selected.value))
const retained = computed(() =>
  suggestion.value ? retainedPlan(suggestion.value, included.value, order.value) : undefined
)
const invalid = computed(() => {
  const p = retained.value
  return p
    ? itemsOf(p)
        .map(i => ({ item: i, problem: issue(i, catalog.value, p.charts) }))
        .filter(r => r.problem)
    : []
})
const preview = computed(() => {
  const p = retained.value
  if (!p) return undefined
  const omit = new Set(invalid.value.map(r => r.item.key))
  const usable = retainedPlan(
    p,
    new Set(
      itemsOf(p)
        .map(i => i.key)
        .filter(k => !omit.has(k))
    ),
    order.value
  )
  if (!usable.charts.length) return undefined
  try {
    const page = materializePage(usable, catalog.value, props.canvasType, { componentIds })
    Object.assign(componentIds, page.componentIds)
    return { page, plan: usable }
  } catch {
    return { problem: t('layout_limit') }
  }
})
type Preview = NonNullable<typeof preview.value>
const previousPreview = shallowRef<Preview>()
watch(
  preview,
  value => {
    if (value?.page) previousPreview.value = value
    else if (!value?.problem) previousPreview.value = undefined
  },
  { flush: 'sync' }
)
const shownPreview = computed(() =>
  preview.value?.problem ? previousPreview.value : preview.value
)
const canSave = computed(
  () =>
    !!preview.value?.page &&
    !!retained.value?.charts.length &&
    !retained.value.questions.length &&
    !invalid.value.length &&
    !!retained.value.name.trim() &&
    !busy.value &&
    !saving.value
)
function select(key: string) {
  selected.value = key
  side.value = 'settings'
}
function edit(next: CreationItem) {
  if (!suggestion.value || busy.value || saving.value) return
  const p = suggestion.value
  suggestion.value = isChart(next)
    ? { ...p, charts: p.charts.map(c => (c.key === next.key ? next : c)) }
    : { ...p, queries: p.queries.map(q => (q.key === next.key ? next : q)) }
  error.value = ''
}
function include(keys: string[], checked: boolean) {
  if (busy.value || saving.value) return
  const copy = new Set(included.value)
  for (const key of keys)
    if (checked) copy.add(key)
    else copy.delete(key)
  included.value = copy
  error.value = ''
}
function move(key: string, to: number) {
  if (busy.value || saving.value) return
  const pos = order.value.indexOf(key)
  if (pos < 0 || !Number.isInteger(to) || to < 1 || to > order.value.length) return
  const target = allItems.value.find(item => item.key === key)
  const at = allItems.value[to - 1]
  if (target && at && isChart(target) !== isChart(at)) {
    ElMessage.info(t('query_order'))
    return
  }
  if (!target || !at) return
  const group = allItems.value
    .filter(item => isChart(item) === isChart(target))
    .map(item => item.key)
  const nextIndex = group.indexOf(at.key)
  group.splice(group.indexOf(key), 1)
  group.splice(nextIndex, 0, key)
  let index = 0
  order.value = allItems.value.map(item =>
    isChart(item) === isChart(target) ? group[index++] : item.key
  )
}
function rename(commit = true) {
  if (!editingName.value) return
  editingName.value = false
  if (commit && suggestion.value && draftName.value.trim())
    suggestion.value = { ...suggestion.value, name: draftName.value.trim() }
}
function beginName() {
  draftName.value = suggestion.value?.name || ''
  editingName.value = true
}
async function saveDraft() {
  if (saving.value || !canSave.value || !retained.value || !proof.value) return
  if (savedId.value) {
    emit('created', savedId.value)
    return
  }
  saving.value = true
  error.value = ''
  try {
    const plan = cloneDeep(retained.value)
    const source = JSON.stringify([pid.value, plan, proof.value])
    if (submission?.source !== source) {
      const verified = await conversation.verify(context(), plan, proof.value)
      if (!active.value) return
      const fields = await hydrateAuthoringCatalog(verified, catalog.value)
      if (!active.value) return
      const native = materializePage(verified, fields, props.canvasType, { componentIds })
      const canvas = {
        pid: pid.value,
        busiFlag: props.canvasType,
        type: props.canvasType,
        name: verified.name,
        nodeType: 'leaf',
        status: 0,
        componentData: JSON.stringify(native.componentData),
        canvasStyleData: JSON.stringify(native.canvasStyleData),
        canvasViewInfo: native.canvasViewInfo
      }
      submission = {
        source,
        payload: {
          requestId: uuid.v4(),
          plan: verified,
          proof: proof.value,
          canvas,
          componentIds: native.componentIds
        }
      }
    }
    const id = await createAuthoringDraft(submission.payload)
    if (active.value) {
      savedId.value = id
      emit('created', id)
    }
  } catch (e) {
    if (active.value) error.value = visibleMessage(e, 'spec_error')
  } finally {
    if (active.value) saving.value = false
  }
}
function previous() {
  if (busy.value || saving.value) return
  step.value = 1
  error.value = ''
}
function cancel() {
  if (!saving.value) emit('close')
}
onMounted(initialize)
onBeforeUnmount(() => {
  active.value = false
  catalogGeneration++
})
</script>
<template>
  <el-dialog
    :model-value="true"
    append-to-body
    class="ai-create-dialog"
    :title="viewTitle"
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    :show-close="!saving"
    @close="cancel"
  >
    <div class="wizard">
      <header class="wizard-steps">
        <span :class="{ current: step === 1 }">{{ t('purpose') }}</span
        ><span aria-hidden="true">›</span
        ><span :class="{ current: step === 2 }">{{ t('preview_step') }}</span>
      </header>
      <div v-if="error" role="alert" class="notice">
        {{ error }}
        <el-button v-if="step === 1 && !pid" link @click="initialize">{{ t('retry') }}</el-button>
      </div>
      <div v-if="step === 1" class="step-body">
        <AiGenerationTrace
          v-if="busy"
          class="generation-skeleton"
          :progress="progress"
          :sources="[]"
        />
        <CreationPurpose
          v-else
          v-model:purpose="purpose"
          v-model:layout="layout"
          v-model:theme="theme"
          v-model:pid="pid"
          :folders="folders"
          :busy="busy || initPending"
        />
        <div v-if="pid && catalogLoaded && !catalog.length && !busy" class="pending">
          <p>{{ t('dataset_handback') }}</p>
          <el-button secondary @click="prepareDataset">{{ t('open_dataset') }}</el-button>
          <el-button link @click="refreshCatalog().catch(() => undefined)">{{
            t('reload_catalog')
          }}</el-button>
        </div>
      </div>
      <template v-else-if="suggestion">
        <header class="plan-head">
          <el-input
            v-if="editingName"
            v-model="draftName"
            autofocus
            maxlength="64"
            :aria-label="t('name')"
            @blur="rename()"
            @keyup.enter="rename()"
            @keydown.esc.stop="rename(false)"
          />
          <button
            v-else
            class="editable"
            type="button"
            :disabled="saving || busy"
            :aria-label="t('name')"
            @click="beginName"
          >
            {{ suggestion.name }} <span>✎</span>
          </button>
          <div class="seg">
            <button type="button" :aria-pressed="tab === 'preview'" @click="tab = 'preview'">
              {{ t('preview') }}</button
            ><button type="button" :aria-pressed="tab === 'list'" @click="tab = 'list'">
              {{ t('list') }}
            </button>
          </div>
        </header>
        <div class="design-body" :class="{ locked: saving || busy }">
          <CreationList
            v-show="tab === 'list'"
            :inert="saving || busy"
            :items="allItems"
            :catalog="catalog"
            :included="included"
            :selected="selected"
            @select="select"
            @include="include"
            @move="move"
          />
          <div v-show="tab === 'preview'" class="preview-pane" :inert="saving || busy">
            <div v-if="preview?.problem" class="notice" role="alert">{{ preview.problem }}</div>
            <CreationCanvas
              v-if="shownPreview?.page"
              :plan="shownPreview.plan"
              :page="shownPreview.page"
              :selected="selected"
              :screen="canvasType === 'dataV'"
              :catalog="catalog"
              @select="select"
            />
            <el-empty v-else :description="preview?.problem || t('empty_chart')" />
            <div v-if="invalid.length" class="issue-list">
              <button v-for="r in invalid" :key="r.item.key" @click="select(r.item.key)">
                {{ r.item.title }} · {{ t(r.problem) }}
              </button>
            </div>
          </div>
          <aside class="side">
            <div class="seg">
              <button
                type="button"
                :aria-pressed="side === 'assistant'"
                @click="side = 'assistant'"
              >
                {{ t('assistant') }}</button
              ><button type="button" :aria-pressed="side === 'settings'" @click="side = 'settings'">
                {{ t('component_settings') }}
              </button>
            </div>
            <div v-show="side === 'assistant'" class="chat">
              <div class="log" aria-live="polite">
                <p v-for="(m, i) in messages" :key="i" :class="{ user: m.user }">{{ m.text }}</p>
                <AiGenerationTrace
                  v-if="busy"
                  class="wizard-trace"
                  :progress="progress"
                  :sources="[]"
                />
                <details v-if="suggestion.advice.length">
                  <summary>{{ t('advice') }}</summary>
                  <ul>
                    <li v-for="note in suggestion.advice" :key="note">{{ note }}</li>
                  </ul>
                </details>
                <el-button v-if="undo" link @click="restore">{{ t('undo') }}</el-button>
                <div
                  v-if="suggestion.questions.length || invalid.length || !suggestion.charts.length"
                  class="modeling"
                >
                  <el-button
                    v-if="suggestion.dataPreparation || !catalog.length"
                    secondary
                    @click="prepareDataset"
                  >
                    {{
                      t(
                        suggestion.dataPreparation?.kind === 'calculation'
                          ? 'editor.data_calculate'
                          : 'open_dataset'
                      )
                    }}
                  </el-button>
                  <el-button link @click="refreshCatalog(true).catch(() => undefined)">{{
                    t('reload_catalog')
                  }}</el-button>
                </div>
              </div>
              <div class="compose">
                <el-input
                  v-model="input"
                  type="textarea"
                  :rows="3"
                  maxlength="2000"
                  :disabled="busy || saving"
                  :placeholder="t('ask')"
                  @keydown.ctrl.enter.prevent="generate()"
                /><el-button v-if="busy" @click="stopGeneration">{{ t('stop') }}</el-button
                ><el-button
                  v-else
                  type="primary"
                  :disabled="!input.trim() || saving"
                  @click="generate()"
                  >{{ t('send') }}</el-button
                >
              </div>
            </div>
            <div v-if="side === 'settings'" class="setting-scroll" :inert="saving || busy">
              <CreationSettings
                v-if="item"
                :item="item"
                :catalog="catalog"
                :charts="suggestion.charts"
                :position="order.indexOf(item.key) + 1"
                :total="order.length"
                @update="edit"
                @move="move"
              /><el-empty v-else :description="t('select_component')" />
            </div>
          </aside>
        </div>
      </template>
      <footer>
        <AiThinkingIndicator
          v-if="conversation.busy.value"
          class="generation-status"
          :label="t('generating')"
        />
        <span v-else-if="preparing" class="generation-status" role="status">{{
          i18n('visualization.data_loading')
        }}</span>
        <el-button secondary :disabled="saving" @click="cancel">{{
          i18n('common.cancel')
        }}</el-button>
        <template v-if="step === 1"
          ><el-button v-if="busy" @click="stopGeneration">{{ t('stop') }}</el-button
          ><el-button
            v-else
            type="primary"
            :disabled="!purpose.trim() || !pid || initPending"
            @click="generate()"
            >{{ t('generate') }}</el-button
          ></template
        >
        <template v-else
          ><el-button secondary :disabled="busy || saving" @click="previous">{{
            t('previous')
          }}</el-button
          ><el-button type="primary" :loading="saving" :disabled="!canSave" @click="saveDraft">{{
            t('save')
          }}</el-button></template
        >
      </footer>
    </div>
  </el-dialog>
  <DatasetPreparationDialog
    v-if="preparation"
    :task="preparation.task"
    @close="preparation = undefined"
    @saved="resumeDataset"
  />
</template>
<style>
.ed-dialog.ai-create-dialog {
  display: flex;
  width: min(1280px, 96vw);
  max-height: 92vh;
  padding: 0;
  margin: 4vh auto !important;
  overflow: hidden;
  flex-direction: column;
}

.ai-create-dialog > [class~='ed-dialog__header'] {
  padding: 16px 20px;
  margin: 0;
  border-bottom: 1px solid #dee0e3;
}

.ai-create-dialog > [class~='ed-dialog__body'] {
  display: flex;
  min-height: 0;
  padding: 0 !important;
  flex: 1;
}
</style>
<style scoped>
.wizard {
  display: flex;
  width: 100%;
  height: min(820px, calc(92vh - 58px));
  min-height: 0;
  color: #1f2329;
  flex-direction: column;
}

.wizard-steps,
.plan-head,
footer {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 12px 20px;
  border-bottom: 1px solid #dee0e3;
  flex: none;
}

.wizard-steps {
  font-size: 14px;
  color: #767d87;
  justify-content: center;
}

.wizard-steps .current {
  font-weight: 600;
  color: #245bdb;
}

.step-body {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.generation-skeleton,
.wizard-trace {
  --text: var(--ed-text-color-primary, #1f2329);
  --muted: var(--ed-text-color-secondary, #646a73);
  --accent: var(--ed-color-primary, #245bdb);
}

.generation-skeleton {
  max-width: 720px;
  padding: 32px 24px;
  margin: 0 auto;
}

.notice,
.issue-list {
  padding: 8px 16px;
  font-size: 13px;
  color: #8f5611;
  background: #fff7e9;
}

.pending {
  max-width: 640px;
  padding: 12px;
  margin: 8px auto;
  color: #646a73;
}

.plan-head {
  justify-content: space-between;
}

.editable {
  overflow: hidden;
  font-size: 17px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.editable span {
  color: #6a7485;
}

.plan-head .ed-input {
  max-width: 460px;
}

.seg {
  display: flex;
  align-items: center;
  flex: none;
  gap: 2px;
}

.seg button,
.editable {
  color: inherit;
  text-align: left;
  cursor: pointer;
  background: none;
  border: 0;
}

.seg button {
  padding: 7px 10px;
  font-size: 13px;
  border-radius: 4px;
}

.seg button[aria-pressed='true'] {
  color: #245bdb;
  background: #edf4ff;
}

.design-body {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.preview-pane {
  display: flex;
  min-width: 0;
  min-height: 0;
  flex: 1;
  flex-direction: column;
}

.side {
  display: flex;
  width: clamp(270px, 28vw, 360px);
  min-height: 0;
  border-left: 1px solid #dee0e3;
  flex: none;
  flex-direction: column;
}

.side > .seg {
  padding: 10px 12px;
  border-bottom: 1px solid #dee0e3;
}

.setting-scroll,
.log {
  min-height: 0;
  overflow: auto;
  flex: 1;
}

.chat {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
}

.log,
.compose {
  padding: 12px;
}

.log p {
  font-size: 13px;
  line-height: 1.55;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.log .user {
  padding: 9px;
  background: #eef4ff;
  border-radius: 6px;
}

.compose {
  display: grid;
  border-top: 1px solid #dee0e3;
  gap: 8px;
  justify-items: end;
}

.issue-list {
  max-height: 75px;
  overflow: auto;
}

.issue-list button {
  display: block;
  color: inherit;
  text-align: left;
  cursor: pointer;
  background: none;
  border: 0;
}

.modeling {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.locked :is(.component-list, .preview-pane, .setting-scroll) {
  pointer-events: none;
  opacity: 0.72;
}

footer {
  border-top: 1px solid #dee0e3;
  border-bottom: 0;
  justify-content: flex-end;
  flex-wrap: wrap;
}

.generation-status {
  margin-inline-end: auto;
}

@media (max-width: 720px) {
  .side {
    width: 42%;
    min-width: 184px;
  }

  .plan-head,
  .wizard-steps,
  footer {
    padding: 8px;
    gap: 8px;
  }

  .seg button {
    padding: 6px 4px;
  }
}
</style>
