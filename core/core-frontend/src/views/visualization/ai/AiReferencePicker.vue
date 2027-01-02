<script setup lang="ts">
import { computed, onScopeDispose, ref, shallowRef, watch } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import { imgUrlTrans } from '@/utils/imgUtils'
import { allFeatures, templateCatalog, type TemplateChoice } from './referenceSelection'
import type { usePageGuidance } from './usePageGuidance'
import type { ReferenceMode } from '@/api/visualization/authoringTypes'

const props = defineProps<{ guide: ReturnType<typeof usePageGuidance>; disabled: boolean }>()
const { t } = useI18n('ai_authoring')
const { choice, features, treatment, canvas } = props.guide
const dialog = ref<HTMLDialogElement>()
const active = ref<TemplateChoice['source']>('market')
const list = shallowRef<TemplateChoice[]>([])
const selected = shallowRef<TemplateChoice>()
const query = ref('')
const group = ref('')
const busy = ref(false)
const failed = ref(false)
const modes: ReferenceMode[] = ['layout', 'style', 'palette']
let controller: AbortController | undefined
const groups = computed(() =>
  Array.from(new Set(list.value.map(item => item.category).filter(Boolean)))
)
const filtered = computed(() =>
  list.value.filter(
    item =>
      (!group.value || item.category === group.value) &&
      [item.name, item.category]
        .join(' ')
        .toLocaleLowerCase()
        .includes(query.value.trim().toLocaleLowerCase())
  )
)
const template = computed(() =>
  typeof choice.value === 'object' && 'id' in choice.value ? choice.value : undefined
)
// Resolve local images in a reactive render. The resource cache returns
// a placeholder until the authenticated thumbnail has finished loading.
function thumbnail(item: TemplateChoice) {
  return item.preview && item.source === 'manage' ? imgUrlTrans(item.preview) : item.preview
}
const preview = computed(() => {
  const item = choice.value
  if (typeof item !== 'object') return
  if ('id' in item) return thumbnail(item)
  if (!('picture' in item)) return
  const thumb = document.createElement('canvas')
  thumb.width = 360
  thumb.height = Math.min(440, Math.round((360 * item.picture.height) / item.picture.width))
  thumb.getContext('2d')?.drawImage(item.picture, 0, 0, thumb.width, thumb.height)
  return thumb.toDataURL('image/jpeg', 0.84)
})
function clear() {
  controller?.abort()
  list.value = []
  selected.value = undefined
  query.value = ''
  group.value = ''
  busy.value = false
}
async function browse(source: TemplateChoice['source']) {
  clear()
  active.value = source
  failed.value = false
  busy.value = true
  if (!dialog.value?.open) dialog.value?.showModal()
  controller = new AbortController()
  const { signal } = controller
  try {
    const catalog = await templateCatalog(canvas.value, source === 'manage', signal)
    if (signal.aborted) return
    list.value = catalog.filter(item => item.source === source)
    selected.value = list.value.find(item => item.id === template.value?.id) ?? list.value[0]
  } catch {
    if (!signal.aborted) failed.value = true
  } finally {
    if (!signal.aborted) busy.value = false
  }
}
function useTemplate() {
  if (!selected.value || props.disabled || !filtered.value.includes(selected.value)) return
  props.guide.selectReference(selected.value)
  dialog.value?.close()
}
function mode(value: ReferenceMode) {
  treatment.value = value
  features.value =
    value === 'palette'
      ? ['colors']
      : allFeatures.filter(key => value === 'layout' || key !== 'layout')
}
function toggle(source: 'match' | 'off') {
  props.guide.selectReference(choice.value === source ? 'off' : source)
}
watch([query, group], () => {
  selected.value = filtered.value[0]
})
watch(
  () => props.disabled,
  value => {
    if (value) dialog.value?.close()
  }
)
onScopeDispose(clear)
</script>

