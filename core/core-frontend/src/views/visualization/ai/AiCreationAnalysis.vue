<script setup lang="ts">
import type { AuthoringAnalysis } from '@/api/visualization/authoringTypes'
import { useI18n } from '@/hooks/web/useI18n'
import { periodLabel } from './authoringChartOptions'

defineProps<{ analysis: AuthoringAnalysis }>()
const { t } = useI18n('ai_authoring')

type Source = AuthoringAnalysis['sources'][number]

function filterValue({ operator, values }: Source['filters'][number]) {
  if (operator === 'period') return periodLabel(values[0])
  if (operator === 'latest') return t('latest')
  if (operator === 'latestComplete') return t('analysis.latestYear', { year: values[0] })
  return values.join(' / ')
}

function scope(source: Source) {
  const filters = source.filters.map(filter => {
    const { name, operator } = filter
    const excluded = operator === 'not_eq' || operator === 'not_in'
    const relation = excluded ? '≠' : operator === 'between' ? '↔' : '='
    return [name, relation, filterValue(filter)].join(' ')
  })
  return [source.dataset, ...filters].join(' · ')
}

function offsets(source: Source) {
  return source.change?.contributions.some(row => row.share?.startsWith('-'))
}

// Retain large integers and small non-zero changes. The server already converted display units.
function amount(value: string | null, unit = '') {
  if (value == null) return t('analysis.unobserved')
  const n = Number(value)
  if (Math.abs(n) >= 1e12 || (n !== 0 && Math.abs(n) < 0.01)) return value + unit
  return n.toLocaleString(undefined, { maximumFractionDigits: 2 }) + unit
}

function changeLabel(value: string, unit: string) {
  if (value === '0') return t('analysis.flat')
  const down = value.startsWith('-')
  return [
    t(down ? 'analysis.decreased' : 'analysis.increased'),
    amount(down ? value.slice(1) : value, unit === '%' ? t('analysis.points') : unit)
  ].join(' ')
}
</script>

