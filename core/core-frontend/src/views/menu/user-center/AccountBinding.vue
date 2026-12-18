<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus-secondary'
import { Icon } from '@/components/icon-custom'
import { bindingProviderName, consumeBindingFailure } from '@/utils/bindingFailure'
import { useI18n } from '@/hooks/web/useI18n'
import request from '@/config/axios'
import router from '@/router'
import { oauth2AuthorizationUrl } from '@/utils/oauth2Login'
import { ensureDekey, rsaEncryp } from '@/utils/encryption'
import {
  BIND_NONCE_HEADER,
  bindingGatewayPath,
  clearBinding,
  pendingBinding,
  type PendingBinding
} from '@/utils/platformBinding'
import {
  bindingVerificationMethodApi,
  bindStatusApi,
  prepareBindApi,
  queryCategoryStatus,
  unBindApi
} from '@/views/component/login/bind'
import WecomQr from '@/views/component/login/WecomQr.vue'
import DingtalkQr from '@/views/component/login/DingtalkQr.vue'
import LarkQr from '@/views/component/login/LarkQr.vue'
import LarksuiteQr from '@/views/component/login/LarksuiteQr.vue'
import casIcon from '@/assets/svg/logo_cas.svg'
import oidcIcon from '@/assets/svg/btn_oidc.svg'
import samlIcon from '@/assets/svg/logo_saml.svg'
import ldapIcon from '@/assets/svg/logo_ldap.svg'
import oauthIcon from '@/assets/svg/logo_oauth.svg'
import wecomIcon from '@/assets/svg/logo_wechat-work.svg'
import dingIcon from '@/assets/svg/logo_dingtalk.svg'
import larkIcon from '@/assets/svg/logo_lark.svg'

const props = defineProps<{
  account: string | null
  name: string | null
  origin: number | null
}>()
const isLocalUser = computed(() => props.origin === 0 || props.origin === null)
const { t } = useI18n()
const providers = ref([
  {
    origin: 3,
    key: 'cas',
    name: bindingProviderName(3),
    icon: casIcon,
    enterprise: true,
    enable: false,
    account: ''
  },
  {
    origin: 9,
    key: 'oauth2',
    name: bindingProviderName(9),
    icon: oauthIcon,
    enterprise: true,
    enable: false,
    account: ''
  },
  {
    origin: 2,
    key: 'oidc',
    name: bindingProviderName(2),
    icon: oidcIcon,
    enterprise: true,
    enable: false,
    account: ''
  },
  {
    origin: 1,
    key: 'ldap',
    name: bindingProviderName(1),
    icon: ldapIcon,
    enterprise: true,
    enable: false,
    account: ''
  },
  {
    origin: 10,
    key: 'saml2',
    name: bindingProviderName(10),
    icon: samlIcon,
    enterprise: true,
    enable: false,
    account: ''
  },
  {
    origin: 6,
    key: 'wecom',
    name: bindingProviderName(6),
    icon: wecomIcon,
    enterprise: false,
    enable: false,
    account: ''
  },
  {
    origin: 5,
    key: 'dingtalk',
    name: bindingProviderName(5),
    icon: dingIcon,
    enterprise: false,
    enable: false,
    account: ''
  },
  {
    origin: 4,
    key: 'lark',
    name: bindingProviderName(4),
    icon: larkIcon,
    enterprise: false,
    enable: false,
    account: ''
  },
  {
    origin: 7,
    key: 'larksuite',
    name: bindingProviderName(7),
    icon: larkIcon,
    enterprise: false,
    enable: false,
    account: ''
  }
])
const group = ref('enterprise')
const availableProviders = computed(() =>
  providers.value.filter(
    item => item.origin !== props.origin && (item.account || (isLocalUser.value && item.enable))
  )
)
const visibleProviders = computed(() =>
  availableProviders.value.filter(item => item.enterprise === (group.value === 'enterprise'))
)
const selected = ref(providers.value[0])
const visible = ref(false)
const unbindVisible = ref(false)
const unbindError = ref('')
const busy = ref(false)
const step = ref(0)
const useMfa = ref(false)
const proof = ref('')
const directoryAccount = ref('')
const directoryPassword = ref('')
const pending = ref<PendingBinding | null>(null)
const identity = ref<{ origin: number; account: string; conflict: boolean } | null>(null)
const qrComponents = { 4: LarkQr, 5: DingtalkQr, 6: WecomQr, 7: LarksuiteQr }
const qr = computed(() => qrComponents[selected.value.origin])
const actionLabel = computed(() => {
  if (step.value === 0) return t('userCenter.binding_next')
  if (step.value === 2) return t('userCenter.binding_confirm')
  return t('userCenter.binding_verify_directory')
})

