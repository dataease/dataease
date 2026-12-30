<template>
  <div
    class="rich-main-class"
    :class="{ 'edit-model': canEdit }"
    @keydown.stop
    @keyup.stop
    @dblclick="setEdit"
    @click="onClick"
    :style="richTextStyle"
  >
    <chart-error
      v-if="isError"
      :err-msg="errMsg"
      :message-key="messageKey"
      :annual-title="view?.title"
      :dark="themes === 'dark'"
      :retry="retry"
    />
    <editor
      v-if="editShow && !isError"
      v-model="myValue"
      class="custom-text-content"
      :style="wrapperStyle"
      :id="tinymceId"
      :init="init"
      :disabled="!canEdit || disabled"
    />
    <div
      class="rich-placeholder"
      :class="{ 'rich-placeholder--dark': themes === 'dark' }"
      v-if="showPlaceHolder"
    >
      {{ init.outer_placeholder }}
    </div>
  </div>
</template>

<script setup lang="ts">
import { formatDataEaseBi, getResourceBaseUrl } from '@/utils/url'
import { getEditorLanguage } from '@/components/rich-text/editorLanguage'
import tinymce from 'tinymce/tinymce' // tinymce默认hidden，不引入不显示
import 'tinymce/tinymce'
import Editor from '@tinymce/tinymce-vue'
import 'tinymce/models/dom'
import 'tinymce/themes/silver'
// Icon
import 'tinymce/icons/default'
// 引入插件
// 源代码
import 'tinymce/plugins/code'
import 'tinymce/themes/silver/theme' // 编辑器主题
import 'tinymce/icons/default' // 引入编辑器图标icon，不引入则不显示对应图标
// 引入编辑器插件（基本免费插件都在这儿了）
import 'tinymce/plugins/advlist' // 高级列表
import 'tinymce/plugins/autolink' // 自动链接
import 'tinymce/plugins/link' // 超链接
import 'tinymce/plugins/image' // 插入编辑图片
import 'tinymce/plugins/lists' // 列表插件
import 'tinymce/plugins/charmap' // 特殊字符
import 'tinymce/plugins/media' // 插入编辑媒体
import 'tinymce/plugins/wordcount' // 字数统计
import 'tinymce/plugins/table' // 表格
import 'tinymce/plugins/directionality'
import 'tinymce/plugins/nonbreaking'
import 'tinymce/plugins/pagebreak'
import './plugins' //自定义插件
import { parseRichTextHtml, sanitizeRichTextHtml } from './richTextHtml'
import { computed, nextTick, reactive, ref, toRefs, watch, onMounted, PropType } from 'vue'
import { snapshotStoreWithOut } from '@/store/modules/data-visualization/snapshot'
import eventBus from '@/utils/eventBus'
import { guid } from '@/views/visualized/data/dataset/form/util'
import { useChartDataLoader, useChartQueryFailure } from '@/hooks/web/useChartDataLoader'
import { useLatestQuery } from '@/hooks/web/useQueryScope'
import { provideChartRuntimeCache } from '@/hooks/web/useChartRuntimeCache'
import { storeToRefs } from 'pinia'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import ChartError from '@/views/chart/components/views/components/ChartError.vue'
import { useEmitt } from '@/hooks/web/useEmitt'
import { valueFormatter } from '@/views/chart/components/js/formatter'
import { parseJson } from '@/views/chart/components/js/util'
import { mappingColorCustom } from '@/views/chart/components/js/panel/common/common_table'
import { CHART_FONT_FAMILY_ORIGIN } from '@/views/chart/components/editor/util/chart'
import { useAppearanceStoreWithOut } from '@/store/modules/appearance'
const snapshotStore = snapshotStoreWithOut()
const dvMainStore = dvMainStoreWithOut()
const { mobileInPc } = storeToRefs(dvMainStore)
const appearanceStore = useAppearanceStoreWithOut()
import { useI18n } from '@/hooks/web/useI18n'
const { t } = useI18n()
const props = defineProps({
  view: { type: Object, required: false },
  scale: {
    type: Number,
    required: false,
    default: 1
  },
  element: {
    type: Object
  },
  editMode: {
    type: String,
    require: false,
    default: 'edit'
  },
  active: {
    type: Boolean,
    require: false,
    default: false
  },
  // 是否禁用
  disabled: {
    type: Boolean,
    default: false
  },
  showPosition: {
    type: String,
    required: false,
    default: 'preview'
  },
  themes: {
    type: String as PropType<EditorTheme>,
    default: 'dark'
  },
  //图表渲染id后缀
  suffixId: {
    type: String,
    required: false,
    default: 'common'
  }
})

