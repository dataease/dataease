<script setup lang="ts">
import type { PageDirection } from '@/api/visualization/authoringTypes'
import { useI18n } from '@/hooks/web/useI18n'
import AiThinkingIndicator from '@/views/common/ai-visualization/AiThinkingIndicator.vue'
import type { usePageGuidance } from './usePageGuidance'
import AiDesignSample from './AiDesignSample.vue'

const props = defineProps<{
  guide: ReturnType<typeof usePageGuidance>
  labels: ReadonlyMap<string, string>
  selecting: boolean
  hasDraft: boolean
}>()
const emit = defineEmits<{ create: [direction?: PageDirection] }>()
const { t } = useI18n('ai_authoring')
const { directions, pending, error } = props.guide

const fieldSources = (direction: PageDirection) => {
  const groups = new Map<string, string[]>()
  direction.fields.forEach((name, index) => {
    const id = direction.recommendedFields?.[index]?.datasetId || ''
    const fields = groups.get(id) ?? []
    fields.push(name)
    groups.set(id, fields)
  })
  return [...groups]
    .map(([id, fields]) => [props.labels.get(id), fields.join(' · ')].filter(Boolean).join(' — '))
    .join('\n')
}
</script>

<template>
  <div class="directions">
    <button
      data-autocreate
      type="button"
      :disabled="selecting || pending === 'reference'"
      @click="emit('create')"
    >
      <svg width="18" height="18" viewBox="0 0 20 20" fill="currentColor" aria-hidden="true">
        <path
          d="M8 2 10.4 8.6 17 11l-6.6 2.4L8 20l-2.4-6.6L0 11l5.6-2.4zM16 0l1.2 2.8L20 4l-2.8 1.2L16 8l-1.2-2.8L12 4l2.8-1.2z"
        />
      </svg>
      {{ t(hasDraft ? 'planning.fromDraft' : 'planning.free') }}
      <span v-if="!hasDraft">{{ t('planning.freeHint') }}</span>
    </button>
    <div class="heading">
      <strong>{{ t('planning.directions') }}</strong>
      <button
        v-if="!pending && !selecting"
        data-refresh
        type="button"
        @click="guide.recommend(true)"
      >
        {{ t(directions.length ? 'planning.refresh' : 'planning.recommend') }}
      </button>
    </div>
    <AiThinkingIndicator
      v-if="selecting || pending === 'recommend'"
      role="status"
      :label="t(selecting ? 'chat.checkingFields' : 'planning.looking')"
    />
    <span v-else-if="error === 'recommend'" role="status">{{ t('planning.noAdvice') }}</span>
    <button
      v-for="item in directions"
      :key="item.title"
      class="direction"
      :disabled="selecting || pending === 'reference'"
      type="button"
      @click="emit('create', item)"
    >
      <span class="mini"><AiDesignSample :recipe="item" /></span>
      <span class="description">
        <strong>{{ item.title }}</strong>
        <span>{{ item.focus }}</span>
        <small :title="fieldSources(item)">{{ item.fields.join(' · ') }}</small>
      </span>
    </button>
  </div>
</template>

<style lang="less" scoped>
.directions {
  display: grid;
  width: 100%;
  gap: 10px;
  grid-template-columns: minmax(0, 1fr);
  color: var(--muted);
  font-size: 13px;
  button {
    color: var(--text);
    font: inherit;
    cursor: pointer;
    border: 0;
    text-align: start;
    background: transparent;
    padding: 0;
    &:disabled {
      opacity: 0.6;
      cursor: default;
    }
    &:focus-visible {
      outline: 2px solid var(--accent);
    }
  }
  strong {
    font-weight: 600;
    color: var(--text);
    font-size: 14px;
  }
  .heading {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin: 6px 0 0;
    button {
      color: var(--accent);
    }
  }
  button[data-autocreate],
  .direction {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 12px;
    border-radius: 12px;
    border: 1px solid var(--line);
    transition-property: background-color, border-color;
    transition-duration: 0.15s;
    &:hover:not(:disabled) {
      border-color: var(--accent);
      background-color: var(--notice-bg);
    }
  }
  button[data-autocreate] {
    font-size: 15px;
    font-weight: 600;
    color: var(--accent);
    background: var(--notice-bg);
    border-color: transparent;
    flex-wrap: wrap;
    span {
      font-size: 12px;
      font-weight: 400;
      color: var(--muted);
      margin-inline-start: auto;
    }
  }
  .mini {
    width: 23%;
    flex-shrink: 0;
  }
  .description {
    display: grid;
    gap: 4px;
    min-width: 0;
    line-height: 1.5;
    color: var(--muted);
    overflow-wrap: anywhere;
    small {
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
      font-size: 12px;
      color: var(--muted);
    }
  }
}
</style>
