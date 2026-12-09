import { defineComponent } from 'vue'
export default defineComponent({
  emits: ['call-back'],
  setup(_, { expose, emit }) {
    expose({
      init(data) {
        window.loginEvents.invalid++
        emit('call-back', { ...data, status: false })
      },
    })
    return () => null
  },
})
