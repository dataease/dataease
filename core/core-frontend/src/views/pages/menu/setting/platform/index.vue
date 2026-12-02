<template>
  <SettingCardStack v-loading="loading">
    <div class="container-sys-platform setting-stack-item">
      <lark-info />
    </div>
    <div class="container-sys-platform setting-stack-item">
      <dingtalk-info ref="dingtalkEditor" />
    </div>
    <div class="container-sys-platform setting-stack-item">
      <wecom-info />
    </div>
    <div class="container-sys-platform setting-stack-item">
      <larksuite-info />
    </div>
  </SettingCardStack>
</template>

<script lang="ts" setup>
import LarkInfo from '@/views/menu/setting/platform/lark/LarkInfo.vue'
import DingtalkInfo from '@/views/menu/setting/platform/dingtalk/DingtalkInfo.vue'
import WecomInfo from '@/views/menu/setting/platform/wecom/WecomInfo.vue'
import LarksuiteInfo from '@/views/menu/setting/platform/larksuite/LarksuiteInfo.vue'
import SettingCardStack from '@/views/system/common/SettingCardStack.vue'
import router from '@/router'
import { onMounted, ref } from 'vue'

const editor = router.currentRoute.value.query.edit as string | null

const dingtalkEditor = ref(null)

const loading = ref(true)
onMounted(() => {
  if (editor === 'dingtalk') {
    loading.value = true
    setTimeout(() => {
      dingtalkEditor.value?.edit()
      loading.value = false
    }, 1000)
    return
  }
  loading.value = false
})
</script>
<style lang="less" scoped>
@import '@/views/system/common/setting-layout.less';

.container-sys-platform {
  .setting-card();
  overflow: hidden;
}
</style>
