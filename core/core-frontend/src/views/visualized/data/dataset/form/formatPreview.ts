import { format, supportedDialects, type SqlLanguage } from 'sql-formatter'

const aliases = new Map<string, SqlLanguage>([
  ['pg', 'postgresql'],
  ['sqlserver', 'transactsql'],
  ['oracle', 'plsql'],
  ['ck', 'clickhouse']
])

// The editor extracts an entire DE_PARAM condition on one line, including quoted parameters.
const sqlParams = [/\$DE_PARAM\{[^{}\r\n]+\}/, /\$f2cde\[[^[\]\r\n]+\]/, /\$\{[^{}\r\n]+\}/]
const field = /\[[^[\]\r\n]+\]/

// Consume the whole input without skipping unknown syntax. Compare intact references, literals,
// comments and operators, since removing all whitespace would also hide changes inside them.
const tokenPattern = [
  /\s+/,
  ...sqlParams,
  /\[(?:\]\]|[^\r\n[\]])+\]/,
  /'(?:''|[^'\\])*'|"(?:""|[^"\\])*"|`(?:``|[^`])*`/,
  /(?<delimiter>\$(?:[a-zA-Z_]\w*)?\$)[\s\S]*?\k<delimiter>/,
  /(?:--|#[ \t])[^\r\n]*|\/\*[\s\S]*?\*\//,
  /[\p{L}_][\p{L}\p{N}_$]*/u,
  /(?:\d+(?:\.\d*)?|\.\d+)(?:[Ee][+-]?\d+)?/,
  /#>>|#>|#-|::|:=|->>|->|<=>|<=|>=|!=|<>|\|\||&&|\/(?!\*)|\*(?!\/)|[-+%,.;()=<>!:~^|&]/
]
  .map(pattern => pattern.source)
  .join('|')

interface Token {
  value: string
  gap: string
  depth: number
}

function readTokens(text: string): Token[] | undefined {
  const scanner = new RegExp(tokenPattern, 'uy')
  const tokens: Token[] = []
  const closing: string[] = []
  let end = 0
  while (scanner.lastIndex < text.length) {
    const match = scanner.exec(text)
    if (!match) return
    const value = match[0]
    if (!value.trim()) continue
    if (value.startsWith('$DE_PARAM{') && !/\$(?:f2cde)?\[[^[\]\r\n]+\]/.test(value)) return
    if (/^\[\s*\]$|^\$\{\s*\}$/.test(value)) return
    if (value.startsWith('$') && /\$(?:f2cde)?\[\s*\]/.test(value)) return

    if (value === '(') closing.push(')')
    if (/^case$/i.test(value)) closing.push('END')
    if ((value === ')' || /^end$/i.test(value)) && closing.pop() !== value.toUpperCase()) return
    if (closing.length > 64) return
    tokens.push({ value, gap: text.slice(end, match.index), depth: closing.length })
    end = scanner.lastIndex
  }
  return closing.length ? undefined : tokens
}

// The formatter breaks function arguments but can leave an entire arithmetic expression on one line.
function wrapFormula(tokens: Token[]) {
  let start = 0
  while (start < tokens.length) {
    let end = start
    const gap = tokens[start].gap
    const indent = gap.slice(gap.lastIndexOf('\n') + 1)
    let width = indent.length - gap.length
    let depth = Infinity
    const operators: Token[] = []
    while (end < tokens.length && (end === start || !tokens[end].gap.includes('\n'))) {
      const token = tokens[end]
      width += token.value.length + token.gap.length
      if (end > start && /^[+*/-]$/.test(token.value) && /[\w\])']$/.test(tokens[end - 1].value)) {
        depth = Math.min(depth, token.depth)
        operators.push(token)
      }
      end++
    }
    if (width > 43) {
      if (/^when$/i.test(tokens[start].value)) {
        const then = tokens.slice(start, end).find(token => /^then$/i.test(token.value))
        if (then) then.gap = '\n' + indent + '  '
      }
      for (const operator of operators) {
        if (operator.depth === depth) operator.gap = '\n' + indent + '  '
      }
    }
    start = end
  }
}

const beforeGroup =
  /^(in|over|as|on|from|and|or|where|select|when|then|else|by|not|values|exists)$/i

export function formatPreview(
  source: string,
  kind: 'sql' | 'formula',
  dialect?: string
): string | undefined {
  // Bound synchronous work for large drafts or deeply nested expressions.
  if (source.length > 20000 || !source.trim()) return
  const before = readTokens(source)
  if (!before) return
  const name = dialect?.toLowerCase() || 'sql'
  const language =
    aliases.get(name) ?? (supportedDialects.includes(name) ? (name as SqlLanguage) : 'sql')
  const formula = kind === 'formula'
  let formatted: string
  try {
    formatted = format(source, {
      language,
      expressionWidth: formula ? 36 : 54,
      paramTypes: {
        custom: (formula ? [field] : sqlParams).map(pattern => ({ regex: pattern.source }))
      }
    })
  } catch {
    return
  }
  const after = readTokens(formatted)
  if (!after || before.length !== after.length) return
  for (let i = 0; i < after.length; i++) {
    const token = after[i]
    if (before[i].value !== token.value) return
    if (!i) continue
    const previous = after[i - 1].value
    // Unknown functions may gain a space before '('; preserve how the author wrote the call.
    if (token.value === '(' && /^[\p{L}_]/u.test(previous) && !beforeGroup.test(previous)) {
      token.gap = before[i].gap
    }
    if (/^(--|#[ \t])/.test(previous) && !token.gap.includes('\n')) return
    if (
      previous.startsWith("'") &&
      token.value.startsWith("'") &&
      before[i].gap.includes('\n') !== token.gap.includes('\n')
    ) {
      return
    }
  }
  if (formula) wrapFormula(after)
  return after.map(token => token.gap + token.value).join('')
}
