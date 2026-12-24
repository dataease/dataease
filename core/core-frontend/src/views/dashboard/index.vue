<script setup lang="ts">
import { emptyStateIcons } from '@/utils/emptyStateIcons'
import { useLatestQuery } from '@/hooks/web/useQueryScope'
import { useCanvasEditSession } from '@/hooks/web/useCanvasEditSession'
const canvasQuery = useLatestQuery('canvas-load')
import {
  computed,
  nextTick,
  onMounted,
  onUnmounted,
  reactive,
  ref,
  defineAsyncComponent,
  watch
} from 'vue'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { storeToRefs } from 'pinia'
import DvSidebar from '../../components/visualization/DvSidebar.vue'
import router from '@/router'
import { useAppStoreWithOut } from '@/store/modules/app'
import { useEmitt } from '@/hooks/web/useEmitt'
import DbToolbar from '@/components/dashboard/DbToolbar.vue'
import { getDatasetTree } from '@/api/dataset'
import { Tree } from '@/views/visualized/data/dataset/form/CreatDsGroup.vue'
import DbCanvasAttr from '@/components/dashboard/DbCanvasAttr.vue'
import {
  decompressionPre,
  initCanvasData,
  onInitReady,
  recoverPublishedCanvas
} from '@/utils/canvasUtils'
import DeCanvas from '@/views/canvas/DeCanvas.vue'
import ViewEditor from '@/views/chart/components/editor/index.vue'
import ChartError from '@/views/chart/components/views/components/ChartError.vue'
import { check, compareStorage } from '@/utils/CrossPermission'
import { useCache } from '@/hooks/web/useCache'
import { cloneDeep } from 'lodash-es'
import { useEmbedded } from '@/store/modules/embedded'
import { snapshotStoreWithOut } from '@/store/modules/data-visualization/snapshot'
import { interactiveStoreWithOut } from '@/store/modules/interactive'
import { watermarkFind } from '@/api/watermark'
import { Base64 } from 'js-base64'
import { deepCopy } from '@/utils/utils'
import { getCanvasDraft } from '@/utils/canvasDraftCache'
const interactiveStore = interactiveStoreWithOut()
import { useRequestStoreWithOut } from '@/store/modules/request'
import { usePermissionStoreWithOut } from '@/store/modules/permission'
import eventBus from '@/utils/eventBus'
import { provideInitialDashboardQueries } from '@/views/visualization/ai/initialDashboardQueries'
import { useEditorAuthoring } from '@/views/visualization/ai/useEditorAuthoring'
import EditorAssistantButton from '@/views/visualization/ai/EditorAssistantButton.vue'
import { useI18n } from '@/hooks/web/useI18n'
import { checkCanvasChange, findCopyResource } from '@/api/visualization/dataVisualization'
import CanvasCacheDialog from '@/components/visualization/CanvasCacheDialog.vue'
import { contextmenuStoreWithOut } from '@/store/modules/data-visualization/contextmenu'
import { useRenderChartAllLoading } from '@/views/chart/components/views/renderChartAll'
const NewWindowHandler = defineAsyncComponent(
  () => import('@/views/component/embedded-iframe/NewWindowHandler.vue')
)
const ThresholdDialog = defineAsyncComponent(
  () => import('@/views/component/threshold-warning/ThresholdDialog.vue')
)
const contextmenuStore = contextmenuStoreWithOut()
const embeddedStore = useEmbedded()
const { wsCache } = useCache()
const canvasCacheOutRef = ref(null)
const canvasCacheOutRefShow = ref(false)
const deCanvasRef = ref(null)
const eventCheck = async e => {
  if (e.key === 'panel-weight' && !compareStorage(e.oldValue, e.newValue)) {
    const { resourceId, opt } = state
    if (resourceId) {
      const allowed =
        opt === 'copy'
          ? await checkPer(resourceId, opt)
          : check(wsCache.get('panel-weight') || {}, resourceId, 7)
      if (!allowed) revokeEditorAccess()
    }
  }
}
const dvMainStore = dvMainStoreWithOut()
const snapshotStore = snapshotStoreWithOut()
const requestStore = useRequestStoreWithOut()
const permissionStore = usePermissionStoreWithOut()
const {
  fullscreenFlag,
  componentData,
  curComponent,
  canvasStyleData,
  canvasViewInfo,
  editMode,
  batchOptStatus,
  hiddenListStatus,
  lastHiddenComponent,
  dvInfo
} = storeToRefs(dvMainStore)
const dataInitState = ref(false)
const templateLoadError = ref(false)
const appStore = useAppStoreWithOut()
const isDataEaseBi = computed(() => appStore.getIsDataEaseBi)
const { t } = useI18n()
const dashboardStage = ref<HTMLElement>()
const AiEditorPanel = defineAsyncComponent(
  () => import('@/views/visualization/ai/AiEditorPanel.vue')
)
const {
  ready: authoringReady,
  open: authoringOpen,
  mounted: authoringMounted,
  key: authoringKey,
  resourceId: authoringResourceId,
  bindUnsavedCanvas,
  toggle: toggleAuthoring
} = useEditorAuthoring()
provideInitialDashboardQueries(authoringKey)
const renderChartAllLoading = useRenderChartAllLoading()
const pageLoading = computed(
  () => requestStore.loadingMap[permissionStore.currentPath] || renderChartAllLoading.value
)

