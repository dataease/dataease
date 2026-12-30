<script setup lang="ts">
import { computed } from 'vue'
import AssistantAnswer from '@/components/assistant/AssistantAnswer.vue'
import { Icon } from '@/components/icon-custom'
import iconRightOutlined12 from '@/assets/svg/icon_right_outlined_12.svg'
import iconLoadingOutlined from '@/assets/svg/icon_loading_outlined_process.svg'
import AssistantToolResult from './AssistantToolResult.vue'
import { useI18n } from '@/hooks/web/useI18n'
import type { AiConversationTool } from '@/api/aiConversation'
import { conversationFailureReason } from './assistantFailure'
import {
  isTableOutsideTask,
  parseToolResult,
  sqlValidationKey,
  toolOutcome,
  type AnswerProcess,
  type ProcessEntry
} from './assistantProcess'

const props = defineProps<{
  process: AnswerProcess
  readonly?: boolean
  elapsed?: string
  status: string
  sessionId?: string
  executionId?: string
}>()
const emit = defineEmits<{
  (event: 'detail-error', error: unknown): void
  (event: 'update:open', open: boolean): void
}>()
const { t } = useI18n()
const tr = (key: string) => t(`ai_conversation.${key}`)
const active = (tool: AiConversationTool) => ['STARTED', 'RUNNING'].includes(tool.status)
const expanded = computed(
  () =>
    props.process.open ??
    (props.status === 'RUNNING' ||
      props.status === 'UNREACHABLE' ||
      props.process.entries.some(item => item.kind === 'tool' && item.open))
)
const finished = computed(() => ['COMPLETED', 'FAILED', 'CANCELLED'].includes(props.status))
const format = (value: unknown) =>
  typeof value === 'string' ? value : JSON.stringify(value, null, 2)
type OutcomeTone = 'neutral' | 'danger'
interface StepOutcome {
  detail?: string
  tag?: { label: string; tone: OutcomeTone }
}
const stepOutcome = (tool: AiConversationTool, error?: string): StepOutcome => {
  if (tool.status === 'SUCCEEDED' && tool.fieldCount != null)
    return { detail: t('ai_conversation.fields_count', { count: tool.fieldCount }) }
  if (active(tool))
    return { tag: { label: tr(props.sessionId ? 'tool_running' : 'incomplete'), tone: 'neutral' } }
  if (tool.status === 'CANCELLED') return { tag: { label: tr('tool_cancelled'), tone: 'neutral' } }
  if (tool.status === 'FAILED')
    return {
      tag: {
        label: tr(error === 'table_outside_task' ? 'table_unconfirmed' : 'tool_failed'),
        tone: 'danger'
      }
    }
  const result = parseToolResult(tool.result)
  if (isTableOutsideTask(result)) return { tag: { label: tr('table_unconfirmed'), tone: 'danger' } }
  const outcome = toolOutcome(tool, result)
  if (tool.name === 'propose_sql') {
    const reason =
      result && typeof result === 'object' && 'reason' in result ? result.reason : undefined
    if (sqlValidationKey(outcome, reason))
      return { tag: { label: tr('suggested_sql'), tone: 'neutral' } }
  }
  switch (outcome) {
    case 'CLARIFY_SEARCH_TERM':
      return { tag: { label: tr('search_needs_business_term'), tone: 'danger' } }
    case 'NO_MATCH':
      return { tag: { label: tr('table_no_match'), tone: 'danger' } }
    case 'INVALID':
    case 'PREVIEW_FAILED':
      return { tag: { label: tr('validation_rejected'), tone: 'danger' } }
    case 'PASS':
    case 'DETAIL_PASS':
      return {}
    case 'NO_PREVIEW_ROWS':
      return { detail: tr('empty_preview') }
    case 'AGGREGATE_PLACEHOLDER':
      return { detail: tr('aggregate_placeholder') }
    case 'CLARIFY_ROLE':
    case 'CLARIFY_FIELD':
      return { tag: { label: tr('validation_clarify'), tone: 'neutral' } }
    default:
      if (['propose_sql', 'propose_calc_field', 'revalidate_current_formula'].includes(tool.name))
        return { tag: { label: tr('validation_unknown'), tone: 'danger' } }
      return {}
  }
}
const actionLabel = (tool: AiConversationTool) => {
  const params = tool.parameters
  const labels: Record<string, [string, string | undefined]> = {
    get_table_fields: ['read_table_fields', params.table],
    get_named_table_fields: ['read_named_fields', params.table],
    find_historical_step: ['find_historical_step', params.subject === '*' ? '' : params.subject],
    revalidate_current_formula: ['validate_formula', undefined],
    propose_calc_field: ['validate_formula_object', params.name || params.expression],
    search_semantics: ['search_registered_tables', params.terms],
    search_registered_tables: ['search_registered_tables', params.terms],
    search_physical_tables: ['search_physical_tables', params.terms],
    list_dialect_topics: ['list_dialect_topics', params.query === '*' ? '' : params.query],
    read_dialect_guide: ['read_dialect_guide', params.topic],
    read_sql_guide: ['read_sql_guide', params.topic],
    read_relations: [
      'read_relations',
      [params.fromTable, params.toTable].filter(Boolean).join(' → ')
    ],
    propose_sql: ['propose_sql', params.sql]
  }
  const label = labels[tool.name]
  const object = (label?.[1] ?? '').replace(/\s+/g, ' ').trim()
  return label
    ? t(`ai_conversation.${label[0]}`, {
        object: object.length > 64 ? object.slice(0, 63) + '…' : object
      }).trim()
    : tool.name
}
const outcomeDetail = (tool: AiConversationTool, error?: string) => stepOutcome(tool, error).detail
const outcomeTag = (tool: AiConversationTool, error?: string) => stepOutcome(tool, error).tag
const toggleTool = (entry: ProcessEntry) => {
  if (entry.kind === 'tool') entry.open = !entry.open
}
</script>

