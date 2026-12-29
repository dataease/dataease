<script lang="ts" setup>
import { computed, onBeforeMount, onBeforeUnmount, ref, shallowRef } from 'vue'
import { useResizeObserver } from '@vueuse/core'
import type { IWorkbookData } from '@univerjs/core'
import { useI18n } from '@/hooks/web/useI18n'
import { useEmbedded } from '@/store/modules/embedded'
import { useLocaleStoreWithOut } from '@/store/modules/locale'
import { onInitReady } from '@/utils/canvasUtils'
import EmptyBackground from '@/components/empty-background/src/EmptyBackground.vue'
import UniverSheet from '@/views/menu/spreadsheet/components/UniverSheet.vue'
import SpreadsheetExcelExport from '@/views/menu/spreadsheet/components/SpreadsheetExcelExport.vue'
import PluginRenderIndicator from '@/views/menu/spreadsheet/components/PluginRenderIndicator.vue'
import { findById, SpreadsheetPublishStatus } from '@/views/menu/spreadsheet/api'
import { parseSheetData } from '@/views/menu/spreadsheet/utils/univerConfig'

const props = defineProps<{ resourceId?: string | number }>()
const { t } = useI18n()
const resourceId = props.resourceId ?? useEmbedded().resourceId
const localeStore = useLocaleStoreWithOut()
const currentLang = computed(() => localeStore.getCurrentLocale.lang)
const workbookContainer = ref<HTMLElement>()
const spreadsheetRef = ref<InstanceType<typeof UniverSheet>>()
const workbookData = shallowRef<Partial<IWorkbookData>>()
const publishedSheetData = shallowRef<string>()
const publishedVersion = ref<string>()
const spreadsheetName = ref('')
const loading = ref(true)
const emptyDescription = ref(t('spreadsheet.no_data'))
let disposed = false

onBeforeUnmount(() => {
  disposed = true
})

// DIV 容器尺寸可能独立变化，直接复用电子表格已有的尺寸刷新入口。
useResizeObserver(workbookContainer, () => spreadsheetRef.value?.resize())

onBeforeMount(async () => {
  try {
    if (!resourceId) {
      return
    }
    const spreadsheet = await findById(resourceId)
    if (disposed || !spreadsheet) {
      return
    }
    // 嵌入预览与管理页保持一致，只展示已发布版本。
    const status = spreadsheet.status ?? SpreadsheetPublishStatus.Unpublished
    if (status === SpreadsheetPublishStatus.Unpublished) {
      emptyDescription.value = t('spreadsheet.unpublished')
      return
    }
    workbookData.value = parseSheetData(spreadsheet.sheetData) || undefined
    publishedSheetData.value = spreadsheet.sheetData
    publishedVersion.value = spreadsheet.publishedVersion ?? undefined
    spreadsheetName.value = spreadsheet.name
  } catch (error) {
    if (disposed) return
    console.error(error)
    emptyDescription.value = t('spreadsheet.load_error')
  } finally {
    if (!disposed) loading.value = false
  }
})
</script>

<template>
  <div class="spreadsheet-embedded-preview" v-loading="loading">
    <template v-if="workbookData">
      <SpreadsheetExcelExport
        v-if="props.resourceId && publishedSheetData"
        class="export-action"
        :resource-id="resourceId"
        source="preview"
        :name="spreadsheetName"
        :sheet="spreadsheetRef"
        :published-data="publishedSheetData"
        :published-version="publishedVersion"
      />
      <div ref="workbookContainer" class="workbook">
        <UniverSheet
          ref="spreadsheetRef"
          :model-value="workbookData"
          :spreadsheet-id="resourceId"
          :locale="currentLang"
          mode="preview"
          @ready="onInitReady({ resourceId })"
        />
        <PluginRenderIndicator />
      </div>
    </template>
    <EmptyBackground v-else-if="!loading" :description="emptyDescription" img-type="none" />
  </div>
</template>

<style lang="less" scoped>
.spreadsheet-embedded-preview {
  position: relative;
  display: flex;
  flex-direction: column;
  width: 100%;
  height: 100%;
  overflow: hidden;

  :deep(.export-action) {
    align-self: flex-end;
    margin: 8px 16px;
  }

  .workbook {
    position: relative;
    flex: 1;
    min-height: 0;
  }
}
</style>
