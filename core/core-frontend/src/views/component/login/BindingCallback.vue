<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { callbackFailure, returnAfterFailure, type BindingFailure } from '@/utils/bindingFailure'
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

defineProps<{ loginPage?: boolean }>()
const emit = defineEmits(['failed'])
const loading = ref(true)
const state = bindingCallbackState()
onMounted(async () => {
  const pending = pendingBinding(state)
  const fail = (failure: BindingFailure) => {
    if (state) clearBinding(state)
    loading.value = false
    emit('failed')
    returnAfterFailure(pending, failure)
  }
  if (!pending) return fail({ key: 'binding_expired' })
  if (!bindingSessionHeaders(pending)['X-DE-TOKEN']) {
    return fail({ key: 'binding_session_missing' })
  }
  const gatewayPath = bindingGatewayPath(pending.origin)
  try {
    if (gatewayPath && !window.location.pathname.startsWith(gatewayPath)) {
      return fail({ key: 'binding_expired' })
    }
    if (!gatewayPath && pending.returnPath !== bindingReturnPath()) {
      window.location.replace(
        bindingCallbackPath(pending) + window.location.search + window.location.hash
      )
      return
    }
    const code =
      new URLSearchParams(window.location.search).get(normalizeOauth2CodeKey(pending.codeKey)) || ''
    if (!gatewayPath && !code) return fail({ key: 'binding_expired' })
    await bindApi(pending, code)
    window.location.replace(
      window.location.origin +
        pending.returnPath +
        '#/user-center/index?tab=1&binding=' +
        encodeURIComponent(pending.state)
    )
  } catch (failure) {
    fail(callbackFailure(pending, failure))
  }
})
</script>

<template>
  <Teleport to="body">
    <div
      v-if="loading && !loginPage"
      v-loading="true"
      class="binding-callback-loading"
      role="status"
    />
  </Teleport>
</template>

<style scoped lang="less">
.binding-callback-loading {
  position: fixed;
  z-index: 3000;
  inset: 0;
  background: #f5f6f7;
}
</style>
