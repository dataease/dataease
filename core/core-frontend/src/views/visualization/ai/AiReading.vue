<script setup lang="ts">
import { computed, onScopeDispose, ref, watch } from 'vue'
import { getAiAvailability } from '@/api/aiConversation'
import { interpretVisualization } from '@/api/aiVisualization'
import type { AuthoringCanvasType } from '@/api/visualization/authoringTypes'
import { readingCharts } from '@/hooks/web/useChartRuntimeCache'
import { useI18n } from '@/hooks/web/useI18n'
import { useUserStoreWithOut } from '@/store/modules/user'
import AiThinkingIndicator from '@/views/common/ai-visualization/AiThinkingIndicator.vue'

const props = defineProps<{ resourceId: string; canvasType: AuthoringCanvasType }>()
const user = useUserStoreWithOut()
const { t } = useI18n('ai_authoring')
const anchor = ref<HTMLElement>()
const available = ref(false)
const opened = ref(false)
const selectionLimit = 16
const manualSelection = ref<string[]>()
const question = ref('')
const result = ref('')
const feedback = ref('')
const busy = ref(false)
let running: AbortController | undefined
const charts = computed(() =>
  opened.value
    ? readingCharts(
        anchor.value?.closest<HTMLElement>('.preview-area, [data-reading-canvas]') || undefined,
        props.resourceId
      )
    : []
)
const selected = computed({
  get: () => manualSelection.value ?? charts.value.slice(0, selectionLimit).map(c => c.viewId),
  set: (ids: string[]) => {
    manualSelection.value = ids
  }
})
const chosen = computed(() => charts.value.filter(c => selected.value.includes(c.viewId)))
const version = computed(() => JSON.stringify(chosen.value.map(c => [c.viewId, c.version])))
function stop() {
  running?.abort()
  running = undefined
  busy.value = false
}
watch(
  () => [props.resourceId, user.uid, user.oid, user.proxyInfo.proxy, user.proxyInfo.proxyOid],
  async (_, __, cleanup) => {
    const read = new AbortController()
    cleanup(() => read.abort())
    opened.value = available.value = false
    stop()
    try {
      const response = await getAiAvailability(read.signal)
      if (!read.signal.aborted) available.value = response.available
    } catch {
      /* The native viewer remains usable when the optional service is unavailable. */
    }
  },
  { immediate: true }
)
watch(
  version,
  () => {
    if (!result.value && !busy.value) return
    stop()
    result.value = ''
    feedback.value = t('reading.changed')
  },
  { flush: 'sync' }
)
// The drawer displays one answer for the current question. Invalidate an old
// request before it can finish under a different question, even in the same tick.
watch(
  () => question.value.trim(),
  () => {
    stop()
    result.value = feedback.value = ''
  },
  { flush: 'sync' }
)
watch(opened, open => {
  stop()
  result.value = feedback.value = ''
  if (open) {
    manualSelection.value = undefined
    question.value = t('reading.example')
  }
})
onScopeDispose(stop)
async function interpret() {
  if (!chosen.value.length || !question.value.trim() || busy.value) return
  const entries = chosen.value.map(({ viewId, chartExtRequest }) => ({ viewId, chartExtRequest }))
  const request = new AbortController()
  const start = version.value
  running = request
  busy.value = true
  result.value = feedback.value = ''
  try {
    const answer = await interpretVisualization(
      { resourceId: props.resourceId, canvasType: props.canvasType, charts: entries },
      question.value.trim(),
      request.signal
    )
    if (!request.signal.aborted && start === version.value) result.value = answer
  } catch (error) {
    if (!request.signal.aborted)
      feedback.value = error instanceof Error ? error.message : t('failed')
  } finally {
    if (running === request) stop()
  }
}
</script>
<template>
  <span ref="anchor" v-if="available" class="reading-entry">
    <el-button secondary @click="opened = true">{{ t('reading.title') }}</el-button>
    <el-drawer
      v-model="opened"
      :title="t('reading.title')"
      size="min(440px, 90vw)"
      append-to-body
      destroy-on-close
    >
      <div class="reading-body">
        <p>{{ t('reading.select', { count: selectionLimit }) }}</p>
        <el-select
          v-model="selected"
          multiple
          :multiple-limit="selectionLimit"
          collapse-tags
          collapse-tags-tooltip
          :aria-label="t('reading.charts')"
          :placeholder="t('reading.charts')"
        >
          <el-option
            v-for="chart in charts"
            :key="chart.viewId"
            :value="chart.viewId"
            :label="chart.title"
          />
        </el-select>
        <p v-if="!charts.length" role="status">{{ t('reading.empty') }}</p>
        <el-input
          v-model="question"
          type="textarea"
          :rows="3"
          :maxlength="1000"
          :aria-label="t('reading.question')"
        />
        <div>
          <el-button v-if="busy" @click="stop">{{ t('stop') }}</el-button>
          <el-button
            v-else
            type="primary"
            :disabled="!chosen.length || !question.trim()"
            @click="interpret"
            >{{ t('reading.ask') }}</el-button
          >
        </div>
        <AiThinkingIndicator v-if="busy" :label="t('reading.loading')" />
        <p v-if="feedback" role="status">{{ feedback }}</p>
        <section v-if="result" aria-live="polite">
          <p class="reading-result">{{ result }}</p>
          <small>{{ t('reading.sources') }} · {{ chosen.map(c => c.title).join('、') }}</small>
        </section>
      </div>
    </el-drawer>
  </span>
</template>
<style scoped>
.reading-entry {
  display: inline-flex;
  margin-inline-end: 8px;
}

.reading-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.reading-body p {
  margin: 0;
  line-height: 1.65;
}

.reading-result {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