<template>
  <section class="reference">
    <div class="reference-top">
      <strong>{{ t('reference.title') }}</strong>
      <button v-if="typeof choice === 'object'" type="button" @click="guide.removeReference()">
        {{ t('art.remove') }}
      </button>
    </div>
    <div class="choices">
      <button
        type="button"
        data-templates
        :disabled="disabled"
        :aria-pressed="!!template"
        @click="browse(template?.source ?? 'market')"
      >
        {{ t('reference.templates') }}
      </button>
      <button
        type="button"
        data-match
        :disabled="disabled"
        :aria-pressed="choice === 'match'"
        @click="toggle('match')"
      >
        {{ t('reference.match') }}
      </button>
      <button
        type="button"
        data-no-reference
        :disabled="disabled"
        :aria-pressed="choice === 'off'"
        @click="toggle('off')"
      >
        {{ t('reference.off') }}
      </button>
    </div>
    <p v-if="typeof choice === 'string'">{{ t('reference.' + choice + 'Hint') }}</p>
    <div v-if="typeof choice === 'object'" class="selected-template">
      <img v-if="preview" :src="preview" alt="" referrerpolicy="no-referrer" />
      <span>{{ template?.name || t('reference.' + choice.source) }}</span>
    </div>
    <template v-if="typeof choice === 'object' && 'picture' in choice">
      <div class="choices">
        <button
          v-for="item in modes"
          :key="item"
          type="button"
          :aria-pressed="item === treatment"
          :data-mode-choice="item"
          @click="mode(item)"
        >
          {{ t('reference.modes.' + item) }}
        </button>
      </div>
      <div v-if="treatment !== 'palette'" class="features">
        <label v-for="item in allFeatures" :key="item">
          <input
            type="checkbox"
            v-model="features"
            :value="item"
            :disabled="
              (features.length === 1 && features.includes(item)) ||
              (item === 'layout' && treatment !== 'layout')
            "
          />
          {{ t('reference.features.' + item) }}
        </label>
      </div>
    </template>
    <dialog
      ref="dialog"
      class="template-dialog"
      :aria-label="t('reference.templates')"
      @close="clear"
      @keydown.esc.stop
    >
      <div class="dialog-top">
        <strong>{{ t('reference.select') }}</strong>
        <button
          type="button"
          class="close"
          :aria-label="t('planning.cancel')"
          @click="dialog?.close()"
        >
          ×
        </button>
      </div>
      <div class="filters">
        <div class="choices">
          <button
            v-for="source in (['market','manage'] as const)"
            type="button"
            :key="source"
            :aria-pressed="source === active"
            @click="browse(source)"
          >
            {{ t('reference.' + source) }}
          </button>
        </div>
        <select v-model="group" :aria-label="t('reference.category')">
          <option value="">{{ t('reference.category') }}</option>
          <option v-for="name in groups" :key="name" :value="name">{{ name }}</option>
        </select>
        <input
          type="search"
          v-model="query"
          :placeholder="t('reference.search')"
          :aria-label="t('reference.search')"
          @keydown.enter.stop.prevent="useTemplate"
        />
      </div>
      <div v-if="busy || !filtered.length" class="empty" role="status">
        {{ t(busy ? 'reference.loading' : failed ? 'reference.failed' : 'reference.empty') }}
        <button v-if="failed" type="button" @click="browse(active)">
          {{ t('reference.retry') }}
        </button>
      </div>
      <div v-else class="browser">
        <div class="grid" :key="active + group + query">
          <button
            type="button"
            v-for="item in filtered"
            :key="item.id"
            class="option"
            :title="item.name"
            :aria-pressed="item.id === selected?.id"
            :data-template="item.id"
            @click="selected = item"
            @dblclick="useTemplate"
          >
            <img
              v-if="item.preview"
              :src="thumbnail(item)"
              loading="lazy"
              referrerpolicy="no-referrer"
              alt=""
            />
            <span>{{ item.name }}</span>
          </button>
        </div>
        <div v-if="selected" class="large-preview">
          <img
            v-if="selected.preview"
            :key="selected.id"
            :src="thumbnail(selected)"
            fetchpriority="high"
            referrerpolicy="no-referrer"
            :alt="selected.name"
          />
          <strong>{{ selected.name }}</strong>
          <span>{{ selected.category }}</span>
        </div>
      </div>
      <div class="actions">
        <span>{{ t('reference.dataHint') }}</span>
        <button type="button" @click="dialog?.close()">{{ t('planning.cancel') }}</button>
        <button
          type="button"
          class="confirm"
          data-use-template
          :disabled="!selected || !filtered.length"
          @click="useTemplate"
        >
          {{ t('reference.use') }}
        </button>
      </div>
    </dialog>
  </section>
