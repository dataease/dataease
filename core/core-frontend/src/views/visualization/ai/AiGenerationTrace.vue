<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import ProgressMark from '@/assets/svg/ai-authoring-progress.svg'
import Chevron from '@/assets/svg/icon_right_outlined.svg'
import type { AuthoringProgress } from './authoringProgress'

const props = defineProps<{
  progress: AuthoringProgress
  failed?: boolean
  waiting?: boolean
  stopped?: boolean
  sources: { name: string; charts: string[]; unused: boolean }[]
}>()
const { t } = useI18n('ai_authoring')
const now = ref(Date.now())
const expanded = ref(true)
const selected = ref(-1)
const running = computed(() => !props.progress.ended)
const sourceNames = computed(() =>
  props.sources
    .filter(source => !source.unused)
    .map(source => source.name)
    .join(t('editor.list_separator'))
)
const current = computed(() => (running.value ? props.progress.steps.at(-1) : undefined))
const showingRepairs = computed(
  () =>
    props.progress.outcome === 'improved' &&
    props.progress.steps[selected.value]?.stage === 'recheck'
)
const actions = computed(() =>
  Array.from(new Set(props.progress.adjustments))
    .map(key => t('chat.repairs.' + key))
    .join(t('editor.list_separator'))
)
const isCapture = (stage?: string) => stage === 'mask' || stage === 'captureOriginal'
function elapsed(start: number, end?: number) {
  const ms = (end ?? props.progress.ended ?? now.value) - start
  return ms < 1000 ? '<1s' : Math.round(ms / 1000) + 's'
}
watch(
  running,
  (active, _, onCleanup) => {
    expanded.value = active
    if (!active) return
    now.value = Date.now()
    const timer = window.setInterval(() => (now.value = Date.now()), 1000)
    onCleanup(() => clearInterval(timer))
  },
  { immediate: true }
)
const status = computed(() => {
  if (props.stopped) return t('chat.cancelled')
  if (props.failed) return t('chat.failed')
  if (!running.value && props.waiting) return t('needs_input')
  if (!running.value) return t('chat.finished')
  return t('chat.running')
})
</script>

