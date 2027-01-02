<script setup lang="ts">
import { computed, ref } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { designCases } from '@/api/visualization/authoringTypes'
import type { usePageGuidance } from './usePageGuidance'
import AiDesignSample from './AiDesignSample.vue'

const props = defineProps<{
  guide: ReturnType<typeof usePageGuidance>
  blank: boolean
  loading: boolean
}>()
const emit = defineEmits<{ choose: [] }>()
const { t } = useI18n('ai_authoring')
const { library, pending, reference, mode, error } = props.guide
const { entries, pinned, selected, current, failure } = library
const source = ref<HTMLInputElement>()
const referenceMessage = computed(() => {
  if (pending.value === 'reference') return t('planning.reading')
  if (error.value === 'reference') return t('planning.badFile')
  if (mode.value === 'image') return t('planning.parsed')
  if (mode.value === 'palette') {
    const choice = props.guide.choice.value
    return t(
      typeof choice === 'object' && 'scene' in choice && choice.scene.parts.length
        ? 'reference.local'
        : 'planning.colorsOnly'
    )
  }
  return t('planning.photoHint')
})
function choose(value: typeof selected.value) {
  props.guide.removeReference()
  selected.value = value
  emit('choose')
}
function fileChange() {
  const file = source.value?.files?.[0]
  if (!file) return
  source.value.value = ''
  void props.guide.readImage(file)
}
</script>

<template>
  <section class="library">
    <template v-if="blank">
      <div class="row">
        <strong>{{ t('planning.design') }}</strong>
        <button type="button" v-if="current" data-follow @click="library.follow()">
          {{ t('planning.follow') }}
        </button>
      </div>
      <div class="samples">
        <button
          type="button"
          v-for="key in designCases"
          :key="key"
          :data-case="key"
          :aria-pressed="current?.designCase === key && !current.style"
          :title="t('planning.notes.' + key)"
          @click="choose({ designCase: key })"
        >
          <AiDesignSample :recipe="{ designCase: key }" />
          <span>{{ t('planning.cases.' + key) }}</span>
        </button>
      </div>
      <p>{{ current ? t('planning.notes.' + current.designCase) : t('planning.automatic') }}</p>
      <div class="row">
        <strong>{{ t('planning.reference') }}</strong>
        <input
          ref="source"
          hidden
          type="file"
          accept="image/png,image/jpeg,image/webp"
          @change="fileChange"
        />
        <button v-if="pending === 'reference'" type="button" @click="guide.removeReference()">
          {{ t('planning.cancel') }}
        </button>
        <button v-else data-upload type="button" :disabled="loading" @click="source?.click()">
          {{ t('planning.upload') }}
        </button>
      </div>
      <p role="status" data-reference :data-mode="mode">
        {{ referenceMessage }}
        <span v-if="mode === 'image' && reference?.bands?.length">
          {{ t('planning.bands', { bands: reference.bands.join(' / ') }) }}
        </span>
      </p>
    </template>
    <template v-if="entries.length">
      <div class="row">
        <strong>{{ t('planning.saved') }}</strong>
      </div>
      <div class="row bookmark" v-for="entry in entries" :key="entry.id">
        <button
          v-if="blank"
          type="button"
          data-use
          :aria-pressed="current === entry"
          @click="choose(entry)"
        >
          <AiDesignSample :recipe="entry" />
          {{ t('planning.cases.' + entry.designCase) }}
        </button>
        <span v-else>{{ t('planning.cases.' + entry.designCase) }}</span>
        <button
          type="button"
          data-pin
          :aria-pressed="pinned === entry.id"
          @click="library.pin(entry.id)"
        >
          {{ t(pinned === entry.id ? 'planning.unpin' : 'planning.pin') }}
        </button>
        <button type="button" data-delete @click="library.remove(entry.id)">
          {{ t('planning.delete') }}
        </button>
      </div>
    </template>
    <p v-if="failure" role="status">{{ t('planning.' + failure) }}</p>
  </section>
</template>

<style lang="less" scoped>
.library {
  font-size: 13px;
  line-height: 1.45;
  margin-bottom: 6px;
  .row {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 6px;
    margin-bottom: 7px;
    > :first-child {
      margin-inline-end: auto;
    }
  }
  button {
    border: 0;
    padding: 0;
    background: none;
    color: var(--accent);
    cursor: pointer;
    font: inherit;
    &:disabled {
      opacity: 0.6;
    }
    &:focus-visible {
      outline: 2px solid var(--accent);
    }
  }
  p {
    font-size: 12px;
    color: var(--muted);
    margin: 7px 0 12px;
    overflow-wrap: anywhere;
  }
  .samples {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 6px;
    button {
      padding: 3px;
      color: var(--text);
      font-size: 12px;
      border-radius: 7px;
      overflow-wrap: anywhere;
    }
    .sample {
      margin-bottom: 4px;
    }
  }
  .samples button,
  .bookmark [data-use] {
    border: 1px solid transparent;
    &:hover,
    &[aria-pressed='true'] {
      border-color: var(--accent);
      color: var(--accent);
    }
  }
  .bookmark {
    font-size: 12px;
    [data-use] {
      display: flex;
      align-items: center;
      gap: 6px;
      color: var(--text);
      padding: 3px;
      border-radius: 6px;
    }
    .sample {
      width: 38px;
      padding: 2px;
      gap: 1px;
    }
  }
}
</style>
