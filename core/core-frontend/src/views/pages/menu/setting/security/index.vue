<template>
  <SettingCardStack>
    <div class="mfa-div setting-stack-item">
      <mfa-info />
    </div>

    <div class="mfa-div setting-stack-item">
      <hmac-info />
    </div>
  </SettingCardStack>
</template>

<script lang="ts" setup>
import MfaInfo from '@/views/menu/setting/security/mfa/MfaInfo.vue'
import HmacInfo from '@/views/menu/setting/security/hmac/HmacInfo.vue'
import SettingCardStack from '@/views/system/common/SettingCardStack.vue'
</script>
<style lang="less" scoped>
.mfa-div {
  max-height: 100%;
  height: auto;
  overflow-y: auto;
  background: var(--ContentBG, #ffffff);
  border-radius: 12px;
}
</style>