<template>
  <div class="generation-trace">
    <button
      type="button"
      class="trace-toggle"
      :aria-expanded="expanded"
      :class="{ running }"
      @click="expanded = !expanded"
    >
      <ProgressMark class="trace-icon" aria-hidden="true" />
      <span>{{ status }}</span>
      <span v-if="!running" class="trace-duration">{{ elapsed(progress.started) }}</span>
      <Chevron v-if="progress.steps.length" class="trace-chevron" aria-hidden="true" />
    </button>
    <div class="trace-live" role="status" aria-atomic="true">
      {{ current ? t('chat.steps.' + current.stage) : status }}
    </div>
    <ol v-if="expanded || current" class="trace-steps">
      <li
        v-for="(step, index) in progress.steps"
        v-show="expanded || step === current"
        :key="index"
        :class="{ current: step === current }"
      >
        <button
          type="button"
          class="trace-step"
          :aria-expanded="selected === index"
          @click="selected = selected === index ? -1 : index"
        >
          <i v-if="step === current" class="trace-spinner" aria-hidden="true"></i>
          <span>{{ t('chat.steps.' + step.stage) }}</span>
          <span v-if="step.round" class="trace-duration">{{
            t('chat.reviewPass', { n: step.round })
          }}</span>
          <span v-if="step.stage === 'query' && progress.total" class="trace-duration"
            >{{ progress.queried }}/{{ progress.total }}</span
          >
          <Chevron class="trace-chevron" aria-hidden="true" />
        </button>
        <div v-if="selected === index" class="step-info">
          <span class="trace-duration">{{
            elapsed(step.started, progress.steps[index + 1]?.started)
          }}</span>
          <span v-if="step.detail">{{ t('chat.designDetail.' + step.detail) }}</span>
          <span v-else-if="step.stage === 'measure' && progress.measured != null">
            {{ t('chat.measured', { count: progress.measured, choices: progress.choices }) }}
          </span>
          <span v-else-if="step.stage === 'recheck' && actions">{{ actions }}</span>
          <span v-else-if="step.stage === 'vision' && isCapture(progress.steps[index + 1]?.stage)">
            {{ t('chat.visionStatus.verified') }}
          </span>
          <span v-else-if="step.stage === 'vision' && progress.visionStatus">
            {{ t('chat.visionStatus.' + progress.visionStatus) }}
          </span>
          <span v-else-if="isCapture(step.stage) && progress.visionStatus">
            {{ t(progress.visionStatus === 'verified' ? 'chat.maskReady' : 'chat.maskSkipped') }}
          </span>
          <span
            v-else-if="
              ['visualReview', 'proposeDesign'].includes(step.stage) && progress.reviewMode
            "
          >
            {{ t('chat.reviewMode.' + progress.reviewMode) }}
            {{ progress.choices ? t('chat.choices', { count: progress.choices }) : '' }}
          </span>
          <span v-else-if="['query', 'build'].includes(step.stage) && progress.total">{{
            t('chat.chartCount', { count: progress.total })
          }}</span>
          <span
            v-else-if="['catalog', 'create', 'dataReview'].includes(step.stage) && sources.length"
            >{{ sourceNames }}</span
          >
          <span v-else-if="step === current">{{ status }}</span>
        </div>
      </li>
    </ol>
    <div
      v-if="expanded && progress.outcome && !failed && !stopped && !showingRepairs"
      class="trace-result"
    >
      {{ t('chat.outcome.' + progress.outcome, { actions }) }}
      <div v-if="progress.reviewStop && progress.outcome !== 'unavailable'">
        {{ t('chat.reviewStop.' + progress.reviewStop) }}
      </div>
    </div>
    <div
      v-if="progress.imageFindings?.length && !failed && !stopped && !running"
      class="trace-result"
    >
      <div v-for="finding in progress.imageFindings" :key="finding.componentId + finding.issue">
        {{ t('chat.imageFinding.' + finding.issue, { title: finding.title }) }}
      </div>
    </div>
    <div
      v-if="
        !failed &&
        !stopped &&
        (progress.templateName ||
          progress.imageReference ||
          progress.referenceUnavailable ||
          progress.referenceUnplaced ||
          progress.comparedReference ||
          progress.checkedGeometry)
      "
      class="trace-result"
      data-design-result
    >
      <div v-if="progress.templateName">
        {{
          t(progress.templateAuto ? 'reference.autoSelected' : 'reference.chosen', {
            name: progress.templateName
          })
        }}
      </div>
      <div v-if="progress.templateSummary" data-template-binding>
        {{ t('reference.binding', progress.templateSummary) }}
        <div v-if="progress.templateSummary.omittedImages">
          {{ t('reference.omittedImages', { count: progress.templateSummary.omittedImages }) }}
        </div>
        <div v-if="progress.templateSummary.pending">
          {{ t('reference.pendingSlots', progress.templateSummary) }}
        </div>
        <div v-if="progress.templateSummary.repeated">
          {{ t('reference.repeated', progress.templateSummary) }}
        </div>
      </div>
      <div v-if="progress.imageReference">
        {{ t('reference.' + progress.imageReference.source) }} ·
        {{ t('reference.modes.' + progress.imageReference.mode) }}
      </div>
      <div v-if="progress.referenceUnavailable">{{ t('reference.templateUnavailable') }}</div>
      <div v-if="progress.referenceUnplaced">{{ t('reference.unplaced') }}</div>
      <div v-if="progress.referenceArtUnavailable">{{ t('reference.artUnavailable') }}</div>
      <div v-if="progress.calibratedReference">{{ t('reference.calibrated') }}</div>
      <div v-for="(repair, index) in progress.spaceRepairs" :key="index">
        {{
          t('reference.reflowed', {
            area: t('reference.space.' + repair.side),
            count: repair.count
          })
        }}
        <span v-if="repair.space">
          {{
            t('reference.spaceChange', {
              length: t('reference.span.' + repair.space.axis),
              before: repair.space.before,
              after: repair.space.after
            })
          }}
        </span>
      </div>
      <div v-if="progress.referenceRestored && !progress.spaceRepairs?.length">
        {{ t('reference.restored') }}
      </div>
      <div v-if="progress.referenceGap && waiting">
        {{ t('reference.openSpace', { area: t('reference.space.' + progress.referenceGap) }) }}
      </div>
      <div v-if="progress.referenceFallback">{{ t('reference.fallback') }}</div>
      <div v-if="progress.referenceAdapted">{{ t('reference.adapted') }}</div>
      <div v-if="progress.comparedReference">{{ t('reference.compare') }}</div>
      <div v-else-if="progress.checkedGeometry">{{ t('reference.geometry') }}</div>
    </div>
    <div v-if="progress.empty && !failed && !stopped" class="trace-result">
      {{ t('chat.emptyCharts', { count: progress.empty }) }}
    </div>
    <details
      v-if="!running && sources.length > 1 && sources.some(s => s.charts.length)"
      class="trace-sources"
    >
      <summary>
        <span>{{ t('chat.sources') }}</span
        >{{ sourceNames }}
      </summary>
      <div v-for="(source, index) in sources" :key="index" class="source-charts">
        <strong>{{ source.name }}</strong>
        <div>
          {{ source.unused ? t('chat.notUsed') : source.charts.join(t('editor.list_separator')) }}
        </div>
      </div>
    </details>
    <p v-else-if="sources.length && !running" class="trace-sources">
      <span>{{ t('chat.sources') }}</span
      >{{ sourceNames }}
    </p>
  </div>
