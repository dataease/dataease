<script setup lang="ts">
import { ref, computed, nextTick } from 'vue'
import { ElMessage } from 'element-plus-secondary'
import Icon from '@/components/icon-custom/src/Icon.vue'
import { useI18n } from '@/hooks/web/useI18n'
import icon_left_outlined from '@/assets/svg/icon_left_outlined.svg'
import icon_sheet_datareference_outlined from '@/assets/svg/icon_sheet-datareference_outlined.svg'
import icon_pc_fullscreen from '@/assets/svg/icon_pc_fullscreen.svg'
import icon_preferences_outlined from '@/assets/svg/icon_preferences_outlined_white.svg'
import icon_more_vertical_outlined from '@/assets/svg/icon_more-vertical_outlined_white.svg'
import icon_upload_outlined from '@/assets/svg/icon_upload_outlined.svg'
import icon_download_outlined from '@/assets/svg/icon_download_outlined.svg'
import dvRecoverOutlined from '@/assets/svg/dv-recover_outlined.svg'
import dvCancelPublish from '@/assets/svg/icon_undo_outlined.svg'
import { SpreadsheetPublishStatus } from '../api'

const { t } = useI18n()

const props = defineProps<{
  name: string
  saving?: boolean
  publishing?: boolean
  publishDisabled?: boolean
  recovering?: boolean
  disabled?: boolean
  status: SpreadsheetPublishStatus
  exportAvailable?: boolean
  exportDisabled?: boolean
}>()

const emit = defineEmits<{
  (e: 'back'): void
  (e: 'save'): void
  (e: 'import-excel'): void
  (e: 'export-excel'): void
  (e: 'preview'): void
  (e: 'fullscreen-preview'): void
  (e: 'publish'): void
  (e: 'recover-published'): void
  (e: 'cancel-publish'): void
  (e: 'replace-dataset'): void
  (e: 'outer-params'): void
  (e: 'rename', value: string): void
}>()

let nameEdit = ref(false)
let inputName = ref('')
let nameInput = ref(null)

const editCanvasName = () => {
  nameEdit.value = true
  inputName.value = props.name
  nextTick(() => {
    nameInput.value?.focus()
  })
}

const closeEditCanvasName = () => {
  nameEdit.value = false
  const nextName = inputName.value?.trim()

  if (!nextName) {
    inputName.value = props.name
    return
  }

  if (nextName === props.name) {
    inputName.value = props.name
    return
  }

  if (nextName.length > 64 || nextName.length < 1) {
    ElMessage.warning(t('components.length_1_64_characters'))
    editCanvasName()
    return
  }

  emit('rename', nextName)
  inputName.value = nextName
}

const handleBack = () => {
  emit('back')
}

const handleSave = () => {
  emit('save')
}

const handlePreview = () => {
  emit('preview')
}

const handleFullscreenPreview = () => {
  emit('fullscreen-preview')
}

const handlePublish = () => {
  emit('publish')
}

const handleRecoverPublished = () => {
  emit('recover-published')
}

const handleCancelPublish = () => {
  emit('cancel-publish')
}

const handleReplaceDataset = () => {
  emit('replace-dataset')
}

const mutating = computed(
  () => props.disabled || props.saving || props.publishing || props.recovering
)

const handleOuterParams = () => {
  if (mutating.value) return
  emit('outer-params')
}

const handleMoreCommand = (command: string) => {
  if (command === 'import') emit('import-excel')
  else if (command === 'export') emit('export-excel')
}
</script>