const { element, editMode, active, disabled, showPosition, suffixId } = toRefs(props)
const state = reactive({
  emptyValue: '-',
  data: null,
  viewDataInfo: null,
  totalItems: 0,
  firstRender: true,
  previewFirstRender: true
})
const dataRowSelect = ref({})
const dataRowNameSelect = ref({})
const dataRowNameSelectSource = ref({})
const dataRowFiledName = ref([])
const initReady = ref(false)
const editShow = ref(true)
const canEdit = ref(false)
// 初始化配置
const chartRuntime = provideChartRuntimeCache(
  () => props.view as Chart,
  () => props.showPosition
)
const failure = useChartQueryFailure(chartRuntime, () => props.showPosition)
const { isError, errMsg, messageKey, retry } = failure
const tinymceId =
  'tinymce-view-' +
  element.value.id +
  '-' +
  suffixId.value +
  '-' +
  showPosition.value +
  '-' +
  chartRuntime.id
const myValue = ref('')

const systemFontFamily = appearanceStore.fontList.map(item => item.name)
const curFontFamily = () => {
  let result = ''
  CHART_FONT_FAMILY_ORIGIN.concat(
    appearanceStore.fontList.map(ele => ({
      name: ele.name,
      value: ele.name
    }))
  ).forEach(font => {
    result = result + font.name + '=' + font.value + ';'
  })
  return result
}
const outerPlaceholder = t('visualization.component_input_tips')
const init = ref({
  selector: '#' + tinymceId,
  toolbar_items_size: 'small',
  ...getEditorLanguage(),
  skin_url: formatDataEaseBi(`${getResourceBaseUrl()}tinymce-dataease-private/skins/ui/oxide`), // 皮肤
  content_css: formatDataEaseBi(
    `${getResourceBaseUrl()}tinymce-dataease-private/skins/content/default/content.css`
  ),
  plugins:
    'vertical-content advlist autolink link image lists charmap  media wordcount table directionality pagebreak letterspacing', // 插件
  // 工具栏
  toolbar:
    'undo redo | fontfamily fontsize |forecolor backcolor bold italic letterspacing |underline strikethrough link lineheight| blocks |' +
    'top-align center-align bottom-align | alignleft aligncenter alignright | bullist numlist |' +
    ' blockquote subscript superscript removeformat | table image ',
  toolbar_location: '/',
  font_family_formats: curFontFamily(),
  font_size_formats:
    '12px 14px 16px 18px 20px 22px 24px 28px 32px 36px 42px 48px 56px 72px 80px 90px 100px 110px 120px 140px 150px 170px 190px 210px', // 字体大小
  menubar: false,
  placeholder: '',
  outer_placeholder: outerPlaceholder,
  inline: true, // 开启内联模式
  // 粘贴样式由富文本白名单过滤，保留通过校验的字号、颜色等排版。
  paste_remove_styles_if_webkit: false,
  branding: false,
  relative_urls: false,
  remove_script_host: false,
  convert_urls: false,
  vertical_align: element.value.propValue.verticalAlign,
  table_default_styles: {
    width: '400px' // 或者使用 table_default_styles 设置宽度，单位为 px
  },
  setup: function (editor) {
    let cloneHandle = null // 用于存储克隆的手柄
    let originalHandle = null // 用于存储原始手柄
    editor.on('BeforeSetContent', event => {
      // TinyMCE 的撤销、重做使用已渲染的内部 HTML，保留其选区标记。
      if (event.format !== 'raw' && event.format !== 'text') {
        event.content = sanitizeRichTextHtml(event.content)
      }
    })
    editor.on('PastePreProcess', event => {
      event.content = sanitizeRichTextHtml(event.content)
    })
    editor.on('SetContent', event => {
      // 粘贴插入不一定触发 v-model 默认监听的 input 或 change。
      if (event.paste && canEdit.value && !event.isDefaultPrevented()) {
        myValue.value = editor.getContent()
      }
    })
    editor.on('init', () => {
      const doc = editor.getDoc()
      // 监测 mouseup、mousedown 和 mousemove 事件
      // 1.单元格问题 因为缩放问题 导致拖拽的坐标系有偏差，此处隐藏原有拖拽定位bar,并根据
      // 缩放比例动态调整时间定位bar的位置，这会代理鼠标移速和bar移速不同步问题，不过bar定位是准确的
      // 可以解决因为缩放导致tinymce 内部坐标系出错问题
      doc.addEventListener('mousedown', event => {
        nextTick(() => {
          originalHandle = event.target.closest('.ephox-snooker-resizer-bar-dragging')
          if (originalHandle) {
            // 克隆原始手柄
            cloneHandle = originalHandle.cloneNode(true)
            cloneHandle.style.zIndex = 9999 // 提升克隆手柄的层级
            originalHandle.style.display = 'none' // 隐藏原始手柄
            // 将克隆手柄添加到原手柄的父元素中
            const parentDiv = originalHandle.parentNode // 获取原手柄的父元素
            parentDiv.appendChild(cloneHandle) // 将克隆手柄添加到父元素中
          }
        })
      })

      // 监听 mousemove 事件以更新克隆手柄位置
      doc.addEventListener('mousemove', event => {
        if (cloneHandle) {
          // // 计算鼠标移动的距离
          if (cloneHandle.offsetHeight > cloneHandle.offsetWidth) {
            // 计算鼠标移动的距离
            const offsetX = event.movementX * props.scale // 使用缩放比例进行调整
            cloneHandle.style.left = `${cloneHandle.offsetLeft + offsetX}px` // 更新克隆手柄的位置
          } else {
            // 计算鼠标移动的距离
            const offsetY = event.movementY * props.scale // 使用缩放比例进行调整
            cloneHandle.style.top = `${cloneHandle.offsetTop + offsetY}px` // 更新克隆手柄的位置
          }
        }
      })

      // 监听 mouseup 事件以结束调整
      doc.addEventListener('mouseup', event => {
        if (cloneHandle) {
          // 显示原始手柄并移除克隆手柄
          originalHandle.style.display = ''
          if (cloneHandle) {
            cloneHandle.parentNode?.removeChild(cloneHandle) // 获取原手柄的父元素
          }
          cloneHandle = null
          originalHandle = null
        }
      })

      // 函数：根据缩放比例调整 .mce-resizehandle 的位置和大小
      const adjustResizeHandles = (aLeft, aTop) => {
        nextTick(() => {
          const nodeRt = doc.getElementById('mceResizeHandlene')
          const nodeRb = doc.getElementById('mceResizeHandlese')
          const nodeLb = doc.getElementById('mceResizeHandlesw')
          if (nodeRt) {
            nodeRt.style.left = `${aLeft}px`
          }
          if (nodeRb) {
            nodeRb.style.left = `${aLeft}px`
            nodeRb.style.top = `${aTop}px`
          }
          if (nodeLb) {
            nodeLb.style.top = `${aTop}px`
          }
        })
      }

      // 监听 ObjectSelected 事件，点击表格时触发调整
      editor.on('ObjectSelected', event => {
        if (event.target.nodeName === 'TABLE') {
          adjustResizeHandles(
            event.target.offsetWidth + event.target.offsetLeft,
            event.target.offsetHeight + event.target.offsetTop
          )
        }
      })

      // 监听 ObjectResized 事件，更新调整大小句柄
      // 在表格调整大小结束时
      // 解决移动表格corner点位resize时因为缩放导致的坐标系放大问题，进而导致移动错位问题
      editor.on('ObjectResized', function (e) {
        const { target, width, height, origin } = e
        if (target.nodeName === 'TABLE' && origin.indexOf('corner') > -1) {
          // 将最终调整的宽高根据缩放比例重设
          target.style.width = `${width}px`
          target.style.height = `${height}px`
        } else if (target.nodeName === 'TABLE' && origin.indexOf('bar-col') > -1) {
          // do nothing
        }
      })
    })
  }
})

