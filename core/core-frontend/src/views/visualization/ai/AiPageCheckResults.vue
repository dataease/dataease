<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import type {
  AuthoringReadingSuggestion,
  AuthoringCheckFocus
} from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { Issue } from './editorAuthoring'

const props = withDefaults(
  defineProps<{
    issues: Issue[]
    suggestions?: AuthoringReadingSuggestion[]
    titles: Record<string, string>
    focus?: AuthoringCheckFocus
    selected: string[]
    previews: {
      id: string
      title: string
      canvas?: NativeCanvasSnapshot
      rows: { label: string; before: string; after: string }[]
    }[]
    stale?: boolean
    busy?: boolean
    canPublish?: boolean
    canvasType: 'dashboard' | 'dataV'
  }>(),
  { canPublish: undefined }
)
const emit = defineEmits<{
  toggle: [issue: Issue]
  locate: [id: string]
  configure: [id: string]
  apply: []
  recheck: []
  publish: []
}>()
const { t } = useI18n('ai_authoring')
const key = (issue: Issue) => issue.reason + '-' + issue.id
const topics: Record<string, string[]> = {
  font: ['small'],
  unit: ['unit'],
  data: ['source', 'fields', 'binding', 'emptyQuery', 'catalog'],
  layout: ['bounds'],
  style: ['small', 'title', 'colors']
}
const focused = computed(() => {
  const reasons = topics[props.focus || 'all']
  return props.issues.filter(i => !reasons || reasons.includes(i.reason))
})
const actionable = computed(() => focused.value.filter(i => i.kind !== 'unchecked'))
const readings = computed(() => {
  const byIssue = new Map<string, AuthoringReadingSuggestion[]>()
  const independent: AuthoringReadingSuggestion[] = []
  for (const note of props.suggestions || []) {
    const reason = note.basis === 'visibleTitle' ? 'title' : note.basis
    const issue = actionable.value.find(i => i.id === note.componentId && i.reason === reason)
    if (issue) {
      const id = key(issue)
      byIssue.set(id, [...(byIssue.get(id) || []), note])
    } else independent.push(note)
  }
  return { byIssue, independent }
})
const required = computed(() => props.issues.filter(i => i.kind === 'required').length)
const unchecked = computed(() => props.issues.filter(i => i.kind === 'unchecked'))
</script>

<template>
  <div class="check-results">
    <p v-if="stale" role="status" class="stale">{{ t('outdated') }}</p>
    <div class="counts" aria-live="polite">
      <strong>{{ t('review.required_count', { n: required }) }}</strong>
      <span>{{
        t('review.suggestion_count', {
          n: issues.filter(i => i.kind === 'recommended').length + readings.independent.length
        })
      }}</span>
    </div>
    <p v-if="focus && focus !== 'all'" class="scope">
      {{ t('review.focused', { scope: t('review.scope_' + focus) }) }}
    </p>
    <p v-if="!actionable.length && !readings.independent.length" role="status">
      {{ t('editor.no_issue') }}
    </p>
    <article v-for="issue in actionable" :key="key(issue)" class="finding" :class="issue.kind">
      <div class="finding-title">
        <span class="severity">{{ t('editor.' + issue.kind) }}</span>
        <strong>{{ t('review.title_' + issue.reason) }}</strong>
      </div>
      <p>{{ t('editor.' + issue.reason, { size: issue.size }) }}</p>
      <p>{{ t('review.impact_' + issue.reason) }}</p>
      <details v-if="readings.byIssue.has(key(issue))" class="reading-note">
        <summary>{{ t('review.reading') }}</summary>
        <template
          v-for="note in readings.byIssue.get(key(issue))"
          :key="note.componentId + note.basis"
        >
          <p>{{ note.reason }}</p>
          <p>{{ note.impact }}</p>
          <p>{{ note.action }}</p>
        </template>
      </details>
      <div v-if="issue.id" class="links">
        <button type="button" :disabled="stale" @click="emit('locate', issue.id)">
          {{ t('editor.locate') }} ·
          {{
            [...(issue.layerNames || []), issue.title || titles[issue.id]]
              .filter(Boolean)
              .join(' / ')
          }}
        </button>
        <button
          v-if="
            (issue.kind === 'required' || issue.reason === 'emptyQuery') && canPublish !== undefined
          "
          type="button"
          :disabled="stale"
          @click="emit('configure', issue.id)"
        >
          {{ t('review.configure') }}
        </button>
      </div>
      <label v-if="issue.fix" class="fix">
        <input
          type="checkbox"
          :aria-label="
            [t('review.adopt'), issue.title || titles[issue.id], t('review.title_' + issue.reason)]
              .filter(Boolean)
              .join(' · ')
          "
          :checked="selected.includes(key(issue))"
          :disabled="stale || busy || issue.locked"
          @change="emit('toggle', issue)"
        />
        {{ t('review.adopt') }}
      </label>
      <small v-else-if="issue.locked">{{ t('review.locked') }}</small>
    </article>
    <article
      v-for="(note, idx) in readings.independent"
      :key="note.componentId + '-' + idx"
      class="finding"
    >
      <div class="finding-title">
        <span class="severity">{{ t('review.reading') }}</span
        ><strong>{{ titles[note.componentId] }}</strong>
      </div>
      <p>{{ note.reason }}</p>
      <p>{{ note.impact }}</p>
      <p>{{ note.action }}</p>
      <div class="links">
        <button type="button" :disabled="stale" @click="emit('locate', note.componentId)">
          {{ t('editor.locate') }} · {{ titles[note.componentId] }}
        </button>
      </div>
    </article>
    <article v-for="issue in unchecked" :key="key(issue)" class="finding unchecked">
      <div class="finding-title">
        <span class="severity">{{ t('editor.unchecked') }}</span
        ><strong>{{ t('review.title_' + issue.reason) }}</strong>
      </div>
      <p>{{ t('editor.' + issue.reason) }}</p>
    </article>
    <section
      v-if="previews.length && !stale"
      class="repair-preview"
      :aria-label="t('review.preview')"
    >
      <h3>{{ t('review.preview') }}</h3>
      <p>{{ t('review.preview_note') }}</p>
      <article v-for="preview in previews" :key="preview.id">
        <h4>{{ preview.title }}</h4>
        <table>
          <thead>
            <tr>
              <th>{{ t('review.config') }}</th>
              <th>{{ t('editor.before') }}</th>
              <th>{{ t('editor.after') }}</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(row, i) in preview.rows" :key="i">
              <td>{{ row.label }}</td>
              <td>{{ row.before }}</td>
              <td>{{ row.after }}</td>
            </tr>
          </tbody>
        </table>
        <slot name="preview" :preview="preview" />
      </article>
    </section>
    <div class="check-actions">
      <button type="button" class="btn" :disabled="busy" @click="emit('recheck')">
        {{ t('review.recheck') }}
      </button>
      <button
        type="button"
        class="btn"
        :disabled="busy || stale || !previews.length"
        @click="emit('apply')"
      >
        {{ t('review.apply') }}
      </button>
      <button
        v-if="canPublish !== undefined"
        type="button"
        class="btn primary"
        :disabled="busy || stale || !canPublish || required > 0"
        @click="emit('publish')"
      >
        {{ t('review.publish') }}
      </button>
    </div>
  </div>