const reload = async () => {
  const [status, bindings] = await Promise.all([queryCategoryStatus(), bindStatusApi(true)])
  for (const item of providers.value) {
    item.enable = !!status.data?.find(value => value.name === item.key)?.enable
    item.account = bindings.data?.find(value => value.origin === item.origin)?.account || ''
  }
  if (!isLocalUser.value && !visibleProviders.value.length && availableProviders.value.length) {
    group.value = availableProviders.value[0].enterprise ? 'enterprise' : 'office'
  }
}
const start = async (origin: number) => {
  if (busy.value) return
  const item = availableProviders.value.find(value => value.origin === origin)
  if (!item?.enable || item.account) return
  busy.value = true
  try {
    let method = 'PASSWORD'
    if (!item.enterprise) method = (await bindingVerificationMethodApi()).data
    if (!['PASSWORD', 'MFA'].includes(method)) {
      ElMessage.warning(t('userCenter.bind_reauth_unavailable'))
      return
    }
    selected.value = item
    useMfa.value = method === 'MFA'
    step.value = 0
    proof.value = ''
    identity.value = null
    pending.value = null
    visible.value = true
  } finally {
    busy.value = false
  }
}
const stateRequest = (url: string) =>
  request.post({
    url: `/platform/bind/${url}`,
    data: { state: pending.value?.state },
    headers: pending.value ? { [BIND_NONCE_HEADER]: pending.value.nonce } : {}
  })
