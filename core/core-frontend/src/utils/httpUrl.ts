export function parseHttpUrl(value: unknown): URL | undefined {
  // URL 解析器会忽略部分控制字符，须在去除首尾空格前检查原值。
  if (typeof value !== 'string' || /\p{Cc}/u.test(value)) return
  const address = value.trim()
  if (!address || address.includes('\\')) return

  // 部分浏览器会把主机名中的空格编码后继续跳转。
  const authority = address.match(/^(?:https?:)?\/\/([^/?#]*)/i)
  if (authority) {
    if (!authority[1] || /\s/.test(authority[1])) return
  } else if (/^[^/?#]*:/.test(address) || (/\s/.test(address) && !/[./?#]/.test(address))) {
    // 拒绝其他协议和普通空白文本，保留历史目录名、文件名中的空格。
    return
  }

  try {
    const url = new URL(address, globalThis.document?.baseURI)
    if (url.protocol === 'https:' || url.protocol === 'http:') return url
  } catch {
    // An empty or malformed URL has no navigation target.
  }
}
