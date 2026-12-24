import type { InjectionKey, Ref } from 'vue'

/** The empty-canvas shortcut inherits the editor's actual availability and session. */
export const dashboardAssistantKey: InjectionKey<{
  ready: Readonly<Ref<boolean>>
  show: () => void
}> = Symbol('dashboard-assistant')
