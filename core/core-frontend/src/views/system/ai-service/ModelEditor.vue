<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import { CustomPassword } from '@/components/custom-password'
import {
  aiFailureKey,
  createAiDraft,
  isAiDraftExpired,
  discoverAiModels,
  getAiModel,
  saveAiModel,
  testAiCandidate,
  type AiCandidate,
  type AiModel
} from '@/api/aiService'

const props = defineProps<{ model?: AiModel }>()
const emit = defineEmits<{ close: []; saved: [] }>()
const { t } = useI18n()
const tr = (key: string, args: Record<string, unknown> = {}) => t(`ai_service.${key}`, args)
const visible = ref(true)
const ready = ref(false)
const loadFailed = ref(false)
const loading = ref(false)
const saving = ref(false)
const discovering = ref(false)
const testing = ref(false)
type DraftAction = 'discover' | 'test' | 'save'
const expiredAction = ref<DraftAction>()
const renewing = ref(false)
const manual = ref(false)
const keyConfigured = ref(false)
const choices = ref<string[]>([])
const discoveryError = ref('')
const discoveryState = ref('')
const testState = ref('')
const testError = ref('')
const basic = ref(false)
const structured = ref(false)
const baseline = ref('')
const connectionBaseline = ref('')
const candidate = reactive<AiCandidate>({
  id: '',
  name: '',
  provider: 'OPENAI_COMPATIBLE',
  baseUrl: '',
  apiKey: '',
  modelIdentifier: '',
  processingLocation: 'UNKNOWN',
  processingNote: ''
})
let generation = 0
let controller: AbortController | undefined
let proofTimer: ReturnType<typeof setTimeout> | undefined
const serialize = () =>
  JSON.stringify(candidate, (key, value) =>
    key === 'draftHandle' || key === 'id' ? undefined : value
  )
const connection = () =>
  JSON.stringify([
    candidate.provider,
    candidate.baseUrl,
    candidate.apiKey,
    candidate.modelIdentifier
  ])
