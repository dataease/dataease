import type { createI18n } from 'vue-i18n'

// Keep this module independent of locale loading, stores and HTTP hooks so their
// HMR updates cannot replace the instance already installed on the application.
export let i18n: ReturnType<typeof createI18n> = import.meta.hot?.data.i18n
const pending = new Set<() => void>()

export const onI18nReady = (callback: () => void) => {
  if (i18n) callback()
  else pending.add(callback)
}

export const setI18n = (instance: ReturnType<typeof createI18n>) => {
  i18n = instance
  // Run after app.use(i18n), outside the initialization call stack.
  pending.forEach(callback => queueMicrotask(callback))
  pending.clear()
}

if (import.meta.hot) {
  import.meta.hot.dispose(data => {
    data.i18n = i18n
  })
}
