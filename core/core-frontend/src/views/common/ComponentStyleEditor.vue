<script setup lang="ts">
import { findComponentAttr } from '@/utils/componentsAttr'
import { storeToRefs } from 'pinia'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import ViewEditor from '@/views/chart/components/editor/index.vue'
import ChartError from '@/views/chart/components/views/components/ChartError.vue'
import { computed } from 'vue'
const dvMainStore = dvMainStoreWithOut()
const { curComponent, batchOptStatus } = storeToRefs(dvMainStore)

const props = defineProps({
  canvasViewInfoMobile: {
    type: Object,
    required: true
  }
})

// 移动端同样保留错误占位，不用 PC 默认样式覆盖坏配置
const currentChartError = computed(
  () => props.canvasViewInfoMobile[curComponent.value?.id]?.configError
)

const otherEditorShow = computed(() => {
  return Boolean(
    curComponent.value &&
      (!['UserView', 'VQuery'].includes(curComponent.value?.component) ||
        (curComponent.value?.component === 'UserView' &&
          curComponent.value?.innerType === 'picture-group')) &&
      !batchOptStatus.value
  )
})

const viewEditorShow = computed(() => {
  return Boolean(
    curComponent.value &&
      ['UserView', 'VQuery'].includes(curComponent.value.component) &&
      curComponent.value.innerType !== 'picture-group' &&
      !batchOptStatus.value
  )
})
</script>

<template>
  <div class="mobile_content">
    <chart-error v-if="currentChartError" :err-msg="currentChartError" />
    <template v-else-if="otherEditorShow">
      <component :is="findComponentAttr(curComponent)" :themes="'light'" />
    </template>
    <template v-else-if="viewEditorShow">
      <view-editor
        :themes="'light'"
        :view="canvasViewInfoMobile[curComponent ? curComponent.id : 'default']"
      ></view-editor>
    </template>
  </div>
</template>

<style scoped lang="less">
.mobile_content {
  width: 100%;
  height: 100%;
}
</style>