const editing = computed(() => Boolean(props.model))
const canConnect = computed(
  () =>
    ready.value &&
    !expiredAction.value &&
    /^https?:\/\//.test(candidate.baseUrl) &&
    (Boolean(candidate.apiKey) || keyConfigured.value)
)
const validAddress = computed(() => {
  try {
    const url = new URL(candidate.baseUrl.trim())
    return (
      ['http:', 'https:'].includes(url.protocol) &&
      /^https?:\/\//i.test(candidate.baseUrl.trim()) &&
      !/[\s\\]/.test(candidate.baseUrl.trim()) &&
      Boolean(url.hostname) &&
      !url.username &&
      !url.password &&
      !candidate.baseUrl.includes('@') &&
      !candidate.baseUrl.includes('?') &&
      !candidate.baseUrl.includes('#') &&
      !candidate.baseUrl.trim().split('/')[2]?.endsWith(':') &&
      url.port !== '0' &&
      candidate.baseUrl.length <= 2048
    )
  } catch {
    return false
  }
})
const canSave = computed(
  () =>
    ready.value &&
    !expiredAction.value &&
    Boolean(candidate.name.trim()) &&
    candidate.name.length <= 128 &&
    candidate.provider === 'OPENAI_COMPATIBLE' &&
    validAddress.value &&
    (candidate.apiKey
      ? /^[\x21-\x7e]{1,4096}$/.test(candidate.apiKey)
      : Boolean(editing.value && keyConfigured.value)) &&
    Boolean(candidate.modelIdentifier.trim()) &&
    candidate.modelIdentifier.length <= 256
)
const requiresRetest = computed(
  () =>
    editing.value &&
    props.model?.validated &&
    connection() !== connectionBaseline.value &&
    !candidate.testProof
)
const dirty = computed(
  () => ready.value && (serialize() !== baseline.value || testState.value === 'PASSED')
)
const cancelWork = () => {
  generation++
  controller?.abort()
  controller = undefined
  discovering.value = false
  testing.value = false
}
const invalidate = (clearIdentifier: boolean, address = false) => {
  cancelWork()
  candidate.testProof = undefined
  clearTimeout(proofTimer)
  testState.value = ''
  testError.value = ''
  basic.value = false
  structured.value = false
  if (clearIdentifier) {
    choices.value = []
    candidate.modelIdentifier = ''
    discoveryError.value = ''
    discoveryState.value = ''
  }
  if (address) {
    if (expiredAction.value) candidate.apiKey = ''
    candidate.processingLocation = 'UNKNOWN'
    candidate.processingNote = ''
  }
}
const refreshDraft = async (action: DraftAction) => {
  if (editing.value || renewing.value) return
  invalidate(false)
  discoveryState.value = ''
  discoveryError.value = ''
  expiredAction.value = action
  renewing.value = true
  const current = generation
  try {
    const draft = await createAiDraft()
    if (current !== generation) return
    candidate.id = draft.id
    candidate.draftHandle = draft.draftHandle
    expiredAction.value = undefined
    ElMessage.success(
      candidate.apiKey ? tr('draft_refreshed', { action: tr(action) }) : tr('draft_enter_key')
    )
  } catch {
    // Leave the recovery action available in the open form.
  } finally {
    renewing.value = false
  }
}
const discover = async () => {
  if (!canConnect.value || discovering.value || testing.value) return
  cancelWork()
  const current = generation
  controller = new AbortController()
  discovering.value = true
  discoveryError.value = ''
  discoveryState.value = ''
  try {
    const result = await discoverAiModels({ ...candidate }, controller.signal)
    if (current !== generation) return
    choices.value = result
    discoveryState.value = result.length ? 'LOADED' : 'EMPTY'
    discoveryError.value = result.length
      ? tr('discovery_loaded', { count: result.length })
      : tr('empty_discovery')
  } catch (error) {
    if (current === generation && !editing.value && isAiDraftExpired(error)) {
      await refreshDraft('discover')
    } else if (current === generation) {
      discoveryState.value = 'FAILED'
      discoveryError.value = typeof error === 'string' ? error : tr('discover_failed')
    }
  } finally {
    if (current === generation) discovering.value = false
  }
}
const test = async () => {
  if (!canConnect.value || !candidate.modelIdentifier.trim() || testing.value) return
  cancelWork()
  const current = generation
  controller = new AbortController()
  testing.value = true
  candidate.testProof = undefined
  testState.value = ''
  testError.value = ''
  try {
    const result = await testAiCandidate({ ...candidate }, controller.signal)
    if (current !== generation) return
    if (!editing.value && result.errorCode === 'draft_expired') {
      await refreshDraft('test')
      return
    }
    basic.value = result.basic
    structured.value = result.structured
    if (result.basic && result.structured && result.testProof) {
      candidate.testProof = result.testProof
      clearTimeout(proofTimer)
      proofTimer = setTimeout(() => {
        candidate.testProof = undefined
        testState.value = ''
      }, 9 * 60 * 1000)
      testState.value = 'PASSED'
    } else {
      testState.value = 'FAILED'
      testError.value = tr(aiFailureKey(result.errorCode, 'modelTest'))
    }
  } catch (error) {
    if (current === generation && !editing.value && isAiDraftExpired(error)) {
      await refreshDraft('test')
    } else if (current === generation) {
      testState.value = 'FAILED'
      testError.value = typeof error === 'string' ? error : tr('test_failed')
    }
  } finally {
    if (current === generation) testing.value = false
  }
}
const clear = () => {
  cancelWork()
  clearTimeout(proofTimer)
  candidate.apiKey = ''
  candidate.testProof = undefined
  candidate.draftHandle = undefined
  choices.value = []
}
const close = async (done?: () => void) => {
  if (saving.value) return
  if (dirty.value) {
    try {
      await ElMessageBox.confirm(tr('discard_text'), tr('discard_title'), {
        confirmButtonText: tr('discard'),
        cancelButtonText: tr('keep_editing'),
        type: 'warning'
      })
    } catch {
      return
    }
  }
  clear()
  visible.value = false
  done?.()
  emit('close')
}
const save = async () => {
  if (!canSave.value || saving.value || testing.value || discovering.value) return
  const current = generation
  saving.value = true
  try {
    await saveAiModel({ ...candidate }, editing.value)
    ElMessage.success(tr('save_success'))
    clear()
    emit('saved')
    emit('close')
  } catch (error) {
    if (current !== generation) return
    if (!editing.value && isAiDraftExpired(error)) {
      await refreshDraft('save')
      return
    }
    // 维持稳定 ID 和候选内容，不因网络失败创建新的模型。
    if (typeof error !== 'string' && !(error as { response?: unknown })?.response) {
      try {
        await getAiModel(candidate.id)
        ElMessage.warning(tr('save_found'))
        emit('saved')
      } catch {
        ElMessage.warning(tr('save_unknown'))
      }
    }
  } finally {
    saving.value = false
  }
}
const initialize = async () => {
  loadFailed.value = false
  loading.value = true
  const current = generation
  try {
    if (props.model) {
      const m = await getAiModel(props.model.id)
      if (generation !== current) return
      keyConfigured.value = m.keyConfigured
      Object.assign(candidate, {
        id: m.id,
        expectedVersion: m.rowVersion,
        expectedConfigRevision: m.configRevision,
        name: m.name,
        provider: m.provider,
        baseUrl: m.baseUrl,
        modelIdentifier: m.modelIdentifier,
        processingLocation: m.processingLocation,
        processingNote: m.processingNote ?? ''
      })
      choices.value = [m.modelIdentifier]
      connectionBaseline.value = connection()
    } else {
      const draft = await createAiDraft()
      if (generation !== current) return
      Object.assign(candidate, draft)
    }
    baseline.value = serialize()
    ready.value = true
  } catch {
    if (current === generation) loadFailed.value = true
  } finally {
    if (current === generation) loading.value = false
  }
}
onMounted(initialize)
onBeforeUnmount(clear)
</script>

