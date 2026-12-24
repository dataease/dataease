<script setup lang="ts">
import { computed, onScopeDispose, ref, watch } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { dashboardThemeOptions, type DashboardThemeOption } from './authoringThemeTemplate'

const props = defineProps<{ modelValue?: DashboardThemeOption; disabled?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [option: DashboardThemeOption | undefined] }>()
const store = dvMainStoreWithOut()
const { t } = useI18n('ai_authoring')
const { t: tr } = useI18n()
const options = ref<DashboardThemeOption[]>([])
// Catalog IDs are strings, including IDs from user-defined templates.
const keepCurrentTheme = 0
const currentId = computed(() => {
  const id = store.canvasStyleData.themeId
  return id == null ? undefined : options.value.find(option => option.themeId === String(id))?.id
})
const loading = ref(false)
const error = ref('')
const enabled = computed(
  () =>
    !props.disabled &&
    store.dvInfo.type === 'dashboard' &&
    store.dataPrepareState &&
    !store.mobileInPc
)
const candidateExpired = computed(
  () =>
    props.modelValue &&
    !loading.value &&
    !options.value.some(
      option => option.id === props.modelValue.id && option.details === props.modelValue.details
    )
)
let sequence = 0

async function reload() {
  const request = ++sequence
  loading.value = true
  error.value = ''
  try {
    const themes = await dashboardThemeOptions()
    if (request === sequence) options.value = themes
  } catch {
    if (request === sequence) error.value = t('editor.theme_load_error')
  } finally {
    if (request === sequence) loading.value = false
  }
}

function choose(id?: string | typeof keepCurrentTheme) {
  if (!enabled.value) return
  if (!id || id === currentId.value) {
    if (props.modelValue) emit('update:modelValue', undefined)
    return
  }
  const option = options.value.find(row => row.id === id)
  if (option) emit('update:modelValue', option)
}

watch(
  () => [store.dvInfo.type, store.dvInfo.id],
  () => {
    sequence++
    options.value = []
    if (store.dvInfo.type === 'dashboard') void reload()
  },
  { immediate: true }
)
onScopeDispose(() => {
  sequence++
})
</script>

<template>
  <div v-if="store.dvInfo.type === 'dashboard'" class="layout-theme-picker">
    <label>
      <span>{{ t('theme') }}</span>
      <el-select
        :model-value="modelValue?.id ?? keepCurrentTheme"
        :clearable="!!modelValue"
        :aria-label="t('theme')"
        :aria-busy="loading"
        :disabled="!enabled"
        @visible-change="open => open && !loading && reload()"
        @update:model-value="choose"
      >
        <el-option :value="keepCurrentTheme" :label="t('editor.theme_keep')" />
        <el-option
          v-if="modelValue && !options.some(option => option.id === modelValue.id)"
          :value="modelValue.id"
          :label="tr(modelValue.name)"
          disabled
        />
        <el-option
          v-for="option in options"
          :key="option.id"
          :value="option.id"
          :label="tr(option.name)"
        />
      </el-select>
    </label>
    <small v-if="error" role="alert"
      >{{ error }}
      <button type="button" class="retry" @click="reload">{{ t('retry') }}</button></small
    >
    <small v-else-if="candidateExpired" role="status">{{ t('editor.theme_changed') }}</small>
    <small v-else-if="!loading && !options.length" role="status"
      >{{ t('editor.theme_empty') }}
      <button type="button" class="retry" @click="reload">{{ t('retry') }}</button></small
    >
  </div>
</template>

<style scoped>
.layout-theme-picker,
label {
  display: grid;
  gap: 6px;
  min-width: 0;
}

label > span {
  font-weight: 500;
}

small {
  color: var(--muted);
}

.retry {
  font: inherit;
  color: var(--accent);
  cursor: pointer;
  background: transparent;
  border: 0;
}
</style>
