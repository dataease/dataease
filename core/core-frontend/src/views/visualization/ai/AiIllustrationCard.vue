<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { imgUrlTrans } from '@/utils/imgUtils'
import type { ArtRegion, Illustration } from '@/api/visualization/authoringTypes'
import { isCanvasArtwork } from './artworkReference'
import { bannerTreatment } from './creationAppearance'
import type { ArtCard, IllustrationUse } from './illustration'
import SwitchIcon from '@/assets/svg/icon_switch_outlined.svg'
import RefreshIcon from '@/assets/svg/icon_refresh_outlined.svg'
import AddIcon from '@/assets/svg/icon_add_outlined.svg'

const props = defineProps<{
  art: Illustration
  canvas: boolean
  dual?: boolean
  backdrop?: boolean
  card: ArtCard
  targets: { id: string; label: string }[]
  active: boolean
  current: boolean
  disabled: boolean
  error?: string
}>()
const emit = defineEmits<{
  choose: [index: number, placement?: IllustrationUse]
  regenerate: [region?: ArtRegion, input?: string]
  remember: []
  slotChange: [backdrop: boolean]
}>()
const { t } = useI18n('ai_authoring')
const backgrounds = ref(false)
const detail = computed(() => props.art.details?.[props.art.choices[props.card.index]?.reference])
const source = computed(() => {
  const url = detail.value?.source
  return url?.startsWith('https://commons.wikimedia.org/wiki/File:') ? url : undefined
})
const sourceKey = computed(() => {
  if (source.value) return 'art.photo'
  const reference = props.art.choices[props.card.index]?.reference
  return isCanvasArtwork(reference) ? 'art.generated' : 'art.reused'
})
const part = ref<ArtRegion>()
const instruction = ref('')
function reset() {
  part.value = undefined
  instruction.value = ''
  backgrounds.value = false
}
watch(() => [props.card.index, props.current, props.active, props.backdrop], reset)
function togglePart() {
  part.value = part.value ? undefined : detail.value?.regions?.[0]
  backgrounds.value = false
}
function toggleBackground() {
  backgrounds.value = !backgrounds.value
  part.value = undefined
}
function onEnter(event: KeyboardEvent) {
  if (event.isComposing) return
  event.preventDefault()
  redraw()
}
function redraw() {
  if (!props.disabled && props.current && part.value)
    emit('regenerate', part.value, instruction.value.trim())
}
const banners = computed(() => props.art.choices.every(asset => bannerTreatment(asset)))
const choose = (index: number, placement?: IllustrationUse) => {
  backgrounds.value = false
  emit('choose', index, placement)
}
const pick = (index: number) => {
  if (props.current && props.card.index !== index) choose(index)
}
</script>

<template>
  <section class="art-card" :aria-label="t('art.pattern')">
    <div v-if="dual" class="art-slots" role="group" :aria-label="t('art.pattern')">
      <button
        v-for="slot in ['header', 'canvas']"
        :key="slot"
        type="button"
        :disabled="disabled"
        :aria-pressed="backdrop === (slot === 'canvas')"
        @click="emit('slotChange', slot === 'canvas')"
      >
        {{ t('art.' + slot) }}
      </button>
    </div>
    <div class="art-caption">
      <span>{{ t(sourceKey) }}</span>
      <span :title="card.label">{{ card.label }}</span>
    </div>
    <div class="art-options" :class="{ night: art.dark, banners }">
      <button
        v-for="(asset, i) of art.choices"
        :key="asset.reference"
        type="button"
        :disabled="!active || !current || disabled"
        :aria-label="t('art.option', { n: i + 1 })"
        :aria-pressed="i === card.index"
        :title="asset.materialName"
        @click="pick(i)"
      >
        <img :src="imgUrlTrans(asset.reference)" :alt="asset.materialName" />
        <svg v-if="i === card.index" width="16" height="16" viewBox="0 0 16 16" aria-hidden="true">
          <circle cx="8" cy="8" r="8" fill="currentColor" />
          <path d="m4.6 8.2 2.2 2.2 4.6-4.8" stroke="white" fill="none" stroke-width="1.6" />
        </svg>
      </button>
    </div>
    <a v-if="source" class="art-credit" :href="source" target="_blank" rel="noopener noreferrer"
      >{{ detail.creator }} · {{ detail.license }} · Wikimedia Commons ↗</a
    >
    <template v-if="active">
      <p v-if="current && !detail?.regions?.length">{{ t('art.noLayers') }}</p>
      <div class="art-actions">
        <button
          v-if="art.choices.length > 1"
          type="button"
          :disabled="!current || disabled"
          @click="pick((card.index + 1) % art.choices.length)"
        >
          <SwitchIcon aria-hidden="true" />{{ t('art.swap') }}
        </button>
        <button type="button" :disabled="!current || disabled" @click="emit('regenerate')">
          <RefreshIcon aria-hidden="true" />{{ t('art.again') }}
        </button>
        <button
          v-if="detail?.regions?.length"
          type="button"
          :disabled="!current || disabled"
          :aria-expanded="!!part"
          @click="togglePart"
        >
          {{ t('art.redraw') }}
        </button>
      </div>
      <div v-if="part" class="art-redraw" @keydown.esc="reset">
        <div class="art-actions">
          <button
            v-for="name of detail.regions"
            :key="name"
            type="button"
            :disabled="disabled"
            :aria-pressed="name === part"
            @click="part = name"
          >
            {{ t('art.' + name) }}
          </button>
        </div>
        <textarea
          v-model="instruction"
          rows="2"
          :aria-label="t('art.redraw')"
          :placeholder="t('art.partHint')"
          :disabled="disabled"
          maxlength="300"
          @keydown.enter.exact="onEnter"
        />
        <button class="run-redraw" type="button" :disabled="disabled" @click="redraw">
          {{ t('art.redrawPart', { part: t('art.' + part) }) }}
        </button>
      </div>
      <div class="art-actions">
        <button
          v-if="targets.length"
          type="button"
          :disabled="disabled"
          :aria-expanded="backgrounds"
          @click="toggleBackground"
        >
          {{ t('art.setBackground') }}<span aria-hidden="true">{{ backgrounds ? '⌃' : '⌄' }}</span>
        </button>
        <button
          type="button"
          :disabled="disabled"
          @click="choose(card.index, { placement: 'picture' })"
        >
          <AddIcon aria-hidden="true" />{{ t('art.addPicture') }}
        </button>
      </div>
      <div class="art-actions">
        <button
          v-if="canvas && card.placement !== 'canvas'"
          type="button"
          :disabled="disabled"
          @click="choose(card.index, { placement: 'canvas' })"
        >
          {{ t('art.useCanvas') }}
        </button>
        <button type="button" :disabled="!current || disabled" @click="emit('remember')">
          {{ t('art.remember') }}
        </button>
      </div>
      <div v-if="backgrounds" class="art-targets">
        <button
          v-for="item in targets"
          :key="item.id"
          type="button"
          :disabled="disabled"
          :title="item.label"
          @click="choose(card.index, { placement: 'background', targetId: item.id })"
        >
          {{ item.label }}
        </button>
      </div>
      <p v-if="error || (!current && !disabled)" role="status">{{ error || t('art.changed') }}</p>
    </template>
  </section>
