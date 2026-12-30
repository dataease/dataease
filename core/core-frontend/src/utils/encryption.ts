import { ElMessage } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import forge from 'node-forge'
import { useCache } from '@/hooks/web/useCache'
import { useAppStoreWithOut } from '@/store/modules/app'
import { queryDekey } from '@/api/login'

const { wsCache } = useCache()
const cacheKey = () => useAppStoreWithOut().getDekey
const encryptionError = (reason: 'invalid_key' | 'encryption_failed') => {
  const { t } = useI18n()
  const message = t(`rsa.${reason}`)
  ElMessage.error(message)
  return new Error(message)
}

const parsePublicKey = (value: unknown) => {
  if (typeof value !== 'string' || !/^MI[A-Za-z0-9+/=]+$/.test(value)) return null
  try {
    const key = forge.pki.publicKeyFromAsn1(forge.asn1.fromDer(forge.util.decode64(value)))
    return key.n.bitLength() >= 1024 && key.e.signum() > 0 ? key : null
  } catch {
    return null
  }
}

export const isPublicKey = (value: unknown): value is string => !!parsePublicKey(value)

export const ensureDekey = async (forceRefresh = false) => {
  let key = forceRefresh ? undefined : wsCache.get(cacheKey())
  if (!isPublicKey(key)) {
    // Discard the old response, which included the deployment storage AES key.
    wsCache.delete(cacheKey())
    const res = await queryDekey()
    key = res.data
    if (!isPublicKey(key)) throw encryptionError('invalid_key')
    wsCache.set(cacheKey(), key)
  }
  return key
}

export const rsaEncryp = (word: string) => {
  const key = parsePublicKey(wsCache.get(cacheKey()))
  if (!key) throw encryptionError('invalid_key')
  // Preserve the previous UTF-8 input limit, including historical 1024-bit keys.
  if (new TextEncoder().encode(word).length > Math.ceil(key.n.bitLength() / 8) - 11) {
    throw encryptionError('encryption_failed')
  }
  try {
    const random = (length: number) =>
      String.fromCharCode(...crypto.getRandomValues(new Uint8Array(length)))
    const secret = random(32)
    const iv = random(12)
    const wrapped = key.encrypt(secret, 'RSA-OAEP', {
      label: 'dataease:transport:v2',
      seed: random(32),
      md: forge.md.sha256.create(),
      mgf1: { md: forge.md.sha256.create() }
    })
    const cipher = forge.cipher.createCipher('AES-GCM', secret)
    cipher.start({ iv, tagLength: 128 })
    cipher.update(forge.util.createBuffer(word, 'utf8'))
    if (!cipher.finish()) throw new Error('Encryption failed')
    return (
      'v2.' +
      forge.util.encode64(wrapped + iv + cipher.output.getBytes() + cipher.mode.tag.getBytes())
    )
  } catch {
    throw encryptionError('encryption_failed')
  }
}

// Configuration responses are already masked by the server; no shared secret is needed.
export const parseConfigurationJson = async <T = unknown>(data: string): Promise<T> =>
  JSON.parse(data) as T
