<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { ChatLineSquare, Clock, Files, List, Refresh } from '@element-plus/icons-vue'
import { useI18n } from '@/hooks/web/useI18n'
import type { AiCallLimits } from '@/api/aiService'
import { count, draftLimits, readLimits, switchUnit } from './callLimits'

const props = defineProps<{ limits: AiCallLimits; disabled: boolean }>()
const { t } = useI18n('ai_service.call')
const tabs = [
  {
    name: 'execution',
    groups: [
      {
        name: 'timeouts',
        icon: Clock,
        keys: ['modelIdleTimeoutSeconds', 'interactiveTimeoutSeconds', 'backgroundTimeoutSeconds']
      },
      {
        name: 'requests',
        icon: ChatLineSquare,
        keys: ['maxModelRequests', 'maxInputChars', 'maxOutputTokens']
      }
    ]
  },
  {
    name: 'queue',
    groups: [
      {
        name: 'foreground',
        icon: ChatLineSquare,
        keys: ['interactiveMaxRunning', 'interactiveMaxWaitSeconds']
      },
      {
        name: 'background',
        icon: List,
        keys: ['maxRunning', 'maxWaitSeconds', 'maxQueued', 'maxQueuedPerUser']
      }
    ]
  },
  {
    name: 'retry',
    groups: [
      {
        name: 'retryRules',
        icon: Refresh,
        keys: ['stepRetries', 'attemptRetries', 'initialDelayMillis']
      }
    ]
  },
  {
    name: 'retention',
    groups: [{ name: 'expiry', icon: Files, keys: ['auditDays', 'deliveryDays'] }]
  }
] as const

const active = ref('execution')
const form = ref<HTMLElement>()
const draft = ref(draftLimits(props.limits))
const saved = JSON.stringify(readLimits(draft.value))
const dirty = computed(() => JSON.stringify(readLimits(draft.value)) !== saved)
const pages = computed(() =>
  tabs.map(tab => ({
    ...tab,
    groups: tab.groups.map(group => ({
      ...group,
      fields: group.keys.map(key => ({
        key,
        field: draft.value[key],
        value: count(draft.value[key])
      }))
    }))
  }))
)
function scrollToTop() {
  form.value?.querySelector('.ed-tabs__content')?.scrollTo(0, 0)
}
function restore(defaults: AiCallLimits) {
  draft.value = draftLimits(defaults)
}
function submit() {
  for (const tab of pages.value) {
    const invalid = tab.groups.flatMap(group => group.fields).find(item => item.value === undefined)
    if (!invalid) continue
    active.value = tab.name
    nextTick(() => {
      const row = form.value?.querySelector<HTMLElement>('[data-limit="' + invalid.key + '"]')
      row?.querySelector<HTMLInputElement>('.limit-input input')?.focus({ preventScroll: true })
      row?.scrollIntoView({ block: 'center' })
    })
    return
  }
  return readLimits(draft.value)
}
defineExpose({ dirty, restore, submit })
</script>
<template>
  <div ref="form" class="call-limits">
    <p class="scope">{{ t('scope') }}</p>
    <el-tabs v-model="active" @tab-change="scrollToTop">
      <el-tab-pane v-for="tab in pages" :key="tab.name" :name="tab.name" :label="t(tab.name)">
        <section v-for="group in tab.groups" :key="group.name">
          <h3>
            <el-icon><component :is="group.icon" /></el-icon>{{ t(group.name) }}
          </h3>
          <div
            v-for="{ key, field, value } in group.fields"
            :key="key"
            class="limit"
            :data-limit="key"
          >
            <div>
              <strong>{{ t(key) }}</strong>
              <p :id="'ai-limit-hint-' + key">{{ t(key + 'Hint') }}</p>
            </div>
            <div class="control">
              <el-select
                v-if="field.unit === 'length'"
                v-model="field.follow"
                :disabled="disabled"
                :aria-label="t('mode', { name: t(key) })"
              >
                <el-option :value="true" :label="t('follow')" />
                <el-option :value="false" :label="t('custom')" />
              </el-select>
              <template v-if="!field.follow">
                <el-input
                  v-model="field.text"
                  class="limit-input"
                  :class="{ invalid: value === undefined }"
                  :disabled="disabled"
                  :aria-label="t(key)"
                  :aria-invalid="value === undefined"
                  :aria-describedby="'ai-limit-hint-' + key"
                  :inputmode="field.unit === 'length' ? 'text' : 'decimal'"
                  :placeholder="field.unit === 'length' ? t('example') : ''"
                  @input="field.exact = undefined"
                >
                  <template v-if="field.scale > 1" #append>
                    <el-select
                      :model-value="field.large"
                      :aria-label="t('unit', { name: t(key) })"
                      :disabled="disabled || (value === undefined && field.text.trim() !== '')"
                      @update:model-value="large => switchUnit(field, large)"
                    >
                      <el-option :value="false" :label="t(field.unit)" />
                      <el-option
                        :value="true"
                        :label="t(field.unit === 'seconds' ? 'minutes' : 'seconds')"
                      />
                    </el-select>
                  </template>
                  <template v-else-if="field.unit !== 'length'" #suffix>{{
                    t(field.unit)
                  }}</template>
                </el-input>
                <p v-if="value === undefined" role="alert" class="error">
                  {{
                    field.unit === 'length'
                      ? t('invalidLength')
                      : t('range', { min: field.min, max: field.max, unit: t(field.unit) })
                  }}
                </p>
                <p v-else-if="field.unit === 'length'" aria-live="polite">
                  {{ t(key + 'Count', { count: value.toLocaleString('en-US') }) }}
                </p>
                <p v-else-if="field.large">{{ value }} {{ t(field.unit) }}</p>
              </template>
            </div>
          </div>
          <p v-if="group.name === 'requests'">{{ t('lengthHint') }}</p>
        </section>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>