</template>

<style scoped lang="less">
.art-card {
  margin-top: 12px;
  padding: 12px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--surface);
  color: var(--text);
  font-size: 13px;

  button {
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 5px;
    border: none;
    color: inherit;
    background: none;
    border-radius: 6px;
    font: inherit;
    cursor: pointer;

    &:hover:not(:disabled) {
      color: var(--accent);
      background: var(--active-bg);
    }
    &:focus-visible {
      outline: 2px solid var(--accent);
      outline-offset: 1px;
    }
    &:disabled {
      cursor: default;
    }
  }

  p {
    margin: 8px 0 0;
    color: var(--muted);
  }
}

.art-slots {
  display: flex;
  margin-bottom: 10px;
  padding: 3px;
  border-radius: 8px;
  background: var(--active-bg);
  button {
    flex: 1;
    min-height: 28px;
    &[aria-pressed='true'] {
      background: var(--surface);
      color: var(--accent);
      font-weight: 500;
    }
  }
}

.art-caption,
.art-options,
.art-actions {
  display: flex;
  gap: 8px;
  align-items: center;
}

.art-caption {
  justify-content: space-between;
  margin-bottom: 8px;
  white-space: nowrap;

  span:last-child {
    color: var(--muted);
    overflow: hidden;
    text-overflow: ellipsis;
  }
}
.art-options {
  button {
    flex: 1;
    position: relative;
    min-width: 0;
    height: 76px;
    padding: 0;
    overflow: hidden;
    background: #edf6f8;

    &[aria-pressed='true'] {
      outline: 2px solid var(--accent);
      outline-offset: 1px;
    }
    svg {
      color: var(--accent);
      position: absolute;
      top: 5px;
      right: 5px;
    }
  }
  &.night button {
    background: #112b49;
  }

  &.banners {
    flex-direction: column;

    button {
      width: 100%;
      flex: none;
      height: auto;
      aspect-ratio: 12;

      svg {
        left: 6px;
        top: calc(50% - 8px);
      }
    }
  }

  img {
    width: 100%;
    height: 100%;
    object-fit: contain;
  }
}
.art-actions {
  margin-top: 9px;
  flex-wrap: wrap;

  button {
    padding: 4px 8px;
    min-height: 30px;
    flex: 1 0 auto;
    background: var(--soft);

    &:disabled {
      opacity: 0.5;
    }
  }

  svg {
    width: 15px;
    height: 15px;
    fill: currentColor;
  }
}
.art-credit {
  margin-top: 8px;
  display: block;
  font-size: 12px;
  color: var(--muted);
  text-decoration: underline;
  overflow-wrap: anywhere;
}
.art-redraw {
  padding: 0 8px 8px;
  border: 1px solid var(--line);
  border-radius: 8px;
  margin-top: 9px;

  button[aria-pressed='true'],
  .run-redraw {
    background: var(--active-bg);
    color: var(--accent);
  }

  .run-redraw {
    margin-inline-start: auto;
    padding: 6px 12px;
  }

  textarea {
    display: block;
    padding: 6px;
    width: 100%;
    border: 1px solid var(--line);
    border-radius: 6px;
    font: inherit;
    line-height: 1.6;
    background: var(--surface);
    color: var(--text);
    margin: 8px 0;
    resize: vertical;

    &::placeholder {
      color: var(--muted);
    }
  }
}
.art-targets {
  margin-top: 8px;
  max-height: 148px;
  overflow: auto;
  border-top: 1px solid var(--line);

  button {
    display: block;
    text-align: start;
    width: 100%;
    padding: 6px;
    white-space: nowrap;
    text-overflow: ellipsis;
    overflow: hidden;
  }
}
</style>
