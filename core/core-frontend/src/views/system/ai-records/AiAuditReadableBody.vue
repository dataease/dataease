<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, useId } from 'vue'
import DOMPurify from 'dompurify'
import { Marked } from 'marked'
import { useI18n } from '@/hooks/web/useI18n'
import type { AuditBodySection } from './auditBody'
import { useAuditLabels } from './auditLabels'

const props = defineProps<{ sections: AuditBodySection[]; conversation?: boolean }>()
const { t } = useI18n()
const tr = (key: string) => t(`ai_records.${key}`)
const { missing } = useAuditLabels()

const escapeText = (value: string) =>
  value.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
const markdown = new Marked({
  gfm: true,
  breaks: true,
  renderer: {
    html: token => escapeText(token.text),
    image: token => escapeText(token.text)
  }
})
const renderMessage = (value: string) => {
  try {
    return DOMPurify.sanitize(markdown.parse(value, { async: false }), {
      ALLOWED_TAGS: [
        'p',
        'br',
        'strong',
        'em',
        'del',
        'ul',
        'ol',
        'li',
        'blockquote',
        'pre',
        'code',
        'table',
        'thead',
        'tbody',
        'tr',
        'th',
        'td',
        'hr',
        'h1',
        'h2',
        'h3',
        'h4',
        'h5',
        'h6'
      ],
      ALLOWED_ATTR: [],
      ALLOW_DATA_ATTR: false,
      ALLOW_ARIA_ATTR: false
    })
  } catch {
    return ''
  }
}

const bodyId = useId()
const messages = ref<HTMLElement[]>([])
const previewHeight = 132
const longPrompts = reactive(new Set<number>())
const expanded = reactive(new Set<number>())
let observer: ResizeObserver | undefined
onMounted(() => {
  // Measure the full message inside the clipped preview so expanding it does not affect the measurement.
  observer = new ResizeObserver(entries => {
    for (const { target, contentRect } of entries) {
      const index = Number(target.getAttribute('data-prompt'))
      if (contentRect.height > previewHeight) longPrompts.add(index)
      else longPrompts.delete(index)
    }
  })
  for (const message of messages.value) {
    if (message.dataset.prompt != null) observer.observe(message)
  }
})
onBeforeUnmount(() => observer?.disconnect())
const togglePrompt = (index: number) => {
  if (expanded.has(index)) expanded.delete(index)
  else expanded.add(index)
}
const readableBody = computed(() => {
  return props.sections.map(section => ({
    ...section,
    collapsed: section.label === 'parameters',
    preview: section.role === 'system' || section.role === 'developer',
    html:
      section.label === 'message' && section.role !== 'tool' && section.text
        ? renderMessage(section.text)
        : ''
  }))
})
const messageRole = (role: string) =>
  ['system', 'developer', 'user', 'assistant', 'tool'].includes(role)
    ? tr(`evidence_role_${role}`)
    : role
</script>