const editStatus = computed(() => {
  return editMode.value === 'edit'
})

watch(
  () => active.value,
  val => {
    if (!val) {
      const ed = tinymce.get(tinymceId)
      if (canEdit.value) {
        element.value.propValue.textValue = ed?.getContent()
      }
      element.value['editing'] = false
      canEdit.value = false
      reShow()
      myValue.value = assignment(element.value.propValue.textValue)
      ed?.setContent(myValue.value)
    }
  }
)

watch(
  () => myValue.value,
  () => {
    if (canEdit.value) {
      const ed = tinymce.get(tinymceId)
      element.value.propValue.textValue = ed?.getContent()
    }
    if (initReady.value && canEdit.value) {
      snapshotStore.recordSnapshotCache('renderChart', element.value.id)
    }
    initFontFamily(myValue.value)
  }
)
const ALIGN_MAP = {
  'top-align': {},
  'center-align': {
    margin: 'auto'
  },
  'bottom-align': {
    'margin-top': 'auto'
  }
}
const wrapperStyle = computed(() => {
  const align = element.value.propValue.verticalAlign
  if (!align) {
    return {}
  }
  return ALIGN_MAP[align]
})
useEmitt({
  name: 'vertical-change-' + tinymceId,
  callback: align => {
    element.value.propValue.verticalAlign = align
  }
})

