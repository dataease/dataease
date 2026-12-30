<template>
  <div class="drag-info-main" :class="{ assisted: assistant?.ready.value }">
    <template v-if="!mobileInPc">
      <el-row style="justify-content: center">
        <img :src="emptyStateIcons['add-component']" style="width: 125px; height: 125px" alt="" />
      </el-row>
      <div v-if="assistant?.ready.value" class="tips-info">
        {{ t('ai_authoring.chat.empty') }}
        <button class="start-assistant" type="button" @mousedown.stop @click.stop="assistant.show">
          <AssistantMark width="16" height="16" aria-hidden="true" />
          {{ t('ai_authoring.chat.open') }}
        </button>
      </div>
      <el-row v-else class="tips-info"> {{ tips }} </el-row>
    </template>
    <div v-else class="mobile-in-pc-tips">请从右侧添加可视化组件</div>
  </div>
</template>

<script lang="ts" setup>
import { inject } from 'vue'
import { editorAssistantKey } from '@/views/visualization/ai/editorAssistant'
import AssistantMark from '@/assets/svg/icon_ai_filled.svg'
import { emptyStateIcons } from '@/utils/emptyStateIcons'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { storeToRefs } from 'pinia'
import { useI18n } from '@/hooks/web/useI18n'
const { t } = useI18n()
const assistant = inject(editorAssistantKey, undefined)

const dvMainStore = dvMainStoreWithOut()
const { dvInfo, mobileInPc } = storeToRefs(dvMainStore)

const tips =
  t('visualization.resource_create_tips') +
  (dvInfo.value.type === 'dashboard'
    ? t('work_branch.dashboard')
    : t('work_branch.big_data_screen'))
</script>

<style lang="less" scoped>
.drag-info-main {
  position: absolute;
  left: calc(50% - 125px);
  top: calc(40% - 90px);
  width: 250px;
  height: 180px;

  &.assisted {
    top: calc(45% - 90px);
  }

  .mobile-in-pc-tips {
    color: #646a73;
    font-size: 16px;
    font-weight: 400;
    line-height: 28px;
    text-align: center;
    margin-top: 40%;
  }
}

.tips-info {
  margin-top: 8px;
  font-size: 14px;
  font-weight: 400;
  line-height: 22px;
  text-align: center;
  color: rgba(100, 106, 115, 1);
}

.screen-assistant-entry {
  // The guide sits above the zoomable screen. Only its button may intercept input.
  z-index: 2;
  pointer-events: none;

  .tips-info {
    color: #a6a6a6;
  }

  .start-assistant {
    color: #91b3ff;
    pointer-events: auto;
  }
}

.start-assistant {
  display: flex;
  align-items: center;
  gap: 4px;
  margin: 2px auto 0;
  padding: 2px 4px;
  font: inherit;
  color: #3370ff;
  background: transparent;
  border: none;
  border-radius: 6px;
  cursor: pointer;

  &:hover,
  &:focus-visible {
    background: rgb(51 112 255 / 10%);
  }
}
</style>