const state = reactive({
  datasetTree: [],
  sourcePid: null,
  canvasId: 'canvas-main',
  opt: null,
  resourceId: null
})

const editorRoutePath = router.currentRoute.value.path
const editorLocation = () => ({
  id: embeddedStore.resourceId || router.currentRoute.value.query.resourceId,
  type: router.currentRoute.value.path === editorRoutePath ? 'dashboard' : '',
  opt: embeddedStore.opt || router.currentRoute.value.query.opt,
  template: embeddedStore.templateParams || router.currentRoute.value.query.templateParams,
  parent: embeddedStore.pid || router.currentRoute.value.query.pid,
  createType: embeddedStore.createType || router.currentRoute.value.query.createType
})
const editorSession = useCanvasEditSession(dvMainStore, editorLocation, () => dvInfo.value)

const initDataset = () => {
  getDatasetTree({}).then(res => {
    state.datasetTree = (res as unknown as Tree[]) || []
  })
}
const ChartStyleBatchSet = defineAsyncComponent(
  () => import('@/views/chart/components/editor/editor-style/ChartStyleBatchSet.vue')
)

const MobileConfigPanel = defineAsyncComponent(() => import('./MobileConfigPanel.vue'))

const DashboardHiddenComponent = defineAsyncComponent(
  () => import('@/components/dashboard/DashboardHiddenComponent.vue')
)
// 损坏图表没有可编辑的配置，保留组件供用户查看错误或移除
const currentChartError = computed(() => canvasViewInfo.value[curComponent.value?.id]?.configError)
const otherEditorShow = computed(() => {
  return Boolean(
    curComponent.value &&
      (!['UserView', 'VQuery'].includes(curComponent.value?.component) ||
        (curComponent.value?.component === 'UserView' &&
          curComponent.value?.innerType === 'picture-group')) &&
      !batchOptStatus.value &&
      !hiddenListStatus.value
  )
})

const resolveComponentAttr = ref<typeof import('@/utils/componentsAttr').findComponentAttr>()
watch(otherEditorShow, async visible => {
  if (visible && !resolveComponentAttr.value) {
    const { findComponentAttr } = await import('@/utils/componentsAttr')
    resolveComponentAttr.value = findComponentAttr
  }
})
const currentAttr = computed(() =>
  otherEditorShow.value ? resolveComponentAttr.value?.(curComponent.value) : undefined
)

const otherEditorTitle = computed(() => {
  return curComponent.value?.component === 'UserView'
    ? t('visualization.attribute')
    : curComponent.value?.label || t('visualization.attribute')
})

