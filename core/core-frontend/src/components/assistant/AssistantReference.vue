<script setup lang="ts">
import { ref, useId } from 'vue'
import iconCloseOutlined from '@/assets/svg/icon_close_outlined.svg'
import iconRightOutlined12 from '@/assets/svg/icon_right_outlined_12.svg'
import { Icon } from '@/components/icon-custom'
import { useI18n } from '@/hooks/web/useI18n'

const props = defineProps<{
  text?: string
  caption: string
  showLabel: string
  hideLabel: string
  origin?: { numberLabel: string; questionId: string }
}>()
const emit = defineEmits<{
  (event: 'locate', questionId: string): void
  (event: 'cancel'): void
}>()
const { t } = useI18n()
const detailId = useId()
const open = ref(false)
const toggle = ref<HTMLButtonElement>()
const closeOnEscape = (event: KeyboardEvent) => {
  if (!open.value) return
  event.stopPropagation()
  open.value = false
  toggle.value?.focus()
}
</script>

<template>
  <div class="assistant-reference" @keydown.esc="closeOnEscape">
    <div class="reference-bar">
      <button
        ref="toggle"
        type="button"
        class="reference-toggle"
        :aria-expanded="open"
        :aria-controls="detailId"
        :aria-label="open ? props.hideLabel : props.showLabel"
        :aria-describedby="detailId + '-caption'"
        :title="props.caption"
        :disabled="!props.text"
        @click="open = !open"
      >
        <span :id="detailId + '-caption'">{{ props.caption }}</span>
        <el-icon v-if="props.text" :class="{ expanded: open }">
          <Icon name="icon_right_outlined_12"><iconRightOutlined12 class="svg-icon" /></Icon>
        </el-icon>
      </button>
      <button
        type="button"
        class="reference-cancel"
        :aria-label="t('ai_conversation.cancel_reference')"
        :title="t('ai_conversation.cancel_reference')"
        @click="emit('cancel')"
      >
        <el-icon>
          <Icon name="icon_close_outlined"><iconCloseOutlined class="svg-icon" /></Icon>
        </el-icon>
      </button>
    </div>
    <div v-if="open && props.text" :id="detailId" class="reference-detail">
      <button
        v-if="props.origin"
        type="button"
        class="reference-origin"
        @click="emit('locate', props.origin.questionId)"
      >
        {{ t('ai_conversation.locate_question', { suggestion: props.origin.numberLabel }) }}
      </button>
      <pre tabindex="0">{{ props.text }}</pre>
    </div>
  </div>
</template>

<style scoped lang="less">
.assistant-reference {
  min-width: 0;
  margin: 10px 12px 0;
  padding: 2px 4px 2px 8px;
  border-left: 3px solid var(--ed-color-primary);
  border-radius: 4px;
  color: var(--ed-text-color-primary);
  background: color-mix(in srgb, var(--ed-text-color-primary) 5%, var(--ed-bg-color));
}
button {
  display: flex;
  align-items: center;
  padding: 0;
  border: 0;
  font-size: 13px;
  line-height: 20px;
  color: inherit;
  background: transparent;
  cursor: pointer;
  &:hover,
  &:focus-visible {
    color: var(--ed-color-primary);
  }
}
.reference-bar {
  display: flex;
  align-items: center;
  gap: 6px;
}
.reference-toggle {
  flex: 1;
  min-width: 0;
  height: 26px;
  gap: 6px;
  span {
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  &:disabled {
    color: inherit;
    cursor: default;
  }
  .expanded {
    transform: rotate(90deg);
  }
}
.reference-cancel {
  flex: none;
  justify-content: center;
  width: 26px;
  height: 26px;
  color: var(--ed-text-color-regular);
}
.reference-detail {
  padding: 4px 4px 6px 0;
  .reference-origin {
    color: var(--ed-color-primary);
    text-decoration: underline;
    margin-bottom: 4px;
  }
  pre {
    overflow: auto;
    max-height: min(120px, 18vh);
    white-space: pre;
    overscroll-behavior: contain;
  }
}
</style>
