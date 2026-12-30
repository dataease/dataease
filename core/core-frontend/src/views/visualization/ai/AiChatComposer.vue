<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useElementSize } from '@vueuse/core'
import { useI18n } from '@/hooks/web/useI18n'
import type { DatasetDirectory } from './authoringDatasets'
import SendIcon from '@/assets/svg/icon_arrow-up_outlined.svg'
import StopIcon from '@/assets/svg/icon_square_filled.svg'
import AiContextChip from './AiContextChip.vue'
import AiDatasetPicker from './AiDatasetPicker.vue'

const props = defineProps<{
  popperClass?: string
  modelValue: string
  canSend: boolean
  busy: boolean
  applying: boolean
  directory: DatasetDirectory
  datasetIds: string[]
  chartName?: string
  loading: boolean
  failed: boolean
}>()
const emit = defineEmits<{
  'update:modelValue': [text: string]
  'update:datasetIds': [ids: string[]]
  clearChart: []
  refresh: []
  enter: [event: KeyboardEvent]
  send: []
  stop: []
}>()
const { t } = useI18n('ai_authoring')
const field = ref<HTMLTextAreaElement>()
const chips = ref<HTMLElement>()
const scrollTop = ref(0)
const { width: chipWidth } = useElementSize(chips)
const stacked = computed(() => props.datasetIds.length + Number(!!props.chartName) > 1)
const { width } = useElementSize(field)
const disabled = computed(() => props.busy || props.applying)
function focus() {
  field.value?.focus()
}
function removeDataset(id: string) {
  emit(
    'update:datasetIds',
    props.datasetIds.filter(item => item !== id)
  )
  nextTick(focus)
}
function clearChart() {
  emit('clearChart')
  nextTick(focus)
}
function backspace(event: KeyboardEvent) {
  if (
    event.isComposing ||
    event.keyCode === 229 ||
    disabled.value ||
    field.value?.selectionEnd !== 0
  )
    return
  if (!props.chartName && !props.datasetIds.length) return
  // Removing a chip can restore the draft before the browser handles this key.
  // Consume the deletion so it cannot also remove the last character.
  event.preventDefault()
  if (props.chartName) clearChart()
  else removeDataset(props.datasetIds[props.datasetIds.length - 1])
  nextTick(() => field.value?.setSelectionRange(0, 0))
}
watch(
  [field, width, chipWidth, stacked, () => props.modelValue],
  () => {
    const input = field.value
    if (!input || !width.value) return
    input.style.height = 'auto'
    input.style.height = input.scrollHeight + 'px'
    scrollTop.value = input.scrollTop
  },
  { flush: 'post' }
)
const picker = ref<InstanceType<typeof AiDatasetPicker>>()
defineExpose({ focus, choose: () => picker.value?.open() })
</script>

<template>
  <form class="chat-composer" @submit.prevent="emit('send')" @keydown.stop @keyup.space.stop>
    <div class="message-input">
      <div
        v-if="datasetIds.length || chartName"
        ref="chips"
        class="chips"
        :class="{ stacked }"
        :style="stacked ? undefined : { transform: 'translateY(-' + scrollTop + 'px)' }"
      >
        <AiContextChip
          v-for="id in datasetIds"
          :key="id"
          kind="dataset"
          :label="directory.labels.get(id) || t('chat.unavailableDataset')"
          :removable="!disabled"
          @remove="removeDataset(id)"
        />
        <AiContextChip
          v-if="chartName"
          kind="chart"
          :label="chartName"
          :removable="!disabled"
          @remove="clearChart"
        />
      </div>
      <textarea
        ref="field"
        rows="1"
        :value="modelValue"
        @scroll="scrollTop = ($event.target as HTMLTextAreaElement).scrollTop"
        :maxlength="2000"
        :style="{ textIndent: (stacked ? 0 : chipWidth) + 'px' }"
        :placeholder="chipWidth ? '' : t('chat.placeholder')"
        :aria-label="t('chat.placeholder')"
        @input="emit('update:modelValue', ($event.target as HTMLTextAreaElement).value)"
        @keydown.enter="emit('enter', $event)"
        @keydown.backspace="backspace"
      ></textarea>
    </div>
    <slot name="assist" />
    <div class="composer-bar">
      <AiDatasetPicker
        ref="picker"
        :popper-class="popperClass"
        :options="directory.options"
        :selected="datasetIds"
        :loading="loading"
        :failed="failed"
        :disabled="disabled"
        @select="emit('update:datasetIds', $event)"
        @done="focus"
        @refresh="emit('refresh')"
      />
      <slot />
      <button
        v-if="busy"
        type="button"
        class="send stop"
        :title="t('editor.stop_generation')"
        :aria-label="t('editor.stop_generation')"
        :disabled="applying"
        @click="emit('stop')"
      >
        <StopIcon aria-hidden="true" />
      </button>
      <button
        v-else
        type="submit"
        class="send"
        :title="t('send')"
        :aria-label="t('send')"
        :disabled="!canSend"
      >
        <SendIcon aria-hidden="true" />
      </button>
    </div>
  </form>
</template>

<style lang="less" scoped>
.chat-composer {
  flex: none;
  margin: 0 16px 16px;
  padding: 11px;
  background: var(--composer-bg, #fff);
  border: 1px solid var(--composer-border, rgb(191 196 204 / 60%));
  box-shadow: 0 6px 24px var(--composer-shadow, rgb(31 35 41 / 8%));
  border-radius: 16px;
  transition: border-color 0.14s;

  &:focus-within {
    border-color: var(--accent);
  }
}

.message-input {
  position: relative;
  min-height: 24px;
  margin-bottom: 12px;
  overflow: hidden;
}

.chips {
  display: flex;
  position: absolute;
  top: 0;
  left: 0;
  max-width: 75%;
  z-index: 1;

  &.stacked {
    position: static;
    flex-wrap: wrap;
    row-gap: 4px;
    max-width: 100%;
    max-height: 80px;
    margin-bottom: 6px;
    overflow-y: auto;
    overscroll-behavior: contain;
    scrollbar-width: thin;
  }
}

textarea {
  display: block;
  width: 100%;
  min-height: 24px;
  max-height: min(120px, 25vh);
  padding: 0;
  border: 0;
  outline: 0;
  resize: none;
  background: transparent;
  font: inherit;
  line-height: 24px;
  color: var(--text);
  scrollbar-width: thin;

  &::placeholder {
    color: var(--placeholder, #8f959e);
  }
}

.composer-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.send {
  display: grid;
  flex: none;
  place-items: center;
  width: 32px;
  height: 32px;
  margin-inline-start: auto;
  padding: 0;
  background: #3370ff;
  color: #fff;
  border: none;
  border-radius: 50%;
  cursor: pointer;

  &:hover,
  &:focus-visible {
    background: #245bdb;
  }

  &:disabled {
    cursor: not-allowed;
    background: var(--disabled-bg, #bbbfc4);
  }

  svg {
    width: 16px;
    height: 16px;
  }

  :deep(path) {
    fill: currentColor;
  }
}
</style>
