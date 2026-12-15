<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import imageIcon from '@/assets/svg/icon-image.svg'
import doneIcon from '@/assets/svg/icon_done_outlined.svg'
import closeIcon from '@/assets/svg/icon_close_outlined.svg'
import {
  fetchMaterial,
  updateMaterial,
  uploadMaterial,
  type MaterialCategory,
  type MaterialContext
} from '@/api/material'
import { getErrorMessage } from '@/config/axios/error'
import { useI18n } from '@/hooks/web/useI18n'
import { imageMaxFileSizeMb, isImageSizeAllowed } from '@/utils/imageUploadLimit'

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    categories: MaterialCategory[]
    context: MaterialContext
    defaultCategoryId?: string | null
    themes?: EditorTheme
  }>(),
  { themes: 'light' }
)
const emit = defineEmits<{
  (event: 'update:modelValue', value: boolean): void
  (event: 'uploaded'): void
}>()
const { t } = useI18n()
const fileHint = computed(() => t('material.file_hint', [imageMaxFileSizeMb.value]))
interface UploadRow {
  key: number
  file: File
  name: string
  categoryId: string
  progress: number
  status: 'queued' | 'uploading' | 'success' | 'failure'
  error: string
  thumbnail: string
  uploaded?: { id: string; name: string }
}
const categoryId = ref('0')
const name = ref('')
const input = ref<HTMLInputElement>()
const rows = reactive<UploadRow[]>([])
const processing = ref(false)
const saving = ref(false)
const busy = computed(() => processing.value || saving.value)
const dragging = ref(false)
const controllers = new Map<number, AbortController>()
const categories = computed(() => props.categories.filter(category => category.id !== null))
let sequence = 0
let batchStart = 0
let disposed = false

const bytes = (value: number) =>
  value < 1024 * 1024
    ? (value / 1024).toFixed(1) + ' KB'
    : (value / 1024 / 1024).toFixed(1) + ' MiB'
const validFile = (file: File) =>
  /\.(png|jpe?g|gif|svg)$/i.test(file.name) && isImageSizeAllowed(file.size)
