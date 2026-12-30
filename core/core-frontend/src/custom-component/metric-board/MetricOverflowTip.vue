<script setup lang="ts">
import { computed, shallowRef, toRef } from 'vue'
import {
  useEventListener,
  useMutationObserver,
  useResizeObserver,
  useTimeoutFn
} from '@vueuse/core'

const props = defineProps<{
  grid: HTMLElement
  effect: 'light' | 'dark'
  width: string
}>()
const grid = toRef(props, 'grid')
type TipTarget = HTMLElement & { mbDetail?: () => string }
const target = shallowRef<TipTarget>()
// 只在悬停时读取画布的实际颜色，缺值横杠沿用提示框文字颜色
const resultColor = computed(() => {
  const el = target.value
  return el?.dataset.mbResult && !el.dataset.mbReason ? getComputedStyle(el).color : undefined
})
const needsTip = (el: TipTarget) =>
  el.clientWidth > 0 && (el.mbDetail || el.dataset.mbReason || el.scrollWidth > el.clientWidth)

// 只测量指针停留的元素，避免每次渲染都遍历所有维度和指标
const { start, stop } = useTimeoutFn(
  (el: HTMLElement) => {
    if (el.matches(':hover') && needsTip(el)) target.value = el
  },
  100,
  { immediate: false }
)
function hide() {
  stop()
  target.value = undefined
}
useEventListener(grid, 'pointerover', (event: PointerEvent) => {
  if (event.pointerType === 'touch') return
  const el = (event.target as Element).closest<HTMLElement>('[data-mb-tip]')
  // 在前缀、数值、单位之间移动时沿用同一次悬停
  if (el && event.relatedTarget instanceof Node && el.contains(event.relatedTarget)) return
  hide()
  if (el) start(el)
})
useEventListener(grid, ['pointerleave', 'pointerdown', 'scroll'], hide)
useResizeObserver(target, () => {
  if (target.value && !needsTip(target.value)) hide()
})
useMutationObserver(target, hide, {
  attributeFilter: ['data-mb-tip', 'data-mb-result', 'data-mb-reason', 'style']
})
</script>

<template>
  <el-tooltip
    v-if="target"
    visible
    virtual-triggering
    :virtual-ref="target"
    :effect="effect"
    placement="top"
    transition="none"
    popper-class="mb-overflow-tip"
    :enterable="false"
    :popper-style="{
      maxWidth: 'min(' + width + ', 100vw - 10px)',
      whiteSpace: 'pre-wrap',
      overflowWrap: 'anywhere',
      pointerEvents: 'none'
    }"
  >
    <template #content>
      <component :is="target.mbDetail ? 'strong' : 'span'" v-if="target.dataset.mbResult">
        {{ target.dataset.mbTip
        }}<span :style="{ color: resultColor }">{{
          (target.dataset.mbTip ? ' ' : '') + target.dataset.mbResult
        }}</span>
      </component>
      <template v-else>{{ target.dataset.mbTip }}</template>
      <div v-if="target.mbDetail" class="mb-tip-detail">{{ target.mbDetail() }}</div>
      <div v-if="target.dataset.mbReason">{{ target.dataset.mbReason }}</div>
    </template>
  </el-tooltip>
</template>

<style scoped>
.mb-tip-detail {
  margin-top: 4px;
  font-variant-numeric: tabular-nums;
}
</style>
