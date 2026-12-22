<script lang="ts" setup>
import { computed, ref } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { DEFAULT_LABEL } from '@/views/chart/components/editor/util/chart'
import BasicStyleSelector from './BasicStyleSelector.vue'
import LabelSelector from './LabelSelector.vue'

const { t } = useI18n()
const props = defineProps<{
  chart: ChartObj
  themes: EditorTheme
  propertyInner: string[]
}>()
const emit = defineEmits(['onLabelChange', 'onBasicStyleChange'])
const activeName = ref('median')
const label = computed(() => props.chart.customAttr.label)
const basicStyle = computed(() => props.chart.customAttr.basicStyle)

// 两页复用同一套标签表单，平均值只写回自己的样式字段
const meanChart = computed(() => ({
  ...props.chart,
  customAttr: {
    ...props.chart.customAttr,
    label: { ...DEFAULT_LABEL, show: label.value.show, ...label.value.boxPlotMean }
  }
}))
const changeMedianLabel = (form, prop) => emit('onLabelChange', form, prop)
const changeMeanLabel = ({ data, render }, prop) => {
  emit('onLabelChange', { data: { boxPlotMean: data }, render }, 'boxPlotMean.' + prop)
}
const changeMean = (form, prop) => emit('onBasicStyleChange', form, prop)
</script>

<template>
  <el-tabs v-model="activeName" class="box-label-tabs" stretch>
    <el-tab-pane
      :label="t('chart.box_plot_median')"
      name="median"
      :inert="!label.show || undefined"
    >
      <el-checkbox
        :model-value="label.boxPlotShowMedian"
        :disabled="!label.show"
        size="small"
        :effect="themes"
        @change="
          show => changeMedianLabel({ data: { boxPlotShowMedian: show } }, 'boxPlotShowMedian')
        "
      >
        {{ t('chart.show_label') }}
      </el-checkbox>
      <label-selector
        v-if="label.boxPlotShowMedian"
        :chart="chart"
        :themes="themes"
        :property-inner="propertyInner"
        @onLabelChange="changeMedianLabel"
      />
    </el-tab-pane>
    <el-tab-pane :label="t('chart.box_plot_mean')" name="mean" :inert="!label.show || undefined">
      <basic-style-selector
        :chart="chart"
        :themes="themes"
        :disabled="!label.show"
        :property-inner="['showMean', 'meanSymbol', 'showMeanLabel']"
        @onBasicStyleChange="changeMean"
      />
      <label-selector
        v-if="basicStyle.showMean && basicStyle.showMeanLabel"
        :chart="meanChart"
        :themes="themes"
        :property-inner="propertyInner"
        @onLabelChange="changeMeanLabel"
      />
    </el-tab-pane>
  </el-tabs>
</template>

<style lang="less" scoped>
.box-label-tabs {
  margin-top: -16px;
  --ed-tabs-header-height: 34px;

  :deep(.ed-tabs__header) {
    border-top: none !important;
  }

  :deep(.ed-tab-pane) {
    padding-top: 8px;
  }
}
</style>
