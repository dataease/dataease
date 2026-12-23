import { defineComponent, onMounted } from 'vue'
export default defineComponent({
  emits: ['auto-callback', 'switch-tab'],
  setup(_, { emit, expose }) {
    expose({
      toMfa() {
        window.loginEvents.mfa++
      },
    })
    onMounted(() =>
      emit('auto-callback', {
        preheat: false,
        activeName:
          new URLSearchParams(location.search).get('category') || 'simple',
      })
    )
    return () => null
  },
})
