<template><BindingCallback v-if="bindingCallback" /></template>
<script lang="ts" setup>
import { useI18n } from '@/hooks/web/useI18n'
import { onMounted } from 'vue'
import BindingCallback from '@/views/component/login/BindingCallback.vue'
import { bindingCallbackState } from '@/utils/platformBinding'
const { t } = useI18n()
const bindingCallback = bindingCallbackState()

const emits = defineEmits(['loaded'])

onMounted(() => {
  emits('loaded', [{ id: 1, link: '/user-center/index?tab=1', label: t('common.personal_info') }])
  emits('loaded', [{ id: 2, link: '/user-center/index?tab=2', label: t('user.change_password') }])
  emits('loaded', [{ id: 3, link: '/user-center/index?tab=3', label: 'API Key' }])
})
</script>
