<script
  setup
  lang="ts"
  generic="T extends { questionId: string; question: string; answer: string }"
>
import { computed, onBeforeUnmount, onMounted, ref, useId, watch } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import iconAiFilled from '@/assets/svg/icon_ai_filled.svg'
import iconArrowUpOutlined from '@/assets/svg/icon_arrow-up_outlined.svg'
import iconSquareFilled from '@/assets/svg/icon_square_filled.svg'
import { ElInput, ElScrollbar } from 'element-plus-secondary'
import { Icon } from '@/components/icon-custom'
import AssistantAnswer from './AssistantAnswer.vue'

const props = defineProps<{
  title: string
  turns: T[]
  disabled?: boolean
  readonly?: boolean
  workspace?: HTMLElement | null
  editorReserve?: number
  inputTestId?: string
  sendTestId?: string
  stopTestId?: string
  stoppable?: boolean
  sendStatus?: { text: string; detail: string }
}>()
const input = defineModel<string>({ default: '' })
const inputField = ref<InstanceType<typeof ElInput>>()
defineExpose({ focusInput: () => inputField.value?.focus() })
const emit = defineEmits<{
  (event: 'send'): void
  (event: 'send-blocked'): void
  (event: 'stop'): void
  (event: 'resize', width: number): void
}>()
const { t } = useI18n()
const composing = ref(false)
const groups = computed(() => {
  const groups = new Map<string, { turn: T; index: number }[]>()
  props.turns.forEach((turn, index) => {
    const group = groups.get(turn.questionId)
    if (group) group.push({ turn, index })
    else groups.set(turn.questionId, [{ turn, index }])
  })
  return [...groups.values()]
})
const send = () => {
  if (!input.value.trim()) return
  if (props.disabled) emit('send-blocked')
  else emit('send')
}
const canSend = computed(() => !!input.value.trim() && !props.disabled)
const inputAutosize = { minRows: 1, maxRows: 5.4 }
const submitTooltip = computed(() =>
  props.stoppable ? t('ai_conversation.stop') : t('ai_conversation.send_prompt')
)
const keydown = (event: KeyboardEvent) => {
  if (
    event.key !== 'Enter' ||
    event.shiftKey ||
    event.isComposing ||
    composing.value ||
    event.keyCode === 229
  )
    return
  event.preventDefault()
  if (!event.repeat) send()
}
const conversation = ref<InstanceType<typeof ElScrollbar>>()
const conversationContent = ref<HTMLElement>()
const conversationLog = () => conversation.value?.wrapRef as HTMLElement | undefined
let followingLatest = true
let lastScrollTop = 0
const logId = useId()
const locatedQuestion = ref<string>()
let highlightTimer: number | undefined
const questionGroup = (log: HTMLElement, id: string) =>
  log.querySelector<HTMLElement>(`[data-question-id="${CSS.escape(id)}"]`)
const locateQuestion = (id: string) => {
  const log = conversationLog()
  if (!log) return
  const question = questionGroup(log, id)?.querySelector<HTMLElement>('.question')
  if (!question) return
  followingLatest = false
  const top =
    log.scrollTop + question.getBoundingClientRect().top - log.getBoundingClientRect().top - 12
  const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  if (reducedMotion) log.scrollTop = top
  else log.scrollTo({ top, behavior: 'smooth' })
  locatedQuestion.value = id
  window.clearTimeout(highlightTimer)
  highlightTimer = window.setTimeout(() => {
    locatedQuestion.value = undefined
  }, 1600)
}
const latestScrollTop = (log: HTMLElement) => {
  const latest = props.turns.at(-1)
  if (latest && latest.questionId !== groups.value.at(-1)?.[0].turn.questionId) {
    const group = questionGroup(log, latest.questionId)
    if (group) {
      return Math.max(
        0,
        log.scrollTop + group.getBoundingClientRect().bottom - log.getBoundingClientRect().bottom
      )
    }
  }
  return Math.max(0, log.scrollHeight - log.clientHeight)
}
const atLatest = (log: HTMLElement, top: number) => Math.abs(top - log.scrollTop) <= 4
const scrollToLatest = () => {
  const log = conversationLog()
  if (!log) return
  const top = latestScrollTop(log)
  if (!followingLatest && !atLatest(log, top)) return
  followingLatest = true
  log.scrollTop = top
  lastScrollTop = log.scrollTop
}
const onConversationScroll = () => {
  const log = conversationLog()
  // Our own scroll event can arrive after another piece of the answer has rendered.
  if (!log || log.scrollTop === lastScrollTop) return
  lastScrollTop = log.scrollTop
  followingLatest = atLatest(log, latestScrollTop(log))
}
const onDisclosureClick = (event: MouseEvent) => {
  if (
    event.target instanceof Element &&
    event.target.closest('details:not([open]) > summary, [aria-expanded="false"]')
  ) {
    followingLatest = false
  }
}
watch(
  () => props.turns.length,
  () => {
    followingLatest = true
    scrollToLatest()
  },
  { flush: 'post' }
)