const release = (row: UploadRow) => {
  controllers.get(row.key)?.abort()
  if (row.thumbnail) URL.revokeObjectURL(row.thumbnail)
}
const reset = () => {
  rows.forEach(release)
  rows.splice(0)
  dragging.value = false
}
const close = () => {
  if (saving.value) return
  controllers.forEach(controller => controller.abort())
  rows.filter(row => row.status === 'queued').forEach(row => remove(row))
  emit('update:modelValue', false)
}
const remove = (row: UploadRow) => {
  release(row)
  const index = rows.indexOf(row)
  if (index !== -1) rows.splice(index, 1)
}
const thumbnail = async (row: UploadRow, id: string, controller: AbortController) => {
  try {
    // Only preview content that has passed server validation, including SVG.
    const blob = await fetchMaterial(id, props.context, controller.signal)
    if (!controller.signal.aborted && rows.includes(row)) row.thumbnail = URL.createObjectURL(blob)
  } catch {
    // A preview failure does not undo a successful upload; keep the type icon.
  } finally {
    controllers.delete(row.key)
  }
}
const processQueue = async () => {
  if (processing.value) return
  processing.value = true
  let attempted = false
  try {
    let row: UploadRow | undefined
    while ((row = rows.find(item => item.status === 'queued'))) {
      const current = row
      if (!validFile(current.file)) {
        current.status = 'failure'
        current.error = fileHint.value
        continue
      }
      const controller = new AbortController()
      controllers.set(current.key, controller)
      current.status = 'uploading'
      attempted = true
      let loadingThumbnail = false
      try {
        const result = await uploadMaterial(
          current.file,
          current.categoryId,
          progress => {
            current.progress = progress
          },
          { name: current.name || undefined, signal: controller.signal }
        )
        if (!controller.signal.aborted && rows.includes(current)) {
          current.progress = 100
          current.status = 'success'
          current.uploaded = { id: result.data.id, name: result.data.name }
          loadingThumbnail = true
          void thumbnail(current, result.data.id, controller)
        }
      } catch (error) {
        if (!controller.signal.aborted && rows.includes(current)) {
          current.status = 'failure'
          current.error = getErrorMessage(error, t('material.upload_failed'))
        }
      } finally {
        if (!loadingThumbnail) controllers.delete(current.key)
      }
    }
  } finally {
    processing.value = false
    // Refresh even after an abort: a request may have committed before it was cancelled.
    if (attempted && !disposed) emit('uploaded')
  }
}
const addFiles = (files: File[]) => {
  if (!props.modelValue || saving.value || !files.length) return
  batchStart = sequence + 1
  for (const file of files) {
    const valid = validFile(file)
    rows.push({
      key: ++sequence,
      file,
      name: name.value.trim(),
      categoryId: categoryId.value,
      progress: 0,
      status: valid ? 'queued' : 'failure',
      error: valid ? '' : fileHint.value,
      thumbnail: ''
    })
  }
}
const pickFiles = (event: Event) => {
  const target = event.target as HTMLInputElement
  addFiles(Array.from(target.files || []))
  target.value = ''
}
const dropFiles = (event: DragEvent) => {
  dragging.value = false
  addFiles(Array.from(event.dataTransfer?.files || []))
}
const displayName = (row: UploadRow) => row.name || row.file.name.trim()
watch(name, value => {
  // The shared name field applies to the most recently selected batch of files.
  rows.filter(row => row.key >= batchStart).forEach(row => (row.name = value.trim()))
})
const finish = async () => {
  if (busy.value) return
  saving.value = true
  let attempted = false
  let failed = false
  try {
    for (const row of rows) {
      if (row.status === 'success') continue
      row.categoryId = categoryId.value
      row.status = 'queued'
      row.progress = 0
      row.error = ''
    }
    await processQueue()
    failed = rows.some(row => row.status === 'failure')
    for (const row of rows) {
      const newName = displayName(row)
      const uploaded = row.uploaded
      const moveCategory = row.categoryId !== categoryId.value
      if (!uploaded || (uploaded.name === newName && !moveCategory)) continue
      attempted = true
      row.error = ''
      try {
        await updateMaterial({
          id: uploaded.id,
          name: newName,
          ...(moveCategory ? { categoryId: categoryId.value, moveCategory: true } : {})
        })
        uploaded.name = newName
        row.categoryId = categoryId.value
      } catch (error) {
        row.error = getErrorMessage(error, t('commons.save_failed'))
        failed = true
      }
    }
  } finally {
    saving.value = false
    if (attempted && !disposed) emit('uploaded')
  }
  if (!failed && !disposed) close()
}
watch(
  () => props.modelValue,
  open => {
    if (open) {
      reset()
      const initialCategory = props.defaultCategoryId
      categoryId.value =
        initialCategory && categories.value.some(category => category.id === initialCategory)
          ? initialCategory
          : '0'
      name.value = ''
    }
  },
  { immediate: true }
)
onBeforeUnmount(() => {
  disposed = true
  controllers.forEach(controller => controller.abort())
  reset()
})
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    :title="t('material.upload')"
    width="640px"
    class="material-upload-dialog"
    :class="{ 'is-dark': themes === 'dark' }"
    append-to-body
    :effect="themes"
    :close-on-click-modal="false"
    :before-close="close"
    @closed="!modelValue && reset()"
  >
    <el-form label-position="left" label-width="104px" class="upload-form">
      <el-form-item :label="t('material.category')">
        <el-select
          v-model="categoryId"
          :disabled="busy"
          :effect="themes"
          :aria-label="t('material.category')"
        >
          <el-option
            v-for="category in categories"
            :key="category.id!"
            :value="category.id!"
            :label="category.id === '0' ? t('material.uncategorized') : category.name"
          />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('material.optional_name')">
        <el-input
          v-model="name"
          :disabled="busy"
          maxlength="255"
          :effect="themes"
          :placeholder="t('material.name_placeholder')"
        />
      </el-form-item>
    </el-form>
    <input
      ref="input"
      type="file"
      accept=".png,.jpg,.jpeg,.gif,.svg"
      :disabled="saving"
      multiple
      hidden
      @change="pickFiles"
    />
    <div
      class="upload-dropzone"
      :class="{ 'is-dragging': dragging }"
      role="button"
      tabindex="0"
      :aria-label="t('material.pick_files')"
      @click="input?.click()"
      @keydown.enter.prevent="input?.click()"
      @keydown.space.prevent="input?.click()"
      @dragover.prevent="dragging = true"
      @dragleave.prevent="dragging = false"
      @drop.prevent="dropFiles"
    >
      <el-icon class="upload-symbol">
        <svg viewBox="0 0 48 48" fill="none" aria-hidden="true">
          <path
            d="M13 36H11a9 9 0 0 1-1-18 14 14 0 0 1 27-2 10 10 0 0 1 0 20h-2M24 42V23m-7 7 7-7 7 7"
            stroke="currentColor"
            stroke-width="2.5"
            stroke-linecap="round"
            stroke-linejoin="round"
          />
        </svg>
      </el-icon>
      <div>
        {{ t('material.drag_files')
        }}<span class="upload-link">{{ t('material.click_upload') }}</span>
      </div>
    </div>
    <p class="upload-file-hint">{{ fileHint }}</p>
    <div v-if="rows.length" class="upload-results" aria-live="polite">
      <div v-for="row in rows" :key="row.key" class="upload-result" :class="'is-' + row.status">
        <div class="upload-thumbnail">
          <img v-if="row.thumbnail" :src="row.thumbnail" :alt="row.file.name" />
          <template v-else
            ><el-icon><image-icon /></el-icon
            ><span>{{ row.file.name.split('.').pop()?.toUpperCase() }}</span></template
          >
        </div>
        <div class="upload-file-info">
          <div class="upload-file-name" :title="displayName(row)">
            {{ displayName(row) }}
          </div>
          <span class="upload-file-size">{{ bytes(row.file.size) }}</span>
        </div>
        <div class="upload-status">
          <span v-if="row.status === 'success'" class="upload-success"
            ><el-icon><done-icon /></el-icon>{{ t('material.upload_complete') }}</span
          >
          <span v-else-if="row.status === 'failure'" class="upload-error" :title="row.error">{{
            t('material.upload_failed')
          }}</span>
          <span v-else-if="row.status === 'queued'" class="upload-waiting">{{
            t('material.upload_waiting')
          }}</span>
          <el-progress v-else :percentage="row.progress" :stroke-width="8" />
        </div>
        <button
          class="upload-remove"
          type="button"
          :disabled="saving"
          :aria-label="t('material.remove_upload') + ' ' + row.file.name"
          @click="remove(row)"
        >
          <el-icon><close-icon /></el-icon>
        </button>
        <div v-if="row.error" class="upload-error-detail">{{ row.error }}</div>
      </div>
    </div>
    <p class="upload-sharing-hint">{{ t('material.upload_hint') }}</p>
    <template #footer>
      <el-button
        class="upload-cancel"
        :class="{ 'is-dark': themes === 'dark' }"
        :disabled="saving"
        secondary
        @click="close"
        >{{ t('common.cancel') }}</el-button
      >
      <el-button type="primary" :disabled="busy" @click="finish">{{
        t('material.upload_done')
      }}</el-button>
    </template>
  </el-dialog>
