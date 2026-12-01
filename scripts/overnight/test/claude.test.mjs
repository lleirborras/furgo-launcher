import { test } from 'node:test';
import assert from 'node:assert/strict';
import { runAgent, validateResult, extractJson, ROLE_TOOLS, DENIED_GIT, defaultExec } from '../lib/claude.mjs';

const builderOk = { status: 'done', summary: 's', commands: [{ cmd: './gradlew test', exit: 0, tail: 'ok' }], files_changed: ['a.kt'] };
const finding = (severity) => ({ severity, file: 'a.kt', line: 3, requirement: 'REQ-CORE-001', summary: 's', fix: 'f' });
const review = (role, verdict, findings = []) => ({ role, verdict, findings, next_owner: 'builder' });
const envelope = (result, extra = {}) => JSON.stringify({ type: 'result', is_error: false, result, total_cost_usd: 0.42, ...extra });
const fence = (obj) => `Done.\n\`\`\`json\n${JSON.stringify(obj)}\n\`\`\`\n`;

function fakeExec(stdout, extra = {}) {
  const calls = [];
  const exec = async (cmd, args, opts) => { calls.push({ cmd, args, opts }); return { code: 0, stdout, stderr: '', timedOut: false, ...extra }; };
  return { exec, calls };
}
const clock = () => { let t = 1000; return () => (t += 500); };

test('builds the claude command line with every required flag', async () => {
  const { exec, calls } = fakeExec(envelope(fence(builderOk)));
  const res = await runAgent({ role: 'builder', prompt: 'P', cwd: '/wt', addDirs: ['/scratch'], timeoutMs: 1000, maxBudgetUsd: 3, exec, now: clock() });
  assert.equal(res.ok, true);
  const { cmd, args, opts } = calls[0];
  assert.equal(cmd, 'claude');
  assert.deepEqual(args.slice(0, 2), ['-p', 'P']);
  const flag = (f) => args[args.indexOf(f) + 1];
  assert.equal(flag('--agent'), 'builder');
  assert.equal(flag('--output-format'), 'json');
  assert.equal(flag('--permission-mode'), 'dontAsk');
  assert.equal(flag('--max-budget-usd'), '3');
  assert.equal(flag('--setting-sources'), 'project,local');
  assert.equal(flag('--add-dir'), '/scratch');
  assert.ok(args.includes('--no-session-persistence'));
  assert.equal(flag('--allowedTools'), ROLE_TOOLS.builder.join(' '));
  assert.equal(opts.cwd, '/wt');
  assert.equal(opts.timeoutMs, 1000);
  assert.equal(res.costUsd, 0.42);
  assert.equal(res.durationMs, 500);
});

