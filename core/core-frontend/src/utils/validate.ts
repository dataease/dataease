export function isExternal(path) {
  return (
    /^(https?:|mailto:|tel:)/.test(path) ||
    /^(http?:|mailto:|tel:)/.test(path) ||
    path.startsWith('/api/pluginCommon/staticInfo')
  )
}

export function validUsername(str) {
  const valid_map = ['admin', 'cyw']
  return valid_map.indexOf(str.trim()) >= 0
}

export const PHONE_REGEX = '^1[3|4|5|7|8][0-9]{9}$'

export const EMAIL_REGEX = '^[a-zA-Z0-9_._-]+@[a-zA-Z0-9_-]+(\\.[a-zA-Z0-9_-]+)+$'

// Fixed code point ranges: whitespace, controls, format/default-ignorable characters
// and blank placeholders (including Braille blank and Hangul fillers). Keep in sync
// with XPack NameValidator; tests compare every Unicode code point across runtimes.
const BLANK_NAME_PATTERN = new RegExp(
  '^[\\u0000-\\u0020\\u007F-\\u00A0\\u00AD\\u034F\\u0600-\\u0605\\u061C' +
    '\\u06DD\\u070F\\u0890-\\u0891\\u08E2\\u115F-\\u1160\\u1680' +
    '\\u17B4-\\u17B5\\u180B-\\u180F\\u2000-\\u200F\\u2028-\\u202F\\u205F-\\u206F\\u2800' +
    '\\u3000\\u3164\\uFE00-\\uFE0F\\uFEFF\\uFFA0\\uFFF0-\\uFFFB' +
    '\\u{110BD}\\u{110CD}\\u{13430}-\\u{1343F}\\u{1BCA0}-\\u{1BCA3}\\u{1D173}-\\u{1D17A}\\u{E0000}-\\u{E0FFF}]*$',
  'u'
)

export function isBlankName(value: string | null | undefined): boolean {
  return value == null || BLANK_NAME_PATTERN.test(value)
}
