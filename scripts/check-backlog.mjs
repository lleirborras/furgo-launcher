#!/usr/bin/env node
// Validate docs/backlog/T-*.md against the issue schema. Exit 1 on any error.
import { readdirSync, readFileSync, existsSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'
import { parseIssue } from './overnight/lib/issue.mjs'

const root = join(dirname(fileURLToPath(import.meta.url)), '..')
const dir = join(root, 'docs/backlog')
const files = readdirSync(dir).filter((f) => /^T-\d+.*\.md$/.test(f)).sort()

const reqIds = new Set()
for (const f of readdirSync(join(root, 'docs/specs')).filter((f) => f.endsWith('.md'))) {
  const t = readFileSync(join(root, 'docs/specs', f), 'utf8')
  for (const m of t.matchAll(/REQ-[A-Z]+-\d+/g)) reqIds.add(m[0])
}

const errors = []
const err = (f, m) => errors.push(`${f}: ${m}`)
const deps = new Map()
const ids = new Map()

for (const f of files) {
  let text = readFileSync(join(dir, f), 'utf8')
  const tdeps = []
  // depends_on holds T-ids in backlog files; map to integers so the driver parser can validate the rest.
  text = text.replace(/^depends_on:\s*\[(.*?)\]\s*$/m, (_, inner) => {
    const nums = []
    for (const p of inner.split(',').map((s) => s.trim()).filter(Boolean)) {
      const m = /^T-(\d+)$/.exec(p)
      if (!m) err(f, `depends_on entry not a T-id: ${p}`)
      else { tdeps.push(`T-${m[1]}`); nums.push(Number(m[1])) }
    }
    return `depends_on: [${nums.join(', ')}]`
  })
  const r = parseIssue(text)
  for (const e of r.errors) err(f, e)
  if (!r.meta) continue
  const id = r.meta.id
  if (!f.startsWith(id + '-') && !f.startsWith(id + '.')) err(f, `file name does not start with id ${id}`)
  if (ids.has(id)) err(f, `duplicate id ${id} (also ${ids.get(id)})`)
  ids.set(id, f)
  deps.set(id, tdeps)
  if (typeof r.meta.spec === 'string' && !existsSync(join(root, r.meta.spec))) err(f, `spec not found: ${r.meta.spec}`)
  for (const q of r.meta.requirements ?? []) if (!reqIds.has(q)) err(f, `requirement not in any spec: ${q}`)
  if (r.meta.overnight === true && !/^(S|M)$/.test(r.meta.size)) err(f, 'overnight needs size S or M')
}

for (const [id, ds] of deps) for (const d of ds) if (!deps.has(d)) errors.push(`${ids.get(id)}: depends on missing ${d}`)

// cycle detection (iterative DFS colouring)
const state = new Map()
for (const start of deps.keys()) {
  if (state.get(start)) continue
  const stack = [[start, 0]]
  state.set(start, 1)
  while (stack.length) {
    const top = stack[stack.length - 1]
    const [n, i] = top
    const ds = deps.get(n) ?? []
    if (i >= ds.length) { state.set(n, 2); stack.pop(); continue }
    top[1]++
    const d = ds[i]
    if (!deps.has(d)) continue
    if (state.get(d) === 1) { errors.push(`cycle through ${n} -> ${d}`); continue }
    if (!state.get(d)) { state.set(d, 1); stack.push([d, 0]) }
  }
}

if (errors.length) {
  console.error(errors.slice(0, 80).join('\n'))
  if (errors.length > 80) console.error(`... ${errors.length - 80} more`)
  console.error(`backlog FAILED: ${errors.length} errors in ${files.length} files`)
  process.exit(1)
}
console.log(`backlog ok (${files.length} issues)`)
