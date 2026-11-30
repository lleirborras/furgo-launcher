import { test } from 'node:test'
import assert from 'node:assert/strict'
import { selectStartable, globsOverlap, promoteReady } from '../lib/schedule.mjs'

function mk(number, o = {}) {
  const { labels = ['status:ready', 'overnight'], state = 'open', ...metaOver } = o
  return {
    number,
    labels,
    state,
    meta: {
      id: `T-${String(number).padStart(3, '0')}`,
      spec: 's.md',
      requirements: ['REQ-X-1'],
      depends_on: [],
      area: `area${number}`,
      size: 'S',
      risk: 'low',
      overnight: true,
      files_hint: [`dir${number}/**`],
      verify: ['true'],
      ...metaOver,
    },
  }
}
const nums = (l) => l.map((i) => i.number)
const run = (issues, extra = {}) =>
  selectStartable({ issues, closedNumbers: [], inFlight: [], maxParallel: 3, ...extra })

test('globsOverlap: spec examples', () => {
  assert.equal(globsOverlap(['app/src/**/home/**'], ['app/src/main/java/x/home/Grid.kt']), true)
  assert.equal(globsOverlap(['app/src/**/home/**'], ['core/**']), false)
})

test('globsOverlap: prefixes, empties, normalization', () => {
  assert.equal(globsOverlap([], ['a/**']), true)
  assert.equal(globsOverlap(['a/**'], []), true)
  assert.equal(globsOverlap([], []), true)
  assert.equal(globsOverlap(['a/b/**'], ['a/**']), true)
  assert.equal(globsOverlap(['a/b/**'], ['a/c/**']), false)
  assert.equal(globsOverlap(['a/b.kt'], ['a/b.kt']), true)
  assert.equal(globsOverlap(['a/b.kt'], ['a/c.kt']), false)
  assert.equal(globsOverlap(['ab/**'], ['a/**']), false)
  assert.equal(globsOverlap(['./a/**'], ['a/x']), true)
  assert.equal(globsOverlap(['**/home/**'], ['core/x']), true)
  assert.equal(globsOverlap(['x/Ho*.kt'], ['x/Home.kt']), true)
  assert.equal(globsOverlap(['x/**', 'y/**'], ['z/**', 'y/q']), true)
})

test('selectStartable: basic and empty input', () => {
  assert.deepEqual(run([]), [])
  assert.deepEqual(nums(run([mk(1), mk(2)])), [1, 2])
})

test('selectStartable: label gating', () => {
  const ok = mk(1)
  const bad = [
    mk(2, { labels: ['status:ready'] }),
    mk(3, { labels: ['overnight'] }),
    ...['needs-human', 'blocked', 'status:in-progress', 'status:in-review', 'status:changes-requested'].map((l, i) =>
      mk(10 + i, { labels: ['status:ready', 'overnight', l] }),
    ),
    mk(20, { state: 'closed' }),
  ]
  assert.deepEqual(nums(run([ok, ...bad])), [1])
})

test('selectStartable: meta gating', () => {
  const issues = [mk(1, { overnight: false }), mk(2, { size: 'L' }), mk(3, { risk: 'high' }), mk(4, { size: 'M', risk: 'med' })]
  assert.deepEqual(nums(run(issues)), [4])
})

test('selectStartable: dependencies must be closed', () => {
  const issues = [mk(1, { depends_on: [10] }), mk(2, { depends_on: [10, 11] }), mk(3)]
  assert.deepEqual(nums(run(issues, { closedNumbers: [10] })), [1, 3])
  assert.deepEqual(nums(run(issues, { closedNumbers: new Set([10, 11]) })), [1, 2, 3])
})

test('selectStartable: in-flight area and overlap conflicts', () => {
  const inFlight = [mk(100, { area: 'core', files_hint: ['app/src/**/home/**'] })]
  const issues = [
    mk(1, { area: 'core', files_hint: ['zzz/**'] }),
    mk(2, { area: 'nav', files_hint: ['app/src/main/java/x/home/Grid.kt'] }),
    mk(3, { area: 'nav', files_hint: ['core/**'] }),
    mk(4, { area: 'media', files_hint: [] }),
  ]
  assert.deepEqual(nums(run(issues, { inFlight })), [3])
})

test('selectStartable: no overlap between selections of the same call', () => {
  const issues = [
    mk(1, { area: 'core', files_hint: ['a/**'] }),
    mk(2, { area: 'core', files_hint: ['b/**'] }),
    mk(3, { area: 'nav', files_hint: ['a/x/**'] }),
    mk(4, { area: 'media', files_hint: ['c/**'] }),
  ]
  assert.deepEqual(nums(run(issues)), [1, 4])
})

test('selectStartable: empty files_hint conflicts with everything', () => {
  const issues = [mk(1, { files_hint: [] }), mk(2)]
  assert.deepEqual(nums(run(issues)), [1])
})

