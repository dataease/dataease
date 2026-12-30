<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import type { createQueryView } from '@/views/chart/components/editor/util/newChartView'

interface Condition {
  id: string
  name: string
  visible: boolean
  displayType: string
  placeholder?: string
  queryConditionWidth?: number
}
const props = defineProps<{
  conditions: Condition[] | string
  config: ReturnType<typeof createQueryView>['customStyle']['component']
  scale: number
}>()
const { t } = useI18n()
const visible = computed(() =>
  Array.isArray(props.conditions) ? props.conditions.filter(condition => condition.visible) : []
)
const buttonLabels = {
  clear: 'commons.clear',
  reset: 'chart.reset',
  sure: 'commons.adv_search.search'
}
</script>

<template>
  <!-- This preview uses the proposed data only. Live VQuery registers chart listeners and loads options. -->
  <div class="query-preview" inert :style="{ zoom: scale }">
    <div
      v-if="config.titleShow"
      :style="{ color: config.titleColor, textAlign: config.titleLayout }"
    >
      {{ config.title }}
    </div>
    <div v-if="!visible.length" class="empty-query">
      {{ t('v_query.here_or_click') }}
      <el-button text>{{ t('v_query.add_query_condition') }}</el-button>
    </div>
    <div v-else class="query-fields">
      <div
        v-for="row in visible"
        :key="row.id"
        class="query-field"
        :style="{
          color: config.labelColor,
          marginRight: config.queryConditionSpacing + 'px',
          gap: config.nameboxSpacing + 'px',
          flexDirection: config.layout === 'vertical' ? 'column' : 'row'
        }"
      >
        <span v-if="config.labelShow">{{ row.name }}</span>
        <div :style="{ width: (row.queryConditionWidth || config.queryConditionWidth) + 'px' }">
          <el-date-picker
            v-if="['1', '7'].includes(row.displayType)"
            :model-value="null"
            :type="row.displayType === '7' ? 'daterange' : 'date'"
            :placeholder="row.placeholder || ' '"
            :start-placeholder="row.placeholder || ' '"
            :end-placeholder="row.placeholder || ' '"
            style="width: 100%"
          />
          <div v-else-if="row.displayType === '22'" class="range">
            <el-input /><span>–</span><el-input />
          </div>
          <el-input v-else-if="row.displayType === '8'" :placeholder="row.placeholder" />
          <el-select v-else model-value="" :placeholder="row.placeholder || ' '" />
        </div>
      </div>
      <div class="query-buttons">
        <el-button
          v-for="button in config.btnList"
          :key="button"
          :type="button === 'sure' ? 'primary' : undefined"
          :style="{
            borderColor: config.btnColor,
            backgroundColor: button === 'sure' ? config.btnColor : 'transparent',
            color: button === 'sure' ? config.labelColorBtn : config.btnColor
          }"
          :plain="button !== 'sure'"
        >
          {{ t(buttonLabels[button]) }}
        </el-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.query-preview {
  position: relative;
  flex: 1;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
  font-size: 14px;
}

.empty-query {
  display: flex;
  height: 100%;
  font-size: 16px;
  color: #646a73;
  text-align: center;
  align-items: center;
  justify-content: center;
}

.empty-query .ed-button {
  font-size: inherit;
}

.query-fields {
  display: flex;
  height: 100%;
  flex-wrap: wrap;
  align-content: space-between;
  padding: 16px 4px 4px;
}

.query-field,
.range {
  display: flex;
  align-items: center;
}

.query-field {
  max-width: 100%;
  margin-block: 5px;
}

.query-buttons {
  margin: auto 7px 5px auto;
}
</style>