</template>
<style lang="less" scoped>
.reference {
  font-size: 13px;
  margin-bottom: 10px;
  border-bottom: 1px solid var(--line);
  padding-bottom: 10px;
  button {
    border: 0;
    background: transparent;
    color: var(--accent);
    font: inherit;
    cursor: pointer;
    padding: 0;
  }
  button:disabled {
    opacity: 0.5;
    cursor: default;
  }
  button:focus-visible {
    outline: 2px solid var(--accent);
    outline-offset: 1px;
  }
  p {
    margin: 5px 0 0;
    color: var(--muted);
    font-size: 12px;
    line-height: 18px;
  }
}
.reference-top,
.dialog-top,
.actions,
.filters,
.selected-template {
  display: flex;
  align-items: center;
  gap: 10px;
}
.reference-top,
.dialog-top {
  justify-content: space-between;
}
.choices {
  display: flex;
  align-items: stretch;
  padding: 3px;
  gap: 3px;
  background: var(--soft);
  border-radius: 7px;
  margin-top: 7px;
  button {
    flex: 1 1 auto;
    min-width: 0;
    font-size: 12px;
    color: var(--text);
    padding: 5px;
    border-radius: 5px;
  }
  button:hover,
  button[aria-pressed='true'] {
    color: var(--accent);
    background: var(--surface);
    box-shadow: 0 1px 4px rgb(0 0 0 / 9%);
  }
}
.features {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px;
  margin-top: 9px;
  font-size: 12px;
  label {
    display: flex;
    align-items: center;
    gap: 6px;
  }
  input {
    margin: 0;
    accent-color: var(--accent);
  }
}
.selected-template {
  margin: 8px 0;
  img {
    width: 68px;
    height: 40px;
    object-fit: cover;
    border-radius: 4px;
  }
  span {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}
.template-dialog {
  position: fixed;
  inset: 0;
  margin: auto;
  padding: 20px;
  width: min(1080px, 94vw);
  height: min(720px, 86vh);
  background: var(--surface);
  color: var(--text);
  border: none;
  border-radius: 14px;
  box-shadow: 0 16px 54px rgb(0 0 0 / 25%);
  box-sizing: border-box;
  &[open] {
    display: flex;
    flex-direction: column;
    gap: 16px;
  }
  &::backdrop {
    background: rgb(6 13 26 / 48%);
  }
  .close {
    font-size: 23px;
    color: var(--muted);
    width: 30px;
    height: 30px;
  }
}
.dialog-top {
  font-size: 17px;
}
.filters {
  flex-wrap: wrap;
  .choices {
    margin: 0;
    margin-right: auto;
  }
  button {
    font-size: 14px;
    padding: 5px 14px;
  }
  input,
  select {
    min-width: 90px;
    max-width: 215px;
    background: var(--surface);
    border-radius: 6px;
    border: 1px solid var(--line);
    padding: 0 10px;
    height: 34px;
    color: var(--text);
    font: inherit;
  }
}
.empty {
  flex: 1;
  align-content: center;
  text-align: center;
  color: var(--muted);
}
.browser {
  min-height: 0;
  display: grid;
  flex: 1;
  grid-template-columns: 47% 1fr;
  gap: 20px;
}
.grid {
  overflow: auto;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(190px, 100%), 1fr));
  gap: 14px;
  padding: 4px 8px 4px 3px;
  align-content: start;
}
.option {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
  text-align: left;
  &.option {
    border-radius: 9px;
    border: 2px solid transparent;
    color: var(--text);
    padding: 5px;
  }
  img {
    width: 100%;
    object-fit: cover;
    aspect-ratio: 16/9;
    border-radius: 4px;
    background: var(--soft);
  }
  span {
    width: 100%;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
  &:hover {
    background: var(--soft);
  }
  &[aria-pressed='true'] {
    color: var(--accent);
    border-color: var(--accent);
    background: var(--active-bg);
  }
}
.large-preview {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  min-width: 0;
  gap: 10px;
  border-radius: 9px;
  padding: 16px;
  background: var(--soft);
  img {
    width: 100%;
    min-height: 0;
    object-fit: contain;
    margin-bottom: 8px;
  }
  span {
    color: var(--muted);
  }
}
.actions {
  flex-wrap: wrap;
  border-top: 1px solid var(--line);
  padding-top: 16px;
  span {
    color: var(--muted);
    margin-right: auto;
  }
  button {
    padding: 7px 15px;
    border-radius: 6px;
    color: var(--text);
  }
  .confirm {
    background: #3370ff;
    color: white;
  }
}
@media (max-width: 720px) {
  .browser {
    grid-template-columns: 1fr;
  }
  .large-preview {
    display: none;
  }
  .grid {
    grid-template-columns: 1fr 1fr;
  }
}
</style>
