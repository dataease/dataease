<template>
  <div class="page-not-found">
    <img :src="emptyStateIcons['no-permission']" width="125" height="125" alt="" />
    <span class="span-403">{{ t('common.no_menu_tips') }}</span>
  </div>
</template>

<script lang="ts" setup>
import { emptyStateIcons } from '@/utils/emptyStateIcons'
import { useI18n } from '@/hooks/web/useI18n'
const { t } = useI18n()
</script>
<style lang="less">
.page-not-found {
  width: 100%;
  top: calc(50% - 100px);
  position: absolute;
  text-align: center;
}
.span-403 {
  display: block;
  margin: 0;
  font-size: var(--ed-font-size-base);
  color: var(--ed-text-color-secondary);
}
</style>
