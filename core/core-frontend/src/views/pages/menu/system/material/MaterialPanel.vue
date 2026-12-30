<script setup lang="ts">
import { emptyStateIcons } from '@/utils/emptyStateIcons'
import { computed, h, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import folder from '@/assets/svg/dv-folder.svg'
import newFolder from '@/assets/svg/dv-new-folder.svg'
import more from '@/assets/svg/icon_more_outlined.svg'
import rename from '@/assets/svg/icon_edit_outlined.svg'
import remove from '@/assets/svg/icon_delete-trash_outlined.svg'
import { ElMessage, ElMessageBox } from 'element-plus-secondary'
import { getErrorMessage } from '@/config/axios/error'
import {
  materialCapabilities,
  materialList,
  materialCategories,
  saveMaterialCategory,
  deleteMaterialCategory,
  updateMaterial,
  deleteMaterial,
  downloadMaterial,
  fetchMaterial,
  type MaterialItem,
  type MaterialCategory,
  type MaterialContext
} from '@/api/material'
import { authenticatedImageUrl } from '@/utils/resourceImages'
import { cardPictureSample } from '@/components/material/cardPictures'
import { imageMaxFileSizeMb } from '@/utils/imageUploadLimit'
import { useI18n } from '@/hooks/web/useI18n'
import FileSaver from 'file-saver'
import MaterialUploadDialog from '@/components/material/MaterialUploadDialog.vue'
import SettingSplitLayout from '@/views/system/common/SettingSplitLayout.vue'

withDefaults(defineProps<{ themes?: EditorTheme }>(), { themes: 'light' })

const { t } = useI18n()
const fileHint = computed(() => t('material.file_hint', [imageMaxFileSizeMb.value]))
const context: MaterialContext = {}
const canManage = ref(false)
const source = ref('custom')
const preset = computed(() => source.value === 'preset')
const keyword = ref('')
const categoryKeyword = ref('')
const format = ref('')
const categoryId = ref<string | null>(null)
const openCategoryId = ref<string | null>(null)
const categories = ref<MaterialCategory[]>([])
const items = ref<MaterialItem[]>([])
const page = ref(1)
const pageSize = 24
const total = ref(0)
const loading = ref(false)
const cards = ref<HTMLElement>()
const batchSelection = ref(new Map<string, MaterialItem>())
const batchDeleting = ref(false)
const canEditCustomMaterials = computed(() => canManage.value && !preset.value)
const showBatchActions = computed(
  () => canEditCustomMaterials.value && batchSelection.value.size > 0
)
const preview = ref('')
const previewed = ref<MaterialItem>()
const uploadOpen = ref(false)
let requestSequence = 0
let gridObserver: ResizeObserver | undefined
const filteredCategories = computed(() =>
  categories.value.filter(category =>
    label(category).toLowerCase().includes(categoryKeyword.value.trim().toLowerCase())
  )
)
const customCategories = computed(() => categories.value.filter(category => category.id !== null))
const query = () => ({
  keyword: keyword.value,
  format: format.value,
  categoryId: categoryId.value,
  preset: preset.value,
  management: true
})
const label = (category: MaterialCategory) => {
  if (category.id === null) return t('material.all')
  return category.id === '0' ? t('material.uncategorized') : category.name
}
const canEditCategory = (category: MaterialCategory) =>
  canEditCustomMaterials.value && category.id !== null && category.id !== '0'
const categoryMenuVisible = (visible: boolean, category: MaterialCategory) => {
  if (visible) openCategoryId.value = category.id
  else if (openCategoryId.value === category.id) openCategoryId.value = null
}
const bytes = (value: number) =>
  value < 1024 * 1024
    ? (value / 1024).toFixed(1) + ' KB'
    : (value / 1024 / 1024).toFixed(1) + ' MiB'

const load = async (append = false) => {
  const sequence = ++requestSequence
  loading.value = true
  const targetPage = append ? page.value + 1 : page.value
  const filters = query()
  try {
    const [list, groups] = await Promise.all([
      materialList(filters, targetPage, pageSize, true),
      append ? undefined : materialCategories(filters)
    ])
    if (sequence !== requestSequence) return
    const records: MaterialItem[] = list.data.records
    if (append) {
      const loadedIds = new Set(items.value.map(item => item.id))
      items.value = [...items.value, ...records.filter(item => !loadedIds.has(item.id))]
      page.value = targetPage
    } else {
      items.value = records
      if (groups) categories.value = groups.data
    }
    total.value = Number(list.data.total)
    if (records.length) {
      void nextTick(() => {
        if (sequence === requestSequence) loadMore()
      })
    }
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}
const loadMore = () => {
  const grid = cards.value
  if (
    !loading.value &&
    page.value * pageSize < total.value &&
    grid &&
    grid.scrollHeight - grid.scrollTop - grid.clientHeight < 160
  ) {
    void load(true)
  }
}
const search = () => {
  batchSelection.value.clear()
  page.value = 1
  items.value = []
  total.value = 0
  if (cards.value) cards.value.scrollTop = 0
  return load()
}
const changeSource = () => {
  categoryId.value = null
  format.value = ''
  return search()
}
const chooseCategory = (category: MaterialCategory) => {
  categoryId.value = category.id
  search()
}

const selectForDeletion = (item: MaterialItem, checked: boolean) => {
  if (!canEditCustomMaterials.value || batchDeleting.value || item.preset) return
  if (checked) batchSelection.value.set(item.id, item)
  else batchSelection.value.delete(item.id)
}

const deleteSelected = async () => {
  if (!canEditCustomMaterials.value || batchDeleting.value || !batchSelection.value.size) return
  const targets = [...batchSelection.value.values()]
  batchDeleting.value = true
  try {
    try {
      await ElMessageBox.confirm(
        t('material.batch_delete_confirm', { count: targets.length }),
        t('material.batch_delete'),
        {
          type: 'warning',
          confirmButtonText: t('common.delete'),
          cancelButtonText: t('common.cancel'),
          confirmButtonType: 'danger'
        }
      )
    } catch (error) {
      if (error === 'cancel' || error === 'close') return
      throw error
    }

    const failures: { name: string; reason: string }[] = []
    for (const item of targets) {
      try {
        await deleteMaterial(item.id, { handleErrorLocally: true })
      } catch (error) {
        failures.push({
          name: item.name,
          reason: getErrorMessage(error) || t('material.batch_delete_unknown_error')
        })
      }
    }

    const result = t('material.batch_delete_result', {
      success: targets.length - failures.length,
      failed: failures.length
    })
    // The request layer reports refresh errors separately from the deletion result.
    await search().catch(() => undefined)
    if (!failures.length) {
      ElMessage.success(result)
      return
    }
    await ElMessageBox.alert(
      h('div', [
        h('p', result),
        h(
          'ul',
          { class: 'material-batch-failures' },
          failures.map(failure => h('li', t('material.batch_delete_failure_detail', failure)))
        )
      ]),
      t('material.batch_delete'),
      { type: 'warning', confirmButtonText: t('common.sure') }
    ).catch(() => undefined)
  } finally {
    batchDeleting.value = false
  }
}

const editCategory = async (category?: MaterialCategory) => {
  try {
    await ElMessageBox.prompt(
      t('material.category_name'),
      category ? t('material.rename_category') : t('material.add_category'),
      {
        customClass: 'material-category-dialog',
        inputValue: category?.name || '',
        confirmButtonText: t('common.sure'),
        cancelButtonText: t('common.cancel'),
        inputValidator: value => Boolean(value?.trim()) && value.trim().length <= 100,
        beforeClose: async (action, instance, done) => {
          if (instance.confirmButtonLoading) return
          if (action !== 'confirm') {
            done()
            return
          }
          instance.confirmButtonLoading = true
          try {
            await saveMaterialCategory(instance.inputValue.trim(), category?.id || undefined)
          } catch {
            // The request layer reports the error; keep the input available for correction.
            instance.confirmButtonLoading = false
            return
          }
          // A close attempt while saving can overwrite the message box action.
          instance.action = 'confirm'
          done()
        }
      }
    )
    await search()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') throw error
  }
}
const removeCategory = async (category: MaterialCategory) => {
  try {
    await ElMessageBox.confirm(t('material.delete_category_hint'), t('material.delete_category'), {
      type: 'warning',
      confirmButtonType: 'danger',
      confirmButtonText: t('common.delete'),
      cancelButtonText: t('common.cancel')
    })
    await deleteMaterialCategory(category.id!)
    if (categoryId.value === category.id) categoryId.value = null
    await search()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') throw error
  }
}
const categoryCommand = (command: string, category: MaterialCategory) => {
  if (command === 'rename') return editCategory(category)
  if (command === 'delete') return removeCategory(category)
}

const previewItem = async (item: MaterialItem) => {
  const blob = await fetchMaterial(item.id, context)
  const reader = new FileReader()
  reader.onload = () => {
    preview.value = String(reader.result)
    previewed.value = item
  }
  reader.readAsDataURL(blob)
}
const moveOpen = ref(false)
const moving = ref<MaterialItem>()
const movingCategory = ref('0')
const move = async () => {
  if (!moving.value) return
  await updateMaterial({
    id: moving.value.id,
    categoryId: movingCategory.value,
    moveCategory: true
  })
  moveOpen.value = false
  await search()
}
const fileExtension = (item: MaterialItem) => {
  const extension = item.format === 'jpg' ? /\.jpe?g$/i : new RegExp('\\.' + item.format + '$', 'i')
  const match = extension.exec(item.name)
  return match && match.index > 0 ? match[0] : ''
}
const itemCommand = async (command: string, item: MaterialItem) => {
  if (command === 'preview') return previewItem(item)
  if (command === 'download') {
    FileSaver.saveAs(
      await downloadMaterial(item.id),
      fileExtension(item) ? item.name : item.name + '.' + item.format
    )
    return
  }
  if (command === 'move') {
    moving.value = item
    movingCategory.value = item.categoryId
    moveOpen.value = true
    return
  }
  try {
    if (command === 'rename') {
      const extension = fileExtension(item)
      const baseName = extension ? item.name.slice(0, -extension.length) : item.name
      const result = await ElMessageBox.prompt(t('material.name'), t('visualization.rename'), {
        inputValue: baseName,
        confirmButtonText: t('common.sure'),
        cancelButtonText: t('common.cancel'),
        inputValidator: value =>
          Boolean(value?.trim()) && value.trim().length + extension.length <= 255
      })
      await updateMaterial({ id: item.id, name: result.value.trim() + extension })
    } else if (command === 'delete') {
      await ElMessageBox.confirm(t('visualization.confirm_delete'), {
        type: 'warning',
        tip: t('material.delete_hint'),
        autofocus: false,
        showClose: false,
        confirmButtonText: t('common.delete'),
        cancelButtonText: t('common.cancel'),
        confirmButtonType: 'danger'
      })
      await deleteMaterial(item.id)
      ElMessage.success(t('material.deleted'))
    }
    await search()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') throw error
  }
}
onMounted(async () => {
  if (cards.value) {
    gridObserver = new ResizeObserver(loadMore)
    gridObserver.observe(cards.value)
  }
  const result = await materialCapabilities()
  canManage.value = result.data.manage
  await load()
})
onBeforeUnmount(() => gridObserver?.disconnect())
</script>

<template>
  <div class="material-library" :class="{ dark: themes === 'dark' }">
    <SettingSplitLayout class="library-body">
      <template #sidebar>
        <aside class="categories setting-split-sidebar">
          <div class="category-heading">
            <strong>{{ t('material.categories') }}</strong>
            <el-button
              v-if="canEditCustomMaterials"
              text
              :aria-label="t('material.add_category')"
              :title="t('material.add_category')"
              @click="editCategory()"
            >
              <el-icon><newFolder /></el-icon>
            </el-button>
          </div>
          <el-input
            v-model="categoryKeyword"
            clearable
            class="category-search"
            :placeholder="t('material.search_categories')"
          />
          <el-scrollbar class="category-list">
            <div
              v-for="category in filteredCategories"
              :key="category.id || 'all'"
              class="category-node"
              :class="{
                active: categoryId === category.id,
                editable: canEditCategory(category),
                'menu-open': openCategoryId !== null && openCategoryId === category.id
              }"
              @click="chooseCategory(category)"
            >
              <el-icon class="category-icon"><folder /></el-icon>
              <span class="category-label">{{ label(category) }}</span>
              <div class="category-actions">
                <span class="category-count">{{ category.count }}</span>
                <el-dropdown
                  v-if="canEditCategory(category)"
                  class="category-more"
                  trigger="click"
                  placement="bottom-end"
                  popper-class="material-category-dropdown"
                  @visible-change="visible => categoryMenuVisible(visible, category)"
                  @command="command => categoryCommand(command, category)"
                >
                  <el-button
                    text
                    :aria-label="label(category) + ' ' + t('visualization.more')"
                    @click.stop
                  >
                    <el-icon><more /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="rename" :icon="rename">{{
                        t('visualization.rename')
                      }}</el-dropdown-item>
                      <el-dropdown-item command="delete" :icon="remove" class="category-delete">{{
                        t('common.delete')
                      }}</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </div>
            </div>
            <p v-if="!filteredCategories.length" class="category-empty">
              {{ t('data_set.no_data') }}
            </p>
          </el-scrollbar>
        </aside>
      </template>
      <main class="materials">
        <div class="source-bar">
          <el-tabs v-model="source" @tab-change="changeSource">
            <el-tab-pane name="custom" :label="t('material.custom')" />
            <el-tab-pane name="preset" :label="t('material.preset')" />
          </el-tabs>
        </div>
        <div class="filters">
          <div class="filter-controls">
            <el-select v-model="format" :placeholder="t('material.all_formats')" @change="search">
              <el-option :label="t('material.all_formats')" value="" />
              <el-option
                v-for="value in ['png', 'jpg', 'gif', 'svg']"
                :key="value"
                :label="value === 'jpg' ? 'JPG/JPEG' : value.toUpperCase()"
                :value="value"
              />
            </el-select>
            <el-input
              v-model="keyword"
              clearable
              :placeholder="t('material.search')"
              @change="search"
            />
          </div>
          <div v-if="canEditCustomMaterials" class="filter-actions">
            <el-button type="primary" @click="uploadOpen = true">{{
              t('material.upload')
            }}</el-button>
          </div>
        </div>
        <div
          ref="cards"
          v-loading="loading && !items.length"
          class="cards"
          :class="{ 'is-empty': !loading && !items.length }"
          @scroll.passive="loadMore"
        >
          <article
            v-for="item in items"
            :key="item.id"
            class="material-card"
            :class="{ selected: batchSelection.has(item.id) }"
            @click="previewItem(item)"
          >
            <div class="thumbnail" :style="cardPictureSample(item)">
              <img :src="authenticatedImageUrl(item.reference)" :alt="item.name" loading="lazy" />
            </div>
            <div v-if="canEditCustomMaterials && !item.preset" class="batch-checkbox" @click.stop>
              <el-checkbox
                :model-value="batchSelection.has(item.id)"
                :disabled="batchDeleting"
                @change="checked => selectForDeletion(item, checked === true)"
              >
                <span class="batch-checkbox-label">{{
                  t('material.batch_select_item', { name: item.name })
                }}</span>
              </el-checkbox>
            </div>
            <div class="card-info">
              <div class="card-name" :title="item.name">{{ item.name }}</div>
              <div class="card-detail">
                {{ item.format.toUpperCase() }} · {{ bytes(item.size) }}
              </div>
              <el-dropdown
                trigger="click"
                class="item-more"
                placement="bottom-end"
                @command="command => itemCommand(command, item)"
              >
                <el-button text :aria-label="t('visualization.more')" @click.stop>
                  <el-icon><more /></el-icon>
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="preview">{{
                      t('material.preview')
                    }}</el-dropdown-item>
                    <template v-if="canManage">
                      <el-dropdown-item command="download">{{
                        t('material.download')
                      }}</el-dropdown-item>
                      <template v-if="!preset">
                        <el-dropdown-item command="rename">{{
                          t('visualization.rename')
                        }}</el-dropdown-item>
                        <el-dropdown-item command="move">{{ t('material.move') }}</el-dropdown-item>
                        <el-dropdown-item command="delete" divided>{{
                          t('common.delete')
                        }}</el-dropdown-item>
                      </template>
                    </template>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </article>
          <el-empty
            v-if="!loading && !items.length"
            class="material-empty"
            :image="emptyStateIcons['no-data']"
            :description="t('material.empty')"
          />
        </div>
        <footer :class="{ 'has-batch-actions': showBatchActions }">
          <div v-if="showBatchActions" class="batch-actions">
            <el-button
              class="batch-delete-button"
              type="danger"
              plain
              :loading="batchDeleting"
              :disabled="batchDeleting"
              @click="deleteSelected"
            >
              {{ t('material.batch_delete') }}
            </el-button>
            <span class="batch-count" aria-live="polite">{{
              t('material.batch_selected_count', { count: batchSelection.size })
            }}</span>
            <el-button
              class="batch-clear-button"
              text
              :disabled="batchDeleting"
              @click="batchSelection.clear()"
            >
              {{ t('user.clear_button') }}
            </el-button>
          </div>
          <span class="material-hint" :title="fileHint">{{ fileHint }}</span>
        </footer>
      </main>
    </SettingSplitLayout>
    <el-dialog
      :model-value="Boolean(preview)"
      :title="previewed?.name"
      class="material-management-preview-dialog"
      modal-class="material-management-preview-overlay"
      append-to-body
      align-center
      width="800px"
      :effect="themes"
      @close="preview = ''"
    >
      <img
        v-if="preview"
        class="full-preview"
        :src="preview"
        :alt="previewed?.name"
        :style="cardPictureSample(previewed, true)"
      />
    </el-dialog>
    <material-upload-dialog
      v-model="uploadOpen"
      :categories="categories"
      :default-category-id="categoryId"
      :context="context"
      :themes="themes"
      @uploaded="search"
    />
    <el-dialog
      v-model="moveOpen"
      :title="t('material.move')"
      append-to-body
      :effect="themes"
      width="420px"
    >
      <el-select v-model="movingCategory">
        <el-option
          v-for="category in customCategories"
          :key="category.id!"
          :value="category.id!"
          :label="label(category)"
        />
      </el-select>
      <template #footer
        ><el-button type="primary" @click="move">{{ t('material.confirm') }}</el-button></template
      >
    </el-dialog>
  </div>
</template>

<style scoped lang="less">
:global(.ed-message-box.material-category-dialog) {
  padding-left: var(--ed-messagebox-padding-primary);
}

:global(.material-category-dialog .ed-message-box__header) {
  padding-bottom: 16px;
}

.material-library {
  --material-bg: #fff;
  --material-text: #1f2329;
  --material-muted: #8f959e;
  --material-border: #dee0e3;
  display: flex;
  flex-direction: column;
  width: 100%;
  height: calc(100% - 8px);
  min-height: 0;
  margin-top: 8px;
  box-sizing: border-box;
  background: var(--ContentBG, #ffffff);
  border-radius: 12px;
  overflow: hidden;
  color: var(--material-text);

  &.dark {
    --material-bg: #242424;
    --material-text: #ebebeb;
    --material-muted: #a6a6a6;
    --material-border: #434343;
  }
}
.library-body {
  flex: 1;
  min-height: 0;
}
.categories {
  display: flex;
  flex-direction: column;
  min-height: 0;
  padding: 16px 0;
  overflow: hidden;
}
.category-search {
  width: calc(100% - 32px);
  margin: 0 16px 8px;
}
.category-list {
  flex: 1;
  min-height: 0;
  padding: 0 8px;
}
.category-heading,
.source-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.category-heading {
  min-height: 24px;
  margin-bottom: 16px;
  padding: 0 16px;
  font-size: 16px;
  font-weight: 500;
  line-height: 24px;
}
.category-heading strong {
  font-weight: inherit;
}
.category-heading :deep(.ed-icon) {
  font-size: 20px;
}
.category-node {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 40px;
  padding: 0 8px;
  border-radius: 4px;
  cursor: pointer;
}
.category-empty {
  margin: 24px 0;
  text-align: center;
  font-size: 14px;
  color: var(--N600, #646a73);
}
.category-node.active {
  color: var(--ed-color-primary);
  background: var(--ed-color-primary-1a, #3370ff1a);
}
.category-node:hover:not(.active),
.category-node.menu-open:not(.active) {
  background: var(--ed-fill-color-light);
}
.category-icon {
  flex-shrink: 0;
  font-size: 18px;
  fill: currentColor;
}
.category-label {
  flex: 1;
  font-size: 14px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.category-count {
  color: var(--material-muted);
  font-size: 12px;
}
.category-actions {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex-shrink: 0;
  width: 28px;
  height: 28px;
}
.category-more {
  position: absolute;
  right: 0;
  opacity: 0;
  pointer-events: none;
}
.category-more :deep(.ed-button) {
  width: 28px;
  height: 28px;
  padding: 4px;
}
.category-node:hover .category-more,
.category-node:focus-within .category-more,
.category-node.menu-open .category-more {
  opacity: 1;
  pointer-events: auto;
}
.category-node.editable:hover .category-count,
.category-node.editable:focus-within .category-count,
.category-node.menu-open .category-count {
  visibility: hidden;
}
:global(.material-category-dropdown .category-delete),
:global(.material-category-dropdown .category-delete:not(.is-disabled):hover),
:global(.material-category-dropdown .category-delete:not(.is-disabled):focus) {
  color: var(--ed-color-danger);
}
.materials {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  padding: 0 24px 24px;
  border-left: 1px solid #d9dcdf;
}
.source-bar :deep(.ed-tabs) {
  flex: 1;
}
.source-bar :deep(.ed-tabs__header) {
  position: relative;
  margin-bottom: 12px;
}
.source-bar :deep(.ed-tabs__header::before),
.source-bar :deep(.ed-tabs__header::after) {
  content: '';
  position: absolute;
  bottom: -1px;
  width: 24px;
  height: 1px;
  background-color: rgba(31, 35, 41, 0.15);
}
.source-bar :deep(.ed-tabs__header::before) {
  left: -24px;
}
.source-bar :deep(.ed-tabs__header::after) {
  right: -24px;
}
.filters,
.filter-controls,
.filter-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}
.filters {
  flex-wrap: wrap;
  justify-content: space-between;
  margin: 4px 0 16px;
}
.filter-controls,
.filter-actions {
  min-width: 0;
}
.filter-actions {
  margin-left: auto;
}
.filters :deep(.ed-input) {
  width: 260px;
  max-width: 260px;
}
.filters :deep(.ed-select) {
  width: 160px;
  flex-shrink: 0;
}
.batch-actions {
  display: flex;
  flex-shrink: 0;
  align-items: center;
}

.batch-delete-button:not(:disabled) {
  color: var(--ed-button-text-color);
  border-color: var(--ed-button-border-color);

  &:hover {
    color: var(--ed-button-hover-text-color);
    border-color: var(--ed-button-hover-border-color);
  }
}

.batch-clear-button {
  &:not(:disabled) {
    color: var(--ed-color-primary);
  }
}

.batch-count {
  margin: 0 16px 0 24px;
  font-size: 14px;
  color: var(--ed-text-color-regular);
  white-space: nowrap;
}
:global(.material-batch-failures) {
  max-height: 40vh;
  overflow-y: auto;
  overflow-wrap: anywhere;
}
.cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
  grid-auto-rows: max-content;
  gap: 12px;
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  align-content: start;
}
.material-empty {
  grid-column: 1 / -1;
  min-height: inherit;
}
.cards.is-empty {
  grid-auto-rows: 1fr;
  align-content: stretch;
}
.material-card {
  position: relative;
  border: 1px solid var(--material-border);
  border-radius: 6px;
  overflow: hidden;
  cursor: pointer;
}
.material-card:hover,
.material-card.selected {
  border-color: var(--ed-color-primary);
}
.batch-checkbox {
  position: absolute;
  top: 8px;
  left: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border-radius: 4px;
  background: var(--material-bg);
}
.batch-checkbox :deep(.ed-checkbox) {
  height: 24px;
}
.batch-checkbox :deep(.ed-checkbox__label) {
  padding: 0;
}
.batch-checkbox-label {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}
.thumbnail {
  height: 120px;
  padding: 8px;
  background: var(--ed-fill-color-light, #f5f6f7);
}
.thumbnail img {
  width: 100%;
  height: 100%;
  object-fit: contain;
}
.card-info {
  position: relative;
  padding: 10px 38px 10px 10px;
}
.card-name {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  font-size: 13px;
}
.card-detail {
  color: var(--material-muted);
  margin-top: 6px;
  font-size: 12px;
}
.item-more {
  position: absolute;
  right: 6px;
  top: 50%;
  transform: translateY(-50%);
}
.item-more :deep(.ed-button) {
  width: 28px;
  height: 28px;
  padding: 4px;
  color: var(--material-text);
}
footer {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  align-items: center;
  flex-shrink: 0;
  min-height: 32px;
  margin-top: 20px;
  color: var(--material-muted);
  font-size: 12px;
}

footer.has-batch-actions {
  min-height: 64px;
  padding: 0 24px;
  margin-inline: -24px;
  margin-bottom: -24px;
  background: var(--material-bg);
  box-shadow: 0 -2px 4px rgba(31, 35, 41, 0.08);
}

.material-hint {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.batch-actions + .material-hint {
  text-align: right;
}

:global(.ed-dialog.material-management-preview-dialog) {
  display: flex;
  flex-direction: column;
  height: min(600px, calc(100dvh - 48px));
  max-width: calc(100vw - 48px);
  overflow: hidden;
}

:global(.material-management-preview-overlay),
:global(.material-management-preview-overlay .ed-overlay-dialog) {
  overflow: hidden;
}

:global(.material-management-preview-dialog .ed-dialog__header) {
  flex-shrink: 0;
  padding-right: 28px;
}

:global(.material-management-preview-dialog .ed-dialog__body) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

:global(.material-management-preview-dialog .ed-dialog__title) {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.full-preview {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: scale-down;
}
@media (max-width: 1000px) {
  .cards {
    grid-template-columns: repeat(auto-fill, minmax(150px, 1fr));
  }
}
</style>