const viewEditorShow = computed(() => {
  return Boolean(
    curComponent.value &&
      ['UserView', 'VQuery'].includes(curComponent.value.component) &&
      curComponent.value.innerType !== 'picture-group' &&
      !batchOptStatus.value &&
      !hiddenListStatus.value
  )
})
const checkPer = async (resourceId, opt) => {
  if (!resourceId) {
    return opt === 'create'
  }
  try {
    if (opt === 'copy') {
      // 临时副本不在资源树中，由后端校验创建者后才允许恢复本地草稿。
      const response = await findCopyResource(resourceId, 'dashboard')
      return !!response.data
    }
    const request = { busiFlag: 'dashboard', resourceTable: 'core' }
    await interactiveStore.setInteractive(request, undefined, () => !editorAccessRevoked)
    return check(wsCache.get('panel-weight') || {}, resourceId, 7)
  } catch (error) {
    console.error(error)
    return false
  }
}

const mobileConfig = ref(false)

const onMobileConfig = () => {
  const canvasStyleDataCopy = cloneDeep(canvasStyleData.value)
  if (!canvasStyleDataCopy.mobileSetting) {
    canvasStyleDataCopy.mobileSetting = {
      backgroundColorSelect: false,
      background: '',
      color: '#ffffff',
      backgroundImageEnable: false,
      customSetting: false
    }
  }
  dvMainStore.setCanvasStyle(canvasStyleDataCopy)
  nextTick(() => {
    mobileConfig.value = true
    dvMainStore.setCurComponent({ component: null, index: null })
  })
}

const loadFinish = ref(false)
let editorAccessRevoked = false
const revokeEditorAccess = () => {
  pendingCanvasDraft = undefined
  editorAccessRevoked = true
  loadFinish.value = false
  canvasCacheOutRefShow.value = false
  canvasQuery.invalidate()
}
watch(
  () => [dvInfo.value.id, dvInfo.value.optType],
  () => {
    if (loadFinish.value && dvInfo.value.id && dvInfo.value.optType !== 'copy') {
      state.resourceId = dvInfo.value.id
      state.opt = null
    }
  }
)
const newWindowFromDiv = ref(false)
let p = null
const xpackReadyPromise = new Promise(r => (p = r))
const XpackLoaded = () => p(true)

let pendingCanvasDraft:
  | {
      resourceId: Parameters<typeof getCanvasDraft>[0]
      data: Awaited<ReturnType<typeof getCanvasDraft>>
    }
  | undefined
const isCurrentDraftResource = resourceId =>
  loadFinish.value && !editorAccessRevoked && String(state.resourceId) === String(resourceId)

const prepareCanvasDraft = async resourceId => {
  const draft = await getCanvasDraft(resourceId)
  if (!isCurrentDraftResource(resourceId) || !draft) return
  let draftOutdated = !draft.dvInfo?.contentId
  if (state.opt !== 'copy' && !draftOutdated) {
    const response = await checkCanvasChange({
      id: resourceId,
      contentId: draft.dvInfo.contentId,
      type: 'dashboard'
    })
    if (!isCurrentDraftResource(resourceId)) return
    if (response?.data !== 'Success' && response?.data !== 'Repeat') return
    draftOutdated = response.data === 'Repeat'
  }
  pendingCanvasDraft = { resourceId, data: draft }
  return { canvasType: 'dashboard', resourceId, draftOutdated }
}

const doUseCache = async flag => {
  const pending = pendingCanvasDraft
  if (!pending || !isCurrentDraftResource(pending.resourceId)) return
  pendingCanvasDraft = undefined
  const load = editorSession.begin()
  if (flag && pending.data) {
    const canvasCacheSeries = deepCopy(pending.data)
    snapshotStore.snapshotPublish(canvasCacheSeries)
    if (!load.ready()) return
    dataInitState.value = true
    setTimeout(() => {
      if (!load.isCurrent()) return
      snapshotStore.recordSnapshotCache('doUseCache')
      // 使用缓存时，初始化的保存按钮为激活状态
      snapshotStore.recordSnapshotCache('renderChart')
    }, 1500)
  } else {
    await snapshotStore.clearCanvasDraft(pending.resourceId)
    if (!isCurrentDraftResource(pending.resourceId)) return
    await initLocalCanvasData()
  }
}