</template>

<style lang="less" scoped>
:global(.material-upload-dialog) {
  max-width: calc(100vw - 32px);
}
:global(.material-upload-dialog.is-dark) {
  --ed-bg-color: #1a1a1a;
  --ed-bg-color-overlay: #292929;
  --ed-dialog-bg-color: #1a1a1a;
  --ed-text-color-primary: #ebebeb;
  --ed-text-color-regular: #ebebeb;
  --ed-text-color-secondary: #a6a6a6;
  --ed-text-color-placeholder: #a6a6a6;
  --ed-border-color: #4c4c4c;
  --ed-border-color-light: #363636;
  --ed-border-color-lighter: #363636;
  --ed-fill-color: #363636;
  --ed-fill-color-light: #292929;
  --ed-fill-color-blank: #292929;
  --ed-color-primary-light-9: #202a40;
  color-scheme: dark;
}
.upload-form {
  :deep(.ed-form-item) {
    margin-bottom: 16px;
  }
  :deep(.ed-select) {
    width: 200px;
  }
}
.upload-cancel.is-dark {
  color: var(--ed-text-color-primary);
  background: var(--ed-fill-color-light);
  border-color: var(--ed-border-color);
  &:hover,
  &:focus-visible {
    background: var(--ed-fill-color);
  }
}
.upload-dropzone {
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  min-height: 120px;
  padding: 16px;
  border: 1px dashed var(--ed-border-color);
  border-radius: 4px;
  color: var(--ed-text-color-regular);
  cursor: pointer;
  &:hover,
  &:focus-visible,
  &.is-dragging {
    border-color: var(--ed-color-primary);
    background: var(--ed-color-primary-light-9);
    outline: none;
  }
  .upload-symbol {
    font-size: 40px;
    color: var(--ed-text-color-secondary);
  }
  .upload-link {
    color: var(--ed-color-primary);
  }
}
.upload-file-hint,
.upload-sharing-hint {
  margin: 8px 0 0;
  font-size: 12px;
  line-height: 20px;
  color: var(--ed-text-color-secondary);
}
.upload-file-hint {
  text-align: center;
}
.upload-sharing-hint {
  margin-top: 16px;
}
.upload-results {
  max-height: 216px;
  overflow-y: auto;
  margin-top: 16px;
  border-top: 1px solid var(--ed-border-color-lighter);
}
.upload-result {
  display: grid;
  grid-template-columns: 64px minmax(0, 1fr) 184px 24px;
  align-items: center;
  gap: 0 12px;
  padding: 12px 0;
  border-bottom: 1px solid var(--ed-border-color-lighter);
}
.upload-thumbnail {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 64px;
  height: 44px;
  border-radius: 4px;
  background: var(--ed-fill-color-light);
  color: var(--ed-text-color-secondary);
  overflow: hidden;
  img {
    width: 100%;
    height: 100%;
    object-fit: contain;
  }
  .ed-icon {
    font-size: 22px;
    :deep(path) {
      fill: currentColor;
    }
  }
  span {
    font-size: 10px;
    line-height: 12px;
  }
}
.upload-file-info {
  min-width: 0;
}
.upload-file-name {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  line-height: 22px;
  color: var(--ed-text-color-primary);
}
.upload-file-size,
.upload-waiting {
  font-size: 12px;
  color: var(--ed-text-color-secondary);
}
.upload-status {
  min-width: 0;
  :deep(.ed-progress__text) {
    min-width: 36px;
    font-size: 12px !important;
  }
}
.upload-success {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  font-size: 12px;
  color: var(--ed-color-success);
  .ed-icon {
    font-size: 18px;
  }
}
.upload-error {
  font-size: 12px;
  color: var(--ed-color-danger);
}
.upload-error-detail {
  grid-column: 2 / -1;
  margin-top: 4px;
  font-size: 12px;
  line-height: 18px;
  color: var(--ed-color-danger);
  overflow-wrap: anywhere;
}
.upload-remove {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  padding: 0;
  border: 0;
  border-radius: 4px;
  background: transparent;
  color: var(--ed-text-color-secondary);
  cursor: pointer;
  &:hover,
  &:focus-visible {
    color: var(--ed-text-color-primary);
    background: var(--ed-fill-color);
  }
}
@media (max-width: 600px) {
  .upload-result {
    grid-template-columns: 44px minmax(0, 1fr) 112px 24px;
    gap: 0 8px;
  }
  .upload-thumbnail {
    width: 44px;
  }
}
</style>
