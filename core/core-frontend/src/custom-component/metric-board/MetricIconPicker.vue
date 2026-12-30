<script setup lang="ts">
import { ref, computed } from 'vue'
import MaterialPickerButton from '@/components/material/MaterialPickerButton.vue'
import { authenticatedImageUrl } from '@/utils/resourceImages'
import { useI18n } from '@/hooks/web/useI18n'
import { symbols } from './symbols'
import type { Decoration } from './model'
const props = defineProps<{
  themes: EditorTheme
  name: string
  icon: Decoration
  image?: string
  color: string
}>()
const emit = defineEmits(['apply'])
const { t } = useI18n()
const tr = (k: string) => t('chart.mb.' + k)
const open = ref(false)

const kind = ref('')
const reference = ref('')
const imageUrl = computed(
  () => props.icon.kind === 'image' && authenticatedImageUrl(props.image || '')
)
const preview = computed(() => authenticatedImageUrl(reference.value))
const canApply = computed(() =>
  kind.value === 'image' ? !!reference.value : !!symbols[kind.value]
)

function pick(key: string, image = '') {
  kind.value = key
  reference.value = image
}
function choose() {
  pick(props.icon.kind, props.icon.kind === 'image' ? props.image : '')
  open.value = true
}
function apply() {
  if (!canApply.value) return
  if (
    kind.value !== props.icon.kind ||
    (kind.value === 'image' && reference.value !== props.image)
  ) {
    emit('apply', kind.value, reference.value || undefined)
  }
  open.value = false
}
defineExpose({ choose })
</script>
<template>
  <div class="mb-symbols">
    <button
      type="button"
      :aria-label="tr('pickIcon') + ' - ' + name"
      :title="tr('pickIcon') + ' - ' + name"
      :style="{ color }"
      @click="choose"
    >
      <img v-if="imageUrl" :src="imageUrl" :alt="tr('image')" /><component
        v-else-if="symbols[icon.kind]"
        :is="symbols[icon.kind]"
      />
    </button>
    <el-button link type="primary" size="small" @click="choose">{{ tr('pickIcon') }}</el-button>
  </div>
  <el-dialog
    destroy-on-close
    v-model="open"
    :title="tr('pickIcon') + ' - ' + name"
    width="440px"
    append-to-body
    :close-on-click-modal="false"
    class="mb-icon-dialog"
    :class="{ 'is-dark': themes === 'dark' }"
    :effect="themes"
  >
    <div class="mb-symbols choices">
      <button
        v-for="(component, key) in symbols"
        :key="key"
        type="button"
        :title="tr(key)"
        :aria-pressed="kind === key"
        @click="pick(key)"
      >
        <component :is="component" />
      </button>
    </div>
    <div class="picture">
      <img v-if="preview" :src="preview" :alt="tr('image')" />
      <material-picker-button
        v-if="open"
        :themes="themes"
        @select="value => pick('image', value)"
      />
    </div>
    <template #footer>
      <el-button @click="open = false">{{ t('chart.cancel') }}</el-button>
      <el-button :disabled="!canApply" type="primary" @click="apply">{{
        t('chart.confirm')
      }}</el-button>
    </template>
  </el-dialog>
</template>
<style scoped lang="less">
.mb-symbols,
.picture {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}
.mb-symbols {
  button:not(.ed-button) {
    border-radius: 4px;
    border: 1px solid var(--ed-border-color);
    background: none;
    color: inherit;
    min-width: 30px;
    font-size: 12px;
    height: 30px;
    display: grid;
    place-items: center;
    padding: 0;
    cursor: pointer;
    &:hover,
    &[aria-pressed='true'] {
      color: var(--ed-color-primary);
      border-color: var(--ed-color-primary);
    }
  }
  button:not(.ed-button) > span {
    padding: 0 4px;
    line-height: 14px;
  }
  svg,
  img {
    width: 20px;
    height: 20px;
    object-fit: contain;
  }
  &.choices button {
    width: 36px;
    height: 36px;
  }
}
.picture:not(:empty) {
  margin-top: 18px;
  img {
    width: 42px;
    height: 42px;
    object-fit: contain;
  }
}
</style>
