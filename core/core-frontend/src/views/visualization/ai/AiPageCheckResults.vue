<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import type {
  DashboardGrid,
  AuthoringReadingSuggestion,
  AuthoringCheckFocus
} from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import {
  alternativeInspectionFixes,
  inspectionKey as key,
  layoutDifferenceRows,
  type Issue
} from './inspectionFinding'
import type { InspectionDifferenceRow } from './inspectionPeers'
import InspectionColorSwatches from './InspectionColorSwatches.vue'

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
      grid?: DashboardGrid
      cell?: { width: number; height: number }
      layerId?: string
      focusId?: string
      rows: InspectionDifferenceRow[]
    }[]
    pendingDraft?: boolean
    previewPending?: boolean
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
function toggle(issue: Issue, event: Event) {
  const input = event.target as HTMLInputElement
  input.checked = props.selected.includes(key(issue))
  emit('toggle', issue)
}
function findingTitle(issue: Issue) {
  if (issue.layout?.candidate.kind === 'modelScreen') return t('review.screen_layout_plan')
  if (issue.layout?.candidate.kind === 'modelGrid') return t('review.dashboard_layout_plan')
  return t(
    issue.layout?.candidate.kind === 'fillGrid'
      ? 'review.grid_coverage'
      : 'review.title_' + issue.reason
  )
}
function fixLabel(issue: Issue) {
  const peer = issue.peer
  if (!peer?.comparisonOnly) return t('review.adopt')
  return t(peer.unit ? 'review.match_axis_unit' : 'review.match_style', {
    property: peer.label,
    target: props.titles[issue.id] || issue.title,
    reference: props.titles[peer.referenceIds[0]]
  })
}
const topics: Record<string, string[]> = {
  font: ['small'],
  unit: ['unit', 'peerAxisUnit'],
  data: ['source', 'fields', 'binding', 'emptyQuery', 'catalog'],
  layout: ['bounds', 'peerAlignment', 'modelLayout'],
  style: ['small', 'title', 'colors', 'peerStyle', 'peerStyleDifference', 'peerAxisUnit']
}
const focused = computed(() => {
  const reasons = topics[props.focus || 'all']
  return props.issues.filter(
    i => !reasons || reasons.includes(i.reason) || (props.focus === 'font' && i.peer?.fontSize)
  )
})
const actionable = computed(() => focused.value.filter(i => i.kind !== 'unchecked'))
const recommended = computed(() => actionable.value.filter(i => i.kind === 'recommended'))
const selectableCount = computed(() => recommended.value.filter(i => i.fix && !i.locked).length)
const lockedCount = computed(() => recommended.value.filter(i => i.locked).length)
const manualCount = computed(() => recommended.value.filter(i => !i.locked && !i.fix).length)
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
      <span>{{ t('review.selectable_count', { n: selectableCount }) }}</span>
      <span v-if="lockedCount">{{ t('review.locked_count', { n: lockedCount }) }}</span>
      <span v-if="manualCount">{{ t('review.manual_count', { n: manualCount }) }}</span>
      <span v-if="readings.independent.length">{{
        t('review.reading_count', { n: readings.independent.length })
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
        <span class="severity">{{
          t(
            issue.kind === 'recommended' && issue.locked
              ? 'review.locked_badge'
              : issue.kind === 'recommended' && !issue.fix
              ? 'review.manual'
              : 'editor.' + issue.kind
          )
        }}</span>
        <strong>{{ findingTitle(issue) }}</strong>
      </div>
      <template v-if="issue.layout">
        <p v-if="issue.layout.rightGap">
          {{
            t('review.grid_edge_gap', {
              rows:
                issue.layout.rightGap.startRow === issue.layout.rightGap.endRow
                  ? issue.layout.rightGap.startRow
                  : t('review.grid_range', {
                      start: issue.layout.rightGap.startRow,
                      end: issue.layout.rightGap.endRow
                    }),
              n: issue.layout.rightGap.columns,
              target: titles[issue.layout.rightGap.id]
            })
          }}
        </p>
        <template v-if="issue.layout.suggestion">
          <p>{{ issue.layout.suggestion.reason }}</p>
          <p>{{ issue.layout.suggestion.impact }}</p>
        </template>
        <p v-else-if="!issue.layout.rightGap && issue.layout.candidate.kind === 'fillGrid'">
          {{
            t('review.grid_area_gain', {
              n: issue.layout.candidate.placements.reduce(
                (cells, r, index) =>
                  cells + r.w * r.h - issue.layout.before[index].w * issue.layout.before[index].h,
                0
              )
            })
          }}
        </p>
        <p v-if="actionable.some(other => other.fix && alternativeInspectionFixes(issue, other))">
          {{ t('review.layout_alternative') }}
        </p>
        <div
          v-for="(row, index) in layoutDifferenceRows(issue, titles)"
          :key="issue.layout.before[index].id"
        >
          <div class="links">
            <button
              type="button"
              :disabled="stale || pendingDraft"
              @click="emit('locate', issue.layout.before[index].id)"
            >
              {{ row.label }}
            </button>
          </div>
          <p>{{ t('review.layout_change', { before: row.before, after: row.after }) }}</p>
        </div>
        <div v-if="issue.layout.candidate.references.length" class="links">
          <span>{{ t('review.references') }}</span>
          <button
            v-for="refId in issue.layout.candidate.references"
            :key="refId"
            type="button"
            :disabled="stale || pendingDraft"
            @click="emit('locate', refId)"
          >
            {{ titles[refId] }}
          </button>
        </div>
      </template>
      <template v-else-if="issue.peer">
        <p>
          <strong>{{ titles[issue.id] || issue.title }}</strong> · {{ issue.peer.label }}
        </p>
        <dl v-if="issue.peer.swatches" class="color-comparison">
          <dt>{{ t('review.current_color') }}</dt>
          <dd><InspectionColorSwatches :colors="issue.peer.swatches.before" /></dd>
          <dt>{{ t('review.reference_color') }}</dt>
          <dd><InspectionColorSwatches :colors="issue.peer.swatches.after" /></dd>
        </dl>
        <p v-else>
          {{
            t(issue.peer.comparisonOnly ? 'review.peer_observation' : 'review.peer_difference', {
              before: issue.peer.before,
              after: issue.peer.after
            })
          }}
        </p>
        <p v-if="issue.peer.previewAfter">
          {{ t('review.suggested_value', { value: issue.peer.previewAfter }) }}
        </p>
        <div v-for="detail in issue.peer.details" :key="detail.label">
          <template v-if="detail.swatches">
            {{ detail.label }} · <InspectionColorSwatches :colors="detail.swatches.before" /> →
            <InspectionColorSwatches :colors="detail.swatches.after" />
          </template>
          <template v-else>{{ detail.label }} · {{ detail.before }} → {{ detail.after }}</template>
        </div>
        <p v-if="issue.peer.style?.groupReason">{{ issue.peer.style.groupReason }}</p>
        <p v-if="issue.peer.style">
          {{
            t('review.peer_majority', {
              total: issue.peer.style.sampleCount,
              count: issue.peer.referenceIds.length
            })
          }}
        </p>
        <div class="links">
          <span>{{ t('review.references') }}</span>
          <button
            v-for="id in issue.peer.referenceIds"
            :key="id"
            type="button"
            :disabled="stale || pendingDraft"
            @click="emit('locate', id)"
          >
            {{ titles[id] }}
          </button>
        </div>
        <p v-if="issue.peer.manual && issue.peer.position && !issue.locked">
          {{ t('review.peer_manual') }}
        </p>
      </template>
      <template v-else>
        <template v-if="issue.suggestedTitle">
          <p>{{ titles[issue.id] || issue.title || t('review.empty_title') }}</p>
          <p>{{ t('review.suggested_title') }} · {{ issue.suggestedTitle }}</p>
        </template>
        <p v-else>{{ t('editor.' + issue.reason, { size: issue.size }) }}</p>
        <dl v-if="issue.colors?.length" class="color-comparison">
          <dt>{{ t('review.current_color') }}</dt>
          <dd><InspectionColorSwatches :colors="issue.colors" /></dd>
          <template v-if="issue.suggestedColors?.length">
            <dt>{{ t('review.suggested_palette') }}</dt>
            <dd>
              <InspectionColorSwatches :colors="issue.suggestedColors" />
            </dd>
          </template>
        </dl>
        <p v-if="!issue.suggestedTitle">{{ t('review.impact_' + issue.reason) }}</p>
      </template>
      <p
        v-if="
          !issue.layout &&
          issue.fix &&
          actionable.some(
            other => other.fix && !other.locked && alternativeInspectionFixes(issue, other)
          )
        "
      >
        {{ t(issue.peer?.position ? 'review.layout_alternative' : 'review.style_alternative') }}
      </p>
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
      <div v-if="issue.id && !issue.layout" class="links">
        <button type="button" :disabled="stale || pendingDraft" @click="emit('locate', issue.id)">
          {{ t('editor.locate') }} ·
          {{
            [...(issue.layerNames || []), titles[issue.id] || issue.title]
              .filter(Boolean)
              .join(' / ')
          }}
        </button>
        <button
          v-if="canPublish === true && !issue.locked && (!issue.fix || issue.peer?.unit)"
          type="button"
          :disabled="stale || pendingDraft"
          @click="emit('configure', issue.id)"
        >
          {{ t('review.configure') }}
        </button>
      </div>
      <label v-if="issue.fix" class="fix">
        <input
          type="checkbox"
          :aria-label="
            [
              fixLabel(issue),
              issue.layout
                ? issue.layout.candidate.placements.map(p => titles[p.id]).join(' · ')
                : titles[issue.id] || issue.title,
              findingTitle(issue),
              issue.peer?.label
            ]
              .filter(Boolean)
              .join(' · ')
          "
          :checked="selected.includes(key(issue))"
          :disabled="stale || busy || issue.locked"
          @change="toggle(issue, $event)"
        />
        {{ fixLabel(issue) }}
      </label>
      <small v-else-if="issue.locked">{{ t('review.locked') }}</small>
    </article>
    <article
      v-for="(note, idx) in readings.independent"
      :key="note.componentId + '-' + idx"
      class="finding"
    >
      <div class="finding-title">
        <span class="severity">{{
          t(note.basis === 'layoutGeometry' ? 'review.title_modelLayout' : 'review.reading')
        }}</span
        ><strong>{{ titles[note.componentId] }}</strong>
      </div>
      <p>{{ note.reason }}</p>
      <p>{{ note.impact }}</p>
      <p>{{ note.action }}</p>
      <div class="links">
        <button
          type="button"
          :disabled="stale || pendingDraft"
          @click="emit('locate', note.componentId)"
        >
          {{ t('editor.locate') }} · {{ titles[note.componentId] }}
        </button>
      </div>
    </article>
    <article v-for="issue in unchecked" :key="key(issue)" class="finding unchecked">
      <div class="finding-title">
        <span class="severity">{{ t('editor.unchecked') }}</span
        ><strong>{{ findingTitle(issue) }}</strong>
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
        <h4>{{ preview.title || t('editor.page') }}</h4>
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
              <td>
                <InspectionColorSwatches v-if="row.swatches" :colors="row.swatches.before" />
                <template v-else>{{ row.before }}</template>
              </td>
              <td>
                <InspectionColorSwatches v-if="row.swatches" :colors="row.swatches.after" />
                <template v-else>{{ row.after }}</template>
              </td>
            </tr>
          </tbody>
        </table>
        <slot name="preview" :preview="preview" />
      </article>
    </section>
    <div v-if="!pendingDraft" class="check-actions">
      <button type="button" class="btn" :disabled="busy" @click="emit('recheck')">
        {{ t('review.recheck') }}
      </button>
      <button
        type="button"
        class="btn"
        :disabled="busy || stale || !previews.length || previewPending"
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
.color-comparison {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  align-items: center;
  gap: 4px 8px;
  margin: 6px 0;
  color: var(--muted);
}
.color-comparison dd {
  margin: 0;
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
