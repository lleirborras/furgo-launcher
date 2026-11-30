import { test } from 'node:test'
import assert from 'node:assert/strict'
import { parseIssue, validateMeta } from '../lib/issue.mjs'

const META = `id: T-012
spec: docs/specs/home-screen.md
requirements: [REQ-CORE-001, REQ-CORE-002]
depends_on: [4, 7]
area: core
size: S
risk: low
overnight: true
files_hint:
  - app/src/main/java/**/home/**
verify:
  - ./gradlew :app:testDebugUnitTest --tests '*Home*'
  - ./gradlew :app:assembleDebug`

const SECTIONS = `
## Goal
Render the grid.

## Acceptance criteria
- [ ] Grid shows apps (REQ-CORE-001).
- [x] Already done.
- [ ] Empty state shown (REQ-CORE-002).

## Out of scope
Widgets.

## Notes
See ADR-0001.
`

const body = (meta = META, rest = SECTIONS, fence = '```agent-meta') => `${fence}\n${meta}\n\`\`\`\n${rest}`

const validMeta = () => ({
  id: 'T-012',
  spec: 'docs/specs/home-screen.md',
  requirements: ['REQ-CORE-001'],
  depends_on: [4, 7],
  area: 'core',
  size: 'S',
  risk: 'low',
  overnight: true,
  files_hint: ['app/**'],
  verify: ['./gradlew test'],
})

test('valid body', () => {
  const r = parseIssue(body())
  assert.equal(r.ok, true, r.errors.join('|'))
  assert.deepEqual(r.errors, [])
  assert.equal(r.meta.id, 'T-012')
  assert.deepEqual(r.meta.depends_on, [4, 7])
  assert.deepEqual(r.sections.acceptance, ['Grid shows apps (REQ-CORE-001).', 'Empty state shown (REQ-CORE-002).'])
  assert.equal(r.sections.goal, 'Render the grid.')
  assert.equal(r.sections.outOfScope, 'Widgets.')
  assert.equal(r.sections.notes, 'See ADR-0001.')
})

test('CRLF line endings', () => {
  const r = parseIssue(body().replace(/\n/g, '\r\n'))
  assert.equal(r.ok, true, r.errors.join('|'))
  assert.equal(r.sections.acceptance.length, 2)
})

test('fence with extra spaces, tilde fence, longer fence', () => {
  assert.equal(parseIssue(body(META, SECTIONS, '```   agent-meta   ')).ok, true)
  assert.equal(parseIssue(body(META, SECTIONS, '  ```agent-meta')).ok, true)
  const long = `\`\`\`\`agent-meta\n${META}\n\`\`\`\`\n${SECTIONS}`
  assert.equal(parseIssue(long).ok, true)
  const tilde = `~~~agent-meta\n${META}\n~~~\n${SECTIONS}`
  assert.equal(parseIssue(tilde).ok, true)
})

test('missing block', () => {
  const r = parseIssue('## Goal\nnothing')
  assert.equal(r.ok, false)
  assert.match(r.errors[0], /agent-meta/)
  assert.equal(parseIssue('```yaml\nid: T-001\n```').ok, false)
  assert.equal(parseIssue('').ok, false)
})

test('unclosed block', () => {
  const r = parseIssue('```agent-meta\nid: T-001\n')
  assert.equal(r.ok, false)
  assert.match(r.errors[0], /not closed/)
})

test('only the first agent-meta block is used', () => {
  const second = '```agent-meta\nid: bad\n```\n'
  assert.equal(parseIssue(body() + second).ok, true)
})

test('yaml error is reported, not thrown', () => {
  const r = parseIssue(body('id: T-001\nsize: &x S'))
  assert.equal(r.ok, false)
  assert.match(r.errors[0], /line 2/)
})

test('empty acceptance', () => {
  const r = parseIssue(body(META, '## Goal\nx\n\n## Acceptance criteria\n- [x] done\n'))
  assert.equal(r.ok, false)
  assert.ok(r.errors.some((e) => /acceptance/.test(e)))
  assert.deepEqual(r.sections.acceptance, [])
  assert.equal(parseIssue(body(META, '## Goal\nx\n')).ok, false)
})

test('unicode in headings and acceptance items', () => {
  const rest = '## Goal\nRenderizar la cuadrícula ✓\n\n## Acceptance criteria\n- [ ] Muestra «Ñandú» 日本語 (REQ-CORE-001)\n'
  const r = parseIssue(body(META, rest))
  assert.equal(r.ok, true)
  assert.deepEqual(r.sections.acceptance, ['Muestra «Ñandú» 日本語 (REQ-CORE-001)'])
  assert.equal(r.sections.goal, 'Renderizar la cuadrícula ✓')
})

test('yaml comment lines inside the meta fence are ignored', () => {
  const r = parseIssue(body(META + '\n# a comment', SECTIONS))
  assert.equal(r.ok, true, r.errors.join('|'))
})

test('validateMeta: valid', () => {
  assert.deepEqual(validateMeta(validMeta()), [])
})

test('validateMeta: each invalid field', () => {
  const cases = {
    id: { id: 'T-12' },
    spec: { spec: '' },
    requirements: { requirements: ['REQ-core-1'] },
    requirementsType: { requirements: 'REQ-CORE-1' },
    depends_on: { depends_on: [0] },
    dependsDup: { depends_on: [3, 3] },
    dependsStr: { depends_on: ['3'] },
    area: { area: 'ui' },
    size: { size: 'XL' },
    risk: { risk: 'medium' },
    overnight: { overnight: 'yes' },
    files_hint: { files_hint: 'app/**' },
    verify: { verify: [] },
    verifyType: { verify: [1] },
  }
  for (const [name, patch] of Object.entries(cases)) {
    assert.ok(validateMeta({ ...validMeta(), ...patch }).length >= 1, name)
  }
})

test('validateMeta: missing fields and non-object', () => {
  assert.ok(validateMeta({}).length >= 8)
  assert.deepEqual(validateMeta(null), ['meta must be a mapping'])
  assert.deepEqual(validateMeta([]), ['meta must be a mapping'])
})

test('validateMeta: empty requirements', () => {
  const m = { ...validMeta(), requirements: [] }
  assert.equal(validateMeta(m).length, 1)
  assert.deepEqual(validateMeta(m, { allowEmptyRequirements: true }), [])
  assert.deepEqual(validateMeta({ ...m, area: 'infra' }), [])
})

test('validateMeta: empty depends_on and files_hint are fine', () => {
  assert.deepEqual(validateMeta({ ...validMeta(), depends_on: [], files_hint: [] }), [])
})

test('validateMeta: overnight with L or high risk', () => {
  assert.equal(validateMeta({ ...validMeta(), size: 'L' }).length, 1)
  assert.equal(validateMeta({ ...validMeta(), risk: 'high' }).length, 1)
  assert.equal(validateMeta({ ...validMeta(), size: 'L', risk: 'high' }).length, 2)
  assert.deepEqual(validateMeta({ ...validMeta(), size: 'L', overnight: false }), [])
})