const initLocalCanvasData = async (callBack?: () => void, awaitRelations = false) => {
  if (!loadFinish.value) return
  const load = editorSession.begin()
  const { resourceId, opt, sourcePid } = state
  const busiFlag = opt === 'copy' ? 'dashboard-copy' : 'dashboard'
  const queryRequest = canvasQuery.start()
  try {
    await initCanvasData(
      resourceId,
      {
        busiFlag,
        resourceTable: 'snapshot',
        source: 'main-edit',
        awaitLoad: true,
        awaitRelations,
        queryRequest,
        isCurrent: load.isCurrent
      },
      function () {
        if (!load.ready()) return
        dataInitState.value = true
        if (dvInfo.value && opt === 'copy') {
          dvInfo.value.dataState = 'prepare'
          dvInfo.value.optType = 'copy'
          dvInfo.value.pid = sourcePid
          setTimeout(() => {
            snapshotStore.recordSnapshotCache('initLocalCanvasData')
          }, 1500)
        }
        onInitReady({ resourceId: resourceId })
        callBack && callBack()
      }
    )
  } catch (error) {
    if (!queryRequest.isCurrent()) return
    load.fail()
    revokeEditorAccess()
    console.error(error)
  }
}
onMounted(async () => {
  document.body.style.overflow = 'hidden'
  dvMainStore.setCurComponent({ component: null, index: null })
  dvMainStore.setHiddenListStatus(false)
  snapshotStore.initSnapShot()
  contextmenuStore.hideContextMenu()
  if (window.location.hash.includes('#/dashboard')) {
    newWindowFromDiv.value = true
  }
  if (appStore.getXpackValid) {
    await xpackReadyPromise
  }
  useEmitt({
    name: 'mobileConfig',
    callback: () => {
      onMobileConfig()
    }
  })
  window.addEventListener('storage', eventCheck)
  window.addEventListener('message', winMsgHandle)
  const resourceId = embeddedStore.resourceId || router.currentRoute.value.query.resourceId
  const pid = embeddedStore.pid || router.currentRoute.value.query.pid
  const opt = embeddedStore.opt || router.currentRoute.value.query.opt
  const createType = embeddedStore.createType || router.currentRoute.value.query.createType
  const templateParams =
    embeddedStore.templateParams || router.currentRoute.value.query.templateParams
  state.sourcePid = pid
  state.opt = opt
  state.resourceId = resourceId
  const checkResult = await checkPer(resourceId, opt)
  if (!checkResult || editorAccessRevoked) {
    return
  }
  loadFinish.value = true
  await nextTick()
  if (editorAccessRevoked) return
  initDataset()
  if (resourceId) {
    dataInitState.value = false
    let draftInfo
    try {
      draftInfo = await prepareCanvasDraft(resourceId)
    } catch (error) {
      // 校验失败时保留本地草稿，先加载服务器版本，避免未经确认恢复旧内容。
      console.error(error)
    }
    if (!isCurrentDraftResource(resourceId)) return
    if (draftInfo) {
      canvasCacheOutRefShow.value = true
      canvasCacheOutRef.value?.dialogInit(draftInfo)
    } else {
      await initLocalCanvasData(() => {
        // do init
      })
    }
  } else if (opt && opt === 'create') {
    const load = editorSession.begin()
    dataInitState.value = false
    let watermarkBaseInfo
    try {
      await watermarkFind().then(rsp => {
        watermarkBaseInfo = rsp.data
        watermarkBaseInfo.settingContent = JSON.parse(watermarkBaseInfo.settingContent)
      })
    } catch (e) {
      console.error('can not find watermark info')
    }
    let deTemplateData
    let preName
    if (createType === 'template') {
      try {
        const templateParamsApply = JSON.parse(
          Base64.decode(decodeURIComponent(templateParams + ''))
        )
        await decompressionPre(templateParamsApply, result => {
          deTemplateData = result
          preName = deTemplateData.baseInfo?.preName
        })
      } catch {
        templateLoadError.value = true
        return
      }
    }
    nextTick(() => {
      dvMainStore.createInit('dashboard', null, pid, watermarkBaseInfo, preName)
      if (!load.ready()) return
      bindUnsavedCanvas(pid, load.isCurrent)
      // 从模板新建
      if (createType === 'template') {
        wsCache.delete('de-template-data')
        dvMainStore.setComponentData(deTemplateData['componentData'])
        dvMainStore.setCanvasStyle(deTemplateData['canvasStyleData'])
        dvMainStore.setCanvasViewInfo(deTemplateData['canvasViewInfo'])
        dvMainStore.setAppDataInfo(deTemplateData['appData'])
        dvInfo.value.materialBundle = deTemplateData.materialBundle
        dvInfo.value.materialSourceTemplateId = deTemplateData.materialSourceTemplateId
        setTimeout(() => {
          snapshotStore.recordSnapshotCache('template')
        }, 1500)
        if (dvMainStore.getAppDataInfo()) {
          eventBus.emit('save')
        }
      }
      dataInitState.value = true
      // preOpt
      canvasStyleData.value.component.chartTitle.color = '#000000'
    })
  } else {
    let url = '#/panel/index'
    window.open(url, '_self')
  }
})

