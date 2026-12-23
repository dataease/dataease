<template>
  <section
    v-show="screen !== 'password'"
    class="self-modify-pwd"
    :class="{ 'authenticator-unavailable': isBlocked }"
    :aria-label="screenTitle"
  >
    <header class="pwd-header">
      <button
        type="button"
        class="back-button"
        :aria-label="t('chart.back')"
        :disabled="submitting && !isExpired"
        @click="back"
      >
        <Icon name="icon_left_outlined"><icon_left_outlined /></Icon>
      </button>
      <h1>{{ screenTitle }}</h1>
    </header>

    <ol v-if="screen === 'verify'" class="pwd-steps">
      <li
        :class="{ 'current-step': screen === 'verify' }"
        :aria-current="screen === 'verify' ? 'step' : undefined"
      >
        <span class="step-number">1</span>
        <span>{{ t('setting_mfa.verify_identity') }}</span>
      </li>
      <li class="step-divider" aria-hidden="true"></li>
      <li
        :class="{ 'current-step': screen === 'password' }"
        :aria-current="screen === 'password' ? 'step' : undefined"
      >
        <span class="step-number">2</span>
        <span>{{ t('setting_mfa.set_new_password') }}</span>
      </li>
    </ol>
    <template v-if="screen === 'verify'">
      <div class="expiry-notice" role="status">
        <Icon name="icon_info_filled"><icon_info_filled /></Icon>
        <span>{{ t('setting_mfa.expired_notice') }}</span>
      </div>
      <p id="self-modify-pwd-code-hint" class="code-hint">
        {{ t('setting_mfa.authenticator_code_hint') }}
      </p>

      <el-form ref="codeForm" :model="form" @submit.prevent="verify">
        <el-form-item
          prop="code"
          :rules="[
            { pattern: /^\d{6}$/, required: true, message: t('setting_mfa.code_input_msg', [6]) }
          ]"
        >
          <el-input
            v-model="form.code"
            :placeholder="t('setting_mfa.code_placeholder')"
            :aria-label="t('setting_mfa.mfa_code')"
            aria-describedby="self-modify-pwd-code-hint"
            inputmode="numeric"
            autocomplete="one-time-code"
            :maxlength="6"
          />
        </el-form-item>
        <el-button class="verify-button" type="primary" native-type="submit" :loading="submitting">
          {{ t('setting_mfa.verify_continue') }}
        </el-button>
      </el-form>
      <el-link
        class="help-link"
        type="primary"
        :underline="false"
        :disabled="submitting"
        @click="showUnavailable"
      >
        {{ t('setting_mfa.authenticator_unavailable') }}
      </el-link>
    </template>
    <template v-else>
      <div class="expiry-notice" role="status">
        <Icon name="icon_info_filled"><icon_info_filled /></Icon>
        <span>{{ blockedNotice }}</span>
      </div>
      <p class="recovery-hint">
        {{
          t(
            isExpired
              ? savedAfterTimeout
                ? 'setting_mfa.login_with_new_password'
                : 'setting_mfa.retry_verification'
              : 'setting_mfa.contact_admin_recovery'
          )
        }}
      </p>
      <el-button class="verify-button" type="primary" @click="emit('close')">
        {{ t('setting_mfa.return_to_login') }}
      </el-button>
    </template>
    <el-dialog
      :model-value="screen === 'password'"
      :title="t('setting_mfa.set_new_password')"
      width="640px"
      align-center
      append-to-body
      destroy-on-close
      :close-on-click-modal="false"
      :close-on-press-escape="!submitting"
      :show-close="!submitting"
      :before-close="closePasswordDialog"
      class="self-modify-pwd-dialog"
    >
      <ol class="pwd-steps dialog-steps">
        <li class="completed-step">
          <span class="step-number">✓</span>
          <span>{{ t('setting_mfa.verify_identity') }}</span>
        </li>
        <li class="step-divider" aria-hidden="true"></li>
        <li class="current-step" aria-current="step">
          <span class="step-number">2</span>
          <span>{{ t('setting_mfa.set_new_password') }}</span>
        </li>
      </ol>
      <el-alert
        :title="t('setting_mfa.identity_verified_notice')"
        type="info"
        show-icon
        :closable="false"
        class="verified-notice"
      />
      <el-form
        id="self-modify-pwd-password-form"
        ref="passwordForm"
        :model="form"
        :rules="passwordRules"
        require-asterisk-position="left"
        label-position="top"
        @submit.prevent="save"
      >
        <el-form-item :label="t('system.new_password')" prop="newPwd">
          <CustomPassword
            v-model="form.newPwd"
            show-password
            type="password"
            autocomplete="new-password"
            :maxlength="20"
            :placeholder="t('system.the_new_password')"
            :disabled="submitting"
          />
          <p class="password-rule">{{ t('setting_mfa.new_password_rule') }}</p>
        </el-form-item>
        <el-form-item :label="t('setting_mfa.confirm_new_password')" prop="confirmPwd">
          <CustomPassword
            v-model="form.confirmPwd"
            show-password
            type="password"
            autocomplete="new-password"
            :maxlength="20"
            :placeholder="t('system.the_confirmation_password')"
            :disabled="submitting"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="submitting" @click="closePasswordDialog()">{{
          t('common.cancel')
        }}</el-button>
        <el-button
          type="primary"
          native-type="submit"
          form="self-modify-pwd-password-form"
          :loading="submitting"
          >{{ t('setting_mfa.save_new_password') }}</el-button
        >
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus-secondary'
import type { FormInstance, FormRules } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import { CustomPassword } from '@/components/custom-password'
import { selfModifyPwdVerifyApi, selfModifyPwdSaveApi, selfModifyPwdCancelApi } from '@/api/login'
import { ensureDekey, rsaEncryp } from '@/utils/encryption'
import icon_left_outlined from '@/assets/svg/icon_left_outlined.svg'
import icon_info_filled from '@/assets/svg/icon_info_filled.svg'

