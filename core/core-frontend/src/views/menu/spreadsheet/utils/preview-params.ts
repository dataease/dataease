import { useEmbedded } from '@/store/modules/embedded'

export const getSpreadsheetPreviewContext = (spreadsheetId: string | number) => {
  const [path, search] = window.location.hash.split('?')
  const isStandalonePreview = path === '#/spreadsheet-preview'
  const embeddedStore = useEmbedded()
  // 嵌入当前窗口只切组件，地址仍属于来源看板，不能继续读取来源的跳转和外参。
  if (
    !isStandalonePreview &&
    embeddedStore.getType === 'Spreadsheet' &&
    String(embeddedStore.resourceId) === String(spreadsheetId) &&
    embeddedStore.jumpInfoParam
  ) {
    const query = new URLSearchParams({ jumpInfoParam: embeddedStore.jumpInfoParam })
    return { query, isStandalonePreview }
  }
  return { query: new URLSearchParams(search || window.location.search), isStandalonePreview }
}
