<script setup lang="ts">
import { useI18n } from '@/hooks/web/useI18n'
import dvAi from '@/assets/svg/dv-ai.svg'
import iconLine from '@/assets/svg/icon_chart-line.svg'
import iconTable from '@/assets/svg/chart-table.svg'
const props = defineProps<{
  purpose: string
  layout: string
  theme: string
  busy: boolean
  folders: { id: string; name: string }[]
  pid: string
}>()
const emit = defineEmits<{
  'update:purpose': [string]
  'update:layout': [string]
  'update:theme': [string]
  'update:pid': [string]
}>()
const { t } = useI18n('ai_authoring')
const { t: translate } = useI18n()
const examples = [
  { key: 'sales', icon: iconLine },
  { key: 'multi', icon: iconTable },
  { key: 'many', icon: dvAi }
]
</script>
<template>
  <div class="purpose-step">
    <div class="form">
      <label
        >{{ t('goal') }} <span aria-hidden="true">*</span>
        <el-input
          :aria-label="t('goal')"
          :model-value="purpose"
          type="textarea"
          :rows="6"
          :maxlength="1000"
          show-word-limit
          :disabled="busy"
          :placeholder="t('placeholder')"
          @update:model-value="emit('update:purpose', $event)"
        />
      </label>
      <p>{{ t('purpose_hint') }}</p>
      <h4>{{ t('settings') }}</h4>
      <div class="field-pair">
        <label
          >{{ t('layout')
          }}<el-select
            :model-value="layout"
            :disabled="busy"
            @change="emit('update:layout', $event)"
            ><el-option
              v-for="l in ['auto', 'overview', 'comparison']"
              :key="l"
              :value="l"
              :label="t(l)" /></el-select
        ></label>
        <label
          >{{ t('theme')
          }}<el-select :model-value="theme" :disabled="busy" @change="emit('update:theme', $event)"
            ><el-option
              v-for="v in ['auto', 'light', 'dark', 'business', 'teal']"
              :key="v"
              :value="v"
              :label="
                v === 'dark' || v === 'light' ? translate('chart.' + v + '_theme') : t(v)
              " /></el-select
        ></label>
      </div>
      <label
        >{{ t('folder')
        }}<el-select
          :model-value="pid"
          :disabled="busy"
          filterable
          @change="emit('update:pid', $event)"
          ><el-option v-for="f in folders" :key="f.id" :value="f.id" :label="f.name" /></el-select
      ></label>
    </div>
    <aside>
      <h4>{{ t('examples') }}</h4>
      <button
        v-for="e in examples"
        :key="e.key"
        type="button"
        :disabled="props.busy"
        @click="emit('update:purpose', t(e.key + '_text'))"
      >
        <component :is="e.icon" class="svg-icon" /><span>{{ t(e.key) }}</span
        ><span aria-hidden="true">›</span>
      </button>
    </aside>
  </div>
</template>
<style scoped>
.purpose-step {
  display: grid;
  grid-template-columns: minmax(0, 1.7fr) minmax(220px, 1fr);
  gap: 32px;
  max-width: 980px;
  padding: 30px;
  margin: auto;
}

.form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.form label {
  display: flex;
  flex-direction: column;
  gap: 7px;
  font-weight: 500;
}

.form > label:first-child {
  display: block;
}

.form > label:first-child :deep(.ed-textarea) {
  margin-top: 8px;
}

.form > label > span {
  color: #ca4040;
}

.form h4,
aside h4 {
  margin: 5px 0;
  font-size: 15px;
}

.field-pair {
  display: flex;
  gap: 12px;
}

.field-pair label {
  flex: 1;
  min-width: 0;
}

p {
  margin: 0 0 10px;
  font-size: 13px;
  color: #646a73;
}

aside {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

aside button {
  display: flex;
  min-height: 58px;
  padding: 12px;
  font: inherit;
  color: #1f2329;
  text-align: left;
  cursor: pointer;
  background: white;
  border: 1px solid #dee0e3;
  border-radius: 7px;
  align-items: center;
  gap: 12px;
}

aside button:hover {
  background: #f1f6ff;
  border-color: #80a7ff;
}

aside button > span:first-of-type {
  flex: 1;
}

aside .svg-icon {
  width: 21px;
  height: 21px;
  color: #3370ff;
}

@media (max-width: 760px) {
  .purpose-step {
    grid-template-columns: 1fr;
    padding: 16px;
    gap: 16px;
  }
}
</style>
