import { unref } from 'vue'
import { i18n } from '@/plugins/vue-i18n/instance'
import { BUILTIN_LOCALES, requestLanguageTag, resolveLocale } from '@/utils/locale'
import { formatDataEaseBi, getResourceBaseUrl } from '@/utils/url'

export const getEditorLanguage = () => {
  // DataEase 内置的 TinyMCE 语言包使用 zh_CN、zh_TW、en_US。
  const locale = resolveLocale([unref(i18n?.global.locale)], BUILTIN_LOCALES)
  const language = requestLanguageTag(locale).replace('-', '_')
  return {
    language,
    language_url: formatDataEaseBi(
      `${getResourceBaseUrl()}tinymce-dataease-private/langs/${language}.js`
    )
  }
}
