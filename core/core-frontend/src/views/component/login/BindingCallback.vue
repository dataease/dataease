<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { bindApi } from './bind'
import { normalizeOauth2CodeKey } from '@/utils/oauth2Login'
import {
  bindingCallbackState,
  bindingGatewayPath,
  bindingReturnPath,
  bindingCallbackPath,
  bindingSessionHeaders,
  clearBinding,
  pendingBinding
} from '@/utils/platformBinding'

const { t } = useI18n()
defineProps<{ loginPage?: boolean }>()
const emit = defineEmits(['failed'])
const error = ref('')
const returnPath = ref('/')
const state = bindingCallbackState()
const back = () => {
  if (state) clearBinding(state)
  window.location.replace(window.location.origin + returnPath.value + '#/user-center/index?tab=1')
}
onMounted(async () => {
  try {
    const pending = pendingBinding(state)
    if (!pending) throw new Error(t('userCenter.binding_expired'))
    returnPath.value = pending.returnPath
    if (!bindingSessionHeaders(pending)['X-DE-TOKEN']) {
      throw new Error(t('userCenter.binding_session_missing'))
    }
    const gatewayPath = bindingGatewayPath(pending.origin)
    if (gatewayPath && !window.location.pathname.startsWith(gatewayPath)) {
      throw new Error(t('userCenter.binding_expired'))
    }
    if (!gatewayPath && pending.returnPath !== bindingReturnPath()) {
      window.location.replace(
        bindingCallbackPath(pending) + window.location.search + window.location.hash
      )
      return
    }
    const code =
      new URLSearchParams(window.location.search).get(normalizeOauth2CodeKey(pending.codeKey)) || ''
    if (!gatewayPath && !code) throw new Error(t('userCenter.binding_expired'))
    await bindApi(pending, code)
    window.location.replace(
      window.location.origin +
        pending.returnPath +
        '#/user-center/index?tab=1&binding=' +
        encodeURIComponent(pending.state)
    )
  } catch (failure) {
    error.value = failure instanceof Error ? failure.message : t('userCenter.binding_expired')
    if (state) clearBinding(state)
    // On success keep the login mask until navigation replaces this page.
    emit('failed')
  }
})
</script>

<template>
  <Teleport to="body">
    <div
      v-if="!error && !loginPage"
      v-loading="true"
      class="binding-callback-loading"
      role="status"
    />
    <section v-if="error" class="binding-callback-error" role="alert">
      <el-alert :title="error" type="warning" :closable="false" show-icon />
      <el-button type="primary" @click="back">{{ t('userCenter.binding_back') }}</el-button>
    </section>
  </Teleport>
</template>

<style scoped lang="less">
.binding-callback-loading {
  position: fixed;
  z-index: 3000;
  inset: 0;
  background: #f5f6f7;
}
.binding-callback-error {
  position: fixed;
  z-index: 3000;
  top: 50%;
  left: 50%;
  width: min(480px, calc(100vw - 32px));
  padding: 24px;
  border-radius: 4px;
  background: #fff;
  box-shadow: 0 8px 32px #1f23291f;
  transform: translate(-50%, -50%);
  .ed-button {
    margin-top: 20px;
  }
}
</style>