const redirect = () => {
  if (!pending.value) return
  const { origin, state, redirectUri, oauth2 } = pending.value
  const path = bindingGatewayPath(origin)
  if (origin === 9) {
    if (!oauth2) throw new Error('Missing OAuth2 authorization')
    window.location.assign(oauth2AuthorizationUrl({ ...oauth2, state, redirectUri }))
  } else if (origin === 10) {
    const url = new URL(redirectUri)
    if (!['http:', 'https:'].includes(url.protocol)) throw new Error('Invalid SAML2 URL')
    window.location.assign(url.href)
  } else if (path) {
    window.location.assign(
      `${path}?state=${encodeURIComponent(state)}#/user-center/index?bindState=${state}`
    )
  }
}
const advance = async () => {
  if (busy.value) return
  busy.value = true
  try {
    if (step.value === 0) {
      if (!proof.value.trim() || (useMfa.value && !/^[0-9]{6}$/.test(proof.value))) return
      if (!useMfa.value) await ensureDekey()
      const prepared = await prepareBindApi(
        selected.value.origin,
        useMfa.value ? { mfaCode: proof.value } : { pwd: rsaEncryp(proof.value) }
      )
      proof.value = ''
      pending.value = pendingBinding(prepared.state)
      if (!pending.value) {
        ElMessage.warning(t('userCenter.binding_expired'))
        return
      }
      directoryAccount.value = ''
      directoryPassword.value = ''
      step.value = 1
      if (selected.value.enterprise && selected.value.origin !== 1) redirect()
    } else if (step.value === 1 && selected.value.origin === 1) {
      if (!directoryAccount.value.trim() || !directoryPassword.value) return
      await ensureDekey()
      const result = await request.post({
        url: '/platform/bind/exchange',
        data: {
          state: pending.value.state,
          origin: 1,
          name: directoryAccount.value,
          pwd: rsaEncryp(directoryPassword.value)
        },
        handleErrorLocally: (error: { code?: number }) => error.code === 20002,
        headers: { [BIND_NONCE_HEADER]: pending.value.nonce }
      })
      directoryPassword.value = ''
      identity.value = result.data
      step.value = 2
    } else if (step.value === 2) {
      await stateRequest('confirm')
      clearBinding(pending.value.state)
      pending.value = null
      visible.value = false
      ElMessage.success(t('role.bind_success'))
      await reload()
    }
  } catch (failure) {
    // The original DE proof is still valid after an LDAP credential error.
    if (step.value === 1 && selected.value.origin === 1 && failure?.code === 20002) {
      ElMessage.error(t('userCenter.binding_ldap_credentials'))
      directoryPassword.value = ''
      return
    }
    if (step.value === 1 && selected.value.enterprise && selected.value.origin !== 1) {
      ElMessage.warning(t('userCenter.binding_expired'))
    }
    if (pending.value) await cancelBinding()
  } finally {
    busy.value = false
  }
}
const cancelBinding = async () => {
  if (pending.value) {
    try {
      await stateRequest('cancel')
    } catch {
      // Local cancellation always closes the flow, including an expired server transaction.
    } finally {
      clearBinding(pending.value.state)
    }
  }
  pending.value = null
  proof.value = ''
  directoryPassword.value = ''
  visible.value = false
}
const cancel = async () => {
  if (busy.value || !visible.value) return false
  busy.value = true
  try {
    await cancelBinding()
    return true
  } finally {
    busy.value = false
  }
}
const refreshQr = async () => {
  const origin = selected.value.origin
  if (await cancel()) await start(origin)
}
const unbind = (origin: number) => {
  if (busy.value || props.origin === origin) return
  const item = providers.value.find(value => value.origin === origin)
  if (!item?.account) return
  selected.value = { ...item }
  unbindError.value = ''
  unbindVisible.value = true
}
const confirmUnbind = async () => {
  if (busy.value || !unbindVisible.value) return
  busy.value = true
  unbindError.value = ''
  try {
    await unBindApi(selected.value.origin, selected.value.account)
  } catch (failure) {
    unbindError.value =
      failure instanceof Error ? failure.message : t('userCenter.binding_unbind_failed')
    try {
      await reload()
    } catch {
      // Keep the original refusal and dialog snapshot if the list cannot be refreshed.
    }
    return
  } finally {
    busy.value = false
  }
  unbindVisible.value = false
  ElMessage.success(t('userCenter.unbind_success'))
  await reload()
}
onMounted(async () => {
  if (consumeBindingFailure()?.office) group.value = 'office'
  await reload()
  if (!isLocalUser.value) return
  const { path, query, hash } = router.currentRoute.value
  const { binding, ...remaining } = query
  if (binding === undefined) return
  // Logout builds its redirect from the router's fullPath.
  await router.replace({ path, query: remaining, hash })
  const state = typeof binding === 'string' ? binding : null
  pending.value = pendingBinding(state)
  if (!pending.value) {
    ElMessage.warning(t('userCenter.binding_expired'))
    return
  }
  selected.value = providers.value.find(item => item.origin === pending.value.origin)
  group.value = selected.value.enterprise ? 'enterprise' : 'office'
  visible.value = true
  busy.value = true
  try {
    identity.value = (await stateRequest('preview')).data
    step.value = 2
  } catch {
    await cancelBinding()
  } finally {
    busy.value = false
  }
})
</script>

