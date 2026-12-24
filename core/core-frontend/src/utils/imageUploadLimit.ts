import { readonly, ref } from 'vue'

const DEFAULT_MAX_FILE_SIZE_MB = 15
const maxFileSizeMb = ref(DEFAULT_MAX_FILE_SIZE_MB)
export const imageMaxFileSizeMb = readonly(maxFileSizeMb)

export const setImageMaxFileSizeMb = (value: unknown) => {
  maxFileSizeMb.value =
    typeof value === 'number' && Number.isSafeInteger(value) && value > 0
      ? value
      : DEFAULT_MAX_FILE_SIZE_MB
}

export const isImageSizeAllowed = (size: number) =>
  size > 0 && size <= maxFileSizeMb.value * 1024 * 1024