<template>
  <div v-if="process.entries.length" class="assistant-process">
    <button type="button" :aria-expanded="expanded" @click="emit('update:open', !expanded)">
      <el-icon v-if="!finished" class="loading-icon">
        <Icon name="icon_loading_outlined_process"><iconLoadingOutlined class="svg-icon" /></Icon>
      </el-icon>
      <span class="process-label"
        >{{ tr('answer_process') }}<span v-if="elapsed"> · {{ elapsed }}</span></span
      >
      <el-icon class="expand-icon">
        <Icon name="icon_right_outlined_12"><iconRightOutlined12 class="svg-icon" /></Icon>
      </el-icon>
    </button>
    <div class="process-steps" :class="{ expanded }">
      <template v-for="entry in process.entries" :key="entry.sequence + '-' + entry.kind">
        <details
          v-if="entry.kind === 'tool'"
          v-show="expanded"
          class="tool-step"
          :open="entry.open"
        >
          <summary @click.prevent="toggleTool(entry)">
            <span class="tool-step-label">
              <span
                >{{ t('ai_conversation.step_number', { number: entry.tool.stepNumber }) }}：</span
              >
              <strong>{{ actionLabel(entry.tool) }}</strong>
              <span v-if="outcomeDetail(entry.tool, entry.error)" class="tool-step-detail">{{
                outcomeDetail(entry.tool, entry.error)
              }}</span>
              <span
                v-if="outcomeTag(entry.tool, entry.error)"
                class="tool-step-tag"
                :class="`is-${outcomeTag(entry.tool, entry.error)?.tone}`"
                >{{ outcomeTag(entry.tool, entry.error)?.label }}</span
              >
            </span>
            <el-icon class="expand-icon">
              <Icon name="icon_right_outlined_12"><iconRightOutlined12 class="svg-icon" /></Icon>
            </el-icon>
          </summary>
          <dl class="tool-detail">
            <div class="tool-name">
              <dt>{{ tr('tool') }}</dt>
              <dd>
                <code>{{ entry.tool.name }}</code>
              </dd>
            </div>
            <div v-if="Object.keys(entry.tool.parameters).length">
              <dt>{{ tr('tool_parameters') }}</dt>
              <dd class="tool-value">
                <pre>{{ format(entry.tool.parameters) }}</pre>
              </dd>
            </div>
            <div
              class="tool-result"
              v-if="entry.tool.result || (!sessionId && entry.displayedResult)"
            >
              <dt>{{ tr('tool_result') }}</dt>
              <dd class="tool-value">
                <AssistantToolResult :result="entry.tool.result || entry.displayedResult" />
              </dd>
            </div>
            <div
              class="tool-result"
              v-if="entry.tool.resultSequence && sessionId && executionId && expanded && entry.open"
            >
              <dt>{{ tr('tool_result') }}</dt>
              <dd class="tool-value">
                <AssistantToolResult
                  :session-id="sessionId"
                  :execution-id="executionId"
                  :sequence="entry.tool.resultSequence"
                  @loaded="entry.displayedResult = $event"
                  @detail-error="emit('detail-error', $event)"
                />
              </dd>
            </div>
            <div v-if="entry.error">
              <dt>{{ tr('tool_end_reason') }}</dt>
              <dd>
                {{ conversationFailureReason(entry.error) }}
              </dd>
            </div>
          </dl>
        </details>
        <AssistantAnswer v-else-if="entry.text.trim()" :text="entry.text" :readonly="readonly" />
      </template>
    </div>
  </div>
