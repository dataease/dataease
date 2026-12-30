<script setup lang="ts">
import { trendGrains } from './model'
import { ref } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import WarningIcon from '@/assets/svg/icon_warning_filled.svg'

export interface TrendLimit {
  grain?: keyof typeof trendGrains
  groupCount: number
  metricCount: number
  cellCount: number
  limit: number
}

defineProps<{
  message: string
  stats?: TrendLimit
  dark: boolean
  fontSize: string
}>()
const { t } = useI18n()
const open = ref(false)
const tr = (key: string) => t('chart.mb.' + key)
const atLeast = (value: number) => t('chart.mb.atLeast', { count: value.toLocaleString() })
</script>

<template>
  <div class="mb-warning" :class="{ dark }" :style="{ fontSize }" @click.stop @mousedown.stop>
    <warning-icon class="svg-icon" aria-hidden="true" />
    <span class="mb-warning-label" :title="tr('trendLimit')">{{ tr('trendLimit') }}</span>
    <button type="button" aria-haspopup="dialog" @click="open = true">
      {{ tr('showDetail') }}
    </button>
  </div>
  <el-dialog
    v-model="open"
    :title="tr('trendLimitTitle')"
    width="480px"
    align-center
    close-on-press-escape
    append-to-body
    destroy-on-close
    class="mb-limit-dialog"
    :class="{ 'is-dark': dark }"
    :effect="dark ? 'dark' : 'light'"
  >
    <div class="limit-content" :class="{ dark }" @click.stop>
      <template v-if="stats">
        <p>{{ tr('trendLimitHint') }}</p>
        <dl>
          <dt>{{ tr('trendGrain') }}</dt>
          <dd>{{ tr(trendGrains[stats.grain || 'y_M_d']) }}</dd>
          <dt>{{ tr('trendGroups') }}</dt>
          <dd>{{ atLeast(stats.groupCount) }}</dd>
          <dt>{{ tr('trendMetrics') }}</dt>
          <dd>{{ stats.metricCount.toLocaleString() }}</dd>
          <dt>{{ tr('trendCells') }}</dt>
          <dd class="exceeded">{{ atLeast(stats.cellCount) }}</dd>
          <dt>{{ tr('trendMax') }}</dt>
          <dd>{{ stats.limit.toLocaleString() }}</dd>
        </dl>
        <strong>{{ tr('trendSuggestions') }}</strong>
        <ul>
          <li v-if="stats.grain !== 'y'">{{ tr('adjustGrain') }}</li>
          <li>{{ tr('narrowDates') }}</li>
          <li>{{ tr('reduceMembers') }}</li>
          <li>{{ tr('reduceMetrics') }}</li>
        </ul>
      </template>
      <p v-else>{{ message }}</p>
    </div>
    <template #footer>
      <el-button type="primary" @click.stop="open = false">{{ tr('acknowledge') }}</el-button>
    </template>
  </el-dialog>
</template>

<style scoped lang="less">
:global(.mb-limit-dialog) {
  max-width: calc(100vw - 32px);
}
:global(.mb-limit-dialog.is-dark) {
  --ed-dialog-bg-color: #1a1a1a;
  --ed-bg-color-overlay: #1a1a1a;
  --ed-bg-color: #1a1a1a;
  --ed-text-color-primary: #ebebeb;
  --ed-text-color-regular: #ebebeb;
  --ed-text-color-secondary: #bfc5cf;
  color-scheme: dark;
}
.mb-warning {
  flex: none;
  display: flex;
  align-items: center;
  gap: 0.5em;
  margin: 0.25em 0.5em;
  padding: 0.45em 0.75em;
  border-radius: 4px;
  background: #fff7e6;
  color: #874d00;
  line-height: 1.6;
  white-space: nowrap;
  &.dark {
    color: #ffd591;
    background: #51381c;
  }
  .svg-icon {
    flex: none;
    width: 1.2em;
    height: 1.2em;
    fill: #ff8800;
  }
  .mb-warning-label {
    flex: 1;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  button {
    flex: none;
    border: none;
    background: transparent;
    font: inherit;
    color: inherit;
    padding: 0;
    text-decoration: underline;
    text-underline-offset: 0.2em;
    cursor: pointer;
  }
}
.limit-content {
  max-height: calc(100dvh - 170px);
  overflow: auto;
  line-height: 1.6;
  overflow-wrap: anywhere;
  p,
  dd {
    margin: 0;
  }
  dl {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 8px 12px;
    padding: 14px 16px;
    margin: 16px 0;
    background: #f5f6f7;
    border-radius: 6px;
  }
  dt {
    color: #646a73;
  }
  dd {
    text-align: right;
    font-variant-numeric: tabular-nums;
    font-weight: 500;
  }
  .exceeded {
    font-weight: 600;
    color: #bd5700;
  }
  ul {
    list-style: disc;
    padding-left: 1.3em;
    margin: 6px 0 0;
  }
  li + li {
    margin-top: 4px;
  }
  &.dark {
    color: #e7ebf3;
    dl {
      background: #ffffff0f;
    }
    dt {
      color: #bfc5cf;
    }
    .exceeded {
      color: #ffad53;
    }
  }
}
</style>