const props = defineProps<{ challenge: string; expiresAt: number }>()
const { t } = useI18n()
const emit = defineEmits<{
  (event: 'close'): void
  (event: 'dialog-change', open: boolean): void
}>()
const screen = ref<'verify' | 'password' | 'unavailable' | 'mfaExpired' | 'changeExpired'>('verify')
watch(
  () => screen.value === 'password',
  open => emit('dialog-change', open)
)
const isExpired = computed(() => screen.value === 'mfaExpired' || screen.value === 'changeExpired')
const isBlocked = computed(() => screen.value === 'unavailable' || isExpired.value)
const savedAfterTimeout = ref(false)
const screenTitle = computed(() => {
  if (savedAfterTimeout.value) return t('setting_mfa.password_saved')
  if (screen.value === 'mfaExpired') return t('setting_mfa.mfa_timeout_title')
  if (screen.value === 'changeExpired') return t('setting_mfa.change_timeout_title')
  return t(
    screen.value === 'unavailable' ? 'setting_mfa.identity_unavailable' : 'setting_mfa.user_enable'
  )
})
const blockedNotice = computed(() => {
  if (savedAfterTimeout.value) return t('setting_mfa.password_saved_notice')
  if (screen.value === 'mfaExpired') return t('setting_mfa.mfa_timeout_notice')
  if (screen.value === 'changeExpired') return t('setting_mfa.change_timeout_notice')
  return t('setting_mfa.identity_unavailable_notice')
})
const form = reactive({ code: '', newPwd: '', confirmPwd: '' })
const codeForm = ref<FormInstance>()
const passwordForm = ref<FormInstance>()
const submitting = ref(false)
let credential = ''
let disposed = false
let timer: ReturnType<typeof setTimeout>
const cancel = (value: string) => {
  if (value) selfModifyPwdCancelApi(value).catch(() => undefined)
}
const startTimer = (expiresAt: number) => {
  clearTimeout(timer)
  timer = setTimeout(() => {
    screen.value = screen.value === 'password' ? 'changeExpired' : 'mfaExpired'
    cancel(credential)
    cancel(props.challenge)
    credential = ''
    form.code = ''
    form.newPwd = ''
    form.confirmPwd = ''
  }, Math.max(0, expiresAt - Date.now()))
}
startTimer(props.expiresAt)
const showUnavailable = () => {
  form.code = ''
  screen.value = 'unavailable'
}
const back = () => {
  if (submitting.value && !isExpired.value) return
  if (screen.value === 'unavailable') {
    screen.value = 'verify'
    return
  }
  emit('close')
}
const closePasswordDialog = (done?: () => void) => {
  if (submitting.value) return
  done?.()
  emit('close')
}
const passwordRules: FormRules = {
  newPwd: [
    { required: true, message: t('system.the_new_password'), trigger: 'blur' },
    {
      pattern:
        /^(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9])(?=.*[~!@#$%^&*()_+\-={}|":<>?`[\];',.\/])[a-zA-Z0-9~!@#$%^&*()_+\-={}|":<>?`[\];',.\/]{8,20}$/,
      message: t('user.pwd_pattern_error'),
      trigger: 'blur'
    }
  ],
  confirmPwd: [
    { required: true, message: t('system.the_confirmation_password'), trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        callback(value === form.newPwd ? undefined : new Error(t('system.twice_are_inconsistent')))
      },
      trigger: 'blur'
    }
  ]
}
const verify = async () => {
  if (submitting.value || screen.value !== 'verify') return
  submitting.value = true
  try {
    if (!(await codeForm.value?.validate().catch(() => false)) || disposed || isExpired.value)
      return
    const result = await selfModifyPwdVerifyApi(props.challenge, form.code)
    if (disposed || isExpired.value) {
      cancel(result.data.credential)
      return
    }
    credential = result.data.credential
    form.code = ''
    startTimer(result.data.expiresAt)
    screen.value = 'password'
  } catch {
    // The shared request layer presents server failures; keep the form available for retry.
  } finally {
    submitting.value = false
  }
}
const save = async () => {
  if (submitting.value || screen.value !== 'password') return
  submitting.value = true
  try {
    if (!(await passwordForm.value?.validate().catch(() => false))) return
    await ensureDekey()
    if (disposed || isExpired.value) return
    await selfModifyPwdSaveApi(credential, rsaEncryp(form.newPwd), rsaEncryp(form.confirmPwd))
    credential = ''
    form.newPwd = ''
    form.confirmPwd = ''
    if (!disposed && isExpired.value) {
      // A save accepted before the deadline may be acknowledged after the local timer fires.
      savedAfterTimeout.value = true
    } else if (!disposed) {
      ElMessage.success(t('system.log_in_again'))
      emit('close')
    }
  } catch {
    // Preserve the user's input after validation or transport failures.
  } finally {
    submitting.value = false
  }
}
onBeforeUnmount(() => {
  disposed = true
  clearTimeout(timer)
  cancel(credential)
  cancel(props.challenge)
  form.code = ''
  form.newPwd = ''
  form.confirmPwd = ''
})
</script>