<template>
  <section v-if="isLocalUser || availableProviders.length" class="account-binding">
    <h2>{{ t('userCenter.binding_settings') }}</h2>
    <el-tabs v-model="group">
      <el-tab-pane
        v-if="isLocalUser || availableProviders.some(item => item.enterprise)"
        :label="t('userCenter.binding_enterprise')"
        name="enterprise"
      />
      <el-tab-pane
        v-if="isLocalUser || availableProviders.some(item => !item.enterprise)"
        :label="t('userCenter.binding_office')"
        name="office"
      />
    </el-tabs>
    <div v-for="item in visibleProviders" :key="item.origin" class="binding-row">
      <el-icon :size="36"
        ><Icon><component :is="item.icon" /></Icon
      ></el-icon>
      <div class="binding-description">
        <div class="binding-name">
          {{ item.name }}
          <el-tag v-if="item.account" type="success" size="small">{{
            t('setting_mfa.bind_ready')
          }}</el-tag>
          <el-tag v-if="!item.enable" type="warning" size="small">{{
            t('userCenter.binding_disabled')
          }}</el-tag>
        </div>
        <p>{{ item.account || t('userCenter.binding_provider_hint', [item.name]) }}</p>
      </div>
      <el-button v-if="item.account" :disabled="busy" @click="unbind(item.origin)">{{
        t('commons.unbind')
      }}</el-button>
      <el-button v-else type="primary" :disabled="busy" @click="start(item.origin)">{{
        t('commons.bind')
      }}</el-button>
    </div>
    <el-empty
      v-if="!visibleProviders.length"
      :description="t('userCenter.binding_none')"
      :image-size="64"
    />
    <el-dialog
      v-model="visible"
      :title="t('commons.bind') + ' ' + selected.name"
      width="560px"
      align-center
      append-to-body
      modal-class="account-binding-overlay"
      destroy-on-close
      :close-on-click-modal="false"
      :close-on-press-escape="!busy"
      :show-close="!busy"
      :before-close="cancel"
      class="account-binding-dialog"
    >
      <ol class="binding-steps" :aria-label="t('userCenter.binding_settings')">
        <template
          v-for="(label, index) in [
            t(useMfa ? 'userCenter.binding_de_identity' : 'userCenter.binding_de_password'),
            t(
              selected.origin === 1 ? 'userCenter.binding_directory' : 'userCenter.binding_platform'
            ),
            t('userCenter.binding_confirm')
          ]"
          :key="index"
        >
          <li v-if="index" class="step-divider" aria-hidden="true" />
          <li
            :class="{ 'current-step': step === index, 'completed-step': step > index }"
            :aria-current="step === index ? 'step' : undefined"
          >
            <span class="step-number">{{ step > index ? '✓' : index + 1 }}</span
            ><span>{{ label }}</span>
          </li>
        </template>
      </ol>
      <div class="binding-content" @keydown.enter.prevent="advance">
        <template v-if="step === 0">
          <el-alert
            type="info"
            class="binding-notice"
            show-icon
            :closable="false"
            :title="t('userCenter.binding_current', [props.name || '', props.account || ''])"
          />
          <el-form label-position="top">
            <el-form-item :label="t(useMfa ? 'userCenter.bind_mfa' : 'userCenter.bind_password')">
              <el-input
                v-model="proof"
                :type="useMfa ? 'text' : 'password'"
                :aria-label="t(useMfa ? 'userCenter.bind_mfa' : 'userCenter.bind_password')"
                autocomplete="off"
                :placeholder="
                  t(useMfa ? 'userCenter.bind_mfa' : 'userCenter.binding_password_placeholder')
                "
                :show-password="!useMfa"
                :disabled="busy"
              />
            </el-form-item>
          </el-form>
        </template>
        <el-form v-else-if="step === 1 && selected.origin === 1" label-position="top">
          <el-form-item :label="t('userCenter.binding_directory_account')"
            ><el-input
              v-model="directoryAccount"
              :aria-label="t('userCenter.binding_directory_account')"
              :disabled="busy"
          /></el-form-item>
          <el-form-item :label="t('userCenter.binding_directory_password')"
            ><el-input
              v-model="directoryPassword"
              type="password"
              :aria-label="t('userCenter.binding_directory_password')"
              autocomplete="off"
              :disabled="busy"
          /></el-form-item>
        </el-form>
        <div v-else-if="step === 1 && selected.enterprise" v-loading="true" role="status" />
        <div v-else-if="step === 1" class="binding-qr">
          <div class="binding-qr-frame">
            <div class="binding-qr-provider">
              <component
                :is="qr"
                v-if="pending"
                :is-bind="true"
                :bind-state="pending.state"
                :bind-redirect-uri="pending.redirectUri"
              />
            </div>
          </div>
          <p>{{ t('userCenter.binding_scan', [selected.name]) }}</p>
        </div>
        <template v-else-if="identity">
          <el-alert
            show-icon
            :class="identity.conflict ? 'binding-warning' : 'binding-notice'"
            :closable="false"
            :type="identity.conflict ? 'warning' : 'info'"
            :title="
              t(identity.conflict ? 'userCenter.binding_conflict' : 'userCenter.binding_verified')
            "
          />
          <dl class="binding-identities">
            <div>
              <dt>{{ t('userCenter.binding_de_user') }}</dt>
              <dd>{{ props.name }} · {{ props.account }}</dd>
            </div>
            <div>
              <dt>{{ t('userCenter.binding_source') }}</dt>
              <dd>{{ selected.name }}</dd>
            </div>
            <div>
              <dt>{{ t('userCenter.binding_external_account') }}</dt>
              <dd>{{ identity.account }}</dd>
            </div>
          </dl>
          <p v-if="!identity.conflict" class="binding-hint">
            {{ t('userCenter.binding_keep_permissions', [selected.name]) }}
          </p>
        </template>
      </div>
      <template #footer>
        <el-button :disabled="busy" @click="cancel">{{ t('dataset.cancel') }}</el-button>
        <el-button v-if="step === 1 && !selected.enterprise" :disabled="busy" @click="refreshQr">{{
          t('commons.refresh')
        }}</el-button>
        <el-button
          v-if="step !== 1 || selected.origin === 1"
          type="primary"
          :loading="busy"
          :disabled="step === 2 && (!identity || identity.conflict)"
          @click="advance"
          >{{ actionLabel }}</el-button
        >
      </template>
    </el-dialog>
    <el-dialog
      v-model="unbindVisible"
      :title="t('commons.unbind') + ' ' + selected.name"
      width="500px"
      align-center
      append-to-body
      modal-class="account-binding-overlay"
      destroy-on-close
      :close-on-click-modal="false"
      :close-on-press-escape="!busy"
      :show-close="!busy"
      class="account-binding-dialog account-unbind-dialog"
    >
      <el-alert
        show-icon
        :class="unbindError ? 'binding-warning' : 'binding-notice'"
        :type="unbindError ? 'warning' : 'info'"
        :closable="false"
        :title="unbindError || t('userCenter.binding_unbind_hint', [selected.name])"
      />
      <dl class="binding-identities">
        <div>
          <dt>{{ t('userCenter.binding_external_account') }}</dt>
          <dd>{{ selected.account }}</dd>
        </div>
        <div>
          <dt>{{ t('userCenter.binding_user') }}</dt>
          <dd>{{ props.name }} · {{ props.account }}</dd>
        </div>
      </dl>
      <template #footer>
        <el-button :disabled="busy" @click="unbindVisible = false">{{
          t('dataset.cancel')
        }}</el-button>
        <el-button type="danger" :loading="busy" @click="confirmUnbind">{{
          t('userCenter.binding_unbind_confirm')
        }}</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped lang="less">