test('selectStartable: maxParallel arithmetic', () => {
  const issues = [mk(1), mk(2), mk(3), mk(4)]
  assert.deepEqual(nums(run(issues, { maxParallel: 2 })), [1, 2])
  assert.deepEqual(nums(run(issues, { maxParallel: 3, inFlight: [mk(50)] })), [1, 2])
  assert.deepEqual(run(issues, { maxParallel: 1, inFlight: [mk(50)] }), [])
  assert.deepEqual(run(issues, { maxParallel: 1, inFlight: [mk(50), mk(51)] }), [])
  assert.deepEqual(run(issues, { maxParallel: 0 }), [])
})

test('selectStartable: skips an issue already in flight', () => {
  const a = mk(1)
  assert.deepEqual(run([a], { inFlight: [a], maxParallel: 3 }), [])
})

test('selectStartable: ordering by transitive dependents then id', () => {
  const issues = [
    mk(5, { id: 'T-005' }),
    mk(6, { id: 'T-006' }),
    mk(7, { id: 'T-007' }),
    mk(8, { id: 'T-008', depends_on: [7] }),
    mk(9, { id: 'T-009', depends_on: [8] }),
  ]
  // 7 unblocks 8 and 9 (transitively), 5 and 6 unblock nothing
  assert.deepEqual(nums(run(issues, { maxParallel: 5 })), [7, 5, 6])
})

test('selectStartable: id ordering is numeric', () => {
  const issues = [mk(1, { id: 'T-1000' }), mk(2, { id: 'T-999' })]
  assert.deepEqual(nums(run(issues)), [2, 1])
})

test('selectStartable: dependency cycle is never started', () => {
  const issues = [mk(1, { depends_on: [2] }), mk(2, { depends_on: [1] }), mk(3, { depends_on: [3] }), mk(4)]
  assert.deepEqual(nums(run(issues)), [4])
})

const body = (extra = '') =>
  '```agent-meta\nid: T-001\nspec: s.md\nrequirements: [REQ-X-1]\ndepends_on: []\narea: core\nsize: S\nrisk: low\novernight: true\nfiles_hint: []\nverify:\n  - ./gradlew test\n```\n' +
  `## Acceptance criteria\n- [ ] one\n${extra}`
const pr = (number, over = {}) => ({
  number,
  state: 'open',
  labels: [],
  ...over,
  ...(over.meta && over.meta.id !== 'bad' ? { meta: { ...over.meta, area: 'core' } } : {}),
})

test('promoteReady: ready and toBlock', () => {
  const issues = [
    pr(1, { meta: mk(1).meta }),
    pr(2, { meta: mk(2, { depends_on: [1] }).meta }),
    pr(3, { meta: mk(3, { depends_on: [9] }).meta, labels: ['blocked'] }),
    pr(4, { meta: mk(4, { depends_on: [9] }).meta }),
    pr(5, { meta: mk(5).meta, labels: ['status:ready'] }),
    pr(6, { meta: mk(6).meta, labels: ['needs-human'] }),
    pr(7, { meta: mk(7).meta, labels: ['blocked'] }),
    pr(8, { meta: mk(8).meta, state: 'closed' }),
  ]
  const r = promoteReady({ issues, closedNumbers: [9] })
  assert.deepEqual(r.ready, [1, 4])
  assert.deepEqual(r.toBlock, [2])
  assert.deepEqual(r.errors, [])
})

test('promoteReady: dependencies closed makes ready; open dependency goes to toBlock', () => {
  const issues = [pr(1, { meta: mk(1, { depends_on: [9] }).meta }), pr(2, { meta: mk(2, { depends_on: [8] }).meta })]
  const r = promoteReady({ issues, closedNumbers: [9] })
  assert.deepEqual(r.ready, [1])
  assert.deepEqual(r.toBlock, [2])
})

test('promoteReady: parses bodies and reports invalid ones', () => {
  const issues = [pr(1, { body: body() }), pr(2, { body: 'no meta here' }), pr(3, { meta: { id: 'bad' } })]
  const r = promoteReady({ issues, closedNumbers: [] })
  assert.deepEqual(r.ready, [1])
  assert.deepEqual(r.errors.map((e) => e.number).sort(), [2, 3])
})

test('promoteReady: cycles are errors, never ready or blocked', () => {
  const issues = [
    pr(1, { meta: mk(1, { depends_on: [2] }).meta }),
    pr(2, { meta: mk(2, { depends_on: [3] }).meta }),
    pr(3, { meta: mk(3, { depends_on: [1] }).meta }),
    pr(4, { meta: mk(4, { depends_on: [1] }).meta }),
    pr(5, { meta: mk(5, { depends_on: [5] }).meta }),
  ]
  const r = promoteReady({ issues, closedNumbers: [] })
  assert.deepEqual(r.ready, [])
  assert.deepEqual(r.errors.map((e) => e.number).sort(), [1, 2, 3, 5])
  assert.deepEqual(r.toBlock, [4])
})

test('promoteReady: empty input', () => {
  assert.deepEqual(promoteReady({ issues: [], closedNumbers: [] }), { ready: [], toBlock: [], errors: [] })
})
