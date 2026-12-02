<script setup lang="ts">
import { useI18n } from '@/hooks/web/useI18n'

const { t } = useI18n()
</script>

<template>
  <section class="ai-records-page">
    <h1>{{ t('ai_service.records') }}</h1>
    <div class="ai-records-placeholder">
      <h2>{{ t('ai_service.records_pending') }}</h2>
      <p>{{ t('ai_service.records_description') }}</p>
    </div>
  </section>
</template>

<style scoped lang="less">
@import '@/views/system/common/setting-layout.less';

.ai-records-page {
  display: flex;
  flex-direction: column;
  height: 100%;
  gap: 20px;
  background: var(--ed-fill-color-light);

  h1 {
    .setting-page-title();
    margin: 0;
  }
}
.ai-records-placeholder {
  .setting-card();
  flex: 1;

  h2 {
    .setting-section-title();
    margin: 0 0 8px;
  }
  p {
    margin: 0;
    color: var(--ed-text-color-secondary);
    font-size: 14px;
    line-height: 22px;
  }
}
</style>
