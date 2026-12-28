<script setup lang="ts">
import { emptyStateIcons } from '@/utils/emptyStateIcons'
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus-secondary'
import searchIcon from '@/assets/svg/icon_search-outline_outlined.svg'
import checkIcon from '@/assets/svg/icon_done_outlined.svg'
import previewIcon from '@/assets/svg/eye-open.svg'
import uploadIcon from '@/assets/svg/icon_upload_outlined.svg'
import {
  materialCapabilities,
  materialCategories,
  materialList,
  fetchMaterial,
  type MaterialCategory,
  type MaterialContext,
  type MaterialItem
} from '@/api/material'
import { authenticatedImageUrl } from '@/utils/resourceImages'
import { cardPictureSample } from './cardPictures'
import { commonHandleDragStart, commonHandleDragEnd } from '@/utils/canvasUtils'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { useI18n } from '@/hooks/web/useI18n'
import MaterialUploadDialog from './MaterialUploadDialog.vue'

const props = withDefaults(
  defineProps<{
    context?: MaterialContext
    themes?: EditorTheme
    toolbar?: boolean
  }>(),
  { context: () => ({}), themes: 'light', toolbar: false }
)
const emit = defineEmits<{
  (event: 'select', reference: string): void
  (event: 'cancel'): void
}>()
const { t } = useI18n()
const source = ref('all')
const keyword = ref('')
const format = ref('')
const page = ref(1)
const size = ref(8)
const total = ref(0)
const categories = ref<MaterialCategory[]>([])
const items = ref<MaterialItem[]>([])
const selected = ref<MaterialItem>()
const canManage = ref(false)
const loading = ref(false)
const loaded = ref(false)
const failed = ref(false)
const uploadOpen = ref(false)
const preview = ref('')
const previewed = ref<MaterialItem>()
let sequence = 0
let requestedKeyword = ''
let previewController: AbortController | undefined
const nodes = computed(() => [
  { id: 'all', name: t('material.all') },
  { id: 'preset', name: t('material.preset') },
  { id: 'custom', name: t('material.custom') },
  { id: '0', name: t('material.uncategorized') },
  ...categories.value
    .filter(category => category.id !== null && category.id !== '0')
    .map(category => ({ id: category.id!, name: category.name }))
])
const query = () => ({
  ...props.context,
  keyword: keyword.value.trim(),
  format: format.value,
  allSources: source.value === 'all',
  preset: source.value === 'preset',
  categoryId: ['all', 'preset', 'custom'].includes(source.value) ? null : source.value
})
const load = async () => {
  const current = ++sequence
  const filters = query()
  requestedKeyword = filters.keyword
  loading.value = true
  selected.value = undefined
  try {
    const result = await materialList(filters, page.value, size.value, false)
    if (current !== sequence) return
    items.value = result.data.records
    total.value = Number(result.data.total)
    failed.value = false
    if (!items.value.length && page.value > 1 && total.value) {
      page.value = Math.max(1, Math.ceil(total.value / size.value))
      await load()
    }
  } catch {
    if (current === sequence) {
      items.value = []
      total.value = 0
      failed.value = true
    }
  } finally {
    if (current === sequence) {
      loading.value = false
      loaded.value = true
    }
  }
}
const search = () => {
  page.value = 1
  return load()
}
const searchKeyword = () => {
  if (keyword.value.trim() !== requestedKeyword) return search()
}
const chooseSource = (id: string) => {
  source.value = id
  return search()
}
const refreshCategories = async () => {
  const result = await materialCategories({ ...props.context, preset: false })
  categories.value = result.data
}
const uploaded = async () => {
  source.value = 'custom'
  keyword.value = ''
  format.value = ''
  await Promise.allSettled([refreshCategories(), search()])
}
const closePreview = () => {
  previewController?.abort()
  if (preview.value) URL.revokeObjectURL(preview.value)
  preview.value = ''
}
const previewItem = async (item: MaterialItem) => {
  closePreview()
  const controller = new AbortController()
  previewController = controller
  try {
    const blob = await fetchMaterial(item.id, props.context, controller.signal)
    if (!controller.signal.aborted) {
      previewed.value = item
      preview.value = URL.createObjectURL(blob)
    }
  } catch {
    if (!controller.signal.aborted) ElMessage.error(t('material.preview_failed'))
  }
}
const drag = (event: DragEvent, item: MaterialItem) => {
  if (!props.toolbar) return
  commonHandleDragStart(event, dvMainStoreWithOut().dvInfo.type)
  event.dataTransfer?.setData('id', 'Picture&Picture')
  event.dataTransfer?.setData('application/x-dataease-material', item.reference)
}
const choose = (item: MaterialItem) => {
  if (loading.value || failed.value) return
  if (props.toolbar) emit('select', item.reference)
  else selected.value = item
}
const confirm = () => {
  if (selected.value && !loading.value && !failed.value) emit('select', selected.value.reference)
}
watch(
  () => props.context,
  () => {
    closePreview()
    items.value = []
    total.value = 0
    loaded.value = false
    failed.value = false
    void initialize()
  },
  { deep: true }
)
const initialize = async () => {
  const results = await Promise.allSettled([
    materialCapabilities().then(result => {
      canManage.value = result.data.manage
    }),
    refreshCategories(),
    search()
  ])
  if (results[0].status === 'rejected') canManage.value = false
}
onMounted(initialize)
onBeforeUnmount(() => {
  sequence++
  closePreview()
})
</script>

