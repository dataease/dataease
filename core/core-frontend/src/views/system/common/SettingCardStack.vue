<template>
  <div class="setting-card-stack-layout">
    <slot />
  </div>
</template>

<style lang="less">
@import '@/views/system/common/setting-layout.less';

.setting-card-stack-layout {
  .setting-card-stack();
}
</style>