test('no role gets gh, git push, git checkout, rm, curl, or ssh', () => {
  for (const [role, tools] of Object.entries(ROLE_TOOLS)) {
    for (const t of tools) assert.doesNotMatch(t, /^Bash\((gh|git push|git checkout|rm|curl|ssh)\b/, `${role}: ${t}`);
  }
  assert.deepEqual(ROLE_TOOLS.reviewer, ROLE_TOOLS['security-reviewer']);
});

test('rejects a forbidden tool override and an unknown role without spawning', async () => {
  const { exec, calls } = fakeExec('');
  const a = await runAgent({ role: 'builder', prompt: 'P', allowedTools: ['Bash(gh:*)'], exec });
  const b = await runAgent({ role: 'wizard', prompt: 'P', exec });
  assert.equal(a.ok, false);
  assert.equal(b.ok, false);
  assert.equal(calls.length, 0);
});

test('timeout reports error timeout', async () => {
  const { exec } = fakeExec('', { code: -1, timedOut: true });
  const res = await runAgent({ role: 'builder', prompt: 'P', exec, now: clock() });
  assert.deepEqual([res.ok, res.error], [false, 'timeout']);
});

test('non-zero exit and non-JSON stdout are errors', async () => {
  assert.match((await runAgent({ role: 'builder', prompt: 'P', exec: fakeExec('', { code: 2, stderr: 'boom' }).exec })).error, /exit 2/);
  assert.match((await runAgent({ role: 'builder', prompt: 'P', exec: fakeExec('not json').exec })).error, /invalid_output/);
});

test('is_error envelope is an agent error', async () => {
  const res = await runAgent({ role: 'builder', prompt: 'P', exec: fakeExec(envelope('rate limited', { is_error: true })).exec });
  assert.match(res.error, /agent_error/);
});

test('missing cost reports 0 with a warning', async () => {
  const stdout = JSON.stringify({ type: 'result', result: fence(builderOk) });
  const res = await runAgent({ role: 'builder', prompt: 'P', exec: fakeExec(stdout).exec });
  assert.equal(res.ok, true);
  assert.equal(res.costUsd, 0);
  assert.equal(res.warnings.length, 1);
});

test('takes the last fenced json block and accepts bare JSON text', () => {
  const text = `${fence({ a: 1 })}\nlater\n${fence({ a: 2 })}`;
  assert.deepEqual(extractJson(text), { a: 2 });
  assert.deepEqual(extractJson('{"a":3}'), { a: 3 });
  assert.equal(extractJson('no json here'), null);
  assert.equal(extractJson('```json\n{broken\n```'), null);
});

test('invalid schema output keeps the parsed result and names the problem', async () => {
  const bad = { ...builderOk, commands: [{ cmd: 'x', exit: 1, tail: '' }] };
  const res = await runAgent({ role: 'builder', prompt: 'P', exec: fakeExec(envelope(fence(bad))).exec });
  assert.equal(res.ok, false);
  assert.match(res.error, /every command exit 0/);
  assert.deepEqual(res.result, bad);
});

test('builder schema', () => {
  assert.deepEqual(validateResult('builder', builderOk), []);
  assert.deepEqual(validateResult('builder', { ...builderOk, status: 'needs_human', reason: 'r', commands: [] }), []);
  assert.ok(validateResult('builder', { ...builderOk, commands: [] }).length);
  assert.ok(validateResult('builder', { ...builderOk, status: 'maybe' }).length);
  assert.ok(validateResult('builder', { ...builderOk, files_changed: 'a' }).length);
  assert.ok(validateResult('builder', null).length);
});

test('reviewer schema', () => {
  assert.deepEqual(validateResult('reviewer', review('reviewer', 'PASS', [finding('minor')])), []);
  assert.deepEqual(validateResult('reviewer', review('reviewer', 'FAIL', [finding('major')])), []);
  assert.ok(validateResult('reviewer', review('reviewer', 'FAIL', [finding('minor')])).length, 'FAIL needs blocker/major');
  assert.ok(validateResult('reviewer', review('reviewer', 'FAIL', [finding('high')])).length, 'high is not a reviewer blocker');
  assert.ok(validateResult('reviewer', review('reviewer', 'PASS', [finding('blocker')])).length);
  assert.ok(validateResult('reviewer', review('security-reviewer', 'PASS')).length, 'role mismatch');
  assert.ok(validateResult('reviewer', { ...review('reviewer', 'PASS'), findings: [{ severity: 'bogus' }] }).length);
});

test('security-reviewer schema', () => {
  assert.deepEqual(validateResult('security-reviewer', review('security-reviewer', 'FAIL', [finding('high')])), []);
  assert.deepEqual(validateResult('security-reviewer', review('security-reviewer', 'PASS', [finding('medium')])), []);
  assert.ok(validateResult('security-reviewer', review('security-reviewer', 'FAIL', [finding('major')])).length);
  assert.ok(validateResult('security-reviewer', review('security-reviewer', 'PASS', [finding('critical')])).length);
});

test('defaultExec captures output and kills a process group on timeout', async () => {
  const ok = await defaultExec(process.execPath, ['-e', 'process.stdout.write("hi")']);
  assert.deepEqual([ok.code, ok.stdout], [0, 'hi']);
  const slow = await defaultExec(process.execPath, ['-e', 'setTimeout(()=>{}, 30000)'], { timeoutMs: 100 });
  assert.equal(slow.timedOut, true);
});

test('every role denies git --output, --ext-diff, --textconv, --no-index and -c, and no allowed tool contradicts it', async () => {
  for (const role of Object.keys(ROLE_TOOLS)) {
    const { exec, calls } = fakeExec(envelope(fence(role === 'builder' ? builderOk : review(role, 'PASS'))));
    await runAgent({ role, prompt: 'P', cwd: '/wt', exec, now: clock() });
    const args = calls[0].args;
    const denied = args[args.indexOf('--disallowedTools') + 1].split(' Bash').map((x, i) => (i ? `Bash${x}` : x));
    for (const flag of ['--output', '--ext-diff', '--textconv', '--no-index', '-c ']) {
      assert.ok(denied.some((d) => d.includes(flag)), `${role} must deny ${flag}`);
    }
    assert.equal(denied.length, DENIED_GIT.length);
    assert.ok(args.indexOf('--disallowedTools') > args.indexOf('--allowedTools'));
  }
});
