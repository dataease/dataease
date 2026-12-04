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
    return JSON.parse(raw, (_, value) => {
      if (
        typeof value === 'number' &&
        (!Number.isFinite(value) || (Number.isInteger(value) && !Number.isSafeInteger(value)))
      ) {
        throw new RangeError()
      }
      return value
    })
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

export const formatAuditJson = (raw: string) => {
  const frames = frameData(raw)
  if (frames.length) {
    const formatted = frames.map(frame => {
      if (frame === '[DONE]') return frame
      const value = parse(frame)
      return value === undefined ? undefined : JSON.stringify(value, null, 2)
    })
    return formatted.includes(undefined) ? raw : formatted.join('\n\n')
  }
  const value = parse(raw)
  return value === undefined ? raw : JSON.stringify(value, null, 2)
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
  return source.startsWith('{') || source.startsWith('[') || fenced
    ? parse(fenced?.[1] ?? source)
    : value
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

const messageSections = (message: BodyRecord): AuditBodySection[] => {
  const { role, content, tool_calls } = message
  const calls = asList(tool_calls).flatMap(value => {
    const call = asRecord(value)
    return call ? [toolSection(call)] : []
  })
  if (role === 'user' && content != null) {
    const decoded = decodeContent(content)
    const question = editorQuestion(decoded)
    if (question) {
      return [
        { label: 'message', role, text: question.text },
        { label: 'context', role, ...sectionBody(question.context) },
        ...calls
      ]
    }
    if (isStructuredContent(content, decoded)) {
      return [{ label: 'context', role, ...sectionBody(content, decoded) }, ...calls]
    }
  }
  const section: AuditBodySection = {
    label: 'message',
    role: asText(role),
    detail: asText(message.tool_call_id),
    ...(content != null ? sectionBody(content) : {})
  }
  return [section, ...calls]
}

const responseMessages = (choices: unknown[]): BodyRecord[] =>
  choices.flatMap(value => {
    const message = asRecord(asRecord(value)?.message)
    return message ? [message] : []
  })

const streamMessages = (raw: string, requireComplete = false): BodyRecord[] => {
  const frames = frameData(raw)
  if (requireComplete && frames.at(-1) !== '[DONE]') return []
  const messages = new Map<
    number,
    { role: string; content: string; calls: Map<number, BodyRecord> }
  >()
  for (const frame of frames) {
    if (frame === '[DONE]') break
    const data = asRecord(parse(frame))
    if (requireComplete && (!data || data.error != null || !Array.isArray(data.choices))) return []
    for (const value of asList(data?.choices)) {
      const choice = asRecord(value)
      const delta = asRecord(choice?.delta)
      if (
        requireComplete &&
        (!delta ||
          (delta.role != null && delta.role !== 'assistant') ||
          (delta.content != null && typeof delta.content !== 'string'))
      ) {
        return []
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
  return [...messages.values()]
    .filter(message => message.content || message.calls.size)
    .map(message => ({
      role: message.role,
      content: message.content || null,
      tool_calls: [...message.calls.values()]
    }))
}

export const readAuditConversation = (
  requestBody: string | null,
  responseBody: string | null
): AuditBodySection[] => {
  const request = requestBody ? asRecord(parse(requestBody)) : undefined
  const response = responseBody ? asRecord(parse(responseBody)) : undefined
  const replies = response
    ? responseMessages(asList(response.choices))
    : responseBody
    ? streamMessages(responseBody, true)
    : []
  const firstReply =
    response?.error == null && replies[0]?.role === 'assistant' ? replies.slice(0, 1) : []
  return [...asList(request?.messages), ...firstReply].flatMap(value => {
    const message = asRecord(value)
    if (!message || (message.role !== 'user' && message.role !== 'assistant')) return []
    const decoded = decodeContent(message.content)
    const question = message.role === 'user' ? editorQuestion(decoded) : undefined
    const text =
      question?.text ??
      (isStructuredContent(message.content, decoded) ? '' : asText(message.content))
    return text.trim() ? [{ label: 'message', role: message.role, text }] : []
  })
}

export const readAuditBody = (
  raw: string,
  direction: 'request' | 'response' | 'technical'
): AuditBodySection[] => {
  const value = parse(raw)
  const record = asRecord(value)
  if (direction === 'request' && record) {
    const { messages, ...parameters } = record
    const sections = asList(messages).flatMap(item => {
      const message = asRecord(item)
      return message ? messageSections(message) : []
    })
    if (sections.length) {
      if (Object.keys(parameters).length) {
        sections.push({ label: 'parameters', fields: fields(parameters) })
      }
      return sections
    }
    if (asText(record.name) && asRecord(record.arguments)) return [toolSection(record)]
  }
  if (direction === 'response') {
    const messages = record ? responseMessages(asList(record.choices)) : streamMessages(raw)
    if (messages.length) return messages.flatMap(messageSections)
  }
  const body = sectionBody(value === undefined ? raw : value)
  return [{ label: body.text === undefined ? 'fields' : 'text', ...body }]
}
