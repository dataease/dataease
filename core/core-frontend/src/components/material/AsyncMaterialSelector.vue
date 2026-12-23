<script setup lang="ts">
import { defineAsyncComponent, defineComponent, h, shallowRef } from 'vue'
import { ElButton } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'

const createSelector = () =>
  defineAsyncComponent({
    loader: () => import('./MaterialSelector.vue'),
    loadingComponent: defineComponent({
      inheritAttrs: false,
      setup() {
        const { t } = useI18n()
        return () =>
          h('div', { class: 'material-selector-state', role: 'status' }, t('material.loading'))
      }
    }),
    errorComponent: defineComponent({
      inheritAttrs: false,
      setup() {
        const { t } = useI18n()
        return () =>
          h('div', { class: 'material-selector-state', role: 'alert' }, [
            h('span', t('material.load_failed')),
            h(
              ElButton,
              {
                text: true,
                type: 'primary',
                onClick: () => {
                  Selector.value = createSelector()
                }
              },
              () => t('material.retry')
            )
          ])
      }
    })
  })
const Selector = shallowRef(createSelector())
</script>

<template>
  <Selector v-bind="$attrs" />
</template>

<style scoped>
.material-selector-state {
  padding: 32px;
  color: var(--ed-text-color-secondary);
  text-align: center;
}
</style>
