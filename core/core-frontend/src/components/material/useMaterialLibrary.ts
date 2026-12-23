import { computed, ref, watch } from 'vue'
import { materialCapabilities, materialContext } from '@/api/material'
import { MATERIAL_LIBRARY_ENTRY_ENABLED } from '@/config/material'
import { useAppStoreWithOut } from '@/store/modules/app'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'

export const useMaterialLibrary = () => {
  const appStore = useAppStoreWithOut()
  const canvas = dvMainStoreWithOut()
  const capable = ref(false)
  const editing = computed(() => canvas.editMode === 'edit' && !canvas.fullscreenFlag)
  const enabled = computed(
    () => MATERIAL_LIBRARY_ENTRY_ENABLED && appStore.getXpackValid && editing.value
  )
  const available = computed(() => enabled.value && capable.value)
  watch(
    enabled,
    async (value, _previousValue, onCleanup) => {
      let active = true
      onCleanup(() => {
        active = false
      })
      capable.value = false
      if (!value) return
      try {
        const result = await materialCapabilities()
        if (active) capable.value = result.data.available === true
      } catch {
        if (active) capable.value = false
      }
    },
    { immediate: true }
  )
  return { editing, available, context: computed(materialContext) }
}

export const isMaterialReference = (reference: string) =>
  /^material:\/\/[1-9][0-9]{0,18}$/.test(reference)
