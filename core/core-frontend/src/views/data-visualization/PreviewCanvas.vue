<script setup lang="ts">
import { useLatestQuery } from '@/hooks/web/useQueryScope'
const canvasQuery = useLatestQuery('canvas-load')
import request from '@/config/axios'
import { queryDefaultSnapshot } from '@/utils/queryDefaultSnapshot'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { useLinkStoreWithOut } from '@/store/modules/link'
import {
  computed,
  nextTick,
  onMounted,
  onUnmounted,
  reactive,
  ref,
  watch,
  defineAsyncComponent
} from 'vue'
import DePreview from '@/components/data-visualization/canvas/DePreview.vue'
import router from '@/router'
import { useEmitt } from '@/hooks/web/useEmitt'
import { initCanvasData, onInitReady } from '@/utils/canvasUtils'
import { queryTargetVisualizationJumpInfo } from '@/api/visualization/linkJump'
import { Base64 } from 'js-base64'
import { getOuterParamsInfo } from '@/api/visualization/outerParams'
import { ElMessage } from 'element-plus-secondary'
import { useEmbedded } from '@/store/modules/embedded'
import { useI18n } from '@/hooks/web/useI18n'
import { propTypes } from '@/utils/propTypes'
import { downloadCanvas2 } from '@/utils/imgUtils'
import { isLink, setTitle, shareAllows } from '@/utils/utils'
import EmptyBackground from '../../components/empty-background/src/EmptyBackground.vue'
import { useRoute } from 'vue-router_2'
import { filterEnumMapSync } from '@/utils/componentUtils'
import CanvasOptBar from '@/components/visualization/CanvasOptBar.vue'
import { useAppStoreWithOut } from '@/store/modules/app'
const NewWindowHandler = defineAsyncComponent(
  () => import('@/views/component/embedded-iframe/NewWindowHandler.vue')
)
const AiReading = defineAsyncComponent(() => import('@/views/visualization/ai/AiReading.vue'))
const Entrances = defineAsyncComponent(
  () => import('@/views/component/embedded-iframe/Entrances.vue')
)
const routeWatch = useRoute()

const dvMainStore = dvMainStoreWithOut()
const linkStore = useLinkStoreWithOut()
const { t } = useI18n()
const embeddedStore = useEmbedded()
const appStore = useAppStoreWithOut()
const previewCanvasContainer = ref(null)
const downloadStatus = ref(false)
const state = reactive({
  canvasDataPreview: null,
  canvasStylePreview: null,
  canvasViewInfoPreview: null,
  dvInfo: null,
  curPreviewGap: 0,
  initState: true,
  editPreview: false,
  showPosition: 'preview',
  showOffset: {
    top: 3,
    left: 3
  }
})

const props = defineProps({
  publicLinkStatus: {
    type: Boolean,
    required: false,
    default: false
  },
  isSelector: {
    type: Boolean,
    default: false
  },
  outerId: {
    type: String,
    required: false
  },
  ticketArgs: propTypes.string.def(null)
})