<template>
  <section class="material-selector" :class="themes">
    <p class="picker-description">
      {{ t(toolbar ? 'material.insert_hint' : 'material.select_hint') }}
    </p>
    <div class="picker-body">
      <nav class="picker-categories" :aria-label="t('material.categories')">
        <button
          v-for="node in nodes"
          :key="node.id"
          type="button"
          class="picker-category"
          :class="{ active: source === node.id }"
          :aria-pressed="source === node.id"
          :title="node.name"
          @click="chooseSource(node.id)"
        >
          {{ node.name }}
        </button>
      </nav>
      <main class="picker-main">
        <div class="picker-filters">
          <el-input
            v-model="keyword"
            clearable
            :effect="themes"
            :prefix-icon="searchIcon"
            :placeholder="t('material.search')"
            @keyup.enter="searchKeyword"
            @change="searchKeyword"
          />
          <el-select
            v-model="format"
            :effect="themes"
            :aria-label="t('material.all_formats')"
            :placeholder="t('material.all_formats')"
            @change="search"
          >
            <el-option :label="t('material.all_formats')" value="" />
            <el-option
              v-for="value in ['png', 'jpg', 'gif', 'svg']"
              :key="value"
              :value="value"
              :label="value === 'jpg' ? 'JPG/JPEG' : value.toUpperCase()"
            />
          </el-select>
          <el-button
            v-if="canManage"
            class="picker-upload"
            :icon="uploadIcon"
            @click="uploadOpen = true"
          >
            {{ t('material.upload_to_library') }}
          </el-button>
        </div>
        <div
          v-loading="loading && !loaded"
          class="picker-cards"
          :class="{ 'is-empty': !items.length }"
          :aria-busy="loading"
        >
          <div v-if="failed" class="picker-error" role="alert">
            <span>{{ t('material.load_failed') }}</span>
            <el-button text type="primary" :disabled="loading" @click="load">{{
              t('material.retry')
            }}</el-button>
          </div>
          <el-empty
            v-else-if="loaded && !items.length"
            :image="emptyStateIcons['no-data']"
            :description="t('material.empty')"
          />
          <article
            v-for="item in items"
            v-else
            :key="item.id"
            class="picker-card"
            :class="{ selected: selected?.id === item.id }"
            :inert="loading"
            :draggable="toolbar"
            :data-id="toolbar ? 'Picture&Picture' : undefined"
            @dragstart="drag($event, item)"
            @dragend="toolbar && commonHandleDragEnd($event, dvMainStoreWithOut().dvInfo.type)"
          >
            <button
              type="button"
              class="picker-card-button"
              :draggable="toolbar"
              :aria-pressed="toolbar ? undefined : selected?.id === item.id"
              :aria-label="item.name"
              @click="choose(item)"
              @dblclick="!toolbar && previewItem(item)"
            >
              <span class="picker-thumbnail" :style="cardPictureSample(item)">
                <img
                  :src="authenticatedImageUrl(item.reference)"
                  :alt="item.name"
                  loading="lazy"
                  draggable="false"
                />
                <span v-if="selected?.id === item.id" class="picker-checked"
                  ><el-icon><check-icon /></el-icon
                ></span>
              </span>
              <span class="picker-card-name" :title="item.name">{{ item.name }}</span>
              <span class="picker-card-format">{{ item.format.toUpperCase() }}</span>
            </button>
            <button
              type="button"
              class="picker-preview"
              :aria-label="t('material.preview') + ' ' + item.name"
              :title="t('material.preview')"
              @click.stop="previewItem(item)"
            >
              <el-icon><preview-icon /></el-icon>
            </button>
          </article>
        </div>
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :total="total"
          :page-sizes="[8, 16, 32]"
          size="small"
          :popper-class="themes === 'dark' ? 'is-dark material-page-size-popper' : undefined"
          layout="total, prev, pager, next, sizes"
          @current-change="load"
          @size-change="search"
        />
      </main>
    </div>
    <footer class="picker-footer">
      <span v-if="!toolbar" class="picker-selection" :title="selected?.name">
        {{ t('material.selected') }}{{ selected?.name || t('material.none_selected') }}
      </span>
      <el-button class="picker-cancel" @click="emit('cancel')">{{
        t(toolbar ? 'commons.close' : 'common.cancel')
      }}</el-button>
      <el-button
        v-if="!toolbar"
        type="primary"
        :disabled="!selected || loading || failed"
        @click="confirm"
        >{{ t('common.sure') }}</el-button
      >
    </footer>
    <MaterialUploadDialog
      v-model="uploadOpen"
      :categories="categories"
      :context="context"
      :themes="themes"
      @uploaded="uploaded"
    />
    <el-dialog
      :model-value="Boolean(preview)"
      :title="previewed?.name"
      width="800px"
      append-to-body
      class="material-preview-dialog"
      :class="{ 'is-dark': themes === 'dark' }"
      @close="closePreview"
    >
      <img
        v-if="preview"
        class="picker-full-preview"
        :src="preview"
        :alt="previewed?.name"
        :style="cardPictureSample(previewed, true)"
      />
    </el-dialog>
  </section>
