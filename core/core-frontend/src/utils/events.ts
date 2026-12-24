import { parseHttpUrl } from './httpUrl'

// 编辑器自定义事件
const events = {
  redirect(url) {
    const target = parseHttpUrl(url)
    if (target) {
      window.location.href = target.href
    }
  },

  alert(msg) {
    if (msg) {
      // eslint-disable-next-line no-alert
      alert(msg)
    }
  }
}

const mixins = {
  methods: events
}

const eventList = [
  {
    key: 'redirect',
    label: '跳转事件',
    event: events.redirect,
    param: ''
  },
  {
    key: 'alert',
    label: 'alert 事件',
    event: events.alert,
    param: ''
  }
]

export { mixins, events, eventList }