</template>

<style scoped>
.assistant-process {
  display: flex;
  flex-direction: column;
  gap: 8px;
  overflow-wrap: anywhere;
}

summary,
button {
  cursor: pointer;
}

button {
  display: flex;
  align-items: center;
  padding: 0;
  font: inherit;
  font-size: 13px;
  line-height: 22px;
  color: var(--ed-text-color-regular);
  background: transparent;
  border: 0;
}

.loading-icon {
  flex: none;
  margin-right: 8px;
  font-size: 16px;
  animation: process-loading-spin 1s linear infinite;
}

.process-label {
  min-width: 0;
}

@keyframes process-loading-spin {
  from {
    transform: rotate(0deg);
  }

  to {
    transform: rotate(360deg);
  }
}

.expand-icon {
  flex: none;
  margin-left: 8px;
  font-size: 12px;
  transition: transform 0.2s;
}

button[aria-expanded='true'] .expand-icon,
details[open] > summary .expand-icon {
  transform: rotate(90deg);
}

.process-steps {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.process-steps.expanded {
  padding-left: 12px;
  border-left: 2px solid #1f232926;
}

.tool-step {
  margin: 0;
  border-radius: 6px;
}

.tool-step > summary:hover {
  background: var(--ed-fill-color-light);
}

.tool-step > summary {
  display: flex;
  min-height: 22px;
  padding: 0 8px 0 0;
  font-size: 14px;
  line-height: 22px;
  color: #8f959e;
  list-style: none;
  border-radius: inherit;
  box-sizing: border-box;
  align-items: center;
}

.tool-step > summary::-webkit-details-marker {
  display: none;
}

.tool-step-label {
  min-width: 0;
}

.tool-step strong {
  font-weight: 400;
}

.tool-step-detail {
  margin-left: 4px;
}

.tool-step-tag {
  display: inline-block;
  height: 20px;
  padding: 0 6px;
  margin-left: 6px;
  font-size: 12px;
  font-weight: 400;
  line-height: 20px;
  white-space: nowrap;
  vertical-align: middle;
  border-radius: 4px;
  box-sizing: border-box;
}

.tool-step-tag.is-neutral {
  color: #646a73;
  background: #e8e9e9;
}

.tool-step-tag.is-danger {
  color: #d03f3b;
  background: #fddbda;
}

.tool-detail {
  display: grid;
  padding: 4px 10px 10px 0;
  margin: 0;
  gap: 8px;
}

.tool-detail dt {
  font-size: 12px;
  line-height: 18px;
  color: var(--ed-text-color-regular);
}

.tool-detail dd {
  min-width: 0;
  margin: 0;
}

.tool-name {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  align-items: baseline;
  gap: 8px;
}

.tool-result {
  padding: 4px 8px 6px;
  background: var(--ed-fill-color-light);
  border-radius: 12px;
}

.tool-result dt {
  margin-bottom: 8px;
  font-family: 'PingFang SC', sans-serif;
  font-size: 14px;
  font-weight: 500;
  line-height: 22px;
}

.tool-detail .tool-value {
  max-height: 160px;
  padding: 0;
  margin-top: 2px;
  overflow: auto;
  border-radius: 4px;
  box-sizing: border-box;
}

.tool-result .tool-value {
  margin-top: 0;
}

.tool-value :deep(pre) {
  margin: 0;
  color: #1f2329;
  white-space: pre-wrap;
}
</style>
