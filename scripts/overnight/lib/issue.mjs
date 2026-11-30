// Choices where the spec is silent:
// - validateMeta(meta, { allowEmptyRequirements }) returns string[] of errors; empty requirements
//   are also accepted when meta.area === 'infra'.
// - parseIssue(body, opts) forwards opts to validateMeta; meta/sections are returned whenever they
//   could be extracted, even if ok is false.
// - Only the first agent-meta fence counts. Sections are matched by `## ` heading, case-insensitive.

import { parse, YamlLiteError } from './yaml-lite.mjs'

export const AREAS = ['core', 'widgets', 'plugins', 'media', 'nav', 'vehicle', 'system', 'design', 'infra']

function extractMeta(lines) {
  let open = null
  for (let i = 0; i < lines.length; i++) {
    if (open === null) {
      const m = lines[i].match(/^ {0,3}(`{3,}|~{3,})\s*(\S+)?.*$/)
      if (m && m[2] === 'agent-meta') open = { start: i, fence: m[1] }
    } else {
      const m = lines[i].match(/^ {0,3}(`{3,}|~{3,})\s*$/)
      if (m && m[1][0] === open.fence[0] && m[1].length >= open.fence.length) {
        return { start: open.start, end: i }
      }
    }
  }
  return open ? { start: open.start, end: -1 } : null
}

function sectionKey(title) {
  const t = title.trim().toLowerCase()
  if (t === 'goal') return 'goal'
  if (t === 'acceptance criteria') return 'acceptance'
  if (t === 'out of scope') return 'outOfScope'
  if (t === 'notes') return 'notes'
  return null
}

function extractSections(lines) {
  const raw = { goal: [], acceptance: [], outOfScope: [], notes: [] }
  let current = null
  for (const line of lines) {
    const h = line.match(/^##\s+(.*?)\s*#*\s*$/)
    if (h) {
      current = sectionKey(h[1])
      continue
    }
    if (current) raw[current].push(line)
  }
  const acceptance = []
  for (const line of raw.acceptance) {
    const m = line.match(/^\s*[-*]\s+\[ \]\s+(.*\S)\s*$/)
    if (m) acceptance.push(m[1])
  }
  return {
    goal: raw.goal.join('\n').trim(),
    acceptance,
    outOfScope: raw.outOfScope.join('\n').trim(),
    notes: raw.notes.join('\n').trim(),
  }
}

const isStr = (v) => typeof v === 'string' && v.trim() !== ''

export function validateMeta(meta, { allowEmptyRequirements = false } = {}) {
  const errors = []
  if (meta === null || typeof meta !== 'object' || Array.isArray(meta)) return ['meta must be a mapping']

  if (typeof meta.id !== 'string' || !/^T-\d{3,}$/.test(meta.id)) errors.push('id must match T-NNN (3+ digits)')
  if (!isStr(meta.spec)) errors.push('spec must be a non-empty string')

  if (!Array.isArray(meta.requirements)) errors.push('requirements must be an array')
  else {
    if (meta.requirements.length === 0 && !allowEmptyRequirements && meta.area !== 'infra') {
      errors.push('requirements must not be empty')
    }
    for (const r of meta.requirements) {
      if (typeof r !== 'string' || !/^REQ-[A-Z]+-\d+$/.test(r)) errors.push(`invalid requirement id: ${r}`)
    }
  }

  if (!Array.isArray(meta.depends_on)) errors.push('depends_on must be an array')
  else {
    for (const d of meta.depends_on) {
      if (!Number.isInteger(d) || d <= 0) errors.push(`depends_on must hold positive integers: ${d}`)
    }
    if (new Set(meta.depends_on).size !== meta.depends_on.length) errors.push('depends_on has duplicates')
  }

  if (!AREAS.includes(meta.area)) errors.push(`area must be one of ${AREAS.join(', ')}`)
  if (!['S', 'M', 'L'].includes(meta.size)) errors.push('size must be S, M or L')
  if (!['low', 'med', 'high'].includes(meta.risk)) errors.push('risk must be low, med or high')
  if (typeof meta.overnight !== 'boolean') errors.push('overnight must be true or false')

  if (!Array.isArray(meta.files_hint) || !meta.files_hint.every(isStr)) {
    errors.push('files_hint must be an array of non-empty strings')
  }
  if (!Array.isArray(meta.verify) || meta.verify.length < 1 || !meta.verify.every(isStr)) {
    errors.push('verify must be an array of at least one non-empty string')
  }

  if (meta.overnight === true && meta.size === 'L') errors.push('overnight issues must not be size L')
  if (meta.overnight === true && meta.risk === 'high') errors.push('overnight issues must not be risk high')
  return errors
}

export function parseIssue(body, opts = {}) {
  const lines = String(body ?? '').replace(/\r\n?/g, '\n').split('\n')
  const errors = []
  const found = extractMeta(lines)
  if (!found) return { ok: false, errors: ['no agent-meta block'] }
  if (found.end === -1) return { ok: false, errors: ['agent-meta block is not closed'] }

  let meta
  try {
    meta = parse(lines.slice(found.start + 1, found.end).join('\n'))
  } catch (e) {
    if (!(e instanceof YamlLiteError)) throw e
    errors.push(`agent-meta: ${e.message}`)
  }
  if (meta) errors.push(...validateMeta(meta, opts))

  const rest = [...lines.slice(0, found.start), ...lines.slice(found.end + 1)]
  const sections = extractSections(rest)
  if (sections.acceptance.length === 0) errors.push('acceptance criteria needs at least one "- [ ]" item')

  const out = { ok: errors.length === 0, errors, sections }
  if (meta) out.meta = meta
  return out
}
