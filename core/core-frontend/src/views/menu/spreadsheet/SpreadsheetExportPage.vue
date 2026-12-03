<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { renderSpreadsheetExport } from './excel-export/render'

const container = ref<HTMLElement>()
let running = false
onMounted(() => {
  if (!window.querySpreadsheetExportData) return
  window.renderSpreadsheetExport = async task => {
    if (running) throw new Error('导出任务正在运行')
    running = true
    try {
      await renderSpreadsheetExport(container.value, task)
    } finally {
      running = false
    }
  }
})
onBeforeUnmount(() => {
  delete window.renderSpreadsheetExport
})
</script>

<template>
  <div ref="container" class="export-workbook"></div>
</template>

<style scoped>
.export-workbook {
  position: fixed;
  inset: 0;
}
</style>