</template>

<style scoped lang="less">
.check-results {
  display: grid;
  gap: 10px;
  color: var(--text);
  font-size: 13px;
}
.counts,
.links,
.finding-title,
.check-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.counts {
  justify-content: space-between;
}
.repair-preview {
  border: 1px solid var(--line);
  border-radius: 6px;
  padding: 10px 12px;
}
.finding {
  border-top: 1px solid var(--line);
  padding: 10px 0 2px;
}
.reading-note {
  color: var(--muted);
  margin: 6px 0;
}
.reading-note summary {
  cursor: pointer;
}
.recommended .severity {
  color: var(--ed-color-warning-dark-2, #925800);
  background: var(--ed-color-warning-light-9, #fff5e5);
}
.unchecked .severity {
  background: var(--surface);
}
.finding p,
.repair-preview p,
.scope {
  color: var(--muted);
  margin: 5px 0;
  line-height: 1.6;
  overflow-wrap: anywhere;
}
.severity {
  border-radius: 3px;
  padding: 2px 5px;
  color: var(--accent);
  background: var(--notice-bg);
  font-size: 11px;
}
.required .severity,
.stale {
  color: var(--ed-color-danger, #c03838);
}
.unchecked .severity {
  color: var(--muted);
}
.links button {
  border: 0;
  background: transparent;
  color: var(--accent);
  padding: 2px 0;
  cursor: pointer;
  font: inherit;
}
.fix {
  display: flex;
  align-items: center;
  gap: 5px;
  margin-top: 6px;
  cursor: pointer;
}
.repair-preview h3,
.repair-preview h4 {
  margin: 6px 0;
}
.repair-preview table {
  width: 100%;
  margin: 8px 0;
  border-collapse: collapse;
  font-size: 12px;
  table-layout: fixed;
}
.repair-preview th,
.repair-preview td {
  border-bottom: 1px solid var(--line);
  text-align: left;
  padding: 5px;
  overflow-wrap: anywhere;
}
.check-actions {
  border-top: 1px solid var(--line);
  padding-top: 9px;
}
.check-actions button {
  padding: 5px 9px;
  border-radius: 4px;
  font: inherit;
  background: transparent;
  border: 1px solid var(--line);
  color: inherit;
  cursor: pointer;
}
.check-actions .primary {
  background: var(--accent);
  color: white;
}
button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
</style>
