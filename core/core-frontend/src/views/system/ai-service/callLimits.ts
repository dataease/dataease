import type { AiCallLimits } from '@/api/aiService'

const maxInt = 2147483647
const scales = { seconds: 60, milliseconds: 1000 }
type Unit = keyof typeof scales | 'tasks' | 'times' | 'days' | 'length'

function field(value: number, min: number, max: number, unit: Unit) {
  const scale = unit === 'seconds' || unit === 'milliseconds' ? scales[unit] : 1
  const large = scale > 1 && value > 0 && value % scale === 0
  return {
    min,
    max,
    unit,
    scale,
    large,
    text: String(large ? value / scale : value),
    follow: false,
    exact: undefined as number | undefined
  }
}
type Field = ReturnType<typeof field>

function length(value: number, text: string) {
  return {
    ...field(value, 1, maxInt, 'length'),
    follow: value === 0,
    text: value ? text ?? String(value) : ''
  }
}

export function draftLimits(s: AiCallLimits) {
  return {
    modelIdleTimeoutSeconds: field(s.modelIdleTimeoutSeconds, 5, 3600, 'seconds'),
    interactiveTimeoutSeconds: field(s.interactiveTimeoutSeconds, 10, 7200, 'seconds'),
    backgroundTimeoutSeconds: field(s.backgroundTimeoutSeconds, 10, 86400, 'seconds'),
    maxModelRequests: field(s.maxModelRequests, 1, maxInt, 'times'),
    maxInputChars: length(s.maxInputChars, s.maxInputCharsText),
    maxOutputTokens: length(s.maxOutputTokens, s.maxOutputTokensText),
    interactiveMaxRunning: field(s.interactiveMaxRunning, 1, 100, 'tasks'),
    interactiveMaxWaitSeconds: field(s.interactiveMaxWaitSeconds, 0, 600, 'seconds'),
    maxRunning: field(s.taskScheduling.maxRunning, 1, 100, 'tasks'),
    maxWaitSeconds: field(s.taskScheduling.maxWaitSeconds, 1, 86400, 'seconds'),
    maxQueued: field(s.taskScheduling.maxQueued, 1, 10000, 'tasks'),
    maxQueuedPerUser: field(s.taskScheduling.maxQueuedPerUser, 1, 1000, 'tasks'),
    stepRetries: field(s.recovery.stepRetries, 0, 5, 'times'),
    attemptRetries: field(s.recovery.attemptRetries, 0, 5, 'times'),
    initialDelayMillis: field(s.recovery.initialDelayMillis, 100, 10000, 'milliseconds'),
    auditDays: field(s.retention.auditDays, 1, 3650, 'days'),
    deliveryDays: field(s.retention.deliveryDays, 1, 3650, 'days')
  }
}

// Match AiLengthLimit's exact decimal arithmetic. Even 1 / 2^20 needs at most 20 decimal places.
export function count(f: Field): number | undefined {
  if (f.follow) return 0
  if (f.exact !== undefined) return f.exact
  const match = /^(\d*)(?:\.(\d+))?\s*([km]?)$/i.exec(f.text.trim())
  if (!match || (!match[1] && !match[2]) || (match[3] && f.unit !== 'length')) return
  const whole = match[1].replace(/^0+/, '')
  const fraction = (match[2] || '').replace(/(^|[1-9])0+$/, '$1')
  if (whole.length > 10 || fraction.length > 20) return
  const suffix = match[3].toUpperCase()
  const scale = suffix === 'K' ? 1024 : suffix === 'M' ? 1048576 : f.large ? f.scale : 1
  const scaled = BigInt(whole + fraction || '0') * BigInt(scale)
  const divisor = BigInt(10) ** BigInt(fraction.length)
  if (scaled % divisor) return
  const value = Number(scaled / divisor)
  if (value >= f.min && value <= f.max) return value
}

type Draft = ReturnType<typeof draftLimits>
const lengthText = (f: Field) => (f.follow ? '0' : f.text.replace(/\s/g, '').toUpperCase())

export function readLimits(d: Draft): AiCallLimits | undefined {
  if (Object.values(d).some(f => count(f) === undefined)) return
  return {
    modelIdleTimeoutSeconds: count(d.modelIdleTimeoutSeconds),
    interactiveTimeoutSeconds: count(d.interactiveTimeoutSeconds),
    backgroundTimeoutSeconds: count(d.backgroundTimeoutSeconds),
    maxModelRequests: count(d.maxModelRequests),
    maxInputChars: count(d.maxInputChars),
    maxInputCharsText: lengthText(d.maxInputChars),
    maxOutputTokens: count(d.maxOutputTokens),
    maxOutputTokensText: lengthText(d.maxOutputTokens),
    interactiveMaxRunning: count(d.interactiveMaxRunning),
    interactiveMaxWaitSeconds: count(d.interactiveMaxWaitSeconds),
    taskScheduling: {
      maxRunning: count(d.maxRunning),
      maxWaitSeconds: count(d.maxWaitSeconds),
      maxQueued: count(d.maxQueued),
      maxQueuedPerUser: count(d.maxQueuedPerUser)
    },
    recovery: {
      stepRetries: count(d.stepRetries),
      attemptRetries: count(d.attemptRetries),
      initialDelayMillis: count(d.initialDelayMillis)
    },
    retention: { auditDays: count(d.auditDays), deliveryDays: count(d.deliveryDays) }
  }
}

// A whole second may be a recurring fraction of a minute. Keep the exact value until edited.
export function switchUnit(f: Field, large: boolean) {
  const value = count(f)
  f.large = large
  if (value === undefined) return
  f.text = String(large ? value / f.scale : value)
  f.exact = value
}