<template>
  <div class="spreadsheet-toolbar-main">
    <div class="spreadsheet-toolbar">
      <!-- Back icon -->
      <el-icon class="custom-el-icon back-icon" @click="handleBack">
        <Icon name="icon_left_outlined">
          <icon_left_outlined class="svg-icon toolbar-icon" />
        </Icon>
      </el-icon>

      <!-- Left area - name -->
      <div class="left-area">
        <span id="spreadsheet-name" class="name-area" @dblclick="editCanvasName">
          {{ name }}
        </span>
      </div>

      <!-- Middle area - empty or can add tools later -->
      <div class="middle-area"></div>

      <!-- Right area - action buttons -->
      <div class="right-area">
        <div class="left-actions">
          <el-tooltip
            effect="dark"
            :content="t('spreadsheet.outer_params_title')"
            placement="bottom"
          >
            <button
              type="button"
              class="toolbar-icon-button"
              :aria-label="t('spreadsheet.outer_params_title')"
              :disabled="mutating"
              @click="handleOuterParams"
            >
              <Icon name="icon_preferences_outlined_white">
                <icon_preferences_outlined class="toolbar-icon-button-icon" />
              </Icon>
            </button>
          </el-tooltip>
          <el-tooltip
            effect="dark"
            :content="t('spreadsheet.dataset_replacement.title')"
            placement="bottom"
          >
            <button
              type="button"
              class="toolbar-icon-button toolbar-icon-button--spaced"
              :aria-label="t('spreadsheet.dataset_replacement.title')"
              @click="handleReplaceDataset"
            >
              <Icon name="icon_sheet-datareference_outlined">
                <icon_sheet_datareference_outlined class="toolbar-icon-button-icon" />
              </Icon>
            </button>
          </el-tooltip>

          <el-divider direction="vertical" class="toolbar-divider" />

          <!-- Preview dropdown -->
          <el-dropdown trigger="hover">
            <el-button class="preview-button" @click="handlePreview">
              {{ t('visualization.preview') }}
            </el-button>
            <template #dropdown>
              <el-dropdown-menu class="drop-style">
                <el-dropdown-item @click="handleFullscreenPreview">
                  <el-icon style="margin-right: 8px; font-size: 16px">
                    <Icon name="icon_pc_fullscreen">
                      <icon_pc_fullscreen class="svg-icon" />
                    </Icon>
                  </el-icon>
                  {{ t('visualization.fullscreen_preview') }}
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>

        <!-- Save button -->
        <el-button type="primary" :loading="saving" :disabled="mutating" @click="handleSave">
          {{ t('data_set.save') }}
        </el-button>

        <!-- Publish button -->
        <el-dropdown
          trigger="hover"
          :disabled="status === SpreadsheetPublishStatus.Unpublished || mutating"
        >
          <el-button
            type="primary"
            class="publish-button"
            :loading="publishing"
            :disabled="mutating || publishDisabled"
            @click="handlePublish"
          >
            {{ t('spreadsheet.publish') }}
          </el-button>
          <template #dropdown>
            <el-dropdown-menu class="drop-style">
              <el-dropdown-item
                v-if="status === SpreadsheetPublishStatus.SavedUnpublished"
                :disabled="mutating"
                @click="handleRecoverPublished"
              >
                <el-icon class="handle-icon">
                  <Icon name="icon_left_outlined">
                    <dv-recover-outlined class="svg-icon toolbar-icon" />
                  </Icon>
                </el-icon>
                {{ t('spreadsheet.recover_publish') }}
              </el-dropdown-item>
              <el-dropdown-item
                v-if="
                  status === SpreadsheetPublishStatus.Published ||
                  status === SpreadsheetPublishStatus.SavedUnpublished
                "
                :disabled="mutating"
                @click="handleCancelPublish"
              >
                <el-icon class="handle-icon">
                  <Icon name="icon_left_outlined">
                    <dv-cancel-publish class="svg-icon toolbar-icon" />
                  </Icon>
                </el-icon>
                {{ t('spreadsheet.unpublish') }}
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>

        <el-dropdown trigger="click" placement="bottom-end" @command="handleMoreCommand">
          <button
            type="button"
            class="more-button"
            :aria-label="t('visualization.more')"
            aria-haspopup="menu"
          >
            <Icon name="icon_more-vertical_outlined_white">
              <icon_more_vertical_outlined class="svg-icon" />
            </Icon>
          </button>
          <template #dropdown>
            <el-dropdown-menu class="drop-style">
              <el-dropdown-item command="import" :disabled="mutating">
                <el-icon class="handle-icon">
                  <Icon name="icon_upload_outlined">
                    <icon_upload_outlined class="svg-icon" />
                  </Icon>
                </el-icon>
                {{ t('spreadsheet.import_excel') }}
              </el-dropdown-item>
              <el-dropdown-item
                v-if="exportAvailable"
                command="export"
                :disabled="mutating || exportDisabled"
              >
                <el-icon class="handle-icon">
                  <Icon name="icon_download_outlined">
                    <icon_download_outlined class="svg-icon" />
                  </Icon>
                </el-icon>
                {{ t('spreadsheet.excel_export.title') }}
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </div>

    <!-- Name edit input -->
    <Teleport v-if="nameEdit" :to="'#spreadsheet-name'">
      <input
        ref="nameInput"
        v-model="inputName"
        @blur="closeEditCanvasName"
        @keyup.enter="closeEditCanvasName"
      />
    </Teleport>
  </div>
