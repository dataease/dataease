<script setup lang="ts">
import { computed, provide } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { boardStyle } from './model'
import { useMetricPrimaryColor } from './symbols'
import Control from './MetricControl.vue'
import MetricSurface from './MetricSurface.vue'
const props = defineProps<{ chart: ChartObj; themes: EditorTheme }>()
const emit = defineEmits(['render'])
const { t } = useI18n()
const store = dvMainStoreWithOut()
const effect = computed(() => (props.themes === 'dark' ? 'dark' : 'light'))
provide('metric-board-effect', effect)
const config = computed(() => props.chart.customAttr.metricBoard)
const primaryColor = useMetricPrimaryColor()
const layout = computed(
  () =>
    boardStyle(
      props.chart.customAttr,
      store.canvasStyleData.dashboard.themeColor === 'dark',
      primaryColor.value,
      !!props.chart.xAxis?.length
    ).layout
)
function change(key: string, value: string) {
  const raw = (config.value.layout ??= {})
  raw[key] = value
  emit('render')
}
</script>
<template>
  <el-collapse-item name="metricBasic" :effect="effect" :title="t('chart.mb.layout')">
    <div class="mb-basic" :class="{ 'mb-dark': themes === 'dark' }">
      <div class="mb-alignment">
        <control
          v-for="key in ['align', 'vertical']"
          :key="key"
          :label="key"
          kind="align"
          :options="['start', 'center', 'end']"
          :value="layout[key]"
          @change="v => change(key, v)"
        />
      </div>
      <metric-surface
        section="layout"
        :style-config="config"
        :frame="layout"
        @render="emit('render')"
      />
    </div>
  </el-collapse-item>
</template>
<style scoped>
.mb-basic {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 8px;
}

.mb-alignment {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(98px, 1fr));
  gap: 8px;
}
</style>
