<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import ProgressMark from '@/assets/svg/ai-authoring-progress.svg'
import Chevron from '@/assets/svg/icon_right_outlined.svg'
import type { AuthoringProgress } from './authoringProgress'

const props = defineProps<{
  progress: AuthoringProgress
  failed?: boolean
  stopped?: boolean
  sources: string[]
}>()
const { t } = useI18n('ai_authoring')
const now = ref(Date.now())
const expanded = ref(true)
const running = computed(() => !props.progress.ended)
function elapsed(start: number, end?: number) {
  const ms = (end ?? props.progress.ended ?? now.value) - start
  return ms < 1000 ? '<1s' : Math.round(ms / 1000) + 's'
}
watch(
  running,
  (active, _, onCleanup) => {
    expanded.value = active
    if (!active) return
    now.value = Date.now()
    const timer = window.setInterval(() => (now.value = Date.now()), 1000)
    onCleanup(() => clearInterval(timer))
  },
  { immediate: true }
)
const status = computed(() => {
  if (props.stopped) return t('chat.cancelled')
  if (props.failed) return t('chat.failed')
  if (!running.value) return t('chat.finished')
  return t('chat.running')
})
</script>

<template>
  <div class="generation-trace">
    <button
      type="button"
      class="trace-toggle"
      :aria-expanded="expanded"
      :class="{ running }"
      @click="expanded = !expanded"
    >
      <ProgressMark class="trace-icon" aria-hidden="true" />
      <span>{{ status }}</span>
      <span class="trace-duration">{{ elapsed(progress.started) }}</span>
      <Chevron v-if="progress.steps.length" class="trace-chevron" aria-hidden="true" />
    </button>
    <ol v-if="expanded" class="trace-steps">
      <li
        v-for="(step, index) in progress.steps"
        :key="index"
        :class="{ current: running && index === progress.steps.length - 1 }"
      >
        <span>{{ t('chat.steps.' + step.stage) }}</span>
        <span v-if="step.stage === 'query' && progress.total"
          >{{ progress.queried }}/{{ progress.total }}</span
        >
        <span v-if="running && index === progress.steps.length - 1" class="dots" aria-hidden="true"
          ><i></i><i></i><i></i
        ></span>
        <span v-else class="trace-duration">
          {{ elapsed(step.started, progress.steps[index + 1]?.started) }}
        </span>
      </li>
    </ol>
    <p v-if="sources.length" class="trace-sources">
      <span>{{ t('chat.sources') }}</span
      >{{ sources.join(t('editor.list_separator')) }}
    </p>
  </div>
</template>

<style lang="less" scoped>
.generation-trace {
  display: grid;
  gap: 10px;
  margin: 0 0 12px;
  font-size: 14px;
  line-height: 24px;
  color: #646a73;
}

.trace-toggle,
.trace-steps li {
  display: flex;
  align-items: center;
  gap: 8px;
}

.trace-toggle {
  width: fit-content;
  padding: 0;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  cursor: pointer;

  &:hover {
    color: var(--accent);
  }
}

.trace-icon {
  width: 16px;
  height: 16px;
}

.running .trace-icon {
  animation: orbit 2.8s linear infinite;
}

.trace-chevron {
  width: 12px;
  height: 12px;
  fill: currentColor;
  transition: transform 0.16s;
}

[aria-expanded='true'] .trace-chevron {
  transform: rotate(90deg);
}

.trace-duration {
  font-variant-numeric: tabular-nums;
}

.trace-steps {
  display: grid;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
  color: #767d87;

  .trace-duration {
    font-size: 12px;
  }
}

.current {
  color: var(--text);
}

.dots {
  display: inline-flex;
  align-self: center;
  gap: 3px;

  i {
    width: 4px;
    height: 4px;
    border-radius: 50%;
    background: var(--accent);
    animation: pulse 1.2s ease-in-out infinite;

    &:nth-child(2) {
      animation-delay: 0.16s;
    }

    &:nth-child(3) {
      animation-delay: 0.32s;
    }
  }
}

.trace-sources {
  padding-bottom: 12px;
  color: var(--text);
  border-bottom: 1px solid var(--line);
  overflow-wrap: anywhere;

  span {
    color: var(--muted);
    margin-inline-end: 6px;
  }
}

@keyframes orbit {
  to {
    transform: rotate(360deg);
  }
}

@keyframes pulse {
  0%,
  60%,
  100% {
    opacity: 0.35;
  }
  30% {
    opacity: 1;
    transform: translateY(-2px);
  }
}

@media (prefers-reduced-motion: reduce) {
  .running .trace-icon,
  .dots i {
    animation: none;
  }
}
</style>