<template>
  <div
    class="ai-audit-readable"
    role="region"
    :aria-label="tr(conversation ? 'evidence_conversation' : 'evidence_readable')"
  >
    <component
      :is="section.collapsed ? 'details' : 'section'"
      v-for="(section, index) in readableBody"
      :key="index"
      class="ai-audit-readable-section"
    >
      <component :is="section.collapsed ? 'summary' : 'header'" class="ai-audit-readable-heading">
        <component :is="section.collapsed ? 'strong' : 'h4'">
          {{
            section.label === 'message' && section.role
              ? messageRole(section.role)
              : tr(`evidence_section_${section.label}`)
          }}
        </component>
        <span
          v-if="section.role && messageRole(section.role) !== section.role"
          class="ai-audit-readable-detail"
          >{{ section.role }}</span
        >
        <span v-if="section.detail" class="ai-audit-readable-detail">{{ section.detail }}</span>
      </component>
      <div class="ai-audit-section-body">
        <div
          v-if="section.text"
          :id="`${bodyId}-message-${index}`"
          :class="{ 'ai-audit-preview': longPrompts.has(index) && !expanded.has(index) }"
          :style="{ '--preview-height': `${previewHeight}px` }"
        >
          <div ref="messages" :data-prompt="section.preview ? index : undefined">
            <div v-if="section.html" class="ai-audit-markdown" v-html="section.html"></div>
            <pre v-else class="ai-audit-readable-text">{{ section.text }}</pre>
          </div>
        </div>
        <el-button
          v-if="longPrompts.has(index)"
          link
          type="primary"
          class="ai-audit-preview-toggle"
          :aria-controls="`${bodyId}-message-${index}`"
          :aria-expanded="expanded.has(index)"
          @click="togglePrompt(index)"
        >
          {{ tr(expanded.has(index) ? 'evidence_collapse' : 'evidence_expand') }}
        </el-button>
        <p v-if="section.emptyRelations" class="ai-audit-readable-text">
          {{ tr('evidence_relations_empty') }}
        </p>
        <div v-if="section.groups?.length" class="ai-audit-body-groups">
          <component
            :is="group.kind === 'schema' ? 'details' : 'section'"
            v-for="(group, groupIndex) in section.groups"
            :key="groupIndex"
            :open="group.kind === 'schema' && groupIndex === 0 ? true : undefined"
            class="ai-audit-body-group"
          >
            <summary v-if="group.kind === 'schema'">
              <code>{{ group.title }}</code>
              <span class="ai-audit-group-detail">
                {{ t('ai_records.evidence_field_count', { value: group.rows.length }) }}
              </span>
            </summary>
            <header v-else>
              <h5 v-if="group.title">{{ group.title }}</h5>
              <div class="ai-audit-related-tables">
                <code>{{ group.tables[0] }}</code>
                <span aria-hidden="true">↔</span>
                <code>{{ group.tables[1] }}</code>
              </div>
            </header>
            <div class="ai-audit-group-body">
              <p v-if="group.description" class="ai-audit-readable-text">
                {{ group.description }}
              </p>
              <table v-if="group.rows.length" class="ai-audit-body-table">
                <template v-if="group.kind === 'schema'">
                  <thead>
                    <tr>
                      <th scope="col">{{ t('dataset.field_name') }}</th>
                      <th scope="col">{{ t('datasource.field_type') }}</th>
                      <th scope="col">{{ t('datasource.field_description') }}</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="(row, rowIndex) in group.rows" :key="rowIndex">
                      <th scope="row">
                        <code>{{ row.name }}</code>
                      </th>
                      <td>
                        <code>{{ row.type || missing }}</code>
                      </td>
                      <td>{{ row.comment || missing }}</td>
                    </tr>
                  </tbody>
                </template>
                <template v-else>
                  <thead>
                    <tr>
                      <th scope="col">{{ tr('evidence_left_field') }}</th>
                      <th scope="col">{{ tr('evidence_right_field') }}</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="(row, rowIndex) in group.rows" :key="rowIndex">
                      <td>
                        <code>{{ row.left }}</code>
                      </td>
                      <td>
                        <code>{{ row.right }}</code>
                      </td>
                    </tr>
                  </tbody>
                </template>
              </table>
              <dl v-if="group.fields.length" class="ai-audit-body-fields">
                <div v-for="field in group.fields" :key="field.name">
                  <dt>{{ field.name }}</dt>
                  <dd>{{ field.text }}</dd>
                </div>
              </dl>
            </div>
          </component>
        </div>
        <dl v-if="section.fields?.length" class="ai-audit-body-fields">
          <div v-for="field in section.fields" :key="field.name">
            <dt>{{ field.name }}</dt>
            <dd>{{ field.text }}</dd>
          </div>
        </dl>
      </div>
    </component>
  </div>
</template>

<style scoped lang="less">
.ai-audit-readable {
  display: grid;
  gap: 18px;
  min-width: 0;
}

.ai-audit-readable-section {
  min-width: 0;
}