// 目标校验： 需要校验targetSourceId 是否是当前可视化资源ID
const winMsgHandle = event => {
  const msgInfo = event.data
  if (msgInfo?.targetSourceId === dvInfo.value.id + '')
    if (msgInfo.type === 'webParams') {
      // 网络消息处理
      winMsgWebParamsHandle(msgInfo)
    }
}

const winMsgWebParamsHandle = msgInfo => {
  const params = msgInfo.params
  dvMainStore.addWebParamsFilter(params)
}

const dashboardComponentData = computed(() =>
  componentData.value.filter(item => !item.dashboardHidden)
)

const cancelHidden = item => {
  if (deCanvasRef.value) {
    if (!(lastHiddenComponent.value?.length && lastHiddenComponent.value.includes(item.id))) {
      item.y = undefined
    }
    deCanvasRef.value.addItemBox(item)
    nextTick(() => {
      deCanvasRef.value.canvasInit(false)
    })
    snapshotStore.recordSnapshotCache('cancelHidden')
  }
}

const doRecoverToPublished = async () => {
  const recovered = await recoverPublishedCanvas()
  if (!recovered || !isCurrentDraftResource(recovered.id)) return
  state.resourceId = recovered.id
  state.sourcePid = recovered.pid
  state.opt = null
  snapshotStore.initSnapShot()
  await initLocalCanvasData(() => {
    nextTick(() => {
      deCanvasRef.value?.canvasInit(false)
      snapshotStore.recordSnapshot('recoverToPublished')
      useEmitt().emitter.emit('calcData-all')
    })
  }, true)
}

onUnmounted(() => {
  revokeEditorAccess()
  document.body.style.overflow = ''
  window.removeEventListener('storage', eventCheck)
  window.removeEventListener('message', winMsgHandle)
})
</script>

