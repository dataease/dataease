<script lang="ts" setup>
withDefaults(defineProps<{ sidebarWidth?: string }>(), {
  sidebarWidth: '269px'
})
</script>

<template>
  <div class="setting-split-layout" :style="{ '--setting-sidebar-width': sidebarWidth }">
    <slot name="sidebar" />
    <slot />
  </div>
</template>

<style lang="less" scoped>
.setting-split-layout {
  display: flex;
}

:slotted(.setting-split-sidebar) {
  width: var(--setting-sidebar-width);
  flex-shrink: 0;
}
</style>
