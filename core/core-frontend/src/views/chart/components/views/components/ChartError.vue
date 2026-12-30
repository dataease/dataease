<script lang="tsx" setup>
import { useI18n } from '@/hooks/web/useI18n'
import { ref } from 'vue'

const { t } = useI18n()

defineProps({
  retry: Function,
  messageKey: String,
  annualTitle: String,
  dark: Boolean,
  errMsg: {
    type: String,
    required: true,
    default: ''
  }
})

const dialogVisible = ref(false)
function showInfo() {
  dialogVisible.value = true
}
</script>

<template>
  <div
    v-if="messageKey === 'i18n_ai_visualization_missing_year'"
    class="annual-empty"
    :class="{ 'annual-card': annualTitle, 'annual-dark': dark }"
    role="status"
  >
    <strong v-if="annualTitle">{{ annualTitle }}</strong>
    <span>{{ t('ai_authoring.analysis.yearUnavailable') }}</span>
  </div>
  <div v-else class="canvas-content error-info">
    <span
      >[{{ t('chart.chart_error_tips')
      }}<a style="color: #0969da; cursor: pointer" @click="showInfo">{{
        t('chart.chart_show_error_info')
      }}</a
      >]</span
    >
    <el-button v-if="retry" link type="primary" @click.stop="retry()">{{
      t('ai_authoring.retry')
    }}</el-button>
    <el-dialog
      :append-to-body="true"
      v-model="dialogVisible"
      width="80%"
      :close-on-click-modal="false"
      center
    >
      <el-main style="height: 400px; padding: 0; margin-top: 20px">
        <span style="white-space: pre-line">
          {{ errMsg }}
        </span>
      </el-main>
      <template #footer>
        <span class="m-dialog-footer">
          <el-button @click="dialogVisible = false">{{ t('commons.close') }}</el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<style lang="less" scoped>
.annual-empty {
  display: grid;
  place-items: center;
  width: 100%;
  min-width: 0;
  height: 100%;
  text-align: center;
  font-size: 13px;
  line-height: 1.4;
  overflow: auto;

  span {
    padding: 4px 8px;
    border-radius: 4px;
    color: #475b72;
    background-color: #edf3f9;
  }
}
.annual-card {
  box-sizing: border-box;
  align-content: center;
  gap: 8px;
  padding: 8px;
  color: #334760;
  background-color: #edf3f9;
  border: 1px solid #d1dfed;
  border-radius: 10px;
  overflow-wrap: anywhere;

  strong {
    font-size: 16px;
  }

  span {
    color: inherit;
    background: none;
    padding: 0;
  }

  &.annual-dark {
    color: #bdd4e8;
    background-color: #0a1c31;
    border-color: #1a3955;
  }
}
.error-info {
  background-color: #ece7e7;
  display: flex;
  justify-content: center;
  align-items: center;
  font-size: 12px;
  color: #9ea6b2;
  width: 100%;
  height: 100%;
  flex-direction: column;
}
.m-dialog-footer {
  display: flex;
  flex-direction: row;
  align-items: center;
  justify-content: center;
}
</style>
