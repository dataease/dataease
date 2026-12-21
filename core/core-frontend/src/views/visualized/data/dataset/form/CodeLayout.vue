<script lang="ts" setup>
import { ref, watch } from 'vue'
import type { Text } from '@codemirror/state'
import { useI18n } from '@/hooks/web/useI18n'

const props = defineProps<{
  source: string | Text
  kind: 'sql' | 'formula'
  dialect?: string
  suggestion?: boolean
}>()
const emit = defineEmits<{ preview: [text: string | undefined] }>()
const { t } = useI18n()
const requested = ref(props.suggestion)
const preview = ref<string>()
const unavailable = ref(false)

// Applying a suggestion or inserting a field changes the draft outside the editor.
// Return to the source so the user can see the edit and continue typing there.
watch(
  () => props.source,
  () => {
    requested.value = props.suggestion
  }
)
watch(
  () => [requested.value, props.source, props.kind, props.dialect] as const,
  async ([show, source, kind, dialect], _, onCleanup) => {
    preview.value = undefined
    unavailable.value = false
    if (!props.suggestion) emit('preview', undefined)
    if (!show || !source?.length) return
    let current = true
    onCleanup(() => {
      current = false
    })
    try {
      const { formatPreview } = await import('./formatPreview')
      if (!current) return
      preview.value = formatPreview(source.toString(), kind, dialect)
      if (!props.suggestion) emit('preview', preview.value)
    } catch {
      // The optional formatter chunk may be unavailable after an upgrade.
      if (current) unavailable.value = true
      return
    }
    unavailable.value = preview.value === undefined
  },
  { immediate: true }
)
</script>

<template>
  <div class="code-layout">
    <div class="layout-switch">
      <button type="button" :aria-pressed="preview === undefined" @click="requested = false">
        {{ t('data_set.code_original') }}
      </button>
      <button
        type="button"
        :aria-pressed="preview !== undefined"
        :disabled="!source?.length"
        @click="requested = true"
      >
        {{ t('data_set.code_formatted') }}
      </button>
    </div>
    <span v-if="unavailable" role="status">{{ t('data_set.code_unavailable') }}</span>
    <span v-else-if="!suggestion && preview !== undefined" role="status">{{
      t('data_set.code_readonly')
    }}</span>
  </div>
  <pre
    v-if="suggestion"
    class="suggestion-preview"
    tabindex="0"
  ><code>{{ preview ?? source }}</code></pre>
</template>

<style lang="less" scoped>
.code-layout {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  color: var(--ed-text-color-secondary);
  font-size: 12px;
  line-height: 16px;
  .layout-switch {
    display: inline-flex;
    flex: none;
    padding: 3px;
    border-radius: 8px;
    background: var(--ed-fill-color, #eff1f5);
  }
  button {
    padding: 2px 10px;
    border: 0;
    background: transparent;
    border-radius: 6px;
    color: var(--ed-text-color-regular);
    font: inherit;
    font-size: 14px;
    line-height: 20px;
    cursor: pointer;
    &:hover:not(:disabled) {
      color: var(--ed-color-primary);
    }
    &[aria-pressed='true'] {
      color: var(--ed-color-primary);
      background: var(--ed-bg-color);
      box-shadow: 0 1px 4px rgb(31 35 41 / 10%);
    }
    &:disabled {
      color: var(--ed-text-color-disabled);
      cursor: default;
    }
  }
}
.code-layout + .suggestion-preview {
  max-height: 288px;
  box-sizing: border-box;
  padding: 12px;
  margin-top: 8px;
  border-radius: 8px;
  background: var(--ed-fill-color-light, #f5f6f7);
  color: var(--ed-text-color-primary);
  white-space: pre;
  overflow: auto;
}
</style>
