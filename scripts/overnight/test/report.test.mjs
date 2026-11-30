import { test } from 'node:test';
import assert from 'node:assert/strict';
import { buildReport } from '../lib/report.mjs';

const T0 = Date.UTC(2026, 11, 1, 1, 0, 0);
const min = (n) => T0 + n * 60000;
const state = { runId: 'run-20261201-0100', startMs: T0, endMs: min(180), spentUsd: 12.345, prsOpened: 3, stopReason: 'no work left' };

test('summarizes merged, needs-human, and unfinished issues', () => {
  const events = [
    { ts: min(0), kind: 'started', issue: 11 },
    { ts: min(10), kind: 'pr_opened', issue: 11, pr: 31 },
    { ts: min(20), kind: 'iteration', issue: 11, pr: 31 },
    { ts: min(40), kind: 'merged', issue: 11, pr: 31 },
    { ts: min(5), kind: 'started', issue: 12 },
    { ts: min(30), kind: 'needs_human', issue: 12, detail: 'loop cap reached' },
    { ts: min(6), kind: 'started', issue: 13 },
    { ts: min(15), kind: 'pr_opened', issue: 13, pr: 33 },
  ];
  const md = buildReport(state, events);
  assert.match(md, /^# Run run-20261201-0100/);
  assert.match(md, /merged: 1; needs-human: 1; unfinished: 1/);
  assert.match(md, /- #11 via PR #31: 1 feedback loop\(s\), 40 min/);
  assert.match(md, /- #12: loop cap reached \[0 loop\(s\)\]/);
  assert.match(md, /Check unfinished #13 \(PR #33\)/);
  assert.match(md, /Spend: \$12\.35/);
  assert.match(md, /Stop reason: no work left/);
});

test('is deterministic and handles an empty run', () => {
  const a = buildReport(state, []);
  assert.equal(a, buildReport(state, []));
  assert.match(a, /Issues attempted: 0/);
  assert.match(a, /Nothing flagged/);
});

test('flags repeated infrastructure trouble', () => {
  const events = [1, 2, 3].map((i) => ({ ts: min(i), kind: 'agent_crash', issue: 20 + i, detail: 'timeout' }));
  assert.match(buildReport(state, events), /rerun `scripts\/preflight\.sh`/);
});