</template>

<style lang="less" scoped>
.drop-style {
  :deep(.ed-dropdown-menu__item) {
    padding: 5px 12px !important;
  }
  :deep(.ed-dropdown-menu__item:not(.is_disabled):focus) {
    color: inherit;
    background-color: rgba(31, 35, 41, 0.1);
  }
}

.spreadsheet-toolbar-main {
  position: relative;
}

.spreadsheet-toolbar {
  height: @top-bar-height;
  white-space: nowrap;
  overflow-x: auto;
  background: #050e21;
  color: #ffffff;
  display: flex;
  align-items: center;
  transition: 0.5s;

  .back-icon {
    margin-left: 20px;
    font-size: 20px;
    cursor: pointer;
  }

  .left-area {
    margin-left: 14px;
    min-width: 200px;
    display: flex;
    flex-direction: column;

    .name-area {
      position: relative;
      line-height: 24px;
      height: 24px;
      font-size: 16px;
      max-width: 300px;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
      cursor: pointer;

      input {
        position: absolute;
        left: 0;
        width: 100%;
        color: #fff;
        background-color: #050e21;
        outline: none;
        border: 1px solid #295acc;
        border-radius: 4px;
        padding: 0 4px;
        height: 100%;
      }
    }
  }

  .middle-area {
    flex: 1;
    display: flex;
    align-items: center;
    justify-content: center;
  }

  .right-area {
    display: flex;
    align-items: center;
    justify-content: flex-end;
    padding-right: 16px;
    gap: 12px;
  }

  .left-actions {
    display: flex;
    align-items: center;
  }

  .toolbar-divider {
    height: 20px;
    margin: 0 20px 0 16px;
    border-left-color: rgba(255, 255, 255, 0.2);
  }

  .more-button {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 28px;
    height: 28px;
    padding: 0;
    color: #ffffff;
    background: transparent;
    border: 0;
    border-radius: 4px;
    outline: none;
    cursor: pointer;

    &:hover {
      background: rgba(255, 255, 255, 0.18);
    }

    &:active {
      background: rgba(255, 255, 255, 0.26);
    }

    &:focus-visible {
      outline: 2px solid var(--ed-color-primary);
      outline-offset: 2px;
    }

    .svg-icon {
      width: 16px;
      height: 16px;
    }
  }

  .toolbar-icon-button {
    display: inline-flex;
    flex: 0 0 28px;
    align-items: center;
    justify-content: center;
    width: 28px;
    height: 28px;
    padding: 4px;
    color: rgba(255, 255, 255, 0.6);
    background: transparent;
    border: 0;
    border-radius: 6px;
    outline: none;
    cursor: pointer;

    &:hover,
    &:focus-visible {
      color: rgba(255, 255, 255, 0.6);
      background: rgba(255, 255, 255, 0.1);
    }

    &:active {
      background: rgba(255, 255, 255, 0.2);
    }

    &:disabled {
      cursor: not-allowed;
      opacity: 0.5;
    }

    .toolbar-icon-button-icon {
      display: block;
      width: 20px;
      height: 20px;
    }
  }

  .toolbar-icon-button--spaced {
    margin-left: 12px;
  }

  .custom-el-icon {
    margin-left: 15px;
    color: #ffffff;
    cursor: pointer;
    vertical-align: -0.2em;
  }

  .toolbar-icon {
    width: 20px;
    height: 20px;
  }
}

.right-area :deep(.preview-button) {
  border-color: rgba(255, 255, 255, 0.3);
  color: #ffffff;
  background-color: #050e21;

  &:hover,
  &:focus {
    background-color: #121a2c;
    border-color: #595f6b;
  }

  &:active {
    border-color: #616774;
    background-color: #1e2637;
  }
}

.custom-normal-button {
  background-color: transparent;
  border-color: #a6a6a6 !important;
  color: #ffffff !important;

  &:hover {
    color: #ffffff;
    background-color: #ffffff1a !important;
  }

  &:active {
    color: #ffffff;
    background-color: #ffffff33 !important;
  }

  &.is-disabled {
    color: var(--ed-button-disabled-text-color) !important;
  }
}
</style>