</template>

<style scoped lang="less">
:global(.material-picker-dialog),
:global(.material-preview-dialog) {
  max-width: calc(100vw - 32px);
}
/* 分页内置选择器的浅色浮层规则也使用标准深色浮层的色值。 */
:global(.material-page-size-popper) {
  --ed-bg-color-overlay: var(--ed-text-color-primary);
  --ed-border-color-light: var(--ed-text-color-primary);
}
:global(.material-picker-dialog.is-dark),
:global(.material-preview-dialog.is-dark) {
  --ed-dialog-bg-color: #1a1a1a;
  --ed-bg-color: #1a1a1a;
  --ed-bg-color-overlay: #292929;
  --ed-text-color-primary: #ebebeb;
  --ed-text-color-regular: #ebebeb;
  --ed-text-color-secondary: #a6a6a6;
  --ed-text-color-placeholder: #a6a6a6;
  --ed-border-color: #434343;
  --ed-border-color-light: #363636;
  --ed-border-color-lighter: #363636;
  --ed-fill-color: #363636;
  --ed-fill-color-light: #292929;
  --ed-fill-color-blank: #292929;
  color-scheme: dark;
}
.material-selector {
  color: var(--ed-text-color-primary);
}
.picker-description {
  margin: 0 0 20px;
  color: var(--ed-text-color-secondary);
  font-size: 13px;
  line-height: 20px;
}
.picker-body {
  display: flex;
  gap: 20px;
  height: min(520px, calc(100vh - 245px));
  min-height: 240px;
}
.picker-categories {
  width: 168px;
  flex-shrink: 0;
  border: 1px solid var(--ed-border-color);
  border-radius: 6px;
  padding: 8px 0;
  overflow-y: auto;
}
.picker-category {
  display: block;
  width: 100%;
  border: 0;
  border-left: 3px solid transparent;
  padding: 12px 16px;
  background: transparent;
  color: inherit;
  text-align: left;
  font: inherit;
  cursor: pointer;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  &:hover,
  &:focus-visible {
    background: var(--ed-fill-color-light);
  }
  &.active {
    color: var(--ed-color-primary);
    border-left-color: var(--ed-color-primary);
    background: #3370ff1a;
    font-weight: 500;
  }
}
.picker-main {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-width: 0;
  gap: 16px;
}
.picker-filters {
  display: flex;
  gap: 12px;
  :deep(.ed-input) {
    flex: 1;
    min-width: 100px;
  }
  :deep(.ed-select) {
    width: 144px;
    flex-shrink: 0;
  }
}
.picker-cards {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  align-content: start;
  gap: 20px 16px;
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  &.is-empty {
    display: flex;
    align-items: center;
    justify-content: center;
  }
}
.picker-card {
  position: relative;
  min-width: 0;
}
.picker-card[draggable='true'] {
  user-select: none;

  .picker-card-button {
    cursor: grab;
  }

  .picker-thumbnail img {
    pointer-events: none;
  }
}
.picker-card-button {
  display: block;
  width: 100%;
  padding: 0;
  border: 0;
  background: transparent;
  color: inherit;
  text-align: left;
  cursor: pointer;
  font: inherit;
}
.picker-thumbnail {
  position: relative;
  box-sizing: border-box;
  display: block;
  aspect-ratio: 1.2;
  border: 2px solid var(--ed-border-color);
  border-radius: 6px;
  background: var(--ed-fill-color-light);
  overflow: hidden;
  img {
    display: block;
    width: 100%;
    height: 100%;
    object-fit: contain;
  }
}
.selected .picker-thumbnail,
.picker-card-button:hover .picker-thumbnail,
.picker-card-button:focus-visible .picker-thumbnail {
  border-color: var(--ed-color-primary);
}
.picker-checked {
  display: flex;
  align-items: center;
  justify-content: center;
  position: absolute;
  top: 6px;
  right: 6px;
  width: 24px;
  height: 24px;
  border-radius: 4px;
  background: var(--ed-color-primary);
  color: #fff;
}
.picker-card-name {
  display: block;
  margin-top: 8px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  line-height: 20px;
}
.picker-card-format {
  display: block;
  margin-top: 2px;
  font-size: 12px;
  line-height: 18px;
  color: var(--ed-text-color-secondary);
}
.picker-preview {
  position: absolute;
  top: 8px;
  left: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  padding: 0;
  border: 0;
  border-radius: 4px;
  color: #fff;
  background: #1f232999;
  cursor: pointer;
  opacity: 0;
}
.picker-card:hover .picker-preview,
.picker-card:focus-within .picker-preview {
  opacity: 1;
}
.picker-main > .ed-pagination {
  margin-left: auto;
  flex-shrink: 0;
}
.picker-main :deep(.ed-pagination__sizes .ed-select) {
  width: 80px;
}
.picker-footer {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  margin-top: 24px;
  .ed-button + .ed-button {
    margin-left: 0;
  }
}
.picker-selection {
  flex: 1;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.picker-footer .ed-button {
  min-width: 88px;
}
.dark .picker-cancel,
.dark .picker-upload {
  color: var(--ed-text-color-primary);
  background: var(--ed-fill-color-light);
  border-color: var(--ed-border-color);
  &:hover {
    background: var(--ed-fill-color);
  }
}
.picker-error {
  display: flex;
  align-items: center;
  gap: 8px;
  grid-column: 1 / -1;
  color: var(--ed-text-color-secondary);
}
.picker-full-preview {
  display: block;
  max-width: 100%;
  max-height: 70vh;
  margin: auto;
}
@media (max-width: 900px) {
  .picker-categories {
    width: 136px;
  }
  .picker-cards {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .picker-filters {
    flex-wrap: wrap;
  }
}
@media (max-height: 800px) {
  .picker-thumbnail {
    aspect-ratio: 1.5;
  }
}
@media (max-width: 600px) {
  .picker-categories {
    width: 104px;
  }
  .picker-category {
    padding: 10px 8px;
  }
  .picker-body {
    gap: 12px;
  }
  .picker-cards {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .picker-footer {
    flex-wrap: wrap;
  }
  .picker-selection {
    flex-basis: 100%;
  }
}
</style>