let reportDefaultsKey: string | undefined
onUnmounted(() => {
  if (reportDefaultsKey) delete window[reportDefaultsKey]
})
const loadCanvasDataAsync = async (dvId, dvType, ignoreParams = false) => {
  if (reportDefaultsKey) delete window[reportDefaultsKey]
  reportDefaultsKey = undefined
  const jumpInfoParam = embeddedStore.jumpInfoParam || router.currentRoute.value.query.jumpInfoParam
  let jumpParam
  // 获取外部跳转参数
  if (jumpInfoParam) {
    jumpParam = JSON.parse(Base64.decode(decodeURIComponent(jumpInfoParam)))
    const jumpRequestParam = {
      sourceDvId: jumpParam.sourceDvId,
      sourceViewId: jumpParam.sourceViewId,
      sourceFieldId: null,
      targetDvId: dvId,
      resourceTable: state.editPreview ? 'snapshot' : 'core'
    }
    try {
      // 刷新跳转目标仪表板联动信息
      await queryTargetVisualizationJumpInfo(jumpRequestParam).then(rsp => {
        dvMainStore.setNowTargetPanelJumpInfo(rsp.data)
      })
    } catch (e) {
      console.error(e)
    }
  }

  let argsObject = null
  try {
    argsObject = JSON.parse(props.ticketArgs)
  } catch (error) {
    console.error(error)
  }
  const hasTicketArgs = argsObject && Object.keys(argsObject)

  // 添加外部参数
  let attachParam = jumpParam?.attachParams
  await getOuterParamsInfo(dvId).then(rsp => {
    dvMainStore.setNowPanelOuterParamsInfoV2(rsp.data, dvId)
  })

  // 外部参数（iframe 或者 iframe嵌入）
  const attachParamsEncode = router.currentRoute.value.query.attachParams
  if (attachParamsEncode || hasTicketArgs) {
    try {
      if (!!attachParamsEncode) {
        attachParam = JSON.parse(Base64.decode(decodeURIComponent(attachParamsEncode)))
      }
      if (hasTicketArgs) {
        attachParam = Object.assign({}, attachParam, argsObject)
      }
    } catch (e) {
      console.error(e)
      ElMessage.error(t('visualization.outer_param_decode_error'))
    }
  }

  const initBrowserTimer = () => {
    if (state.canvasStylePreview.refreshBrowserEnable && isLink()) {
      const gap = state.canvasStylePreview.refreshBrowserUnit === 'minute' ? 60 : 1
      const browserRefreshTime = state.canvasStylePreview.refreshBrowserTime * gap * 1000
      setTimeout(() => {
        window.location.reload()
      }, browserRefreshTime)
    }
  }

  await initCanvasData(
    dvId,
    {
      busiFlag: dvType,
      resourceTable: state.editPreview ? 'snapshot' : 'core',
      onlyPreview: !!props.outerId,
      awaitLoad: props.publicLinkStatus,
      queryRequest: canvasQuery.start()
    },
    async function ({
      canvasDataResult,
      canvasStyleResult,
      dvInfo,
      canvasViewInfoPreview,
      curPreviewGap
    }) {
      state.dvInfo = dvInfo
      if (state.dvInfo.status) {
        if (jumpParam || (!ignoreParams && attachParam)) {
          await filterEnumMapSync(canvasDataResult)
        }
      }
      state.canvasDataPreview = canvasDataResult
      if (router.currentRoute.value.query.taskId) {
        reportDefaultsKey = `de-report-query-defaults-${dvId}`
        window[reportDefaultsKey] = () => queryDefaultSnapshot(canvasDataResult, t)
      }
      state.canvasStylePreview = canvasStyleResult
      state.canvasViewInfoPreview = canvasViewInfoPreview
      if (state.editPreview) {
        state.dvInfo.status = 1
      }
      state.curPreviewGap = curPreviewGap
      if (state.dvInfo.status) {
        if (jumpParam) {
          dvMainStore.addViewTrackFilter(jumpParam)
        }
        if (!ignoreParams) {
          state.initState = false
          dvMainStore.addOuterParamsFilter(attachParam)
          state.initState = true
        }
      }

      if (props.publicLinkStatus) {
        // 设置浏览器title为当前仪表板名称
        document.title = dvInfo.name
        setTitle(dvInfo.name)
      }
      initBrowserTimer()
      await nextTick(() => {
        onInitReady({ resourceId: dvId })
      })
    }
  )
}

const downloadH2 = type => {
  if (!shareAllows(4)) return
  downloadStatus.value = true
  nextTick(() => {
    const vueDom = previewCanvasContainer.value.querySelector('.canvas-container')
    downloadCanvas2(type, vueDom, state.dvInfo.name, () => {
      downloadStatus.value = false
    })
  })
}
// 监听路由变化
// 监听路由变化
watch(
  () => ({ path: routeWatch.path, params: routeWatch.params }),
  () => {
    location.reload() // 重新加载浏览器页面
  },
  { deep: true }
)