<template>
  <el-drawer
    v-model="visible"
    :title="tr(editing ? 'edit' : 'add')"
    size="600px"
    :before-close="close"
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    class="ai-model-drawer"
  >
    <el-skeleton v-if="loading" :rows="8" animated />
    <div v-else-if="loadFailed" role="alert">
      <p>{{ tr('load_failed') }}</p>
      <el-button @click="initialize">{{ tr('refresh') }}</el-button>
    </div>
    <el-form
      v-else
      :model="candidate"
      label-position="top"
      require-asterisk-position="right"
      :disabled="saving || !ready"
      class="ai-model-form"
      @submit.prevent="save"
    >
      <div v-if="expiredAction" role="status">
        {{ tr('draft_expired') }}
        <el-button :loading="renewing" @click="expiredAction && refreshDraft(expiredAction)">{{
          tr('refresh_draft')
        }}</el-button>
      </div>
      <el-form-item
        :label="tr('model_name')"
        prop="name"
        required
        :rules="[
          {
            required: true,
            whitespace: true,
            message: t('common.please_input') + t('common.empty') + tr('model_name'),
            trigger: 'blur'
          }
        ]"
      >
        <el-input v-model="candidate.name" :maxlength="128" :placeholder="tr('name_placeholder')" />
      </el-form-item>
      <el-form-item
        :label="tr('provider')"
        prop="provider"
        required
        :rules="[
          {
            required: true,
            message: t('common.please_select') + t('common.empty') + tr('provider'),
            trigger: 'change'
          }
        ]"
      >
        <el-select v-model="candidate.provider" @change="invalidate(true)"
          ><el-option value="OPENAI_COMPATIBLE" :label="tr('openai')"
        /></el-select>
      </el-form-item>
      <el-form-item
        :label="tr('address')"
        prop="baseUrl"
        required
        :rules="[
          {
            required: true,
            whitespace: true,
            message: t('common.please_input') + t('common.empty') + tr('address'),
            trigger: 'blur'
          }
        ]"
      >
        <el-input
          v-model="candidate.baseUrl"
          :maxlength="2048"
          :placeholder="tr('address_placeholder')"
          @input="invalidate(true, true)"
        />
      </el-form-item>
      <el-form-item
        :label="tr('key')"
        prop="apiKey"
        :required="!editing"
        :rules="
          editing ? [] : [{ required: true, message: tr('key_placeholder'), trigger: 'blur' }]
        "
      >
        <CustomPassword
          v-model="candidate.apiKey"
          type="password"
          show-password
          reveal-when-empty
          :reveal-resource-id="editing && keyConfigured ? candidate.id : undefined"
          reveal-secret-type="AI_MODEL_API_KEY"
          autocomplete="new-password"
          :maxlength="4096"
          :placeholder="tr(editing ? 'key_keep' : 'key_placeholder')"
          @input="invalidate(true)"
        />
      </el-form-item>
      <el-button
        class="ai-discover"
        :loading="discovering"
        :disabled="!canConnect || testing"
        @click="discover"
        >{{ tr(discovering ? 'discovering' : 'discover') }}</el-button
      >
      <p
        v-if="discoveryError"
        role="status"
        class="ai-catalog-result"
        :class="{
          'ai-passed': discoveryState === 'LOADED',
          'ai-failed': discoveryState === 'FAILED'
        }"
      >
        {{ discoveryError }}
      </p>
      <el-form-item
        class="ai-identifier-field"
        :label="tr('identifier')"
        prop="modelIdentifier"
        required
        :rules="[
          {
            required: true,
            whitespace: true,
            message: tr(manual ? 'manual_placeholder' : 'choose_model'),
            trigger: manual ? 'blur' : 'change'
          }
        ]"
      >
        <template #label
          ><div class="ai-field-label">
            <span>{{ tr('identifier') }}</span
            ><el-button class="ai-manual-toggle" link type="primary" @click="manual = !manual">{{
              tr(manual ? 'from_list' : 'manual')
            }}</el-button>
          </div></template
        >
        <el-input
          v-if="manual"
          v-model="candidate.modelIdentifier"
          :maxlength="256"
          :placeholder="tr('manual_placeholder')"
          @input="invalidate(false)"
        />
        <el-select
          v-else
          v-model="candidate.modelIdentifier"
          :disabled="!choices.length"
          :placeholder="tr(choices.length ? 'choose_model' : 'discover_first')"
          @change="invalidate(false)"
        >
          <el-option v-for="choice in choices" :key="choice" :value="choice" :label="choice" />
        </el-select>
      </el-form-item>
      <el-form-item :label="tr('location')">
        <el-select v-model="candidate.processingLocation"
          ><el-option
            v-for="location in ['UNKNOWN', 'PUBLIC', 'PRIVATE', 'GATEWAY', 'UNVERIFIED']"
            :key="location"
            :value="location"
            :label="tr(location)"
        /></el-select>
        <p class="ai-form-hint">{{ tr('location_hint') }}</p>
      </el-form-item>
      <el-form-item :label="tr('location_note')"
        ><el-input
          v-model="candidate.processingNote"
          :maxlength="512"
          :placeholder="tr('note_placeholder')"
      /></el-form-item>
      <el-alert
        v-if="requiresRetest"
        type="warning"
        :closable="false"
        :title="tr('save_requires_retest')"
      />
      <el-alert
        v-if="testState === 'FAILED'"
        type="error"
        :closable="false"
        :title="testError || tr('test_failed')"
      />
      <p v-if="testState === 'FAILED'" class="ai-form-hint">
        {{ tr('basic') }}：{{ tr(basic ? 'PASSED' : 'FAILED') }} · {{ tr('structured') }}：{{
          tr(structured ? 'PASSED' : 'FAILED')
        }}
      </p>
    </el-form>
    <template #footer
      ><div class="ai-drawer-footer">
        <div class="ai-test-feedback">
          <el-button
            :loading="testing"
            :disabled="!canConnect || !candidate.modelIdentifier || discovering || saving"
            @click="test"
            >{{ tr(testing ? 'testing' : testState === 'FAILED' ? 'retest' : 'test') }}</el-button
          ><span
            v-if="testState"
            :class="testState === 'PASSED' ? 'ai-passed' : 'ai-failed'"
            :title="testState === 'PASSED' ? tr('test_passed_detail') : testError"
            role="status"
            >{{ tr(testState) }}</span
          >
        </div>
        <div>
          <el-button :disabled="saving" @click="close()">{{ tr('cancel') }}</el-button
          ><el-button
            type="primary"
            :loading="saving"
            :disabled="!canSave || testing || discovering"
            @click="save"
            >{{ tr('save') }}</el-button
          >
        </div>
      </div></template
    >
  </el-drawer>
</template>
<style scoped lang="less">
.ai-model-form {
  .ed-form-item {
    margin-bottom: 16px;
  }
  .ed-select {
    width: 100%;
  }
  :deep(.ed-form-item__error) {
    font-size: 12px;
    line-height: 14px;
  }
}
.ai-field-label {
  display: inline;
}
.ai-identifier-field {
  position: relative;
}
.ai-manual-toggle {
  position: absolute;
  top: 0;
  right: 0;
}
:deep(.ed-form-item__label) {
  width: 100%;
}
.ai-discover {
  margin-bottom: 20px;
}
.ai-form-hint {
  color: var(--ed-text-color-secondary);
  font-size: 12px;
  line-height: 20px;
  margin: 6px 0 0;
}
.ai-drawer-footer {
  display: flex;
  justify-content: space-between;
  gap: 12px;
}
.ai-test-feedback {
  display: flex;
  align-items: center;
  gap: 12px;
}
.ai-passed {
  color: var(--ed-color-success);
  font-size: 14px;
}
.ai-failed {
  color: var(--ed-color-danger);
  font-size: 14px;
}
.ai-catalog-result {
  margin: -12px 0 20px;
  font-size: 12px;
  line-height: 20px;
}
</style>