<style lang="less" scoped>
.self-modify-pwd {
  box-sizing: border-box;
  width: 100%;
  max-width: 438px;
  padding: 20px;
  color: #1f2329;
  background: #fff;
  font-size: 14px;
  line-height: 22px;
}

.pwd-header {
  display: flex;
  gap: 8px;
  align-items: center;
  margin-left: -5px;

  h1 {
    margin: 0;
    font-size: 22px;
    font-weight: 600;
    line-height: 32px;
  }
}

.back-button {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  padding: 0;
  color: inherit;
  cursor: pointer;
  background: transparent;
  border: 0;
  border-radius: 4px;

  &:hover {
    background: #f2f3f5;
  }

  :deep(svg) {
    width: 16px;
    height: 16px;
  }
}

.pwd-steps {
  display: flex;
  gap: 12px;
  align-items: center;
  padding: 0;
  margin: 14px 0 16px;
  color: #646a73;
  list-style: none;

  li {
    display: flex;
    gap: 6px;
    align-items: center;
  }

  .step-divider {
    flex-shrink: 0;
    width: 24px;
    height: 1px;
    background: #dee0e3;
  }

  .current-step {
    color: var(--ed-color-primary, #3370ff);
    font-weight: 600;

    .step-number {
      color: #fff;
      background: var(--ed-color-primary, #3370ff);
      border-color: var(--ed-color-primary, #3370ff);
    }
  }
}

.step-number {
  box-sizing: border-box;
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  font-weight: 400;
  border: 1px solid currentColor;
  border-radius: 50%;
}

.expiry-notice {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 10px 12px;
  background: #fff9ed;
  border: 1px solid #ffcf8b;
  border-radius: 4px;

  :deep(svg) {
    flex-shrink: 0;
    width: 16px;
    height: 16px;
    color: #a56300;
    fill: currentColor;
  }
}

.code-hint {
  margin: 12px 0 18px;
  color: #646a73;
}

:deep(.ed-form-item) {
  margin-bottom: 24px;
}

:deep(.ed-input) {
  height: 40px;
}

.verify-button {
  width: 100%;
  height: 40px;
  font-weight: 600;
}

.help-link {
  margin-top: 12px;
  font-weight: 600;
  line-height: 22px;
}
.authenticator-unavailable {
  .pwd-header h1 {
    font-size: 20px;
    line-height: 28px;
  }

  .expiry-notice {
    margin-top: 16px;
  }

  .recovery-hint {
    margin: 12px 0 24px;
    color: #646a73;
    font-size: 12px;
    line-height: 20px;
  }
}
.dialog-steps {
  margin: 0 0 16px;
}

.completed-step {
  color: #00865a;
}

.verified-notice {
  margin-bottom: 24px;
  background: #f0f5ff;
  border: 1px solid #cbdcff;

  :deep(.ed-alert__title) {
    color: #1f2329;
    font-weight: 400;
  }
}

.password-rule {
  margin: 4px 0 0;
  color: #646a73;
  font-size: 12px;
  line-height: 20px;
}
</style>
