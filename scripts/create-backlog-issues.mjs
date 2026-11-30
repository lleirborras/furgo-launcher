#!/usr/bin/env node
// Create GitHub issues from docs/backlog/T-*.md in dependency order. Dry run unless --apply.
// Usage: node scripts/create-backlog-issues.mjs --repo owner/name [--t001 <issue-number>] [--apply]
import { readdirSync, readFileSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'
import { execFileSync } from 'node:child_process'
import { parseIssue } from './overnight/lib/issue.mjs'

const args = process.argv.slice(2)
const opt = (n) => { const i = args.indexOf(n); return i >= 0 ? args[i + 1] : undefined }
const apply = args.includes('--apply')
const repo = opt('--repo')
const t001 = opt('--t001')
if (!repo) { console.error('usage: create-backlog-issues.mjs --repo owner/name [--t001 N] [--apply]'); process.exit(64) }
if (apply && !t001) { console.error('--apply needs --t001 <number of the bootstrap issue>'); process.exit(64) }

const dir = join(dirname(fileURLToPath(import.meta.url)), '..', 'docs/backlog')
const items = new Map()
for (const f of readdirSync(dir).filter((f) => /^T-\d+.*\.md$/.test(f)).sort()) {
  const raw = readFileSync(join(dir, f), 'utf8')
  const title = /^# (.+)$/m.exec(raw)?.[1]?.trim()
  const labels = (/^Labels:\s*(.+)$/m.exec(raw)?.[1] ?? '').split(',').map((s) => s.trim()).filter(Boolean)
  const id = /^id:\s*(T-\d+)/m.exec(raw)?.[1]
  const deps = (/^depends_on:\s*\[(.*?)\]/m.exec(raw)?.[1] ?? '').split(',').map((s) => s.trim()).filter(Boolean)
  if (!title || !id) { console.error(`${f}: missing title or id`); process.exit(1) }
  const body = raw.replace(/^# .+\n/m, '').replace(/^Labels:.*\n/m, '').replace(/^\n+/, '')
  items.set(id, { id, file: f, title, labels, deps, body })
}

// topological order
const order = []
const seen = new Set()
const visit = (id, trail = []) => {
  if (seen.has(id)) return
  if (trail.includes(id)) throw new Error(`cycle: ${[...trail, id].join(' -> ')}`)
  const it = items.get(id)
  if (!it) throw new Error(`missing dependency ${id}`)
  for (const d of it.deps) visit(d, [...trail, id])
  seen.add(id)
  order.push(id)
}
for (const id of items.keys()) visit(id)

const gh = (a, input) => execFileSync('gh', a, { encoding: 'utf8', input, stdio: ['pipe', 'pipe', 'pipe'] })

const existing = new Map()
if (apply) {
  for (const i of JSON.parse(gh(['issue', 'list', '--repo', repo, '--state', 'all', '--limit', '2000', '--json', 'number,body']))) {
    const m = /^id:\s*(T-\d+)\s*$/m.exec(i.body ?? '')
    if (m) existing.set(m[1], i.number)
  }
}

const num = new Map()
if (t001) num.set('T-001', Number(t001))
let created = 0, skipped = 0, fake = 1000
for (const id of order) {
  const it = items.get(id)
  if (id === 'T-001') continue
  if (existing.has(id)) { num.set(id, existing.get(id)); skipped++; continue }
  const nums = it.deps.map((d) => num.get(d) ?? (apply ? undefined : ++fake))
  if (nums.some((n) => n === undefined)) { console.error(`${id}: dependency has no issue number`); process.exit(1) }
  const body = it.body.replace(/^depends_on:.*$/m, `depends_on: [${nums.join(', ')}]`)
  const parsed = parseIssue(body)
  if (!parsed.ok) { console.error(`${id}: ${parsed.errors.join('; ')}`); process.exit(1) }
  if (!apply) { num.set(id, ++fake); console.log(`would create ${id} [${it.labels.join(',')}] ${it.title}`); continue }
  const a = ['issue', 'create', '--repo', repo, '--title', it.title, '--body-file', '-']
  for (const l of it.labels) a.push('--label', l)
  const url = gh(a, body).trim().split('\n').pop()
  num.set(id, Number(url.split('/').pop()))
  created++
  console.log(`${id} -> #${num.get(id)}`)
}
console.log(apply ? `created ${created}, already existed ${skipped}` : `dry run: ${order.length - 1} issues would be created (T-001 skipped); nothing sent`)