</template>

<style lang="less" scoped>
.generation-trace {
  position: relative;
  display: grid;
  gap: 10px;
  margin: 0 0 12px;
  font-size: 14px;
  line-height: 24px;
  color: var(--muted);
}

.trace-toggle,
.trace-step {
  display: flex;
  align-items: center;
  gap: 8px;
  width: fit-content;
  padding: 0;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  text-align: start;
  cursor: pointer;

  &:hover {
    color: var(--accent);
  }
}

.trace-icon {
  width: 16px;
  height: 16px;
}

.running .trace-icon {
  animation: orbit 2.8s linear infinite;
}

.trace-chevron {
  flex: 0 0 12px;
  width: 12px;
  height: 12px;
  fill: currentColor;
  transition: transform 0.16s;
}

[aria-expanded='true'] .trace-chevron {
  transform: rotate(90deg);
}

.trace-duration {
  flex: none;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
  font-size: 12px;
}

.trace-steps {
  display: grid;
  gap: 10px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.trace-live {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
}

.current {
  color: var(--text);
}

.trace-spinner {
  box-sizing: border-box;
  flex: 0 0 14px;
  width: 14px;
  height: 14px;
  border: 2px solid var(--muted);
  border-top-color: transparent;
  border-radius: 50%;
  animation: orbit 0.95s linear infinite;
}

.step-info,
.trace-result {
  display: flex;
  gap: 8px;
  color: var(--muted);
  font-size: 12px;
  line-height: 20px;
  overflow-wrap: anywhere;
}

.trace-sources {
  summary {
    cursor: pointer;
  }

  .source-charts {
    margin-top: 6px;
    padding-left: 10px;
    border-left: 2px solid var(--line);

    div {
      color: var(--muted);
    }
  }

  padding-bottom: 12px;
  color: var(--text);
  border-bottom: 1px solid var(--line);
  overflow-wrap: anywhere;

  span {
    color: var(--muted);
    margin-inline-end: 6px;
  }
}

@keyframes orbit {
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .running .trace-icon,
  .trace-spinner {
    animation: none;
  }
}
</style>