<template>
  <section class="analysis-report">
    <header>{{ t('analysis.title') }}</header>
    <section v-for="(source, index) in analysis.sources" :key="index" class="source">
      <div class="scope">{{ scope(source) }}</div>
      <template v-if="source.change">
        <div class="period">
          {{ source.timeField }} · {{ source.change.from }} → {{ source.change.to }} ·
          {{ source.change.metric }}
        </div>
        <div class="change">
          {{ amount(source.change.before, source.change.unit) }} →
          {{ amount(source.change.after, source.change.unit) }}
          <strong>
            {{ changeLabel(source.change.difference, source.change.unit) }}
            <template v-if="source.change.percent != null && source.change.difference !== '0'">
              ({{ amount(source.change.percent, '%') }})
            </template>
          </strong>
        </div>
        <div v-if="source.change.contributions.length" class="group-heading">
          {{
            t(
              source.change.contributions[0].share == null
                ? 'analysis.balanced'
                : 'analysis.drivers'
            )
          }}
        </div>
        <div v-if="offsets(source)" class="scope">{{ t('analysis.offsets') }}</div>
        <div v-for="(row, id) in source.change.contributions" :key="id" class="contribution">
          <strong>{{ row.dimension }} · {{ row.member }}</strong>
          {{ changeLabel(row.difference, source.change.unit) }}
          <div class="scope">
            {{ amount(row.before, source.change.unit) }} →
            {{ amount(row.after, source.change.unit) }}
            <template v-if="row.share != null">
              · {{ t('analysis.share', { rate: amount(row.share) }) }}</template
            >
          </div>
        </div>
      </template>
      <div v-if="source.leaders.length && source.change" class="group-heading">
        {{ t('analysis.allPeriods') }}
      </div>
      <div v-for="(row, n) in source.leaders" :key="n" class="contribution">
        <strong>{{ row.dimension }} · {{ row.member }}</strong>
        {{ row.metric }}{{ t(row.tied ? 'analysis.tied' : 'analysis.highest') }}
        {{ amount(row.value, row.unit) }}
        <div v-if="row.share != null" class="scope">
          {{ t('analysis.portion', { rate: amount(row.share) }) }}
        </div>
      </div>
      <div v-for="(metric, n) in source.metrics.slice(0, 4)" :key="n" class="metric">
        <span>{{ metric.name }} · {{ t('analysis.' + metric.aggregation) }}</span>
        <b>{{ amount(metric.value, metric.unit) }}</b>
      </div>
      <details v-if="source.metrics.length > 4">
        <summary>{{ t('analysis.moreMetrics', { count: source.metrics.length - 4 }) }}</summary>
        <div v-for="(metric, n) in source.metrics.slice(4)" :key="n" class="metric">
          <span>{{ metric.name }} · {{ t('analysis.' + metric.aggregation) }}</span>
          <b>{{ amount(metric.value, metric.unit) }}</b>
        </div>
      </details>
      <div v-for="reason in source.limitations" :key="reason" class="scope">
        {{ t('analysis.' + reason) }}
      </div>
      <details v-if="source.rows != null || source.fields.length">
        <summary>{{ t('analysis.details') }}</summary>
        <div v-if="source.rows != null">{{ t('analysis.rows', { count: source.rows }) }}</div>
        <div v-if="source.earliest">
          {{ t('analysis.period') }} · {{ source.timeField }} · {{ source.earliest }} →
          {{ source.latest }}
        </div>
        <template v-for="(field, n) in source.fields" :key="n">
          <div v-if="field.distinctValues != null">
            {{ t('analysis.members', { name: field.name, count: field.distinctValues }) }}
          </div>
          <div v-if="field.missing != null && field.missing !== '0'">
            {{ t('analysis.field', { name: field.name, count: field.missing }) }}
          </div>
        </template>
        <div v-if="source.fields.length && source.fields.every(f => f.missing === '0')">
          {{
            t('analysis.noMissing', {
              names: source.fields.map(f => f.name).join(t('editor.list_separator'))
            })
          }}
        </div>
        <div v-if="source.change?.contributions.length">{{ t('analysis.verify') }}</div>
      </details>
    </section>
    <details v-if="analysis.coverage?.length && (analysis.coverage.length > 1 || analysis.skipped)">
      <summary>{{ t('analysis.coverage') }}</summary>
      <div v-for="(item, key) in analysis.coverage" :key="key" class="scope">
        <strong>{{ item.dataset }}</strong> ·
        {{ t(item.charted ? 'analysis.charted' : 'analysis.notCharted') }} ·
        {{ t('analysis.' + item.status) }}
        <span v-if="item.scopes > 1">（{{ item.verified }} / {{ item.scopes }}）</span>
      </div>
    </details>
    <div v-else-if="analysis.skipped" class="scope">
      {{ t('analysis.skipped', { count: analysis.skipped }) }}
    </div>
    <footer v-if="analysis.reused">{{ t('analysis.reused') }}</footer>
    <footer v-else-if="analysis.queries">
      {{
        t('analysis.read', {
          count: analysis.queries,
          seconds: (analysis.elapsedMillis / 1000).toFixed(2)
        })
      }}
      <div>{{ t('analysis.scope') }}</div>
    </footer>
  </section>
</template>

<style scoped lang="less">
.analysis-report {
  margin: 12px 0;
  padding: 12px;
  border-radius: 10px;
  background: var(--soft);
  color: var(--text);
  font-size: 13px;
  line-height: 1.6;
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;

  header,
  strong,
  b {
    font-weight: 600;
  }

  .scope,
  details,
  footer {
    color: var(--muted);
    font-size: 12px;
  }

  .source + .source,
  footer {
    border-top: 1px solid var(--line);
    margin-top: 8px;
    padding-top: 8px;
  }

  .source,
  details,
  .period {
    margin-top: 4px;
  }

  .change strong {
    color: var(--accent);
  }

  .group-heading {
    font-weight: 600;
    margin-top: 8px;
  }

  .contribution {
    padding-left: 8px;
    border-left: 2px solid var(--accent);
    margin: 8px 0;
  }

  .metric,
  .change {
    display: flex;
    justify-content: space-between;
    gap: 0 6px;
    flex-wrap: wrap;
  }

  summary {
    cursor: pointer;
  }
}
</style>