const viewInit = () => {
  useEmitt({
    name: 'fieldSelect-' + element.value.id,
    callback: function (val) {
      fieldSelect(val)
    }
  })
  tinymce.init({})
  myValue.value = assignment(element.value.propValue.textValue)
}
const initCurFieldsChange = () => {
  if (!canEdit.value) {
    myValue.value = assignment(element.value.propValue.textValue)
    const ed = tinymce.get(tinymceId)
    ed?.setContent(myValue.value)
  }
}

// A report uses the native formatting rules. In automatic mode the requested
// precision is a minimum, so a model cannot round away significant decimals.
function formatReportToken(mark: HTMLElement, fieldName: string, value: string) {
  const raw = dataRowNameSelectSource.value[fieldName]
  if (mark.closest('.dr-delta')) {
    const measured = Number(raw)
    mark.classList.toggle('dr-up', measured > 0)
    mark.classList.toggle('dr-down', measured < 0)
  }
  const config = props.view?.yAxis?.find((axis: Axis) => axis.name === fieldName)?.formatterCfg
  const unit = mark.nextElementSibling
  if (
    unit?.classList.contains('dr-unit') &&
    (raw == null || config?.suffix || config?.type === 'percent' || Number(config?.unit || 1) !== 1)
  )
    unit.remove()
  if (config?.type !== 'auto' || !/^-?[0-9,]+(?:\.[0-9]+)?$/.test(value)) return value
  const digits = Math.min(4, config.decimalCount || 0)
  if (digits <= 0) return value
  const [whole, fraction = ''] = value.split('.')
  return whole + '.' + fraction.padEnd(digits, '0')
}

