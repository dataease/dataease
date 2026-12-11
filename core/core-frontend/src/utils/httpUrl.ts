export function parseHttpUrl(value: string): URL | undefined {
  try {
    const url = new URL(value)
    if (url.protocol === 'https:' || url.protocol === 'http:') return url
  } catch {
    // An empty or malformed URL has no navigation target.
  }
}
