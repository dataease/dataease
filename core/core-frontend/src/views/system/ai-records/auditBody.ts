type BodyRecord = Record<string, unknown>

interface BodyField {
  name: string
  text: string
}

type BodyGroup = {
  title: string
  description: string
  fields: BodyField[]
} & (
  | { kind: 'schema'; rows: { name: string; type: string; comment: string }[] }
  | { kind: 'relation'; tables: string[]; rows: { left: string; right: string }[] }
)

export interface AuditBodySection {
  label: 'message' | 'context' | 'tool' | 'parameters' | 'fields' | 'text'
  role?: string
  detail?: string
  text?: string
  fields?: BodyField[]
  groups?: BodyGroup[]
  emptyRelations?: boolean
}

const asRecord = (value: unknown): BodyRecord | undefined =>
  value != null && typeof value === 'object' && !Array.isArray(value)
    ? (value as BodyRecord)
    : undefined

const asList = (value: unknown): unknown[] => (Array.isArray(value) ? value : [])

const asText = (value: unknown): string => (typeof value === 'string' ? value : '')

const parse = (raw: string): unknown => {
  try {
    let parsedKeys = 0
    const parsed = JSON.parse(raw, (_, value) => {
      if (asRecord(value)) parsedKeys += Object.keys(value).length
      if (
        typeof value === 'number' &&
        (!Number.isFinite(value) || (Number.isInteger(value) && !Number.isSafeInteger(value)))
      ) {
        throw new RangeError()
      }
      return value
    })
    // JSON.parse collapses duplicate keys and rounds long decimals before the reviver runs.
    // Count source keys and inspect numeric literals, skipping the contents of quoted strings.
    const tokens = /"(?:[^"\\]|\\.)*"\s*(:)?|(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)/g
    let sourceKeys = 0
    for (const [, colon, number] of raw.matchAll(tokens)) {
      if (colon) sourceKeys++
      if (number && number.length > 15 && String(Number(number)) !== number) return undefined
    }
    return sourceKeys === parsedKeys ? parsed : undefined
  } catch {
    return undefined
  }
}

const format = (value: unknown): string =>
  typeof value === 'string' ? value : JSON.stringify(value, null, 2)

const fields = (record: BodyRecord | unknown[]): BodyField[] =>
  Object.entries(record).map(([name, value]) => ({ name, text: format(value) }))

const frameData = (raw: string) => {
  if (!/(?:^|[\r\n])data:/.test(raw)) return []
  return raw
    .replace(/\r\n?/g, '\n')
    .split(/\n\n+/)
    .map(frame =>
      frame
        .split('\n')
        .filter(line => line.startsWith('data:'))
        .map(line => line.slice(5).trimStart())
        .join('\n')
    )
    .filter(Boolean)
}

export const parseAuditBody = (raw: string) => ({ raw, value: parse(raw) })

export const formatAuditJson = ({ raw, value }: ReturnType<typeof parseAuditBody>) => {
  if (value === undefined) return raw
  // Only change whitespace outside strings. Keep the capture if parsing changed any token
  // (e.g. duplicate keys or rounded decimals). Framed responses retain their full wire text.
  const compact = raw.replace(/"(?:[^"\\]|\\.)*"|[ \t\r\n]+/g, token =>
    token.startsWith('"') ? token : ''
  )
  return JSON.stringify(value) === compact ? JSON.stringify(value, null, 2) : raw
}

const schemaGroup = (value: unknown): BodyGroup | undefined => {
  const table = asRecord(value)
  if (!table || !asText(table.name) || !Array.isArray(table.fields)) return
  const { name, comment, fields: columns, ...other } = table
  const rows = asList(columns).map(value => asRecord(value))
  if (
    !rows.every(
      row =>
        row &&
        asText(row.name) &&
        Object.keys(row).every(key => ['name', 'type', 'comment'].includes(key))
    )
  )
    return
  return {
    kind: 'schema',
    title: asText(name),
    description: format(comment ?? ''),
    fields: fields(other),
    rows: rows.map(row => ({
      name: asText(row?.name),
      type: format(row?.type ?? ''),
      comment: format(row?.comment ?? '')
    }))
  }
}

