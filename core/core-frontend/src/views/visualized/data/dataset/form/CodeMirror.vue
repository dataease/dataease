<script lang="ts" setup>
import { sql } from '@codemirror/lang-sql'
import { basicSetup } from 'codemirror'
import { EditorState, type Text } from '@codemirror/state'
import { indentWithTab } from '@codemirror/commands'
import {
  Decoration,
  EditorView,
  ViewPlugin,
  WidgetType,
  MatchDecorator,
  keymap
} from '@codemirror/view'
import { propTypes } from '@/utils/propTypes'
import { onBeforeUnmount, shallowRef, watch, type PropType } from 'vue'
import CodeLayout from './CodeLayout.vue'

const props = defineProps({
  domId: propTypes.string.def('editor'),
  height: propTypes.string.def('250px'),
  previewKind: String as PropType<'sql' | 'formula'>,
  dialect: String,
  quotaMap: propTypes.arrayOf(String).def(() => []),
  dimensionMap: propTypes.arrayOf(String).def(() => []),
  regexp: {
    type: RegExp,
    default: /\[(.*?)\]/g
  }
})
const emits = defineEmits(['change'])

let editorView = null
let matcher = null
let pluginSpec = null
const source = shallowRef<Text>()
let previewView: EditorView | undefined

// Keep the original EditorView (including history and selection) as the only draft.
const showPreview = (text?: string) => {
  if (!previewView && text === undefined) return
  previewView?.destroy()
  previewView = undefined
  if (!editorView) return
  if (text === undefined) {
    editorView.dom.hidden = false
    editorView.requestMeasure()
    return
  }
  previewView = new EditorView({
    parent: editorView.dom.parentElement,
    doc: text,
    extensions: [
      basicSetup,
      EditorState.readOnly.of(true),
      EditorView.editable.of(false),
      EditorView.contentAttributes.of({ tabindex: '0', 'aria-readonly': 'true' }),
      ...(props.previewKind === 'sql' ? [sql()] : []),
      pluginSpec
    ]
  })
  editorView.dom.hidden = true
}

onBeforeUnmount(() => previewView?.destroy())

const codeComInit = (doc: string, sqlMode?: boolean) => {
  function _optionalChain(ops) {
    let lastAccessLHS = undefined
    let value = ops[0]
    let i = 1
    while (i < ops.length) {
      const op = ops[i]
      const fn = ops[i + 1]
      i += 2
      if ((op === 'optionalAccess' || op === 'optionalCall') && value == null) {
        return undefined
      }
      if (op === 'access' || op === 'optionalAccess') {
        lastAccessLHS = value
        value = fn(value)
      } else if (op === 'call' || op === 'optionalCall') {
        value = fn((...args) => value.call(lastAccessLHS, ...args))
        lastAccessLHS = undefined
      }
    }
    return value
  } //!placeholderMatcher

  const placeholderMatcher = new MatchDecorator({
    regexp: new RegExp(props.regexp),
    decoration: match => {
      const { dimensionMap, quotaMap } = props
      const styled = !!(dimensionMap?.length || quotaMap?.length)
      const isQuota = styled && quotaMap.includes(match[1])
      return Decoration.replace({
        widget: new PlaceholderWidget(match[1], isQuota, styled)
      })
    }
  })

  //!placeholderPlugin

  const placeholders = ViewPlugin.fromClass(
    class {
      placeholders
      constructor(view) {
        this.placeholders = placeholderMatcher.createDeco(view)
      }
      update(update) {
        this.placeholders = placeholderMatcher.updateDeco(update, this.placeholders)
      }
    },
    {
      decorations: instance => instance.placeholders,
      provide: plugin =>
        EditorView.atomicRanges.of(view => {
          return (
            _optionalChain([
              view,
              'access',
              _ => _.plugin,
              'call',
              _2 => _2(plugin),
              'optionalAccess',
              _3 => _3.placeholders
            ]) || Decoration.none
          )
        })
    }
  )

  //!placeholderWidget

  class PlaceholderWidget extends WidgetType {
    name: string
    isQuota: boolean
    styled: boolean
    constructor(name: string, isQuota: boolean, styled: boolean) {
      super()
      this.name = name
      this.isQuota = isQuota
      this.styled = styled
    }
    eq(other) {
      return this.name == other.name && this.isQuota == other.isQuota && this.styled == other.styled
    }
    toDOM() {
      let elt = document.createElement('span')
      elt.textContent = `[${this.name}]`
      if (!this.styled) {
        return elt
      }
      const isQuota = this.isQuota
      elt.style.borderRadius = '2px'
      elt.style.margin = '0 4px'
      elt.style.padding = '0 6px'
      elt.style.background = isQuota ? 'rgba(0, 214, 185, 0.20)' : 'rgba(51, 112, 255, 0.20)'
      elt.style.color = isQuota ? '#04B49C' : '#2B5FD9'
      return elt
    }
    ignoreEvent() {
      return false
    }
  }
  const changed = EditorView.updateListener.of(update => {
    if (!update.docChanged) return
    if (props.previewKind) source.value = update.state.doc
    emits('change')
  })
  const extensionsAttach = sqlMode
    ? [basicSetup, sql(), placeholders, keymap.of([indentWithTab]), changed]
    : [basicSetup, placeholders, keymap.of([indentWithTab]), changed]
  matcher = placeholderMatcher
  pluginSpec = placeholders
  editorView = new EditorView({
    doc,
    extensions: extensionsAttach,
    parent: document.querySelector(`#${props.domId}`)
  })
  if (props.previewKind) source.value = editorView.state.doc
  return editorView
}

watch(
  () => [...props.dimensionMap, '\u0000', ...props.quotaMap].join('\u0001'),
  () => {
    if (!editorView || !matcher || !pluginSpec) return
    for (const view of [editorView, previewView]) {
      const plugin = view?.plugin(pluginSpec)
      if (!plugin) continue
      plugin.placeholders = matcher.createDeco(view)
      view.dispatch({})
    }
  }
)

defineExpose({
  codeComInit
})
</script>

<template>
  <div
    :style="{ height: height }"
    class="editor-placeholder"
    :class="{ 'has-layout': previewKind }"
    :id="domId"
  >
    <CodeLayout
      v-if="previewKind && source"
      :kind="previewKind"
      :source="source"
      :dialect="dialect"
      @preview="showPreview"
    />
  </div>
</template>

<style lang="less" scoped>
.editor-placeholder {
  width: 100%;
  &.has-layout {
    display: grid;
    grid-template-columns: minmax(0, 1fr) auto;
    grid-template-rows: minmax(0, 1fr) auto;
    background: #eff0f1;
    :deep(.cm-editor) {
      grid-area: 1 / 1 / 2 / -1;
      min-height: 0;
      min-width: 0;
    }
    // CodeMirror sets display: flex !important, which overrides the browser's hidden style.
    :deep(.cm-editor[hidden]) {
      display: none !important;
    }
    :deep(.code-layout) {
      grid-area: 2 / 1;
      padding: 4px 8px;
    }
    :deep(.editor-actions) {
      grid-area: 2 / 2;
      align-self: center;
    }
  }
}
</style>
<style lang="less">
.cm-editor,
.cm-scroller {
  height: 100% !important;
  background: #eff0f1;
}
</style>