<style scoped lang="less">
.call-limits {
  display: flex;
  height: 100%;
  min-height: 0;
  flex-direction: column;
  font-size: 14px;
  line-height: 22px;
  overflow-wrap: anywhere;

  :deep(.ed-tabs) {
    display: flex;
    min-height: 0;
    flex-direction: column;
  }

  :deep(.ed-tabs__header) {
    flex: none;
    margin-bottom: 0;
  }

  :deep(.ed-tabs__content) {
    overflow: auto;
    overscroll-behavior: contain;
  }
}

p {
  margin: 4px 0 0;
  font-size: 13px;
  line-height: 20px;
  color: var(--ed-text-color-regular);
}

.scope {
  margin: 0 0 8px;
}

section {
  padding: 18px 0 12px;

  & + section {
    border-top: 1px solid var(--ed-border-color-lighter);
  }
}

h3 {
  display: flex;
  margin: 0 0 4px;
  font-size: 15px;
  font-weight: 600;
  align-items: center;
  gap: 8px;

  .ed-icon {
    color: var(--ed-color-primary);
  }
}

.limit {
  display: grid;
  padding: 12px 2px;
  grid-template-columns: minmax(0, 1fr) 196px;
  gap: 24px;

  strong {
    font-weight: 500;
  }
}

.control {
  min-width: 0;

  > .ed-select {
    width: 100%;
    margin-bottom: 6px;
  }

  :deep(.ed-input-group__append) {
    padding: 0;
  }

  :deep(.ed-input-group__append .ed-select) {
    width: 90px;
    margin: 0;
  }

  .error {
    color: var(--ed-color-danger);
  }

  .invalid :deep(.ed-input__wrapper) {
    box-shadow: 0 0 0 1px var(--ed-color-danger) inset;
  }
}

@media (width <= 520px) {
  // The global tab spacing in index.less uses !important.
  .call-limits :deep(.ed-tabs__item) {
    padding-inline: 7px !important;
    font-size: 13px;
  }

  .limit {
    grid-template-columns: 1fr;
    gap: 8px;
  }
}
</style>
