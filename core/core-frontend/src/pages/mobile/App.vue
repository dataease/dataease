<script setup lang="ts">
import { onBeforeUnmount, onMounted } from 'vue'
import configGlobal from '@/components/config-global/src/ConfigGlobal.vue'

// 仅识别「从屏幕左缘起滑」的返回手势，避免表格/列表滚动（尤其斜向滑动）误触 history.back
const EDGE_WIDTH = 24
const SWIPE_THRESHOLD = 80
const HORIZONTAL_RATIO = 1.5

let startX = 0
let startY = 0
let fromLeftEdge = false

const onTouchStart = (event: TouchEvent) => {
  const touch = event.touches[0]
  if (!touch) return
  startX = touch.pageX
  startY = touch.pageY
  fromLeftEdge = startX <= EDGE_WIDTH
}

const onTouchEnd = (event: TouchEvent) => {
  if (!fromLeftEdge) return
  const touch = event.changedTouches[0]
  if (!touch) return

  const diffX = touch.pageX - startX
  const diffY = Math.abs(touch.pageY - startY)
  const absX = Math.abs(diffX)

  // 必须横向主导，且右滑足够远，才视为返回
  if (diffX > SWIPE_THRESHOLD && absX > diffY * HORIZONTAL_RATIO) {
    window.history.back()
  }
}

onMounted(() => {
  document.addEventListener('touchstart', onTouchStart, { passive: true })
  document.addEventListener('touchend', onTouchEnd, { passive: true })
})

onBeforeUnmount(() => {
  document.removeEventListener('touchstart', onTouchStart)
  document.removeEventListener('touchend', onTouchEnd)
})
</script>
<template>
  <config-global>
    <router-view />
  </config-global>
</template>
