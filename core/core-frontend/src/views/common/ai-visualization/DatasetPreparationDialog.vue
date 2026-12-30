<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import { uuid } from 'vue-uuid'
import { ElMessageBox } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import router from '@/router'
import type { AuthoringDataPreparation } from '@/api/visualization/authoringTypes'

const props = defineProps<{ task: AuthoringDataPreparation }>()
const emit = defineEmits<{ close: []; saved: [id: string] }>()
const { t } = useI18n('ai_authoring')
const key = uuid.v4()
const frame = ref<HTMLIFrameElement>()
const calculation = props.task.kind === 'calculation'
const title = t(calculation ? 'editor.data_calculate' : 'open_dataset')
const href = router.resolve({
  path: '/dataset-form',
  query: { aiAuthoring: key, ...(calculation && { id: props.task.datasetId }) }
}).href
let delivered = false
let connected = false

function receive({ source, origin, data }: MessageEvent) {
  if (
    delivered ||
    !frame.value ||
    source !== frame.value.contentWindow ||
    origin !== window.location.origin ||
    data?.key !== key
  )
    return
  if (data.event === 'ready') {
    connected = true
    frame.value.contentWindow?.postMessage(
      {
        key,
        event: 'purpose',
        kind: props.task.kind,
        datasetId: props.task.datasetId,
        text: props.task.purpose
      },
      origin
    )
  } else if (
    connected &&
    data.event === 'saved' &&
    typeof data.id === 'string' &&
    /^[1-9][0-9]{0,18}$/.test(data.id) &&
    (!calculation || data.id === props.task.datasetId)
  ) {
    delivered = true
    emit('saved', data.id)
  }
}
window.addEventListener('message', receive)
onBeforeUnmount(() => window.removeEventListener('message', receive))

function close() {
  void ElMessageBox.confirm(t('editor.data_cancel'), title)
    .then(() => emit('close'))
    .catch(() => undefined)
}
</script>

<template>
  <el-dialog
    :model-value="true"
    :title="title"
    append-to-body
    fullscreen
    :close-on-click-modal="false"
    :close-on-press-escape="false"
    :before-close="close"
  >
    <iframe ref="frame" :title="title" :src="href" class="data-preparation" />
  </el-dialog>
</template>

<style scoped>
.data-preparation {
  display: block;
  width: 100%;
  height: calc(100vh - 108px);
  border: 0;
}
</style>
