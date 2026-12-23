<template>
  <header class="setting-page-header">
    <slot name="title" />
    <slot name="actions" />
  </header>
</template>

<style lang="less" scoped>
.setting-page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
</style>
