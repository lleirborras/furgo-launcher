// Subset parser for agent-meta blocks. Choices where the spec is silent:
// - `key:` with no value and no following list parses as [] (an empty list).
// - A `- ` list item may start at indent 0 or deeper; the key must be at indent 0.
// - Plain scalars may contain ':' not followed by a space; `- a: b` (map item) is rejected.

export class YamlLiteError extends Error {
  constructor(message, line) {
    super(`line ${line}: ${message}`)
    this.name = 'YamlLiteError'
    this.line = line
  }
}

function stripComment(s) {
  let quote = null
  for (let i = 0; i < s.length; i++) {
    const c = s[i]
    if (quote) {
      if (quote === '"' && c === '\\') i++
      else if (c === quote) {
        if (quote === "'" && s[i + 1] === "'") i++
        else quote = null
      }
    } else if ((c === '"' || c === "'") && (i === 0 || /[\s[,]/.test(s[i - 1]))) {
      quote = c
    } else if (c === '#' && (i === 0 || /\s/.test(s[i - 1]))) {
      return s.slice(0, i)
    }
  }
  return s
}

function parseQuoted(s, line) {
  const q = s[0]
  let out = ''
  let i = 1
  for (; i < s.length; i++) {
    const c = s[i]
    if (q === '"' && c === '\\') {
      const n = s[++i]
      const map = { n: '\n', t: '\t', '"': '"', '\\': '\\', '/': '/' }
      if (n === undefined || !(n in map)) throw new YamlLiteError(`unsupported escape in ${s}`, line)
      out += map[n]
    } else if (c === q) {
      if (q === "'" && s[i + 1] === "'") {
        out += "'"
        i++
      } else {
        if (s.slice(i + 1).trim() !== '') throw new YamlLiteError(`unexpected text after closing quote: ${s}`, line)
        return out
      }
    } else out += c
  }
  throw new YamlLiteError(`unterminated quoted string: ${s}`, line)
}

function parseScalar(raw, line) {
  const s = raw.trim()
  if (s === '') throw new YamlLiteError('empty value', line)
  if (s[0] === '"' || s[0] === "'") return parseQuoted(s, line)
  if (/^[&*!|>{}%@`]/.test(s)) throw new YamlLiteError(`unsupported syntax: ${s}`, line)
  if (s === 'true') return true
  if (s === 'false') return false
  if (/^-?\d+$/.test(s)) return Number(s)
  if (/:(\s|$)/.test(s)) throw new YamlLiteError(`nested map not supported: ${s}`, line)
  return s
}

function splitInline(inner, line) {
  const parts = []
  let cur = ''
  let quote = null
  for (let i = 0; i < inner.length; i++) {
    const c = inner[i]
    if (quote) {
      cur += c
      if (quote === '"' && c === '\\') cur += inner[++i] ?? ''
      else if (c === quote) {
        if (quote === "'" && inner[i + 1] === "'") cur += inner[++i]
        else quote = null
      }
    } else if ((c === '"' || c === "'") && cur.trim() === '') {
      quote = c
      cur += c
    } else if (c === ',') {
      parts.push(cur)
      cur = ''
    } else if (c === '[' || c === ']') {
      throw new YamlLiteError('nested arrays not supported', line)
    } else cur += c
  }
  if (quote) throw new YamlLiteError('unterminated quoted string in array', line)
  parts.push(cur)
  if (parts.length === 1 && parts[0].trim() === '') return []
  return parts.map((p) => parseScalar(p, line))
}

export function parse(text) {
  const result = {}
  const lines = String(text).replace(/\r\n?/g, '\n').split('\n')
  let listKey = null
  for (let idx = 0; idx < lines.length; idx++) {
    const lineNo = idx + 1
    const raw = lines[idx]
    if (/\t/.test(raw.match(/^\s*/)[0])) throw new YamlLiteError('tab indentation not supported', lineNo)
    const body = stripComment(raw)
    if (body.trim() === '') continue
    const indent = body.match(/^ */)[0].length
    const content = body.trim()

    if (/^-(\s|$)/.test(content)) {
      if (listKey === null) throw new YamlLiteError('list item without a key', lineNo)
      const item = content.slice(1).trim()
      if (item === '') throw new YamlLiteError('empty list item', lineNo)
      if (item[0] === '[') throw new YamlLiteError('nested arrays not supported', lineNo)
      if (item[0] === '-' && /^-\s/.test(item)) throw new YamlLiteError('nested lists not supported', lineNo)
      result[listKey].push(parseScalar(item, lineNo))
      continue
    }

    if (indent > 0) throw new YamlLiteError('nested maps not supported', lineNo)
    const m = content.match(/^([A-Za-z_][\w-]*):(?:\s+(.*))?$/)
    if (!m) throw new YamlLiteError(`cannot parse: ${content}`, lineNo)
    const key = m[1]
    if (Object.hasOwn(result, key)) throw new YamlLiteError(`duplicate key: ${key}`, lineNo)
    const value = m[2]?.trim() ?? ''
    listKey = null
    if (value === '') {
      result[key] = []
      listKey = key
    } else if (value[0] === '[') {
      if (value.at(-1) !== ']') throw new YamlLiteError('unterminated inline array', lineNo)
      result[key] = splitInline(value.slice(1, -1), lineNo)
    } else {
      result[key] = parseScalar(value, lineNo)
    }
  }
  return result
}
