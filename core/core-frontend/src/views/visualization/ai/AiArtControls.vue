<script setup lang="ts">
import { computed, onScopeDispose, ref, watch } from 'vue'
import { onClickOutside } from '@vueuse/core'
import { materialContext } from '@/api/material'
import MaterialPickerButton from '@/components/material/MaterialPickerButton.vue'
import { useI18n } from '@/hooks/web/useI18n'
import AiReferencePicker from './AiReferencePicker.vue'
import { effectiveReferenceMode, type ReferenceSelection } from './referenceSelection'
import { referenceFile, referencePalette, type useArtPreference } from './artPreference'
import AiDesignLibrary from './AiDesignLibrary.vue'
import type { usePageGuidance } from './usePageGuidance'

const props = defineProps<{
  model: ReturnType<typeof useArtPreference>
  guide: ReturnType<typeof usePageGuidance>
  blank: boolean
  activeReference?: ReferenceSelection
  dark: boolean
  disabled: boolean
}>()
const { t } = useI18n('ai_authoring')
const { reference, saved, failed, canUndo } = props.model
const palette = computed(() => reference.value ?? saved.value?.palette)
const styleLabel = computed(() => {
  const selection = props.activeReference ?? (props.blank ? props.guide.selection() : undefined)
  if (selection?.choice === 'match') return t('reference.match')
  if (selection && typeof selection.choice === 'object') {
    if ('name' in selection.choice) return selection.choice.name
    return t('reference.modes.' + effectiveReferenceMode(selection))
  }
  const design = props.blank && props.guide.library.current.value
  if (design) return t('planning.cases.' + design.designCase)
  if (reference.value) return t('art.colors')
  return t(saved.value ? 'art.remembered' : 'art.style')
})
const root = ref<HTMLElement>()
const show = ref(false)
const loading = ref(false)
const error = ref(false)
let task: AbortController | undefined
onClickOutside(root, () => (show.value = false))
onScopeDispose(() => task?.abort())
watch(
  props.model.scope,
  () => {
    task?.abort()
    show.value = false
    error.value = false
  },
  { flush: 'sync' }
)
watch(
  () => props.disabled,
  disabled => {
    if (!disabled) return
    task?.abort()
    show.value = false
  }
)
watch([saved, failed], () => {
  if (!props.disabled) show.value = true
})
async function select(asset: string) {
  if (props.disabled) return
  props.guide.removeReference()
  task?.abort()
  const controller = new AbortController()
  task = controller
  loading.value = true
  error.value = false
  show.value = true
  try {
    if (props.blank) {
      const blob = await referenceFile(asset, materialContext(), controller.signal)
      if (!controller.signal.aborted) await props.guide.readImage(blob, 'material')
      return
    }
    const colors = await referencePalette(asset, materialContext(), controller.signal)
    if (!controller.signal.aborted) reference.value = colors
  } catch {
    if (!controller.signal.aborted) error.value = true
  } finally {
    if (controller === task) loading.value = false
  }
}
</script>