.ai-audit-readable-heading,
.ai-audit-body-group > summary,
.ai-audit-body-group > header {
  overflow-wrap: anywhere;
  color: var(--ed-text-color-primary);
  font-size: 12px;
  line-height: 20px;
}

.ai-audit-readable-heading {
  h4,
  strong {
    display: inline;
    margin: 0;
    font-size: inherit;
    font-weight: 600;
  }
}

summary.ai-audit-readable-heading,
.ai-audit-body-group > summary {
  cursor: pointer;
}

.ai-audit-readable-detail,
.ai-audit-group-detail {
  margin-left: 8px;
  color: var(--ed-text-color-secondary);
  font-size: 12px;
}

.ai-audit-section-body {
  margin-top: 8px;
  padding: 12px 14px;
  border-radius: 4px;
  background: var(--ed-fill-color-light);
  background: color-mix(in srgb, var(--ed-fill-color-light) 55%, var(--ed-bg-color));
  color: var(--ed-text-color-primary);
}

.ai-audit-preview {
  max-height: var(--preview-height);
  overflow: hidden;
  mask-image: linear-gradient(#000 82%, transparent);
}

.ai-audit-preview-toggle {
  margin-top: 6px;
  font-size: 12px;
}

.ai-audit-readable-text {
  margin: 0;
  overflow-wrap: anywhere;
  color: var(--ed-text-color-primary);
  font: inherit;
  font-size: 13px;
  line-height: 22px;
  white-space: pre-wrap;
}

.ai-audit-markdown {
  display: grid;
  gap: 8px;
  overflow-x: auto;
  overflow-wrap: anywhere;
  font-size: 13px;
  line-height: 22px;

  :deep(> *) {
    margin-block: 0;
  }

  :deep(:is(h1, h2, h3, h4, h5, h6)) {
    font-size: 14px;
    font-weight: 600;
  }

  :deep(ul),
  :deep(ol) {
    padding-inline-start: 20px;
  }

  :deep(code) {
    font-family: monospace;
    font-size: 0.95em;
  }

  :deep(pre) {
    padding: 8px 10px;
    border-radius: 6px;
    background: var(--ed-fill-color-light);
    white-space: pre-wrap;
  }
}

.ai-audit-body-groups {
  display: grid;
  gap: 12px;
}

.ai-audit-body-group {
  min-width: 0;

  & + & {
    padding-top: 12px;
    border-top: 1px solid var(--ed-border-color-light);
  }

  h5 {
    margin: 0;
    color: var(--ed-text-color-primary);
    font-size: 13px;
    font-weight: 600;
  }
}

.ai-audit-group-body {
  display: grid;
  gap: 8px;
  margin-top: 8px;
}

.ai-audit-related-tables {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 8px;
}

.ai-audit-body-table {
  width: 100%;
  border-collapse: collapse;
  table-layout: fixed;
  font-size: 13px;
  text-align: left;

  th,
  td {
    padding: 5px 8px;
    border-bottom: 1px solid var(--ed-border-color-lighter);
    overflow-wrap: anywhere;
  }

  thead {
    background: var(--ed-fill-color);
    color: var(--ed-text-color-regular);
  }

  tbody th {
    font-weight: 400;
  }
}

.ai-audit-body-fields {
  display: grid;
  margin: 0;
  font-size: 13px;

  .ai-audit-body-groups + & {
    margin-top: 8px;
  }

  div {
    display: grid;
    grid-template-columns: minmax(0, 132px) minmax(0, 1fr);
    gap: 4px 12px;
    padding: 7px 0;
    overflow-wrap: anywhere;
    line-height: 20px;

    & + div {
      border-top: 1px solid var(--ed-border-color-light);
    }
  }

  dt {
    color: var(--ed-text-color-secondary);
    font-family: monospace;
  }

  dd {
    margin: 0;
    color: var(--ed-text-color-primary);
    white-space: pre-wrap;
  }
}

@media (width <= 600px) {
  .ai-audit-body-fields div {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
