import request from '@/config/axios'
import type { AxiosResponse } from 'axios'
import { guid } from '@/views/visualized/data/dataset/form/util.js'
import { ElMessage } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import { imageMaxFileSizeMb, isImageSizeAllowed } from '@/utils/imageUploadLimit'

const staticResourcePath = '/static-resource/'
export const uploadFile = (fileId: number | string, param) =>
  request.post({
    url: '/staticResource/upload/' + fileId,
    headersType: 'multipart/form-data',
    loading: true,
    data: param
  })

export function beforeUploadCheck(file: File) {
  const { t } = useI18n()
  if (!file.type.startsWith('image/')) {
    ElMessage.error(t('visualization.image_add_tips'))
    return false
  }
  if (!isImageSizeAllowed(file.size)) {
    ElMessage.error(
      file.size === 0
        ? t('visualization.img_can_not_null')
        : t('visualization.pic_size_error', [imageMaxFileSizeMb.value])
    )
    return false
  }
  return true
}

export function uploadFileResult(file, callback) {
  const fileId = guid()
  const fileName = file.name
  const newFileName = fileId + fileName.substr(fileName.lastIndexOf('.'), fileName.length)
  const fileUrl = staticResourcePath + newFileName
  const param = new FormData()
  param.append('file', file)
  return uploadFile(fileId, param)
    .then(() => {
      callback(fileUrl, null)
    })
    .catch(error => {
      callback(null, error)
    })
}

export function findResourceAsBase64(params) {
  return request.post({
    url: '/staticResource/findResourceAsBase64',
    data: params
  })
}

export const fetchResourceImage = async (path: string, signal: AbortSignal): Promise<Blob> => {
  const response = await request.get<Promise<AxiosResponse<Blob>>>({
    url: path,
    // Revalidate protected images without bypassing the browser cache.
    headers: { 'Cache-Control': 'max-age=0', Pragma: false },
    responseType: 'blob',
    signal,
    handleErrorLocally: true
  })
  return response.data
}
