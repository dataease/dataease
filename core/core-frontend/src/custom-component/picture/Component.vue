<template>
  <div class="pic-main">
    <img
      draggable="false"
      v-if="propValue['url']"
      :style="imageAdapter"
      :src="imgUrlTrans(propValue['url'])"
    />
    <div
      v-else-if="
        !dvMainStore.mobileInPc &&
        (showPosition === 'edit' || showPosition === 'popEdit' || showPosition.startsWith('canvas'))
      "
      class="pic-upload"
    >
      <input ref="files" type="file" accept=".jpeg,.jpg,.png,.gif,.svg" hidden @change="upload" />
      <el-button text :icon="Plus" :disabled="uploading" @click="files?.click()">
        {{ t('visualization.pic_upload_tips') }}
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { Plus } from '@element-plus/icons-vue'
import { type CSSProperties, type PropType, computed, toRefs } from 'vue'
import { imgUrlTrans } from '@/utils/imgUtils'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { usePictureUpload } from './usePictureUpload'
import { useI18n } from '@/hooks/web/useI18n'
const { t } = useI18n()

const props = defineProps({
  propValue: {
    type: Object,
    required: true
  },
  showPosition: {
    type: String,
    default: 'preview'
  },
  element: {
    type: Object as PropType<{
      id: string
      propValue: { url: string }
      style?: { adaptation?: string }
    }>,
    required: true
  }
})

const { propValue, element } = toRefs(props)
const dvMainStore = dvMainStoreWithOut()
const { files, uploading, upload } = usePictureUpload(() => element.value)

const imageAdapter = computed(() => {
  const style: CSSProperties = {
    position: 'relative',
    width: '100%',
    height: '100%'
  }
  if (element.value.style?.adaptation === 'original') {
    style.width = 'auto'
    style.height = 'auto'
  } else if (element.value.style?.adaptation === 'equiratio') {
    style.objectFit = 'contain'
  }
  return style
})
</script>

<style lang="less" scoped>
.pic-main {
  overflow: hidden;
  width: 100%;
  height: 100%;
}
.pic-upload {
  display: flex;
  width: 100%;
  height: 100%;
  color: #5370af;
  align-items: center;
  justify-content: center;
}
</style>
