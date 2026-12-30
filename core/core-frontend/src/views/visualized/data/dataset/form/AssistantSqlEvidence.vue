<script setup lang="ts">
import { computed } from 'vue'
import type { AiSqlTableEvidence } from '@/api/aiConversation'
import { Icon } from '@/components/icon-custom'
import iconRightOutlined12 from '@/assets/svg/icon_right_outlined_12.svg'
import { useI18n } from '@/hooks/web/useI18n'

const props = defineProps<{ tables?: AiSqlTableEvidence[] | null }>()
const { t } = useI18n()
const tr = (key: string) => t(`ai_conversation.${key}`)
const sources = computed(() =>
  (props.tables ?? []).map(table => ({
    ...table,
    hasMeanings: table.fields.some(
      field => field.businessName || field.description || field.values?.length
    )
  }))
)
</script>

<template>
  <details class="sql-evidence">
    <summary>
      {{ tr('sql_evidence') }}
      <el-icon class="expand-icon">
        <Icon name="icon_right_outlined_12"><iconRightOutlined12 class="svg-icon" /></Icon>
      </el-icon>
    </summary>
    <p v-if="!sources.length" class="empty">{{ tr('no_sql_evidence') }}</p>
    <section v-for="source in sources" :key="source.table" class="evidence-table">
      <header>
        <div class="table-title">
          <code>{{ source.table }}</code>
          <small>{{ tr(source.inspected ? 'verified_structure' : 'sql_reference') }}</small>
        </div>
        <p v-if="source.description">{{ source.description }}</p>
        <p v-if="source.grain">{{ source.grain }}</p>
      </header>
      <div v-for="relation in source.relations" :key="JSON.stringify(relation)" class="relation">
        <p>{{ tr('registered_join') }} · {{ relation.name }} · {{ relation.cardinality }}</p>
        <code>{{ relation.leftTable }} {{ relation.joinType }} JOIN {{ relation.rightTable }}</code>
        <p v-if="relation.actual">
          {{ tr('actual_join') }} ·
          <code
            >{{ relation.actual.leftTable }} {{ relation.actual.joinType }} JOIN
            {{ relation.actual.rightTable }}</code
          >
        </p>
        <code v-for="pair in relation.conditions" :key="pair.leftField + '=' + pair.rightField">
          {{ relation.leftTable }}.{{ pair.leftField }} = {{ relation.rightTable }}.{{
            pair.rightField
          }}
        </code>
      </div>
      <div v-if="source.fields.length" class="fields">
        <table :aria-label="source.table">
          <colgroup v-if="source.hasMeanings">
            <col class="name-col" />
            <col class="type-col" />
            <col />
          </colgroup>
          <thead>
            <tr>
              <th scope="col">{{ t('datasource.column_name') }}</th>
              <th scope="col">{{ t('datasource.field_type') }}</th>
              <th v-if="source.hasMeanings" scope="col">
                {{ t('datasourceMetadata.fieldSemantics') }}
              </th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="field in source.fields" :key="field.name">
              <th scope="row">
                <code>{{ field.name }}</code>
                <span
                  v-if="
                    field.comment &&
                    field.comment !== field.name &&
                    field.comment !== field.businessName
                  "
                  class="field-note"
                >
                  {{ field.comment }}
                </span>
              </th>
              <td>
                <code class="field-type">{{ field.type }}</code>
              </td>
              <td v-if="source.hasMeanings">
                <span v-if="field.businessName">{{ field.businessName }}</span>
                <span
                  v-if="field.description && field.description !== field.businessName"
                  class="field-note"
                  >{{ field.description }}</span
                >
                <span v-for="value in field.values" :key="value.value" class="field-note"
                  ><code>{{ value.value }}</code> → {{ value.meaning }}</span
                >
                <span
                  v-if="!field.businessName && !field.description && !field.values?.length"
                  class="field-note"
                  >—</span
                >
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </details>
</template>

<style scoped lang="less">
.sql-evidence {
  min-width: 0;
  color: #646a73;
  font-size: 12px;
  line-height: 20px;
  overflow-wrap: anywhere;

  > summary {
    display: flex;
    align-items: center;
    color: #8f959e;
    font-size: 12px;
    line-height: 20px;
    list-style: none;
    cursor: pointer;

    &::-webkit-details-marker {
      display: none;
    }
  }

  .expand-icon {
    flex: none;
    margin-left: 8px;
    font-size: 12px;
    transition: transform 0.2s;
  }

  &[open] > summary .expand-icon {
    transform: rotate(90deg);
  }

  p {
    margin: 0;
  }

  .empty {
    padding: 8px 0;
    color: #8f959e;
    font-size: 14px;
    line-height: 22px;
  }
}

.evidence-table {
  margin: 8px 0 0;
  overflow: hidden;
  background: var(--ed-bg-color);
  border: 1px solid #dee0e3;
  border-radius: 12px;

  header,
  .relation {
    padding: 10px 12px;
  }

  header {
    background: #f5f6f7;
  }

  header p {
    margin-top: 4px;
    color: #646a73;
    font-size: 12px;
    line-height: 18px;
  }
}

.table-title {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 8px;
  align-items: center;

  code {
    color: #1f2329;
    font-size: 14px;
    font-weight: 500;
    line-height: 22px;
  }

  small {
    color: #8f959e;
    font-size: 12px;
    line-height: 18px;
  }
}

.relation {
  display: grid;
  gap: 4px;
  border-top: 1px solid #dee0e3;

  p {
    color: #646a73;
    font-size: 12px;
    line-height: 18px;
  }

  code {
    color: #1f2329;
    font-size: 12px;
    line-height: 18px;
  }

  > code {
    display: block;
    padding: 4px 8px;
    background: #f5f6f7;
    border-radius: 6px;
  }
}

.fields {
  max-height: min(320px, 42vh);
  overflow: auto;
  background: var(--ed-bg-color);
  border-top: 1px solid #dee0e3;

  table {
    width: 100%;
    table-layout: fixed;
    border-collapse: separate;
    border-spacing: 0;
    font: inherit;
    text-align: start;
  }

  .name-col {
    width: 34%;
  }

  .type-col {
    width: 22%;
  }

  td,
  th {
    padding: 8px 10px;
    vertical-align: top;
    font-weight: 400;
    line-height: 20px;
    text-align: start;
  }

  thead th {
    position: sticky;
    top: 0;
    z-index: 1;
    color: #646a73;
    font-size: 12px;
    font-weight: 500;
    line-height: 18px;
    white-space: nowrap;
    background: var(--ed-bg-color);
    border-bottom: 1px solid #dee0e3;
  }

  tbody tr {
    transition: background-color 0.15s;

    &:hover {
      background: #f5f6f7;
    }
  }

  tbody tr + tr > * {
    border-top: 1px solid #eff0f1;
  }

  tbody th {
    color: #1f2329;
    font-weight: 500;
  }

  .field-note {
    display: block;
    margin-top: 2px;
    color: #646a73;
    font-size: 12px;
    line-height: 18px;
  }

  .field-type {
    color: #646a73;
    font-size: 12px;
    line-height: 18px;
  }
}
</style>