<template>
  <div ref="root" class="style-picker" @keydown.esc.stop="show = false">
    <button
      type="button"
      class="style-button"
      :class="{ selected: saved || reference || (blank && guide.library.current.value) }"
      :title="styleLabel"
      :aria-label="t('art.style')"
      :aria-expanded="show"
      :disabled="disabled"
      @click="show = !show"
    >
      <span v-if="palette?.length" class="swatches" aria-hidden="true">
        <i v-for="(color, i) in palette.slice(0, 3)" :key="i" :style="{ backgroundColor: color }" />
      </span>
      <svg v-else width="17" height="17" viewBox="0 0 20 20" fill="none" aria-hidden="true">
        <path
          d="M9.8 2a8 8 0 0 0 0 16c1.7 0 2.5-1.1 2-2.4-.7-1.7 0-2.6 1.9-2.6H15c1.8 0 3-1.4 3-3.6C18 5.2 14.4 2 9.8 2Z"
          stroke="currentColor"
          stroke-width="1.6"
        />
        <g fill="currentColor">
          <circle cx="6" cy="11" r="1.25" />
          <circle cx="7.3" cy="7" r="1.25" />
          <circle cx="11.7" cy="6.4" r="1.25" />
          <circle cx="14.6" cy="9.3" r="1.25" />
        </g>
      </svg>
      <span class="style-label">{{ styleLabel }}</span>
    </button>
    <div v-show="show" role="group" :aria-label="t('art.style')" class="style-panel">
      <AiReferencePicker
        v-if="blank"
        :guide="guide"
        :disabled="loading || disabled || guide.pending.value === 'reference'"
      />
      <AiDesignLibrary :guide="guide" :blank="blank" :loading="loading" @choose="show = false" />
      <div class="row">
        <strong>{{ t(blank ? 'reference.material' : 'art.reference') }}</strong>
        <MaterialPickerButton
          :themes="dark ? 'dark' : 'light'"
          :disabled="loading || disabled || guide.pending.value === 'reference'"
          @select="select"
        />
      </div>
      <p v-if="!blank && !guide.mode.value">{{ t('art.referenceHint') }}</p>
      <p v-if="loading || error || failed" role="status">
        {{ t(loading ? 'art.reading' : error ? 'art.badReference' : 'art.cannotSave') }}
      </p>
      <div v-if="reference" class="row">
        <span class="swatches">
          <i
            v-for="color in reference"
            :key="color"
            :style="{ backgroundColor: color }"
            :title="color"
          />
        </span>
        <button v-if="!blank" type="button" @click="guide.removeReference()">
          {{ t('art.remove') }}
        </button>
      </div>
      <div class="row bottom">
        <strong>{{ t(saved ? 'art.remembered' : 'art.preference') }}</strong>
        <button v-if="saved" type="button" @click="model.clear()">{{ t('art.clear') }}</button>
        <button v-if="canUndo" type="button" @click="model.undo()">{{ t('art.undo') }}</button>
      </div>
      <span v-if="saved?.palette?.length" class="swatches">
        <i
          v-for="(color, i) in saved.palette"
          :key="i"
          :style="{ backgroundColor: color }"
          :title="color"
        />
      </span>
      <p>{{ t('art.preferenceHint') }}</p>
    </div>
  </div>
</template>

<style lang="less" scoped>
.style-picker {
  position: relative;
  font-size: 13px;
  color: var(--text);

  button {
    padding: 0;
    border: 0;
    font: inherit;
    background: none;
    color: var(--accent);
    cursor: pointer;

    &:focus-visible {
      outline: 2px solid var(--accent);
    }
    &:disabled {
      opacity: 0.6;
      cursor: default;
    }
  }

  .style-label {
    max-width: 8em;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .style-button {
    display: flex;
    align-items: center;
    gap: 5px;
    padding: 5px;
    white-space: nowrap;
    border-radius: 6px;
    color: inherit;

    &:hover:not(:disabled),
    &[aria-expanded='true'],
    &.selected {
      color: var(--accent);
      background: var(--active-bg);
    }
  }
}
.style-panel {
  position: absolute;
  bottom: calc(100% + 8px);
  inset-inline-start: -80px;
  z-index: 6;
  width: min(294px, calc(100vw - 54px));
  max-height: min(60vh, 540px);
  overflow-y: auto;
  overscroll-behavior: contain;
  padding: 12px;
  border-radius: 10px;
  border: 1px solid var(--line);
  box-shadow: 0 4px 18px rgb(0 0 0 / 12%);
  background: var(--surface);
  line-height: 20px;

  .row {
    display: flex;
    align-items: center;
    gap: 8px;
    min-height: 30px;

    > :first-child {
      margin-inline-end: auto;
    }
  }
  .bottom {
    margin-top: 8px;
    padding-top: 6px;
    border-top: 1px solid var(--line);
  }

  p {
    color: var(--muted);
    margin: 3px 0;
    font-size: 12px;
  }
}

.swatches {
  display: inline-flex;
  border-radius: 4px;
  overflow: hidden;
  box-shadow: 0 0 0 1px var(--line);

  i {
    width: 22px;
    height: 16px;
  }
}
.style-button .swatches i {
  width: 6px;
}
</style>