let p = null
let p1 = null
// 子组件可能在父组件 onMounted 之前同步触发事件，Promise 需在 setup 阶段创建
const xpackReadyPromise = new Promise(r => (p = r))
const iframeReadyPromise = new Promise(r => (p1 = r))
const XpackLoaded = () => p(true)
const initIframe = () => p1(true)
onMounted(async () => {
  useEmitt({
    name: 'canvasDownload',
    callback: function (type = 'img') {
      downloadH2(type)
    }
  })
  console.info('Preview Canvas init')
  if (!props.outerId && appStore.getXpackValid) {
    await Promise.all([xpackReadyPromise, iframeReadyPromise])
  }
  console.info('Preview Canvas Promise End')
  // 公共链接 iframe 场景：父页面将 linkToken 注入 URL，在第一个 API 请求发出前初始化
  const { linkToken } = router.currentRoute.value.query
  if (linkToken) {
    linkStore.setLinkToken(linkToken as string)
  }
  let dvId = props.outerId || embeddedStore.dvId || router.currentRoute.value.query.dvId
  if (router.currentRoute.value.query.jumpInfoParam && router.currentRoute.value.query.dvId) {
    dvId = router.currentRoute.value.query.dvId
  }
  // 检查外部参数
  const ignoreParams = router.currentRoute.value.query.ignoreParams === 'true'
  const isPopWindow = router.currentRoute.value.query.popWindow === 'true'
  const isFrameFlag = window.self !== window.top
  state.editPreview = router.currentRoute.value.query.editPreview === 'true'
  dvMainStore.setIframeFlag(isFrameFlag)
  dvMainStore.setIsPopWindow(isPopWindow)
  state.showPosition = state.editPreview ? 'edit-preview' : 'preview'
  const { dvType, callBackFlag, taskId, showWatermark } = router.currentRoute.value.query
  if (!!taskId) {
    dvMainStore.setCanvasAttachInfo({ taskId, showWatermark })
  }
  if (dvId) {
    if (linkStore.getLinkToken) {
      const permissions = await request.get({ url: `/share/visitorPermissions/${dvId}` })
      linkStore.setVisitorPermissions(permissions.data)
    }
    await loadCanvasDataAsync(dvId, dvType, ignoreParams)
    return
  }
  dvMainStore.setEmbeddedCallBack(callBackFlag || 'no')
})

const dataVKeepSize = computed(() => {
  return state.canvasStylePreview?.screenAdaptor === 'keep'
})

const freezeStyle = computed(() => [
  { '--top-show-offset': state.showOffset.top },
  { '--left-show-offset': state.showOffset.left }
])

defineExpose({
  loadCanvasDataAsync
})
</script>

<template>
  <div
    class="content"
    data-reading-canvas
    v-loading="!state.initState"
    :class="{ 'canvas_keep-size': dataVKeepSize }"
    ref="previewCanvasContainer"
    :style="freezeStyle"
  >
    <AiReading
      v-if="
        state.initState &&
        state.dvInfo?.id &&
        state.dvInfo.status &&
        !state.editPreview &&
        !downloadStatus &&
        !isLink() &&
        !props.isSelector &&
        !props.publicLinkStatus &&
        !props.ticketArgs &&
        !appStore.getIsIframe &&
        !appStore.getIsDataEaseBi &&
        routeWatch?.path === '/preview'
      "
      class="standalone-reading"
      :key="state.dvInfo.id"
      :resource-id="String(state.dvInfo.id)"
      :canvas-type="state.dvInfo.type === 'dataV' ? 'dataV' : 'dashboard'"
    />
    <canvas-opt-bar
      style="position: fixed"
      canvas-id="canvas-main"
      :canvas-style-data="state.canvasStylePreview || {}"
      :component-data="state.canvasDataPreview || []"
    ></canvas-opt-bar>
    <de-preview
      ref="dvPreview"
      v-if="state.canvasStylePreview && state.initState"
      :component-data="state.canvasDataPreview"
      :canvas-style-data="state.canvasStylePreview"
      :canvas-view-info="state.canvasViewInfoPreview"
      :dv-info="state.dvInfo"
      :cur-gap="state.curPreviewGap"
      :is-selector="props.isSelector"
      :download-status="downloadStatus"
      :show-pop-bar="true"
      :show-position="state.showPosition"
      :show-linkage-button="false"
    ></de-preview>
    <empty-background
      v-if="!state.initState"
      :description="t('visualization.no_params_tips')"
      img-type="noneWhite"
    />
  </div>
  <NewWindowHandler v-if="appStore.getXpackValid" @loaded="XpackLoaded" @load-fail="XpackLoaded">
  </NewWindowHandler>

  <Entrances
    v-if="appStore.getXpackValid"
    @init-iframe="initIframe"
    @load-fail="initIframe"
  ></Entrances>
</template>

<style lang="less" scoped>
::-webkit-scrollbar {
  display: none;
}

.standalone-reading {
  position: fixed;
  inset-block-start: 12px;
  inset-inline-end: 12px;
  z-index: 10;
}

.content {
  position: relative;
  background-color: #ffffff;
  width: 100%;
  height: 100vh;
  align-items: center;
  overflow-x: hidden;
  overflow-y: auto;
}
</style>