const relationGroup = (value: unknown): BodyGroup | undefined => {
  const record = asRecord(value)
  if (!record || !asText(record.leftTable) || !asText(record.rightTable)) return
  const { name, leftTable, rightTable, conditions, description, ...other } = record
  if (!Array.isArray(conditions)) return
  const pairs = conditions.map(value => asRecord(value))
  if (
    !pairs.every(
      pair =>
        pair && asText(pair.leftField) && asText(pair.rightField) && Object.keys(pair).length === 2
    )
  )
    return
  const tables = [asText(leftTable), asText(rightTable)]
  return {
    kind: 'relation',
    title: format(name ?? ''),
    tables,
    description: format(description ?? ''),
    fields: fields(other),
    rows: pairs.map(pair => ({ left: asText(pair?.leftField), right: asText(pair?.rightField) }))
  }
}

const decodeContent = (value: unknown) => {
  const source = typeof value === 'string' ? value.trim() : ''
  const fenced = source.match(/^```json\s+([\s\S]*?)\s*```$/i)
  if (!fenced && !source.startsWith('{') && !source.startsWith('[')) return value
  const decoded = parse(fenced?.[1] ?? source)
  return decoded === undefined ? value : decoded
}

const sectionBody = (
  value: unknown,
  parsed = decodeContent(value)
): Pick<AuditBodySection, 'text' | 'fields' | 'groups' | 'emptyRelations'> => {
  const record = asRecord(parsed)

  if (Array.isArray(parsed) && parsed.length) {
    const groups = parsed.map(schemaGroup)
    return groups.every(group => group !== undefined) ? { groups } : { fields: fields(parsed) }
  }
  if (record && Object.keys(record).length) {
    const { metadata, relations, ...other } = record
    const nestedTable = schemaGroup(metadata)
    if (nestedTable) {
      return {
        groups: [nestedTable],
        fields: fields(relations === undefined ? other : { relations, ...other })
      }
    }
    const table = schemaGroup(record)
    if (table) return { groups: [table] }
    if (Array.isArray(relations)) {
      const groups = relations.map(relationGroup)
      if (groups.every(group => group !== undefined)) {
        return { groups, fields: fields(other), emptyRelations: relations.length === 0 }
      }
    }
    return { fields: fields(record) }
  }
  return { text: format(value) }
}

const toolSection = (call: BodyRecord): AuditBodySection => {
  const fn = asRecord(call.function) ?? call
  const detail = [fn.name, call.id ?? call.callId].filter(asText).join(' · ')
  return { label: 'tool', detail, ...sectionBody(fn.arguments ?? call) }
}

const editorQuestion = (decoded: unknown) => {
  const record = asRecord(decoded)
  const target = asRecord(record?.currentTarget)
  // The editor carries the author's text and the active target in a single model message.
  if (!record || typeof record.userMessage !== 'string' || typeof target?.resourceId !== 'string') {
    return
  }
  const { userMessage, ...context } = record
  return { text: userMessage, context }
}