const minimum = ref(0)
const maximum = ref(0)
const preferred = ref<number>()
const clamp = (width: number) => Math.min(maximum.value, Math.max(minimum.value, width))
const width = computed(() => clamp(preferred.value ?? minimum.value))
const measure = () => {
  if (!props.workspace) return
  const space = props.workspace.clientWidth
  minimum.value = Math.min(420, Math.round(window.innerWidth * 0.42), space)
  maximum.value = Math.max(minimum.value, space - (props.editorReserve ?? 240))
}
watch(width, size => emit('resize', size))
watch(() => props.editorReserve, measure)
let observer: ResizeObserver | undefined
let conversationObserver: ResizeObserver | undefined
onMounted(() => {
  scrollToLatest()
  conversationObserver = new ResizeObserver(scrollToLatest)
  if (conversationLog()) conversationObserver.observe(conversationLog()!)
  if (conversationContent.value) conversationObserver.observe(conversationContent.value)
  if (props.workspace) {
    measure()
    observer = new ResizeObserver(measure)
    observer.observe(props.workspace)
    window.addEventListener('resize', measure)
  }
})
onBeforeUnmount(() => {
  window.clearTimeout(highlightTimer)
  conversationObserver?.disconnect()
  observer?.disconnect()
  window.removeEventListener('resize', measure)
})

let drag: { id: number; x: number; width: number } | undefined
const startDrag = (event: PointerEvent) => {
  if (!event.isPrimary || event.button !== 0) return
  const grip = event.currentTarget as HTMLElement
  grip.setPointerCapture(event.pointerId)
  drag = { id: event.pointerId, x: event.clientX, width: width.value }
}
const moveDrag = (event: PointerEvent) => {
  if (drag?.id === event.pointerId) resizeTo(drag.width + drag.x - event.clientX)
}
const resizeTo = (size: number) => {
  preferred.value = size <= minimum.value ? undefined : clamp(size)
}
const resizeKey = (event: KeyboardEvent) => {
  const targets: Record<string, number> = {
    ArrowLeft: width.value + 16,
    ArrowRight: width.value - 16,
    Home: minimum.value,
    End: maximum.value
  }
  if (!(event.key in targets)) return
  event.preventDefault()
  resizeTo(targets[event.key])
}
</script>