const assignment = (templateHtml: string) => {
  if (!templateHtml) return ''

  const template = parseRichTextHtml(templateHtml)
  const year = String(state.viewDataInfo?.data?.resolvedReportYear || '')
  if (/^(19|20|21)\d{2}$/.test(year)) {
    const labels = template.content.querySelectorAll('.de-report .dr-report-year')
    labels.forEach(label => {
      label.textContent = year + ' · ' + label.textContent
    })
  }
  const thresholdStyleInfo = conditionAdaptor(state.viewDataInfo)
  const walker = document.createTreeWalker(template.content, NodeFilter.SHOW_TEXT)
  const textNodes: Text[] = []
  while (walker.nextNode()) textNodes.push(walker.currentNode as Text)

  for (const node of textNodes) {
    const text = node.data
    if (!text.includes('[')) continue
    const fragment = document.createDocumentFragment()
    let offset = 0
    for (const match of text.matchAll(/\[(.+?)\]/g)) {
      const [token, fieldName] = match
      if (!dataRowFiledName.value.includes(token)) continue

      const { index = 0 } = match
      fragment.append(text.slice(offset, index))
      const value = dataRowNameSelect.value[fieldName]
      const thresholdStyle = thresholdStyleInfo?.[fieldName]
      const mark = node.parentElement
      const formatted = String((value === 0 ? 0 : value || state.emptyValue) ?? '')
      const replacement =
        mark?.classList.contains('dr-number') && mark.closest('.de-report')
          ? formatReportToken(mark, fieldName, formatted)
          : formatted
      if (!initReady.value && !value && value !== 0) {
        fragment.append(`[${t('visualization.data_loading')}]`)
      } else if (thresholdStyle) {
        const span = document.createElement('span')
        span.style.color = thresholdStyle.color
        span.style.backgroundColor = thresholdStyle.backgroundColor
        span.textContent = replacement
        fragment.append(span)
      } else {
        fragment.append(replacement)
      }
      offset = index + token.length
    }
    if (offset > 0) {
      fragment.append(text.slice(offset))
      node.replaceWith(fragment)
    }
  }

  template.content.querySelectorAll('.base-selected').forEach(node => {
    node.classList.remove('base-selected')
  })
  // 预览保留 DataEase 站内跳转地址的转换规则。
  template.content.querySelectorAll('a[href^="#/"]').forEach(link => {
    link.setAttribute('href', '/' + link.getAttribute('href'))
  })
  const content = template.innerHTML
  resetSelect()
  initFontFamily(content)
  return content
}

// Applying an editor proposal and restoring history replace the component object. TinyMCE
// keeps its own document; typing in the mounted editor mutates the current object in place.
watch(
  () => element.value,
  (current, previous) => {
    const html = current.propValue?.textValue
    if (html === previous?.propValue?.textValue) return
    const next = canEdit.value ? sanitizeRichTextHtml(html) : assignment(html)
    const ed = tinymce.get(tinymceId)
    const bookmark = canEdit.value && ed?.hasFocus() ? ed.selection.getBookmark(2, true) : null
    if (ed?.initialized && ed.getContent() !== next) {
      ed.setContent(next)
      if (bookmark) ed.selection.moveToBookmark(bookmark)
    }
    myValue.value = next
  },
  { flush: 'post' }
)

