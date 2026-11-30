import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createRunState, shouldStop, recordOutcome, recordSpend } from '../lib/budget.mjs'

const H = 3600 * 1000
const MIN = 60 * 1000
const mk = (o = {}) => createRunState({ startMs: 1_000_000, maxHours: 8, maxPrs: 25, budgetUsd: 100, maxParallel: 3, ...o })
const at = (state, ms) => shouldStop(state, state.startMs + ms)
const times = (state, kind, n) => {
  for (let i = 0; i < n; i++) recordOutcome(state, { kind })
}

test('fresh state keeps running', () => {
  assert.deepEqual(at(mk(), 0), { stop: false, softDeadline: false })
})

test('hard stop at maxHours, soft deadline in the last 30 minutes', () => {
  const s = mk()
  assert.deepEqual(at(s, 7.5 * H - 1), { stop: false, softDeadline: false })
  assert.deepEqual(at(s, 7.5 * H), { stop: false, softDeadline: true })
  assert.deepEqual(at(s, 8 * H - 1), { stop: false, softDeadline: true })
  const r = at(s, 8 * H)
  assert.equal(r.stop, true)
  assert.equal(r.reason, 'max-hours')
  assert.equal(r.softDeadline, true)
})

test('maxPrs', () => {
  const s = mk({ maxPrs: 2 })
  recordOutcome(s, { kind: 'pr_opened' })
  assert.equal(at(s, 0).stop, false)
  recordOutcome(s, { kind: 'pr_opened' })
  assert.deepEqual(at(s, 0), { stop: true, reason: 'max-prs', softDeadline: false })
})

test('budget', () => {
  const s = mk({ budgetUsd: 10 })
  recordSpend(s, 9.99)
  assert.equal(at(s, 0).stop, false)
  recordSpend(s, 0.01)
  assert.equal(at(s, 0).reason, 'budget')
  assert.equal(mk({ budgetUsd: 0 }).spentUsd, 0)
  assert.equal(at(mk({ budgetUsd: 0 }), 0).reason, 'budget')
})

test('stop file', () => {
  const s = mk()
  s.stopFileExists = true
  assert.deepEqual(at(s, 0), { stop: true, reason: 'stop-file', softDeadline: false })
})

test('stop reasons take priority over the breaker', () => {
  const s = mk({ maxPrs: 0 })
  times(s, 'agent_crash', 3)
  assert.equal(at(s, 0).reason, 'max-prs')
  assert.equal(s.breakerTrips, 0)
})

test('breaker: 3 ci infra failures pauses once, then stops', () => {
  const s = mk()
  times(s, 'ci_infra_failure', 2)
  assert.equal(at(s, 0).pause, undefined)
  recordOutcome(s, { kind: 'ci_infra_failure' })
  const first = at(s, 0)
  assert.equal(first.stop, false)
  assert.equal(first.pause, 20 * MIN)
  assert.match(first.reason, /ci-infra/)
  assert.deepEqual(s.consecutive, { ciInfra: 0, crash: 0, needsHuman: 0 })
  assert.deepEqual(at(s, 0), { stop: false, softDeadline: false })
  times(s, 'ci_infra_failure', 3)
  const second = at(s, 0)
  assert.equal(second.stop, true)
  assert.match(second.reason, /circuit-breaker/)
})

test('breaker: 3 agent crashes, pause then stop (mixed causes)', () => {
  const s = mk()
  times(s, 'agent_crash', 3)
  assert.equal(at(s, 0).pause, 20 * MIN)
  times(s, 'needs_human', 2)
  assert.equal(at(s, 0).stop, false)
  times(s, 'needs_human', 3)
  assert.equal(at(s, 0).stop, true)
})

test('breaker: 5 consecutive needs_human, 4 does not trip', () => {
  const s = mk()
  times(s, 'needs_human', 4)
  assert.deepEqual(at(s, 0), { stop: false, softDeadline: false })
  recordOutcome(s, { kind: 'needs_human' })
  const r = at(s, 0)
  assert.equal(r.pause, 20 * MIN)
  assert.match(r.reason, /needs-human/)
})

test('ok and merged reset consecutive counters', () => {
  for (const kind of ['ok', 'merged']) {
    const s = mk()
    times(s, 'ci_infra_failure', 2)
    times(s, 'agent_crash', 2)
    times(s, 'needs_human', 2)
    recordOutcome(s, { kind })
    assert.deepEqual(s.consecutive, { ciInfra: 0, crash: 0, needsHuman: 0 })
  }
  const s = mk()
  times(s, 'ci_infra_failure', 2)
  recordOutcome(s, { kind: 'ci_failure' })
  recordOutcome(s, { kind: 'pr_opened' })
  assert.equal(s.consecutive.ciInfra, 2)
})

test('merged counts, pr_opened counts', () => {
  const s = mk()
  recordOutcome(s, { kind: 'merged' })
  recordOutcome(s, { kind: 'pr_opened' })
  assert.equal(s.merged, 1)
  assert.equal(s.prsOpened, 1)
})

test('3 needs_human in one run drops maxParallel to 1, even when interleaved with ok', () => {
  const s = mk()
  times(s, 'needs_human', 2)
  recordOutcome(s, { kind: 'ok' })
  assert.equal(s.maxParallel, 3)
  recordOutcome(s, { kind: 'needs_human' })
  assert.equal(s.maxParallel, 1)
  const one = mk({ maxParallel: 1 })
  times(one, 'needs_human', 3)
  assert.equal(one.maxParallel, 1)
})

test('recordSpend accumulates; unknown outcome throws', () => {
  const s = mk()
  recordSpend(s, 1.5)
  recordSpend(s, 2)
  assert.equal(s.spentUsd, 3.5)
  assert.throws(() => recordOutcome(s, { kind: 'wat' }))
})

test('small maxHours is immediately in the soft deadline', () => {
  assert.equal(at(mk({ maxHours: 0.25 }), 0).softDeadline, true)
})