<template>
  <aside
    class="assistant-panel"
    :aria-label="title"
    :style="width ? { width: width + 'px' } : undefined"
  >
    <div
      v-if="workspace && maximum > minimum"
      class="width-grip"
      role="separator"
      tabindex="0"
      aria-orientation="vertical"
      :aria-label="t('ai_conversation.resize_panel')"
      :aria-controls="logId"
      :aria-valuemin="minimum"
      :aria-valuemax="maximum"
      :aria-valuenow="width"
      @pointerdown="startDrag"
      @pointermove="moveDrag"
      @lostpointercapture="drag = undefined"
      @keydown="resizeKey"
      @dblclick="preferred = undefined"
    ></div>
    <header class="assistant-heading">
      <div class="assistant-heading-title">
        <el-icon class="assistant-heading-icon">
          <Icon name="icon_ai_filled"><iconAiFilled class="svg-icon" /></Icon>
        </el-icon>
        <strong>{{ t('ai_conversation.assistant_title') }}</strong>
      </div>
      <slot name="header-actions" />
    </header>
    <el-scrollbar
      :id="logId"
      ref="conversation"
      class="conversation"
      role="log"
      @scroll="onConversationScroll"
      @click.capture="onDisclosureClick"
    >
      <div v-if="!turns.length" class="assistant-empty">
        <el-icon class="assistant-empty-icon">
          <Icon name="icon_ai_filled"><iconAiFilled class="svg-icon" /></Icon>
        </el-icon>
        <span class="assistant-empty-text">{{ t('ai_conversation.empty_guide') }}</span>
      </div>
      <div ref="conversationContent">
        <article
          v-for="group in groups"
          :key="group[0].turn.questionId"
          :data-question-id="group[0].turn.questionId"
        >
          <p class="question" :class="{ located: locatedQuestion === group[0].turn.questionId }">
            {{ group[0].turn.question }}
          </p>
          <component
            :is="attempt < group.length - 1 ? 'details' : 'div'"
            v-for="({ turn, index }, attempt) in group"
            :key="index"
            class="attempt"
          >
            <summary v-if="attempt < group.length - 1">
              {{ t('ai_conversation.previous_answer') }} <slot name="previous" :turn="turn" />
            </summary>
            <div class="attempt-content">
              <slot name="attempt" :turn="turn" :index="index">
                <AssistantAnswer v-if="turn.answer" :text="turn.answer" />
              </slot>
            </div>
          </component>
        </article>
        <slot name="notice" />
      </div>
    </el-scrollbar>
    <div v-if="$slots.status" class="composer-status">
      <slot name="status" />
    </div>
    <footer class="composer">
      <slot name="reference" :locate-question="locateQuestion" />
      <el-input
        ref="inputField"
        class="composer-input"
        type="textarea"
        :autosize="inputAutosize"
        :data-testid="inputTestId"
        v-model="input"
        :readonly="readonly"
        :aria-label="t('ai_conversation.message')"
        :placeholder="t('ai_conversation.send_shortcut')"
        @compositionstart="composing = true"
        @compositionend="composing = false"
        @keydown="keydown"
      />
      <div class="composer-actions">
        <slot name="draft-action" />
        <small v-if="sendStatus" class="send-hint">
          <el-tooltip :content="sendStatus.detail" :trigger="['hover', 'focus']" placement="top">
            <span class="send-status" role="status" tabindex="0" :aria-label="sendStatus.detail">
              {{ sendStatus.text }}
            </span>
          </el-tooltip>
        </small>
        <slot name="actions" />
        <el-tooltip :content="submitTooltip" placement="top" effect="dark">
          <span class="composer-submit-wrap">
            <button
              type="button"
              class="composer-submit"
              :class="{ active: stoppable || canSend }"
              :disabled="!stoppable && !canSend"
              :data-testid="stoppable ? stopTestId : sendTestId"
              :aria-label="stoppable ? t('ai_conversation.stop') : t('ai_conversation.send')"
              @click="stoppable ? emit('stop') : send()"
            >
              <el-icon>
                <Icon :name="stoppable ? 'icon_square_filled' : 'icon_arrow-up_outlined'">
                  <component
                    :is="stoppable ? iconSquareFilled : iconArrowUpOutlined"
                    class="svg-icon"
                  />
                </Icon>
              </el-icon>
            </button>
          </span>
        </el-tooltip>
      </div>
    </footer>
  </aside>
</template>

