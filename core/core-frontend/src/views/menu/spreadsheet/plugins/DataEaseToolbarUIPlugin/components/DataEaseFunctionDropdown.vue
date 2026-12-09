<script setup lang="ts">
import { computed, nextTick, ref, useId } from 'vue'
import type { DataEaseFunctionDropdownProps } from '../controllers/function-menu'

const props = defineProps<DataEaseFunctionDropdownProps>()

const submenuId = useId()
const submenu = ref<HTMLElement>()
const activeCategoryKey = ref('')
const activeTrigger = ref<HTMLButtonElement>()
const activeCategory = computed(() =>
  props.categories.find(category => category.key === activeCategoryKey.value)
)

const closeSubmenu = () => {
  activeCategoryKey.value = ''
}

const handleMouseLeave = () => {
  if (!submenu.value?.contains(submenu.value.ownerDocument.activeElement)) closeSubmenu()
}

const openCategory = (key: string, event: MouseEvent | KeyboardEvent) => {
  activeTrigger.value = event.currentTarget as HTMLButtonElement
  activeCategoryKey.value = key

  // 键盘展开后直接进入函数列表，鼠标悬停时保留当前焦点。
  if (event.type === 'keydown' || (event.type === 'click' && event.detail === 0)) {
    void nextTick(() => submenu.value?.querySelector('button')?.focus({ preventScroll: true }))
  }
}

const focusCategory = () => {
  activeTrigger.value?.focus()
  closeSubmenu()
}
</script>

<template>
  <div class="dataease-function-dropdown" @click.stop @wheel.stop @mouseleave="handleMouseLeave">
    <div class="dataease-function-dropdown__primary">
      <div @mouseenter="closeSubmenu" @focusin="closeSubmenu">
        <button
          v-for="name in commonFunctions"
          :key="name"
          type="button"
          class="dataease-function-dropdown__item"
          @click="onChange?.(name)"
        >
          {{ name }}
        </button>
        <button
          type="button"
          class="dataease-function-dropdown__item"
          @click="onToggleAllFunctions"
        >
          {{ allFunctionsLabel }}
        </button>
      </div>

      <template v-if="categories.length">
        <div class="dataease-function-dropdown__divider" role="separator"></div>
        <button
          v-for="category in categories"
          :key="category.key"
          :id="`${submenuId}-${category.key}`"
          type="button"
          class="dataease-function-dropdown__item dataease-function-dropdown__category"
          aria-haspopup="dialog"
          :aria-expanded="category.key === activeCategoryKey"
          :aria-controls="category.key === activeCategoryKey ? submenuId : undefined"
          @mouseenter="openCategory(category.key, $event)"
          @click="openCategory(category.key, $event)"
          @keydown.right.prevent="openCategory(category.key, $event)"
        >
          <span class="dataease-function-dropdown__text" :title="category.label">
            {{ category.label }}
          </span>
          <span class="dataease-function-dropdown__arrow" aria-hidden="true"></span>
        </button>
      </template>
    </div>

    <!-- 二级菜单留在 Univer 浮层内，跨菜单移动和点击时沿用同一套关闭逻辑。 -->
    <el-popover
      :visible="!!activeCategory"
      :reference-el="activeTrigger"
      virtual-triggering
      :teleported="false"
      :persistent="false"
      placement="right-start"
      :fallback-placements="['left-start']"
      :offset="3"
      :width="280"
      role="dialog"
      :aria-labelledby="`${submenuId}-${activeCategoryKey}`"
      popper-class="dataease-function-submenu"
    >
      <div
        v-if="activeCategory"
        :id="submenuId"
        ref="submenu"
        class="dataease-function-dropdown__submenu"
        @keydown.left.prevent.stop="focusCategory"
      >
        <div :key="activeCategory.key" class="dataease-function-dropdown__functions">
          <button
            v-for="item in activeCategory.functions"
            :key="item.name"
            type="button"
            class="dataease-function-dropdown__item dataease-function-dropdown__function"
            :title="item.desc || undefined"
            @click="onChange?.(item.name)"
          >
            <span class="dataease-function-dropdown__text">{{ item.name }}</span>
            <span
              v-if="item.desc"
              class="dataease-function-dropdown__text dataease-function-dropdown__description"
            >
              {{ item.desc }}
            </span>
          </button>
        </div>
        <button
          type="button"
          class="dataease-function-dropdown__item"
          @click="onToggleAllFunctions"
        >
          {{ allFunctionsLabel }}
        </button>
      </div>
    </el-popover>
  </div>
</template>

<style scoped lang="less">
/* 一级内部滚动，Univer 外层允许二级菜单伸到右侧或左侧。 */
:global([data-slot='popover-content']:has(.dataease-function-dropdown)) {
  box-sizing: border-box;
  width: 160px;
  max-width: calc(100vw - 24px);
  overflow: visible;
  border: 1px solid #dee0e3;
}

:global(.dataease-function-submenu.ed-popper.ed-popover) {
  box-sizing: border-box;
  min-width: 0;
  max-width: calc(100vw - 24px);
  padding: 4px;
  border: 1px solid #dee0e3;
  border-radius: 6px;
}

.dataease-function-dropdown,
.dataease-function-dropdown__submenu {
  color: #1f2329;
  font-family: var(--de-custom_font, 'PingFang SC', 'Microsoft YaHei', Arial, sans-serif);
  font-size: 14px;
}

.dataease-function-dropdown__primary {
  box-sizing: border-box;
  max-height: min(calc(100dvh - 24px), calc(var(--radix-popper-available-height, 100dvh) - 2px));
  padding: 4px;
  overflow: auto;
  overscroll-behavior: contain;
}

.dataease-function-dropdown__item {
  box-sizing: border-box;
  display: block;
  width: 100%;
  min-height: 32px;
  padding: 0 8px;
  border: 0;
  border-radius: 4px;
  background: transparent;
  color: inherit;
  cursor: pointer;
  font: inherit;
  line-height: 20px;
  text-align: left;

  &:hover,
  &[aria-expanded='true'] {
    background: #eff0f1;
  }

  &:focus-visible {
    outline: 2px solid #1456f0;
    outline-offset: -2px;
  }
}

.dataease-function-dropdown__divider {
  height: 1px;
  margin: 4px 0;
  background: #dee0e3;
}

.dataease-function-dropdown__category {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.dataease-function-dropdown__arrow {
  flex: none;
  width: 8px;
  height: 8px;
  margin-right: 3px;
  border-top: 1px solid #646a73;
  border-right: 1px solid #646a73;
  transform: rotate(45deg);
}

.dataease-function-dropdown__submenu {
  display: flex;
  max-height: min(480px, calc(100dvh - 32px));
  flex-direction: column;

  > .dataease-function-dropdown__item {
    flex-shrink: 0;
  }
}

.dataease-function-dropdown__functions {
  min-height: 0;
  overflow: auto;
  overscroll-behavior: contain;
}

.dataease-function-dropdown__function {
  padding: 4px 8px;
}

.dataease-function-dropdown__text {
  display: block;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dataease-function-dropdown__description {
  color: #646a73;
  font-size: 12px;
  line-height: 18px;
}
</style>
