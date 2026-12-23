import { ref } from 'vue'
import { beforeUploadCheck, uploadFileResult } from '@/api/staticResource'
import { snapshotStoreWithOut } from '@/store/modules/data-visualization/snapshot'

export const usePictureUpload = (
  getComponent: () => { id: string; propValue: { url: string } }
) => {
  const files = ref<HTMLInputElement>()
  const uploading = ref(false)
  const upload = async (event: Event) => {
    const input = event.target as HTMLInputElement
    const file = input.files?.[0]
    input.value = ''
    if (uploading.value || !file || !beforeUploadCheck(file)) return
    const component = getComponent()
    const picture = component.propValue
    uploading.value = true
    try {
      await uploadFileResult(file, (url, error) => {
        if (!error && url && component.propValue === picture) {
          picture.url = url
          snapshotStoreWithOut().recordSnapshotCache('renderChart', component.id)
        }
      })
    } finally {
      uploading.value = false
    }
  }
  return { files, uploading, upload }
}
