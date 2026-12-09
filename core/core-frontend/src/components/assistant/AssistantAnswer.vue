<script setup lang="ts">
import { ref, watchEffect } from 'vue'
import { Marked } from 'marked'
import DOMPurify from 'dompurify'
import { ElMessage } from 'element-plus-secondary'
import useClipboard from 'vue-clipboard3'
import { useI18n } from '@/hooks/web/useI18n'

const props = defineProps<{
  text: string
  suggestions?: string[]
  formulaSuggestion?: boolean
  readonly?: boolean
}>()
const { t } = useI18n()
const { toClipboard } = useClipboard()
const content = ref<HTMLElement>()
const escape = (value: string) =>
  value.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
const markdown = new Marked({
  gfm: true,
  breaks: true,
  renderer: {
    html: token => escape(token.text),
    image: token => escape(token.text)
  }
})

// Ignore formatting between calculation tokens while preserving literal values and field names.
const formulaTokens = (source: string) => {
  const pattern = /[ \t\r\n]*(?!--|\/[/*])('(?:''|[^'\\\r\n])*'|\[[^\]\r\n]+\]|[\w.]+|[(),+*/%-])/y
  const tokens: string[] = []
  while (pattern.lastIndex < source.length) {
    const token = pattern.exec(source)
    if (!token) return
    tokens.push(token[1])
  }
  return tokens
}

watchEffect(
  () => {
    if (!content.value) return
    let html: string
    try {
      html = markdown.parse(props.text, { async: false })
    } catch {
      content.value.textContent = props.text
      return
    }
    const fragment = DOMPurify.sanitize(html, {
      RETURN_DOM_FRAGMENT: true,
      ALLOWED_TAGS: [
        'p',
        'br',
        'strong',
        'em',
        'del',
        'ul',
        'ol',
        'li',
        'blockquote',
        'pre',
        'code',
        'table',
        'thead',
        'tbody',
        'tr',
        'th',
        'td',
        'hr',
        'a',
        'h1',
        'h2',
        'h3',
        'h4',
        'h5',
        'h6'
      ],
      ALLOWED_ATTR: ['href', 'start'],
      ALLOW_DATA_ATTR: false
    })
    for (const source of props.suggestions ?? []) {
      const suggestion = source.replace(/\r\n/g, '\n').trim()
      if (!suggestion) continue
      const suggestedTokens = props.formulaSuggestion ? formulaTokens(suggestion) : undefined
      for (const block of fragment.querySelectorAll('pre, p')) {
        const text = block.textContent?.trim()
        if (text === suggestion) {
          block.remove()
        } else if (text && suggestedTokens && !block.querySelector('br')) {
          const tokens = formulaTokens(text)
          if (
            tokens?.length === suggestedTokens.length &&
            tokens.every((token, index) => token === suggestedTokens[index])
          ) {
            block.remove()
          }
        }
      }
    }
    for (const pre of props.readonly ? [] : fragment.querySelectorAll('pre')) {
      const button = document.createElement('button')
      button.type = 'button'
      button.textContent = t('ai_conversation.copy_code')
      pre.after(button)
    }
    for (const link of fragment.querySelectorAll<HTMLAnchorElement>('a[href]')) {
      link.target = '_blank'
      link.rel = 'noopener noreferrer'
    }
    content.value.replaceChildren(fragment)
  },
  { flush: 'post' }
)

const copyExample = async (event: MouseEvent) => {
  if (props.readonly || !(event.target instanceof HTMLButtonElement)) return
  const code = event.target.previousElementSibling?.querySelector('code')
  if (!code) return
  try {
    await toClipboard((code.textContent ?? '').replace(/\n$/, ''))
    ElMessage.success(t('data_set.copied_successfully'))
  } catch {
    ElMessage.error(t('ai_conversation.copy_code_failed'))
  }
}
</script>

<template>
  <div ref="content" class="assistant-answer" @click="copyExample"></div>
</template>

<style scoped lang="less">
.assistant-answer {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 8px;
  overflow-x: auto;
  overflow-wrap: anywhere;

  :deep(> *) {
    margin-block: 0;
  }
  :deep(:is(h1, h2, h3, h4, h5, h6)) {
    font-size: 1em;
    font-weight: 600;
  }
  :deep(:is(h1, h2)) {
    font-size: 1.1em;
  }

  :deep(ul) {
    padding-inline-start: 18px;
  }
  :deep(ol) {
    padding-inline-start: 2em;
  }
  :deep(li + li),
  :deep(li > p + p) {
    margin-block-start: 6px;
  }

  :deep(pre) {
    padding: 8px 10px;
    border-radius: 6px;
    background: var(--ed-fill-color-light);
    white-space: pre-wrap;
  }
  :deep(pre + button) {
    justify-self: end;
    padding: 2px 6px;
    color: var(--ed-color-primary);
    background: transparent;
    border: 0;
    font: inherit;
    font-size: 12px;
    cursor: pointer;
  }
  :deep(pre + button:hover) {
    text-decoration: underline;
  }

  :deep(table) {
    border-collapse: collapse;
  }

  :deep(td),
  :deep(th) {
    padding: 4px 8px;
    border: 1px solid var(--ed-border-color);
  }

  :deep(blockquote) {
    margin-inline: 0;
    padding-inline-start: 12px;
    border-inline-start: 3px solid var(--ed-border-color);
  }
}
</style>