.account-binding {
  h2 {
    font-size: 16px;
    font-weight: 500;
    margin: 0 0 8px;
  }
  .binding-row {
    display: flex;
    align-items: center;
    gap: 16px;
    padding: 12px 18px;
    border: 1px solid #dee0e3;
    border-radius: 4px;
    margin-top: 10px;
  }
  .binding-description {
    flex: 1;
    min-width: 0;
  }
  .binding-name {
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: 15px;
    font-weight: 500;
  }
  p {
    color: #646a73;
    margin: 4px 0 0;
    font-size: 13px;
    overflow-wrap: anywhere;
  }
}
.binding-steps {
  display: flex;
  gap: 6px;
  align-items: center;
  padding: 0;
  margin: 0;
  color: #8f959e;
  font-size: 12px;
  line-height: 20px;
  list-style: none;

  li {
    display: flex;
    gap: 5px;
    align-items: center;
  }
  .step-divider {
    flex: 1;
    height: 1px;
    background: #dee0e3;
  }
  .step-number {
    display: inline-flex;
    flex-shrink: 0;
    align-items: center;
    justify-content: center;
    width: 21px;
    height: 21px;
    border-radius: 50%;
    background: #eff0f1;
    color: #646a73;
  }
  .current-step {
    color: var(--ed-color-primary, #3370ff);
    font-weight: 500;
    .step-number {
      color: #fff;
      background: var(--ed-color-primary, #3370ff);
    }
  }
  .completed-step .step-number {
    color: var(--ed-color-primary, #3370ff);
    background: #edf3ff;
  }
}
.binding-content {
  margin-top: 18px;
  min-height: 206px;
  .ed-form {
    margin-top: 16px;
  }
  :deep(.ed-input__wrapper) {
    min-height: 36px;
  }
  :deep(.ed-form-item__label) {
    font-weight: 500;
    margin-bottom: 6px;
  }
  :deep(.ed-form-item:last-child) {
    margin-bottom: 0;
  }
}
.binding-qr {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
  padding: 8px 0 12px;
  .binding-qr-frame {
    max-width: 100%;
    padding: 12px;
    overflow: auto;
    border: 1px solid #dee0e3;
    border-radius: 8px;
    background: #fff;
  }
  .binding-qr-provider {
    width: max-content;
    :deep(iframe) {
      display: block;
      border: 0;
    }
    :deep(.de2-wecom-bind-qr) {
      margin-top: 0;
    }
  }
  p {
    margin: 0;
    color: #646a73;
    font-size: 14px;
    line-height: 22px;
    text-align: center;
  }
}
.binding-notice,
.binding-warning {
  align-items: flex-start;
  padding: 10px 12px;
  border-radius: 5px;
  :deep(.ed-alert__icon) {
    width: 15px;
    margin-top: 2px;
    font-size: 15px;
  }
  :deep(.ed-alert__content) {
    padding: 0 0 0 8px;
  }
  :deep(.ed-alert__title) {
    color: inherit;
    font-size: 13px;
    font-weight: 400;
    line-height: 20px;
  }
}
.binding-notice {
  color: #325789;
  border: 1px solid #d8e7ff;
  background: #edf4ff;
}
.binding-warning {
  color: #865b10;
  border: 1px solid #f4e4bf;
  background: #fff7e8;
}
.binding-identities {
  margin: 12px 0;
  border: 1px solid #dee0e3;
  border-radius: 4px;
  > div {
    display: grid;
    grid-template-columns: 104px minmax(0, 1fr);
    gap: 10px;
    padding: 8px 12px;
    font-size: 13px;
    line-height: 21px;
  }
  > div + div {
    border-top: 1px solid #eff0f1;
  }
  dt {
    color: #646a73;
  }
  dd {
    margin: 0;
    overflow-wrap: anywhere;
  }
}
.binding-hint {
  margin: 0;
  color: #646a73;
  font-size: 13px;
  line-height: 20px;
}
</style>

<style lang="less">
.account-binding-overlay {
  background-color: #17213666;
}
.account-binding-dialog {
  padding: 0;
  max-width: calc(100vw - 32px);
  border-radius: 10px;
  max-height: min(720px, calc(100dvh - 38px));
  display: flex;
  flex-direction: column;
  .ed-button {
    min-width: 0;
    padding: 0 14px;
  }
  .ed-button + .ed-button {
    margin-left: 8px;
  }
  .ed-button--danger {
    --ed-button-bg-color: #d54941;
    --ed-button-border-color: #d54941;
    --ed-button-hover-bg-color: #b93832;
    --ed-button-hover-border-color: #b93832;
  }
  .ed-dialog__header {
    margin-right: 0;
    padding: 19px 24px 15px;
  }
  .ed-dialog__title {
    font-size: 18px;
    font-weight: 600;
    line-height: 28px;
  }
  .ed-dialog__body {
    padding: 0 24px 19px;
    overflow: auto;
    min-height: 0;
  }
  .ed-dialog__footer {
    flex-shrink: 0;
    padding: 13px 24px 17px;
    border-top: 1px solid #eff0f1;
  }
}
</style>