<template>
  <el-empty
    v-if="templateLoadError"
    :image="emptyStateIcons['load-failed']"
    :description="t('visualization.template_load_failed')"
  />
  <div
    class="dv-common-layout dv-teleport-query"
    :class="isDataEaseBi && !newWindowFromDiv && 'dataease-w-h'"
    v-loading="pageLoading"
    v-if="loadFinish && !mobileConfig && !templateLoadError"
  >
    <DbToolbar
      @recoverToPublished="doRecoverToPublished"
      @open-native-panel="authoringOpen = false"
    >
      <template #authoring>
        <EditorAssistantButton
          v-if="authoringReady"
          compact
          :expanded="authoringOpen"
          :controls="authoringMounted ? 'editor-assistant-panel' : undefined"
          @click="toggleAuthoring"
        />
      </template>
    </DbToolbar>
    <el-container
      class="dv-layout-container"
      :class="{ 'preview-content': editMode === 'preview' }"
      element-loading-background="rgba(0, 0, 0, 0)"
    >
      <!-- 中间画布 -->
      <main ref="dashboardStage" class="center" :class="{ 'de-screen-full': fullscreenFlag }">
        <de-canvas
          style="overflow-x: hidden"
          v-if="dataInitState"
          ref="deCanvasRef"
          :canvas-id="state.canvasId"
          :component-data="dashboardComponentData"
          :canvas-style-data="canvasStyleData"
          :canvas-view-info="canvasViewInfo"
          :font-family="canvasStyleData.fontFamily"
        ></de-canvas>
      </main>
      <AiEditorPanel
        id="editor-assistant-panel"
        v-if="authoringMounted"
        v-show="authoringOpen"
        :visible="authoringOpen"
        :dashboard-stage="dashboardStage"
        :dataset-tree="state.datasetTree"
        :key="authoringKey"
        :resource-id="authoringResourceId"
        canvas-type="dashboard"
        @close="authoringOpen = false"
      />
      <!-- 右侧侧组件列表 -->
      <dv-sidebar
        v-if="otherEditorShow"
        v-show="!authoringOpen"
        :theme-info="'light'"
        :title="otherEditorTitle"
        :width="420"
        :side-name="'componentProp'"
        :aside-position="'right'"
        :view="canvasViewInfo[curComponent.id]"
        :element="curComponent"
        class="left-sidebar"
      >
        <chart-error v-if="currentChartError" :err-msg="currentChartError" />
        <component v-else :is="currentAttr" :key="curComponent.id" :themes="'light'" />
      </dv-sidebar>
      <dv-sidebar
        v-show="!authoringOpen && !curComponent && !batchOptStatus && !hiddenListStatus"
        :theme-info="'light'"
        :title="t('visualization.dashboard_configuration')"
        :width="420"
        aside-position="right"
        side-name="canvas"
        class="left-sidebar"
      >
        <DbCanvasAttr></DbCanvasAttr>
      </dv-sidebar>
      <div v-if="viewEditorShow" v-show="!authoringOpen" style="height: 100%">
        <chart-error v-if="currentChartError" :err-msg="currentChartError" />
        <view-editor
          v-else
          :themes="'light'"
          :view="canvasViewInfo[curComponent ? curComponent.id : 'default']"
          :dataset-tree="state.datasetTree"
        ></view-editor>
      </div>
      <dv-sidebar
        v-if="batchOptStatus"
        :theme-info="'light'"
        :title="t('visualization.batch_style_set')"
        :width="280"
        aside-position="right"
        class="left-sidebar"
        :side-name="'batchOpt'"
      >
        <chart-style-batch-set></chart-style-batch-set>
      </dv-sidebar>
      <dv-sidebar
        v-if="hiddenListStatus"
        v-show="!authoringOpen"
        :theme-info="'light'"
        :title="t('visualization.hidden_components')"
        :width="280"
        aside-position="right"
        class="left-sidebar"
      >
        <DashboardHiddenComponent @cancel-hidden="cancelHidden"></DashboardHiddenComponent>
      </dv-sidebar>
    </el-container>
  </div>
  <MobileConfigPanel
    @pcMode="mobileConfig = false"
    v-else-if="loadFinish && mobileConfig && !templateLoadError"
  ></MobileConfigPanel>
  <NewWindowHandler
    v-if="appStore.getXpackValid"
    @loaded="XpackLoaded"
    @load-fail="XpackLoaded"
  ></NewWindowHandler>
  <ThresholdDialog v-if="loadFinish && appStore.getXpackValid"></ThresholdDialog>
  <canvas-cache-dialog
    v-if="loadFinish"
    v-show="canvasCacheOutRefShow"
    ref="canvasCacheOutRef"
    @doUseCache="doUseCache"
  ></canvas-cache-dialog>
</template>

<style lang="less">
.dv-common-layout {
  height: 100vh;
  width: 100vw;

  .dv-layout-container {
    height: calc(100vh - @top-bar-height);
    .left-sidebar {
      height: 100%;
    }
    .center {
      display: flex;
      flex-direction: column;
      height: 100%;
      flex: 1;
      position: relative;
      overflow: auto;
      .content {
        flex: 1;
        width: 100%;
        .db-canvas {
          padding: 2px;
          background-size: 100% 100% !important;
          overflow-y: auto;
          width: 100%;
          height: 100%;
        }
      }
    }
    .right-sidebar {
      height: 100%;
    }
  }

  &.dataease-w-h {
    height: 100%;
    width: 100%;
    .dv-layout-container {
      height: calc(100% - @top-bar-height);
    }
  }
}

.preview-aside {
  border: 0px !important;
  width: 0px !important;
  overflow: hidden;
  padding: 0px;
}

.preview-content {
  :deep(.editor-light) {
    border: 0 !important;
  }
}
</style>
