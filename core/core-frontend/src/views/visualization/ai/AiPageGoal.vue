<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from '@/hooks/web/useI18n'
import type { AuthoringPlan, CreativeContext, PageGoal } from '@/api/visualization/authoringTypes'
import { recipeFrom, type useDesignCollection } from './designCollection'
import AiDesignSample from './AiDesignSample.vue'

const props = defineProps<{
  plan: AuthoringPlan
  goal?: PageGoal
  creative?: CreativeContext
  library: ReturnType<typeof useDesignCollection>
}>()
const { t } = useI18n('ai_authoring')
const recipe = computed(() => recipeFrom(props.plan, props.goal, props.creative))
const saved = computed(() => props.library.find(recipe.value))
const { pinned, failure } = props.library
</script>

<template>
  <div class="outlook" data-plan-goal>
    <div class="heading">
      <span class="mini"><AiDesignSample :recipe="recipe" /></span>
      <div>
        <strong>{{ goal?.subject || plan.name }}</strong>
        <span
          >{{ t('planning.cases.' + recipe.designCase)
          }}<template v-if="goal?.audience"> · {{ goal.audience }}</template></span
        >
      </div>
    </div>
    <details v-if="goal?.chapters?.length || goal?.emphasis">
      <summary>{{ t('planning.brief') }}</summary>
      <p v-if="goal.chapters?.length">{{ goal.chapters.join(' · ') }}</p>
      <p v-if="goal.emphasis">{{ goal.emphasis }}</p>
    </details>
    <div class="bookmark">
      <button
        type="button"
        data-save-design
        :aria-pressed="!!saved"
        @click="saved ? library.remove(saved.id) : library.save(recipe)"
      >
        {{ t(saved ? 'planning.unsave' : 'planning.save') }}
      </button>
      <button
        type="button"
        data-default-design
        v-if="saved"
        :aria-pressed="pinned === saved.id"
        @click="library.pin(saved.id)"
      >
        {{ t(pinned === saved.id ? 'planning.unpin' : 'planning.pin') }}
      </button>
    </div>
    <p v-if="failure" role="status">{{ t('planning.' + failure) }}</p>
  </div>
</template>

<style scoped lang="less">
.outlook {
  margin: 10px 0;
  border: 1px solid var(--line);
  border-radius: 10px;
  padding: 12px;
  font-size: 13px;
  line-height: 1.5;
  color: var(--muted);
  .heading,
  .bookmark {
    display: flex;
    align-items: center;
    gap: 12px;
  }
  .mini {
    width: 56px;
    flex-shrink: 0;
  }
  strong {
    display: block;
    color: var(--text);
    font-weight: 600;
  }
  .heading > div {
    overflow-wrap: anywhere;
  }
  .bookmark,
  details {
    margin-top: 8px;
  }
  summary,
  button {
    cursor: pointer;
  }
  button {
    background: none;
    border: 0;
    font: inherit;
    color: var(--accent);
    padding: 0;
  }
  p {
    margin: 4px 0;
  }
}
</style>
