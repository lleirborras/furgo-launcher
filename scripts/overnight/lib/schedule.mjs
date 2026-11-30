// Choices where the spec is silent:
// - Ordering: issues that unblock the most open issues (transitive dependents) go first, then lower meta.id.
// - inFlight entries have the same shape as issues ({ number, meta }).
// - promoteReady returns { ready, toBlock, errors }; errors are { number, error } for invalid meta
//   and dependency cycles. Cycle members are in neither ready nor toBlock.
// - An issue without `meta` uses `parseIssue(issue.body)`; with `meta` it is validated directly.
// - An open dependency is any depends_on number not in closedNumbers (including unknown numbers).

import { parseIssue, validateMeta } from './issue.mjs'

const BLOCKING_LABELS = ['needs-human', 'blocked', 'status:in-progress', 'status:in-review', 'status:changes-requested']

function literalPrefix(glob) {
  const segs = glob.replace(/^\.?\//, '').split('/').filter(Boolean)
  const out = []
  for (const s of segs) {
    if (/[*?[{]/.test(s)) break
    out.push(s)
  }
  return out
}

function isPrefix(a, b) {
  if (a.length > b.length) return false
  return a.every((s, i) => s === b[i])
}

export function globsOverlap(a, b) {
  if (a.length === 0 || b.length === 0) return true
  const pb = b.map(literalPrefix)
  return a.map(literalPrefix).some((x) => pb.some((y) => isPrefix(x, y) || isPrefix(y, x)))
}

function conflicts(meta, others) {
  return others.some((o) => o.meta.area === meta.area || globsOverlap(meta.files_hint, o.meta.files_hint))
}

function dependentCounts(issues) {
  const open = issues.filter((i) => i.state === 'open')
  const dependents = new Map()
  for (const i of open) {
    for (const d of i.meta?.depends_on ?? []) {
      if (!dependents.has(d)) dependents.set(d, [])
      dependents.get(d).push(i.number)
    }
  }
  const count = (n) => {
    const seen = new Set()
    const stack = [...(dependents.get(n) ?? [])]
    while (stack.length) {
      const x = stack.pop()
      if (seen.has(x)) continue
      seen.add(x)
      stack.push(...(dependents.get(x) ?? []))
    }
    seen.delete(n)
    return seen.size
  }
  return count
}

export function selectStartable({ issues, closedNumbers, inFlight, maxParallel }) {
  const capacity = maxParallel - inFlight.length
  if (capacity <= 0) return []
  const closed = new Set(closedNumbers)
  const flying = new Set(inFlight.map((i) => i.number))
  const countDependents = dependentCounts(issues)

  const candidates = issues.filter((i) => {
    const m = i.meta
    if (i.state !== 'open' || !m || flying.has(i.number)) return false
    if (!i.labels.includes('status:ready') || !i.labels.includes('overnight')) return false
    if (BLOCKING_LABELS.some((l) => i.labels.includes(l))) return false
    if (m.overnight !== true || m.size === 'L' || m.risk === 'high') return false
    return m.depends_on.every((d) => closed.has(d))
  })

  candidates.sort((x, y) => {
    const d = countDependents(y.number) - countDependents(x.number)
    return d !== 0 ? d : Number(x.meta.id.slice(2)) - Number(y.meta.id.slice(2))
  })

  const selected = []
  for (const c of candidates) {
    if (selected.length >= capacity) break
    if (conflicts(c.meta, inFlight) || conflicts(c.meta, selected)) continue
    selected.push(c)
  }
  return selected
}

function cycleMembers(metaByNumber) {
  const members = new Set()
  for (const start of metaByNumber.keys()) {
    const seen = new Set()
    const stack = [...metaByNumber.get(start).depends_on]
    while (stack.length) {
      const x = stack.pop()
      if (x === start) {
        members.add(start)
        break
      }
      if (seen.has(x) || !metaByNumber.has(x)) continue
      seen.add(x)
      stack.push(...metaByNumber.get(x).depends_on)
    }
  }
  return members
}

export function promoteReady({ issues, closedNumbers }) {
  const closed = new Set(closedNumbers)
  const errors = []
  const valid = []
  for (const i of issues) {
    if (i.state !== 'open') continue
    let meta = i.meta
    if (!meta) {
      const p = parseIssue(i.body ?? '')
      if (!p.ok) {
        errors.push({ number: i.number, error: p.errors.join('; ') })
        continue
      }
      meta = p.meta
    } else {
      const errs = validateMeta(meta)
      if (errs.length) {
        errors.push({ number: i.number, error: errs.join('; ') })
        continue
      }
    }
    valid.push({ ...i, meta })
  }

  const cyclic = cycleMembers(new Map(valid.map((i) => [i.number, i.meta])))
  for (const n of cyclic) errors.push({ number: n, error: 'dependency cycle' })

  const ready = []
  const toBlock = []
  for (const i of valid) {
    if (cyclic.has(i.number)) continue
    if (i.labels.some((l) => l.startsWith('status:'))) continue
    if (i.labels.includes('blocked') || i.labels.includes('needs-human')) continue
    if (i.meta.depends_on.every((d) => closed.has(d))) ready.push(i.number)
  }
  for (const i of valid) {
    if (cyclic.has(i.number) || i.labels.includes('blocked')) continue
    if (i.meta.depends_on.some((d) => !closed.has(d))) toBlock.push(i.number)
  }
  return { ready, toBlock, errors }
}