const encodeHTMLEntities = (text: unknown): string =>
  String(text ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
const initFontFamily = htmlText => {
  const regex = /font-family:\s*([^;"]+);/g
  let match
  while ((match = regex.exec(htmlText)) !== null) {
    const font = match[1].trim()
    if (systemFontFamily.includes(font)) {
      appearanceStore.setCurrentFont(font)
    }
  }
}
const fieldSelect = field => {
  const ed = tinymce.get(tinymceId)
  const fieldId = 'changeText-' + guid()
  const value =
    '<span id="' +
    fieldId +
    '"><span class="mceNonEditable" contenteditable="false">[' +
    encodeHTMLEntities(field.name) +
    ']</span></span>'
  const attachValue = '<span id="attachValue">&nbsp;</span>'
  ed.insertContent(value)
  ed.insertContent(attachValue)
  snapshotStore.resetStyleChangeTimes()
}
const onClick = (event: MouseEvent) => {
  const paragraph = event.target instanceof Element ? event.target.closest('p') : null
  if (paragraph && (event.currentTarget as HTMLElement).contains(paragraph)) {
    event.stopPropagation()
  }

  if (canEdit.value) {
    const ed = tinymce.get(tinymceId)
    if (!ed?.selection) {
      return
    }
    const node = ed.selection.getNode()
    resetSelect(node)
  }
}
const resetSelect = (node?) => {
  const edInner = tinymce.get(tinymceId)
  if (edInner?.dom) {
    edInner.dom.select('.base-selected').forEach(nodeInner => {
      nodeInner.classList.remove('base-selected')
    })
    const field = node?.parentElement
    if (field?.id.startsWith('changeText-')) {
      field.classList.add('base-selected')
      edInner.selection.select(field)
    }
  }
}

const computedCanEdit = computed<boolean>(() => {
  return (
    ['canvas', 'canvasDataV', 'edit'].includes(showPosition.value) &&
    editStatus.value &&
    canEdit.value === false &&
    !isError.value &&
    !disabled.value &&
    !mobileInPc.value
  )
})

const showPlaceHolder = computed<boolean>(() => {
  return (
    computedCanEdit.value && (myValue.value == undefined || myValue.value == '') && !isError.value
  )
})

const editActive = computed<boolean>(() => {
  if (element.value.canvasId.includes('Group') && !active.value) {
    return false
  } else {
    return true
  }
})

const setEdit = () => {
  setTimeout(() => {
    if (computedCanEdit.value && editActive.value) {
      canEdit.value = true
      element.value['editing'] = true
      myValue.value = sanitizeRichTextHtml(element.value.propValue.textValue)
      const ed = tinymce.get(tinymceId)
      ed.setContent(myValue.value)
      reShow()
    }
  })
}
const reShow = () => {
  editShow.value = false
  nextTick(() => {
    editShow.value = true
    editCursor()
  })
}

const editCursor = () => {
  setTimeout(() => {
    const myDiv = document.getElementById(tinymceId)
    // Focus the cursor on the end of the text
    const range = document.createRange()
    const sel = window.getSelection()
    if (myDiv && myDiv.childNodes.length) {
      const lastNode = myDiv.childNodes[myDiv.childNodes.length - 1]
      // 文本节点用字符长度，元素节点用子节点数量作为可用偏移的上限
      const maxOffset =
        lastNode.nodeType === Node.TEXT_NODE
          ? lastNode.textContent?.length ?? 0
          : lastNode.childNodes.length
      range.setStart(lastNode, Math.min(1, maxOffset))
      range.collapse(false)
      if (sel) {
        sel.removeAllRanges()
        sel.addRange(range)
      }
    }
    // For some browsers, it may be necessary to set the cursor to the end in another way
    if (myDiv && myDiv.focus) {
      myDiv.focus()
    }
    tinymce.init({
      selector: tinymceId,
      plugins: 'table',
      setup: function (editor) {
        editor.on('init', function () {
          console.info('====init====')
        })
      }
    })
  }, 100)
}

const updateEmptyValue = view => {
  state.emptyValue =
    view?.senior?.functionCfg?.emptyDataStrategy === 'custom'
      ? view.senior.functionCfg.emptyDataCustomValue || ''
      : '-'
}

const checkCompareCalc = view => {
  let compareCount = 0
  view.yAxis?.forEach(item => {
    if (item?.compareCalc?.type !== 'none') {
      compareCount++
    }
  })
  return compareCount > 0
}

const getData = useChartDataLoader()
const dataQuery = useLatestQuery('chart-data')
const invalidateQuery = () => {
  dataQuery.invalidate()
  failure.clear()
}

const calcData = (view: Chart, callback) => {
  const request = dataQuery.start()
  try {
    failure.clear()
    updateEmptyValue(view)
    if (view.tableId || view['dataFrom'] === 'template') {
      const v = JSON.parse(JSON.stringify(view))
      if (!checkCompareCalc(view)) {
        v.resultCount = 1
        v.resultMode = 'custom'
      }
      const report = (message?: string, key?: string) => {
        state.data = null
        state.viewDataInfo = null
        state.totalItems = 0
        clearFields()
        failure.capture(request, message, () => calcData(v, undefined), key)
      }
      return getData(v, request)
        .then(res => {
          if (!request.isCurrent()) return
          if (res.code && res.code !== 0) {
            report(res.msg, res.messageKey)
          } else {
            state.data = res?.data
            state.viewDataInfo = res
            state.totalItems = res?.totalItems
            const curViewInfo = chartRuntime.view
            // 此处是编辑时使用，多仪表板嵌入 canvasViewInfo 会被覆盖可能出现无法读取情况
            if (res.data && curViewInfo) {
              curViewInfo['curFields'] = res.data.fields
            }
            chartRuntime.setDetails(res)
            if (chartRuntime.publishToStore) dvMainStore.setViewDataDetails(element.value.id, res)
            initReady.value = true
            initCurFields(res)
          }
          callback?.()
          nextTick(() => {
            if (!request.isCurrent()) return
            initReady.value = true
          })
        })
        .catch(() => {
          if (!request.isCurrent()) return
          report()
          nextTick(() => {
            if (!request.isCurrent()) return
            initReady.value = true
          })
          callback?.()
        })
        .finally(request.finish)
    } else if (!view.tableId) {
      state.data = []
      state.viewDataInfo = {}
      state.totalItems = 0
      const curViewInfo = chartRuntime.view
      if (curViewInfo) {
        curViewInfo['curFields'] = []
        chartRuntime.setDetails(state.viewDataInfo)
        if (chartRuntime.publishToStore)
          dvMainStore.setViewDataDetails(element.value.id, state.viewDataInfo)
        initReady.value = true
        initCurFields(curViewInfo)
      }
      initReady.value = true
      callback?.()
      nextTick(() => {
        if (!request.isCurrent()) return
        initReady.value = true
      })
    } else {
      nextTick(() => {
        if (!request.isCurrent()) return
        initReady.value = true
      })
      callback?.()
    }
    request.finish()
  } catch (error) {
    request.finish()
    throw error
  }
}

const clearFields = () => {
  dataRowFiledName.value = []
  dataRowSelect.value = {}
  dataRowNameSelect.value = {}
  dataRowNameSelectSource.value = {} // 记录原格式，部分数字是经过格式化的，再匹配颜色时会有问题
}

const initCurFields = chartDetails => {
  clearFields()
  if (chartDetails.data && chartDetails.data.sourceFields) {
    const checkAllAxisStr =
      JSON.stringify(chartDetails.xAxis) +
      JSON.stringify(chartDetails.xAxisExt) +
      JSON.stringify(chartDetails.yAxis) +
      JSON.stringify(chartDetails.yAxisExt)
    chartDetails.data.sourceFields.forEach(field => {
      if (checkAllAxisStr.indexOf(field.id) > -1) {
        dataRowFiledName.value.push(`[${field.name}]`)
      }
    })
    if (checkAllAxisStr.indexOf('"记录数*"') > -1) {
      dataRowFiledName.value.push(`[记录数*]`)
    }
    // Get the corresponding relationship between id and value
    const nameIdMap = chartDetails.data.fields.reduce((pre, next) => {
      pre[next['dataeaseName']] = next['id']
      return pre
    }, {})
    const sourceFieldNameIdMap = chartDetails.data.fields.reduce((pre, next) => {
      pre[next['dataeaseName']] = next['name']
      return pre
    }, {})
    const rowData = chartDetails.data.tableRow[0]
    if (chartDetails.type === 'rich-text') {
      let yAxis = JSON.parse(JSON.stringify(chartDetails.yAxis))
      const yDataeaseNames = []
      const yDataeaseNamesCfg = []
      yAxis.forEach(yItem => {
        yDataeaseNames.push(yItem.dataeaseName)
        yDataeaseNamesCfg[yItem.dataeaseName] = yItem.formatterCfg
      })
    }
    const valueFieldMap: Record<string, Axis> = chartDetails.yAxis.reduce((p, n) => {
      p[n.dataeaseName] = n
      return p
    }, {})
    for (const key in rowData) {
      dataRowSelect.value[nameIdMap[key]] = rowData[key]
      let rowDataValue = rowData[key]
      const rowDataValueSource = rowData[key]
      const f = valueFieldMap[key]
      if (f && f.formatterCfg) {
        rowDataValue = valueFormatter(rowDataValue, f.formatterCfg)
      }
      dataRowNameSelect.value[sourceFieldNameIdMap[key]] = rowDataValue
      dataRowNameSelectSource.value[sourceFieldNameIdMap[key]] = rowDataValueSource
    }
  }
  element.value.propValue['innerType'] = chartDetails.type
  element.value.propValue['render'] = chartDetails.render
  nextTick(() => {
    initCurFieldsChange()
    eventBus.emit('initCurFields-' + element.value.id)
  })
}

// 初始化此处不必刷新
const renderChart = viewInfo => {
  //do renderView
  updateEmptyValue(viewInfo)
  initCurFieldsChange()
  eventBus.emit('initCurFields-' + element.value.id)
}

const conditionAdaptor = (chart: Chart) => {
  if (!chart || !chart.senior) {
    return
  }
  const { threshold } = parseJson(chart.senior)
  if (!threshold.enable) {
    return
  }

  const idNameMapping = {}
  if (chart.xAxis && Array.isArray(chart.xAxis)) {
    chart.xAxis.forEach(item => {
      idNameMapping[item.id] = item.name
    })
  }
  if (chart.yAxis && Array.isArray(chart.yAxis)) {
    chart.yAxis.forEach(item => {
      idNameMapping[item.id] = item.name
    })
  }
  const res = {}
  const conditions = threshold.tableThreshold ?? []
  if (conditions?.length > 0) {
    for (let i = 0; i < conditions.length; i++) {
      const field = conditions[i]
      let defaultValueColor = 'none'
      let defaultBgColor = 'none'
      const colorCondition = mappingColorCustom(
        dataRowNameSelectSource.value[field.field.name],
        defaultValueColor,
        field,
        'color'
      )
      const backgroundColorCondition = mappingColorCustom(
        dataRowNameSelectSource.value[field.field.name],
        defaultBgColor,
        field,
        'backgroundColor'
      )
      res[idNameMapping[colorCondition.targetFieldId] || field.field.name] = {
        color: colorCondition.color,
        backgroundColor: backgroundColorCondition.color
      }
    }
  }
  return res
}

const richTextStyle = computed(() => [{ '--de-canvas-scale': props.scale }])

onMounted(() => {
  viewInit()
})

defineExpose({
  invalidateQuery,
  calcData,
  renderChart
})
</script>

<style lang="less" src="./report.less"></style>

<style lang="less" scoped>
.rich-main-class {
  display: flex;
  font-size: initial;
  width: 100%;
  height: 100%;
  overflow-y: auto !important;
  position: relative;
  div::-webkit-scrollbar {
    width: 0px !important;
    height: 0px !important;
  }
}

:deep(.ol) {
  display: block !important;
  list-style-type: decimal;
  margin-block-start: 1em !important;
  margin-block-end: 1em !important;
  margin-inline-start: 0px !important;
  margin-inline-end: 0px !important;
  padding-inline-start: 40px !important;
}

:deep(ul) {
  display: block !important;
  list-style-type: disc;
  margin-block-start: 1em !important;
  margin-block-end: 1em !important;
  margin-inline-start: 0px !important;
  margin-inline-end: 0px !important;
  padding-inline-start: 40px !important;
}

:deep(li) {
  margin-left: 20px;
  display: list-item !important;
  text-align: -webkit-match-parent !important;
}

:deep(.base-selected) {
  background-color: #b4d7ff;
}

:deep(p) {
  margin: 0px;
  padding: 0px;
}

.edit-model {
  cursor: text;
}

.mceNonEditable {
  background: rgba(51, 112, 255, 0.4);
}

.tox-tinymce-inline {
  left: var(--drawLeft);
  right: var(--drawRight);
}
</style>

<style lang="less">
.tox-tinymce-inline {
  border-radius: 2px !important;
  border-bottom: 1px solid #ccc !important;
  z-index: 1000;
}
.tox-tbtn {
  height: auto !important;
}
.tox-collection__item-label {
  p {
    color: #1a1a1a !important;
  }
  h1 {
    color: #1a1a1a !important;
  }
  h2 {
    color: #1a1a1a !important;
  }
  h3 {
    color: #1a1a1a !important;
  }
  h4 {
    color: #1a1a1a !important;
  }
  h5 {
    color: #1a1a1a !important;
  }
  h6 {
    color: #1a1a1a !important;
  }
  pre {
    color: #1a1a1a !important;
  }
}

.rich-placeholder {
  position: absolute;
  top: 50%;
  left: 50%;

  color: #646a73;
  font-size: 16px;
  font-style: normal;
  font-weight: 400;
  line-height: 24px;

  transform: translate(-50%, -50%);

  &.rich-placeholder--dark {
    color: #fff;
  }
}

.custom-text-content {
  width: 100%;
  overflow-y: auto;
  outline: none !important;
  border: none !important;
  ol {
    list-style-type: decimal;
  }
}
</style>
