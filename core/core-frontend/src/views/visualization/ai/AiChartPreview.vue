<script setup lang="ts">
import { computed, nextTick, provide, ref, shallowRef, watch } from 'vue'
import { cloneDeep } from 'lodash-es'
import { getData } from '@/api/chart'
import { ACTION_SELECTION } from '@/custom-component/component-list'
import { useI18n } from '@/hooks/web/useI18n'
import { isolateChartRuntime } from '@/hooks/web/useChartRuntimeCache'
import { chartDataLoaderKey } from '@/hooks/web/useChartDataLoader'
import ChartComponentG2Plot from '@/views/chart/components/views/components/ChartComponentG2Plot.vue'
import ChartComponentS2 from '@/views/chart/components/views/components/ChartComponentS2.vue'
import DeIndicator from '@/custom-component/indicator/DeIndicator.vue'
import { demoChartResponse, type AuthoringDemoFilter } from './demoData'
import chartViewManager from '@/views/chart/components/js/panel'
import { ChartLibraryType } from '@/views/chart/components/js/panel/types'

const props = defineProps<{
  scale?: number
  view: ChartObj
  filters?: AuthoringDemoFilter[]
  mode?: 'demo' | 'live' | 'cached'
  cachedData?: Partial<Chart['data']>
}>()

// The renderers augment their local view while drawing. Never publish those changes to the plan.
const localView = computed(() => cloneDeep(props.view))
const renderer = computed(() => {
  if (props.view.type === 'indicator') return DeIndicator
  if (
    chartViewManager.getChartView(props.view.render, props.view.type)?.library ===
    ChartLibraryType.S2
  )
    return ChartComponentS2
  return ChartComponentG2Plot
})
const chart = ref<{ calcData: (view: ChartObj, done?: () => void) => Promise<unknown> }>()
const element = computed(() => ({
  id: props.view.id,
  canvasId: 'canvas-main',
  actionSelection: { ...ACTION_SELECTION },
  style: {},
  propValue: {}
}))
provide('chartExtRequest', shallowRef({}))
const { t } = useI18n()
isolateChartRuntime()
provide(chartDataLoaderKey, async (view, request) => {
  if (props.mode === 'live') return getData(view, request)
  if (props.mode === 'cached') {
    return { ...view, data: cloneDeep(props.cachedData), drillFilters: [] }
  }
  return demoChartResponse(view, props.filters)
})
let revision = 0
watch(
  [chart, localView, () => props.filters, () => props.mode, () => props.cachedData],
  async () => {
    const seq = ++revision
    await nextTick()
    if (!chart.value || seq !== revision) return
    const view = localView.value
    const preview = {
      ...view,
      resultMode: props.mode === 'live' ? 'custom' : view.resultMode,
      resultCount:
        props.mode === 'live' ? Math.min(view.resultCount || 100, 100) : view.resultCount,
      chartExtRequest: { ...view.chartExtRequest }
    }
    await chart.value.calcData(preview)
  },
  { immediate: true, deep: true, flush: 'post' }
)
</script>

<template>
  <div class="ai-chart-preview">
    <span v-if="mode === 'cached' && !cachedData">{{ t('commons.no_data_now') }}</span>
    <component
      v-else
      :is="renderer"
      :key="view.id + '-' + view.type"
      ref="chart"
      :element="element"
      :scale="scale ?? 1"
      :view="localView"
      :common-params="{}"
      show-position="ai-preview"
    />
  </div>
</template>

<style scoped>
.ai-chart-preview {
  width: 100%;
  height: 100%;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
}
</style>