<style scoped lang="less">
.assistant-panel {
  position: relative;
  width: min(420px, 42vw);
  height: 100%;
  min-width: 0;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  border-left: 1px solid var(--ed-border-color);
  background: var(--ed-bg-color);
  color: var(--ed-text-color-primary);
  font-size: 14px;
  line-height: 22px;
  text-align: start;

  :deep(pre),
  :deep(code) {
    @codeFontFamily: ui-monospace, SFMono-Regular, Consolas, monospace;
    font: 13px/20px @codeFontFamily;
  }
  :deep(pre) {
    margin: 0;
    overflow: auto;
  }
  :deep(summary) {
    cursor: pointer;
    color: var(--ed-text-color-secondary);
    font-size: 13px;
  }
  :deep(small) {
    font-size: 12px;
    line-height: 18px;
    color: var(--ed-text-color-secondary);
  }
}
.assistant-heading,
.composer-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.assistant-heading {
  flex: none;
  height: 56px;
  box-sizing: border-box;
  padding: 0 16px;
  border-bottom: 1px solid var(--ed-border-color);
  strong {
    font-size: 16px;
    font-weight: 600;
  }
}
.assistant-heading-title {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}
.assistant-heading-icon {
  font-size: 24px;
}
.assistant-empty {
  position: absolute;
  top: min(270px, 50%);
  transform: translateY(-50%);
  left: 0;
  right: 0;
  height: 60px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  pointer-events: none;
}
.assistant-empty-icon {
  font-size: 24px;
}
.assistant-empty-text {
  font-size: 16px;
  font-weight: 400;
  line-height: 24px;
  letter-spacing: 0;
  text-align: center;
}
.conversation {
  container-type: size;
  min-height: 0;
  min-width: 0;
  flex: 1;

  :deep(.ed-scrollbar__wrap) {
    overscroll-behavior: contain;
  }
  :deep(.ed-scrollbar__view) {
    padding: 16px;
    box-sizing: border-box;
  }
}
@container (max-height: 84px) {
  .assistant-empty {
    display: none;
  }
}
article,
.attempt-content {
  display: flex;
  flex-direction: column;
  min-width: 0;
  overflow-wrap: anywhere;
}
article {
  gap: 0;
}
.attempt-content {
  margin-top: 24px;
  gap: 12px;
}
article + article {
  margin-top: 12px;
  padding-top: 16px;
  border-top: 1px solid var(--ed-border-color);
}
.question {
  align-self: flex-end;
  min-height: 52px;
  max-width: 80%;
  box-sizing: border-box;
  padding: 12px;
  margin: 0;
  border-radius: 12px;
  background: #f5f6f7;
  font-weight: 400;
  font-size: 16px;
  line-height: 28px;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.question.located {
  outline: 2px solid var(--ed-color-primary);
  outline-offset: 2px;
}
.attempt[open] > summary {
  margin-bottom: 10px;
}
.composer-status {
  flex: none;
  min-width: 0;
  margin: 0 16px 8px;
  &:empty {
    display: none;
  }
  :deep(p) {
    margin: 0;
  }
}
.composer {
  position: relative;
  flex: none;
  min-width: 0;
  min-height: 92px;
  box-sizing: border-box;
  margin: 0 16px 16px;
  padding: 0;
  border: 1px solid #d9dcdf99;
  border-radius: 16px;
  background: var(--ed-bg-color);
  box-shadow: 0px 6px 24px 0px #1f232914;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.composer-input {
  flex: 1;

  :deep(.ed-textarea) {
    display: block;
  }

  :deep(.ed-textarea__inner) {
    box-sizing: border-box;
    padding: 11px 12px 8px;
    border: none;
    border-radius: 0;
    background: transparent;
    box-shadow: none;
    resize: none;
    overflow-y: auto;
    color: #1f2329;
    font-family: 'PingFang SC', var(--de-custom_font, sans-serif);
    font-weight: 400;
    font-size: 16px;
    line-height: 24px;
    letter-spacing: 0;

    &::placeholder {
      color: #8f959e;
      font-weight: 400;
      font-style: normal;
      font-size: 16px;
      line-height: 24px;
      letter-spacing: 0;
    }
  }
}
.composer-actions {
  justify-content: flex-end;
  padding: 0 12px 11px;
}
.composer-submit-wrap {
  flex: none;
  width: 32px;
  height: 32px;
}
.composer-submit {
  width: 100%;
  height: 100%;
  padding: 0;
  border: none;
  border-radius: 50%;
  background: #bbbfc4;
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: not-allowed;
  transition: background-color 0.2s;

  .ed-icon {
    font-size: 16px;
  }

  &.active {
    background: var(--ed-color-primary, #3370ff);
    cursor: pointer;

    &:hover {
      background: var(--ed-color-primary-light-3);
    }

    &:active {
      background: var(--ed-color-primary-dark-2);
    }
  }
}
.send-hint {
  flex: 1 1 7em;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.send-status {
  color: var(--ed-text-color-regular);
  cursor: help;

  &::before {
    content: '';
    display: inline-block;
    width: 7px;
    height: 7px;
    margin-inline-end: 6px;
    border-radius: 50%;
    background: var(--ed-color-warning);
    vertical-align: 1px;
  }
}
.width-grip {
  position: absolute;
  left: -4px;
  top: 0;
  bottom: 0;
  width: 8px;
  z-index: 1;
  cursor: col-resize;
  touch-action: none;
  user-select: none;

  &:hover,
  &:focus-visible {
    background: var(--ed-color-primary-light-7);
  }
}
</style>