const isStructuredContent = (content: unknown, decoded: unknown): boolean => {
  if (typeof content !== 'string') return true
  return (
    Boolean(asRecord(decoded)) ||
    Array.isArray(decoded) ||
    /^(?:```json(?:\s|$)|\{\s*(?:"|$)|\[\s*(?:[[{"\d-]|true\b|false\b|null\b|$))/i.test(
      content.trimStart()
    )
  )
}

interface ReadableBody {
  conversation: AuditBodySection[]
  sections: AuditBodySection[]
}

const appendMessage = (body: ReadableBody, message: BodyRecord, showConversation: boolean) => {
  const { role, content, tool_calls } = message
  const decoded = decodeContent(content)
  const question = role === 'user' ? editorQuestion(decoded) : undefined
  const structured = isStructuredContent(content, decoded)
  if (question) {
    const target = showConversation && question.text.trim() ? body.conversation : body.sections
    target.push({ label: 'message', role: 'user', text: question.text })
    body.sections.push({ label: 'context', role: 'user', ...sectionBody(question.context) })
  } else if (role === 'user' && content != null && structured) {
    body.sections.push({ label: 'context', role, ...sectionBody(content, decoded) })
  } else if (
    showConversation &&
    (role === 'user' || role === 'assistant') &&
    !structured &&
    asText(content).trim()
  ) {
    body.conversation.push({ label: 'message', role, text: asText(content) })
  } else {
    body.sections.push({
      label: 'message',
      role: asText(role),
      detail: asText(message.tool_call_id),
      ...(content != null ? sectionBody(content, decoded) : {})
    })
  }
  for (const value of asList(tool_calls)) {
    const call = asRecord(value)
    if (call) body.sections.push(toolSection(call))
  }
}

const responseMessages = (choices: unknown[]): BodyRecord[] =>
  choices.flatMap(value => {
    const message = asRecord(asRecord(value)?.message)
    return message ? [message] : []
  })

const streamMessages = (raw: string) => {
  const frames = frameData(raw)
  let complete = frames.at(-1) === '[DONE]'
  const messages = new Map<
    number,
    { role: string; content: string; calls: Map<number, BodyRecord> }
  >()
  for (const frame of frames) {
    if (frame === '[DONE]') break
    const data = asRecord(parse(frame))
    if (!data) return { replies: [], complete: false }
    if (data.error != null || !Array.isArray(data.choices)) complete = false
    for (const value of asList(data?.choices)) {
      const choice = asRecord(value)
      const delta = asRecord(choice?.delta)
      if (
        !delta ||
        (delta.role != null && delta.role !== 'assistant') ||
        (delta.content != null && typeof delta.content !== 'string')
      ) {
        complete = false
      }
      if (!delta) continue
      const index = typeof choice?.index === 'number' ? choice.index : 0
      const message = messages.get(index) ?? { role: 'assistant', content: '', calls: new Map() }
      message.role = asText(delta.role) || message.role
      message.content += asText(delta.content)
      for (const part of asList(delta.tool_calls)) {
        const call = asRecord(part)
        if (!call) continue
        const callIndex = typeof call.index === 'number' ? call.index : 0
        const previous = message.calls.get(callIndex)
        const fn = asRecord(call.function)
        message.calls.set(callIndex, {
          id: asText(call.id) || previous?.id,
          name: asText(fn?.name) || previous?.name,
          arguments: asText(previous?.arguments) + asText(fn?.arguments)
        })
      }
      messages.set(index, message)
    }
  }
  const replies = [...messages.values()]
    .filter(message => message.content || message.calls.size)
    .map(message => ({
      role: message.role,
      content: message.content || null,
      tool_calls: [...message.calls.values()]
    }))
  return { replies, complete }
}

export const readAuditBody = (
  { raw, value }: ReturnType<typeof parseAuditBody>,
  direction: 'request' | 'response' | 'technical'
): ReadableBody => {
  const body: ReadableBody = { conversation: [], sections: [] }
  const record = asRecord(value)
  if (direction === 'request' && record) {
    const { messages, ...parameters } = record
    for (const item of asList(messages)) {
      const message = asRecord(item)
      if (message) appendMessage(body, message, true)
    }
    if (body.conversation.length || body.sections.length) {
      if (Object.keys(parameters).length) {
        body.sections.push({ label: 'parameters', fields: fields(parameters) })
      }
      return body
    }
    if (asText(record.name) && asRecord(record.arguments)) {
      body.sections.push(toolSection(record))
      return body
    }
  }
  if (direction === 'response') {
    const { replies, complete } = record
      ? { replies: responseMessages(asList(record.choices)), complete: record.error == null }
      : streamMessages(raw)
    if (replies.length) {
      replies.forEach((message, index) =>
        appendMessage(body, message, complete && index === 0 && message.role === 'assistant')
      )
      return body
    }
  }
  if (value === undefined && !raw.trimStart().startsWith('```')) {
    body.sections.push({ label: 'text', text: raw })
    return body
  }
  const section = sectionBody(value === undefined ? raw : value)
  body.sections.push({ label: section.text === undefined ? 'fields' : 'text', ...section })
  return body
}
