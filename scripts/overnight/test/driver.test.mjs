import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { main, parseArgs, fillTemplate, slugify, waitForChecks, listAdrs } from '../driver.mjs';
import { GH_WRITE_METHODS } from '../lib/gh.mjs';

const PROMPTS = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'prompts');
const PASS_CHECK = [{ name: 'ci-ok', state: 'SUCCESS', bucket: 'pass', link: 'https://github.com/o/r/actions/runs/9/job/1' }];

function metaBody(id, { deps = [], area = 'core', files = ['app/src/core/**'] } = {}) {
  return [
    '```agent-meta', `id: ${id}`, 'spec: docs/specs/x.md', 'requirements: [REQ-CORE-001]', `depends_on: [${deps.join(', ')}]`,
    `area: ${area}`, 'size: S', 'risk: low', 'overnight: true', 'files_hint:', ...files.map((f) => `  - ${f}`),
    'verify:', '  - ./gradlew test', '```', '', '## Goal', 'Do it.', '', '## Acceptance criteria', '- [ ] It works (REQ-CORE-001)', '',
  ].join('\n');
}

function makeWorld() {
  const w = {
    issues: new Map(), prs: new Map(), comments: new Map(), version: new Map(), agents: [], writes: [], gitWrites: [],
    pushes: [], drafts: [], createdIssues: [], mergeOrder: [], mergeShas: [], resets: [], pushShas: [], branchOfDir: new Map(), sleeps: [], t: Date.UTC(2026, 11, 1, 0, 0), nextPr: 100,
    files: ['app/src/core/X.kt'], reviewer: () => 'PASS', builder: null, checksPlan: null, execFail: null, branchesWithoutPr: [],
  };
  w.addIssue = (number, { labels = ['overnight'], deps, area, files, title } = {}) => {
    w.issues.set(number, { number, title: title ?? `[core] Task ${number}`, body: metaBody(`T-${String(number).padStart(3, '0')}`, { deps, area, files }), labels: [...labels], state: 'open' });
  };
  w.addPr = (number, branch, labels = []) => w.prs.set(number, { number, headRefName: branch, headRefOid: 'sha1', state: 'OPEN', labels, mergeStateStatus: 'CLEAN', isDraft: false });
  const issueOfPr = (n) => Number(/issue-(\d+)/.exec(w.prs.get(n).headRefName)[1]);
  const target = (n) => w.issues.get(n) ?? w.prs.get(n);
  const botComment = (n, body) => { (w.comments.get(n) ?? w.comments.set(n, []).get(n)).push({ user: { login: 'bot' }, body }); };

  const gh = {
    listIssues: async () => [...w.issues.values()].map((i) => ({ ...i, labels: [...i.labels] })),
    getIssue: async (n) => ({ ...w.issues.get(n), labels: [...w.issues.get(n).labels] }),
    listPullRequests: async () => [...w.prs.values()].filter((p) => p.state === 'OPEN').map((p) => ({ ...p })),
    getPullRequest: async (n) => ({ ...w.prs.get(n) }),
    getPrDiff: async (n) => `+++ b/x\n+version ${w.version.get(issueOfPr(n))}\n`,
    getPrFiles: async () => w.files,
    listComments: async (n) => [...(w.comments.get(n) ?? [])],
    getViewerLogin: async () => 'bot',
    listAgentBranches: async () => w.branchesWithoutPr,
    checks: async (n) => (w.checksPlan ? w.checksPlan(n) : PASS_CHECK),
    failedLogTail: async () => 'job log tail',
    addLabels: async (n, labels) => { const t = target(n); t.labels = [...new Set([...t.labels, ...labels])]; },
    removeLabels: async (n, labels) => { const t = target(n); t.labels = t.labels.filter((l) => !labels.includes(l)); },
    setStatusLabel: async (n, status) => {
      const t = target(n);
      t.labels = [...t.labels.filter((l) => !l.startsWith('status:')), ...(status ? [`status:${status}`] : [])];
    },
    comment: async (n, body) => { botComment(n, body); return { posted: true }; },
    createPr: async ({ branch }) => {
      const number = w.nextPr++;
      w.addPr(number, branch);
      return { number, url: `https://github.com/o/r/pull/${number}`, existing: false };
    },
    convertToDraft: async (n) => { w.drafts.push(n); w.prs.get(n).isDraft = true; },
    updateBranch: async () => {},
    mergePr: async (n, sha) => { w.mergeShas.push(sha); w.prs.get(n).state = 'MERGED'; w.issues.get(issueOfPr(n)).state = 'closed'; w.mergeOrder.push(n); return { merged: true }; },
    rerunFailed: async () => {},
    createIssue: async (i) => { w.createdIssues.push(i); return { number: 999, url: 'u' }; },
    closeIssue: async (n) => { w.issues.get(n).state = 'closed'; },
  };
  for (const name of GH_WRITE_METHODS) {
    const fn = gh[name];
    gh[name] = async (...args) => { w.writes.push(name); return fn(...args); };
  }

  const dirIssue = (dir) => Number(/issue-(\d+)/.exec(dir)?.[1]);
  const git = {
    fetch: async () => {},
    fetchSha: async (dir, sha) => { w.fetchedShas = [...(w.fetchedShas ?? []), sha]; },
    untracked: async () => w.untracked ?? [],
    hiddenTracked: async () => w.hidden ?? [],
    pinRemote: async () => 'url',
    auditRepo: async () => w.audit ?? [],
    pinWorktree: async () => {},
    pruneWorktrees: async () => {},
    verifyCheckout: async () => w.checkoutBad ?? [],
    snapshotGitDir: () => ({ common: new Map([['config', w.cfgHash ?? 'a']]), own: new Map([['.git', w.ownHash ?? 'o']]) }),
    version: async () => w.gitVersion ?? [2, 56],
    createDetachedWorktree: async ({ dir, sha }) => { fs.mkdirSync(dir, { recursive: true }); w.detached = [...(w.detached ?? []), { dir, sha }]; return { dir }; },
    createWorktree: async ({ wtRoot, issueNumber, slug, branch, baseRef }) => {
      w.baseRefs = { ...(w.baseRefs ?? {}), [issueNumber]: baseRef };
      w.gitWrites.push('createWorktree');
      const dir = path.join(wtRoot, `issue-${issueNumber}`);
      fs.mkdirSync(dir, { recursive: true });
      if (!w.version.has(issueNumber)) w.version.set(issueNumber, 1);
      const name = branch ?? `agent/issue-${issueNumber}-${slug}`;
      w.branchOfDir.set(dir, name);
      return { dir, branch: name };
    },
    removeWorktree: async ({ dir }) => { w.gitWrites.push('removeWorktree'); fs.rmSync(dir, { recursive: true, force: true }); },
    patchId: async (dir) => `pid-${dirIssue(dir)}-${w.version.get(dirIssue(dir))}`,
    patchIdFromDiff: async () => 'pid-from-diff',
    diff: async () => w.diffText ?? 'diff --git a/app/src/core/X.kt b/app/src/core/X.kt\n--- a/app/src/core/X.kt\n+++ b/app/src/core/X.kt\n@@ -0,0 +1,1 @@\n+val x = 1\n',
    diffStat: async () => ({ lines: w.statLines ?? 1, binary: w.statBinary ?? 0, bytes: w.statBytes ?? 100, files: w.statFiles ?? 1, gitlinks: w.statGitlinks ?? 0, symlinks: w.statSymlinks ?? 0 }),
    diffFiles: async () => w.files,
    isClean: async () => w.dirty !== true,
    headSha: async () => w.head ?? 'sha1',
    remoteSha: async () => 'base-sha',
    resetHard: async (dir, ref) => { w.resets.push(ref); w.head = ref; },
    unexpectedIgnored: async () => w.ignored ?? [],
    revParse: async (dir, ref) => { w.revParsed = true; if (ref.startsWith('origin/') && w.remoteHead) return w.remoteHead; return (ref.startsWith('refs/heads/') && w.branchRefSha) || w.head || 'sha1'; },
    symbolicRef: async (dir) => w.symref ?? `refs/heads/${w.branchOfDir.get(dir)}`,
    commitAll: async () => { w.gitWrites.push('commitAll'); },
    push: async ({ branch, sha }) => { w.gitWrites.push('push'); w.pushes.push(branch); w.pushShas.push(sha); },
  };

  const builderOk = (summary = 'done') => ({ status: 'done', summary, commands: [{ cmd: './gradlew test', exit: 0, tail: 'BUILD SUCCESSFUL' }], files_changed: w.files });
  const runAgent = async ({ role, prompt }) => {
    const issue = Number(/GitHub issue #(\d+)/.exec(prompt)[1]);
    w.agents.push({ role, issue, prompt });
    if (role === 'builder') {
      if (/feedback iteration/.test(prompt)) w.version.set(issue, w.version.get(issue) + 1);
      const custom = w.builder?.(issue, w.agents.filter((a) => a.role === 'builder' && a.issue === issue).length);
      if (custom) return custom;
      return { ok: true, result: builderOk(), costUsd: 0.5, durationMs: 1 };
    }
    const version = w.version.get(issue);
    const verdict = w.reviewer(issue, role, version);
    const findings = verdict === 'PASS' ? [] : [{ severity: role === 'reviewer' ? 'major' : 'high', file: 'X.kt', line: 1, requirement: 'REQ-CORE-001', summary: verdict === 'FAIL' ? `bug in v${version}` : verdict, fix: 'fix it' }];
    return { ok: true, result: { role, verdict: verdict === 'PASS' ? 'PASS' : 'FAIL', findings, next_owner: 'builder' }, costUsd: 0.25, durationMs: 1 };
  };

  return { w, gh, git, runAgent };
}

async function run(world, args = [], extra = {}) {
  const base = fs.mkdtempSync(path.join(os.tmpdir(), 'overnight-driver-'));
  const repoDir = path.join(base, 'repo');
  const wtRoot = path.join(base, 'wt');
  fs.mkdirSync(repoDir);
  if (extra.beforeRun) extra.beforeRun({ repoDir, wtRoot });
  const lines = [];
  const { w } = world;
  const result = await main(['--repo', 'o/r', '--repo-dir', repoDir, '--wt-root', wtRoot, '--bot-login', 'bot', ...(extra.noAutoMerge ? [] : ['--auto-merge']), ...args], {
    gh: world.gh,
    git: world.git,
    runAgent: world.runAgent,
    exec: async (cmd, a) => (w.execFail?.(a) ?? { code: 0, stdout: 'ok', stderr: '' }),
    preflight: async () => ({ code: 0, stdout: '', stderr: '' }),
    now: () => w.t,
    sleep: async (ms) => { w.t += ms; w.sleeps.push(ms); await new Promise((r) => setTimeout(r, 1)); },
    out: (s) => lines.push(s),
    ...extra.deps,
  });
  return { ...result, repoDir, wtRoot, lines: lines.join('') };
}

const issuePrs = (w) => [...w.prs.values()].filter((p) => !p.headRefName.startsWith('agent/report-'));
const labelsOf = (w, n) => w.issues.get(n).labels;
const botBodies = (w, n) => (w.comments.get(n) ?? []).map((c) => c.body);

test('ready -> builder -> PR -> both reviewers PASS -> merged, then the dependent is unblocked and merged', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.addIssue(2, { deps: [1], area: 'widgets', files: ['app/src/widgets/**'] });
  const res = await run(world);

  assert.equal(res.stopReason, 'no work left');
  assert.equal(w.issues.get(1).state, 'closed');
  assert.equal(w.issues.get(2).state, 'closed');
  assert.equal(w.mergeOrder.length, 2);
  assert.deepEqual(w.agents.filter((a) => a.role === 'builder').map((a) => a.issue), [1, 2]);
  const pr = w.prs.get(100);
  assert.ok(pr.labels.includes('gate:review-pass') && pr.labels.includes('gate:security-pass'));
  const verdicts = botBodies(w, 100).filter((b) => b.includes('agent-verdict'));
  assert.equal(verdicts.length, 2);
  assert.ok(verdicts.every((b) => b.includes('"patch_id":"pid-1-1"')));
  assert.ok(!labelsOf(w, 2).includes('blocked'));
  assert.deepEqual(w.pushes.filter((b) => !b.startsWith('agent/report-')), ['agent/issue-1-task-1', 'agent/issue-2-task-2']);
  assert.equal(w.createdIssues.length, 1);
  assert.match(w.createdIssues[0].title, /^Nightly run run-20261201-0000$/);
  assert.match(w.createdIssues[0].body, /merged: 2/);
  assert.ok(fs.existsSync(path.join(res.wtRoot, 'run-20261201-0000.log')));
  assert.match(res.lines, /#1 PR #100 opened/);
  assert.match(res.lines, /#1 -> status:ready/);
});

test('builder prompt carries the issue, verify commands, hard rules, and schema', async () => {
  const world = makeWorld();
  world.w.addIssue(1);
  await run(world);
  const p = world.w.agents.find((a) => a.role === 'builder').prompt;
  assert.match(p, /GitHub issue #1: \[core\] Task 1/);
  assert.match(p, /`\.\/gradlew test`/);
  assert.match(p, /docs\/specs\/x\.md/);
  assert.match(p, /Never ask a question/);
  assert.match(p, /"status": "done \| needs_human \| blocked"/);
});

test('reviewer FAIL -> one feedback iteration -> new patch id -> PASS -> merged', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.reviewer = (issue, role, version) => (role === 'reviewer' && version === 1 ? 'FAIL' : 'PASS');
  const res = await run(world);

  assert.equal(w.issues.get(1).state, 'closed');
  assert.equal(w.agents.filter((a) => a.role === 'builder').length, 2);
  assert.equal(w.agents.filter((a) => a.role === 'reviewer').length, 2);
  const iter = w.agents.filter((a) => a.role === 'builder')[1].prompt;
  assert.match(iter, /feedback iteration 1 of 2/);
  assert.match(iter, /bug in v1/);
  assert.match(iter, /Suggested fix: fix it/);
  assert.ok(botBodies(w, 100).some((b) => b.includes('<!-- agent-iteration: 1 -->')));
  assert.ok(botBodies(w, 100).some((b) => b.includes('"patch_id":"pid-1-2"') && b.includes('"verdict":"PASS"')));
  assert.ok(res.events.some((e) => e.kind === 'iteration'));
  assert.match(res.lines, /reviewer FAIL/);
});

test('loop cap: a third FAIL after two iterations is needs-human and the PR becomes a draft', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.reviewer = (issue, role) => (role === 'reviewer' ? 'FAIL' : 'PASS');
  const res = await run(world);

  assert.equal(w.agents.filter((a) => a.role === 'builder').length, 3);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.ok(!labelsOf(w, 1).some((l) => l.startsWith('status:')));
  assert.deepEqual(w.drafts, [100]);
  assert.equal(w.issues.get(1).state, 'open');
  assert.equal(w.mergeOrder.length, 0);
  assert.ok(botBodies(w, 1).some((b) => /loop cap reached/.test(b)));
  assert.match(res.events.find((e) => e.kind === 'needs_human').detail, /loop cap/);
});

test('same blocker twice in a row is needs-human before the cap', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.runAgentOriginal = world.runAgent;
  const original = world.runAgent;
  world.runAgent = async (args) => {
    const r = await original(args);
    if (args.role === 'reviewer') r.result.findings[0].summary = 'always the same';
    return r;
  };
  w.reviewer = (issue, role) => (role === 'reviewer' ? 'FAIL' : 'PASS');
  await run(world);
  assert.equal(w.agents.filter((a) => a.role === 'builder').length, 2);
  assert.ok(botBodies(w, 1).some((b) => /same blocker/.test(b)));
});

test('builder needs_human: label, comment, no PR, no push', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.builder = () => ({ ok: true, result: { status: 'needs_human', summary: 's', reason: 'spec contradicts ADR', commands: [], files_changed: [] }, costUsd: 0.1, durationMs: 1 });
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.equal(issuePrs(w).length, 0);
  assert.deepEqual(w.pushes.filter((b) => !b.startsWith('agent/report-')), []);
  assert.ok(botBodies(w, 1).some((b) => b.includes('spec contradicts ADR')));
});

test('guardrail violation (protected path) is needs-human without a push', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.files = ['app/src/core/X.kt', '.github/workflows/ci.yml'];
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.equal(issuePrs(w).length, 0);
  assert.ok(botBodies(w, 1).some((b) => /protected-path/.test(b)));
});

for (const [name, set, re] of [
  ['too many lines', (w) => { w.statLines = 20001; }, /too large to guard/],
  ['too many bytes', (w) => { w.statBytes = 6 * 1024 * 1024; }, /too large to guard/],
  ['too many files', (w) => { w.statFiles = 1001; }, /too large to guard/],
  ['binary file', (w) => { w.statBinary = 1; }, /binary file/],
  ['gitlink', (w) => { w.statGitlinks = 1; }, /gitlink/],
  ['symlink', (w) => { w.statSymlinks = 1; }, /symlink/],
]) {
  test(`diff pre-check: ${name} is needs-human before any verify command or push`, async () => {
    const world = makeWorld();
    const { w } = world;
    w.addIssue(1);
    set(w);
    const ran = [];
    w.execFail = (a) => { ran.push(a[1]); return null; };
    await run(world);
    assert.ok(labelsOf(w, 1).includes('needs-human'));
    assert.equal(issuePrs(w).length, 0);
    assert.ok(botBodies(w, 1).some((b) => re.test(b)));
    assert.ok(!ran.includes('./gradlew test'), 'verify must not run');
  });
}

test('a commit made during verify is not pushed: needs-human', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.execFail = (a) => { if (a[1] === './gradlew test') w.head = 'unguarded-sha'; return null; };
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.equal(issuePrs(w).length, 0);
  assert.ok(botBodies(w, 1).some((b) => /changed during verify/.test(b)));
});

test('the branch ref moving during verify while HEAD stays is not pushed: needs-human', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.execFail = (a) => { if (a[1] === './gradlew test') w.branchRefSha = 'moved-sha'; return null; };
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.deepEqual(w.pushes.filter((b) => !b.startsWith('agent/report-')), []);
  assert.ok(botBodies(w, 1).some((b) => /branch ref moved/.test(b)));
});

test('HEAD detached or on another branch during verify is not pushed: needs-human', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.execFail = (a) => { if (a[1] === './gradlew test') w.symref = 'refs/heads/other'; return null; };
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.deepEqual(w.pushes.filter((b) => !b.startsWith('agent/report-')), []);
  assert.ok(botBodies(w, 1).some((b) => /left the branch/.test(b)));
});

test('the push and the guards use the guarded sha, even when a process commits after the check', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.head = 'guarded-sha';
  const seen = [];
  const stat = world.git.diffStat;
  world.git.diffStat = async (d, b, ref) => { seen.push(['diffStat', ref]); return stat(d, b, ref); };
  world.git.diffFiles = async (d, b, ref) => { seen.push(['diffFiles', ref]); return w.files; };
  world.git.diff = async (d, b, ref) => { seen.push(['diff', ref]); return '+++ b/app/src/core/X.kt\n+val x = 1\n'; };
  const isClean = world.git.isClean;
  world.git.isClean = async (...a) => { const r = await isClean(...a); if (w.revParsed) w.head = 'late-commit'; return r; };
  await run(world);
  assert.deepEqual(seen, [['diffStat', 'guarded-sha'], ['diffFiles', 'guarded-sha'], ['diff', 'guarded-sha']]);
  assert.deepEqual(w.pushShas.slice(0, 1), ['guarded-sha']);
});

test('merge is pinned to the head sha the gate evaluated', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  await run(world);
  assert.deepEqual(w.mergeShas, ['sha1']);
});

test('files left uncommitted by verify are not pushed: needs-human', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.execFail = (a) => { if (a[1] === './gradlew test') w.dirty = true; return null; };
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.equal(issuePrs(w).length, 0);
});

test('verify re-run failing after a builder claim of done is needs-human', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.execFail = (a) => (a[1] === './gradlew test' ? { code: 1, stdout: '', stderr: 'FAILED' } : null);
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.equal(issuePrs(w).length, 0);
});

test('CI infrastructure failure is rerun once and then merges', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  let calls = 0;
  w.checksPlan = () => (++calls === 1 ? [{ name: 'ci-ok', state: 'CANCELLED', bucket: 'cancel', link: 'https://github.com/o/r/actions/runs/9/job/1' }] : PASS_CHECK);
  const res = await run(world);
  assert.equal(w.issues.get(1).state, 'closed');
  assert.ok(w.writes.includes('rerunFailed'));
  assert.ok(res.events.some((e) => e.kind === 'ci_infra_failure'));
});

test('CI test failure after one rerun feeds the feedback loop', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const failing = [{ name: 'unit', state: 'FAILURE', bucket: 'fail', link: 'https://github.com/o/r/actions/runs/9/job/1' }];
  w.checksPlan = () => (w.version.get(1) === 1 ? failing : PASS_CHECK);
  await run(world);
  assert.equal(w.issues.get(1).state, 'closed');
  assert.equal(w.agents.filter((a) => a.role === 'builder').length, 2);
  assert.match(w.agents.filter((a) => a.role === 'builder')[1].prompt, /CI failed after one rerun[\s\S]*job log tail/);
});

test('circuit breaker: three agent crashes pause 20 minutes, three more stop the run', async () => {
  const world = makeWorld();
  const { w } = world;
  for (let n = 1; n <= 8; n++) w.addIssue(n, { area: 'core', files: ['app/src/core/**'] });
  w.builder = () => ({ ok: false, error: 'timeout', costUsd: 0, durationMs: 1 });
  const res = await run(world, ['--max-parallel', '1']);

  assert.match(res.stopReason, /^circuit-breaker/);
  assert.ok(w.sleeps.includes(20 * 60 * 1000));
  assert.equal(w.agents.filter((a) => a.role === 'builder').length, 12);
  assert.equal(new Set(w.agents.map((a) => a.issue)).size, 6);
  assert.deepEqual(w.mergeOrder, []);
  assert.equal(res.state.maxParallel, 1);
});

test('STOP file present at start: no agents, no builders', async () => {
  const world = makeWorld();
  world.w.addIssue(1);
  const res = await run(world, [], { beforeRun: ({ repoDir }) => fs.writeFileSync(path.join(repoDir, 'STOP'), '') });
  assert.equal(res.stopReason, 'stop-file');
  assert.equal(world.w.agents.length, 0);
  assert.deepEqual(world.w.writes, []);
});

test('STOP file created mid-run stops after the in-flight step and cleans up', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  let repoDirSeen;
  w.builder = () => { fs.writeFileSync(path.join(repoDirSeen, 'STOP'), ''); return null; };
  const res = await run(world, [], { beforeRun: ({ repoDir }) => { repoDirSeen = repoDir; } });
  assert.equal(res.stopReason, 'stop-file');
  assert.equal(w.agents.length, 1);
  assert.equal(w.issues.get(1).state, 'open');
  assert.match(fs.readFileSync(path.join(res.wtRoot, 'run-20261201-0000-report.md'), 'utf8'), /Unfinished/);
});

test('--dry-run reads GitHub, spawns no agents, and performs no writes', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.addIssue(2, { labels: ['overnight', 'status:in-progress'], area: 'widgets', files: ['app/src/widgets/**'] });
  w.addIssue(3, { deps: [1], area: 'nav', files: ['app/src/nav/**'] });
  w.branchesWithoutPr = ['agent/issue-9-old'];
  const res = await run(world, ['--dry-run']);

  assert.equal(res.stopReason, 'dry-run');
  assert.deepEqual(w.writes, []);
  assert.deepEqual(w.gitWrites, []);
  assert.deepEqual(w.agents, []);
  assert.match(res.lines, /dry-run: would call gh\.setStatusLabel/);
  assert.match(res.lines, /would start builder/);
  assert.match(res.lines, /reconcile: .*status:in-progress without a PR/);
  assert.match(res.lines, /agent branch agent\/issue-9-old has no open PR/);
  assert.deepEqual(labelsOf(w, 1), ['overnight']);
});

test('--once advances every lane one step and exits', async () => {
  const world = makeWorld();
  world.w.addIssue(1);
  const res = await run(world, ['--once']);
  assert.equal(res.stopReason, 'once');
  assert.equal(world.w.agents.length, 1);
  assert.equal(issuePrs(world.w).length, 1);
  assert.equal(world.w.issues.get(1).state, 'open');
});

test('reconcile resets an orphaned in-progress issue and resumes an in-review PR', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1, { labels: ['overnight', 'status:in-progress'] });
  w.addIssue(2, { labels: ['overnight', 'status:in-review'], area: 'widgets', files: ['app/src/widgets/**'] });
  w.addPr(50, 'agent/issue-2-resume');
  w.version.set(2, 1);
  await run(world);
  assert.equal(w.issues.get(1).state, 'closed');
  assert.equal(w.issues.get(2).state, 'closed');
  assert.deepEqual(w.agents.filter((a) => a.role === 'builder').map((a) => a.issue), [1]);
  assert.ok(w.mergeOrder.includes(50));
});

test('budget stop: spend at the limit stops new work', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.addIssue(2, { area: 'widgets', files: ['app/src/widgets/**'] });
  const res = await run(world, ['--max-parallel', '1', '--budget-usd', '1']);
  assert.equal(res.stopReason, 'budget');
  assert.ok(w.issues.get(2).state === 'open' || w.issues.get(1).state === 'open');
});

test('usage errors exit 64 and preflight failure exits 2', async () => {
  assert.equal((await main([], { out: () => {} })).exitCode, 64);
  const world = makeWorld();
  const res = await run(world, [], { deps: { preflight: async () => ({ code: 1, stdout: 'FAIL jdk', stderr: '' }) } });
  assert.equal(res.exitCode, 2);
  assert.deepEqual(world.w.writes, []);
});

test('parseArgs defaults and validation', () => {
  const o = parseArgs(['--repo', 'o/r', '--repo-dir', '/tmp/x/launcher', '--max-hours', '2', '--dry-run']);
  assert.equal(o.maxHours, 2);
  assert.equal(o.maxParallel, 1);
  assert.equal(o.autoMerge, false);
  assert.equal(parseArgs(['--repo', 'o/r', '--repo-dir', '/tmp/x', '--auto-merge', '--max-parallel', '3']).autoMerge, true);
  assert.equal(parseArgs(['--repo', 'o/r', '--repo-dir', '/tmp/x', '--max-parallel', '3']).maxParallel, 3);
  assert.equal(o.maxPrs, 25);
  assert.equal(o.dryRun, true);
  assert.equal(o.wtRoot, '/tmp/x/launcher-wt');
  assert.throws(() => parseArgs(['--repo', 'o/r']), /--repo-dir/);
  assert.throws(() => parseArgs(['--repo', 'o/r', '--repo-dir', '.', '--max-hours', 'x']), /positive number/);
  assert.throws(() => parseArgs(['--bogus']), /unknown argument/);
});

test('fillTemplate fills placeholders and refuses unknown ones', () => {
  assert.equal(fillTemplate('a {{x}} b {{x}}', { x: 1 }), 'a 1 b 1');
  assert.throws(() => fillTemplate('{{missing}}', {}), /missing/);
  assert.equal(fillTemplate('{{x}}', { x: '{{y}}' }), '{{y}}');
  assert.equal(slugify('[core] Render the Home grid!'), 'render-the-home-grid');
});

test('prompt templates carry the hard rules and exact output schemas', () => {
  const read = (n) => fs.readFileSync(path.join(PROMPTS, `${n}.md`), 'utf8');
  for (const n of ['builder', 'builder-iteration', 'reviewer', 'security-reviewer']) {
    const t = read(n);
    assert.match(t, /Never ask a question/);
    assert.match(t, /`gh`, `git push`/);
    assert.match(t, /\{\{verify_commands\}\}/);
    assert.match(t, /\{\{issue_body\}\}/);
  }
  for (const n of ['builder', 'builder-iteration']) {
    const t = read(n);
    assert.match(t, /Do not add dependencies/);
    assert.match(t, /\.github\/`, `\.claude\/`, `docs\/workflow\/`, `scripts\/`/);
    assert.match(t, /"status": "done \| needs_human \| blocked"/);
    assert.match(t, /"commands": \[\{"cmd": "string", "exit": 0, "tail"/);
  }
  assert.match(read('reviewer'), /"role": "reviewer"[\s\S]*blocker \| major \| minor/);
  assert.match(read('security-reviewer'), /"role": "security-reviewer"[\s\S]*critical \| high \| medium \| low/);
  for (const n of ['reviewer', 'security-reviewer']) {
    const t = read(n);
    assert.match(t, /\{\{diff_path\}\}/);
    assert.match(t, /\{\{files_path\}\}/);
    assert.match(t, /\{\{patch_id\}\}/);
    assert.match(t, /Do not trust the PR title/);
  }
});

test('waitForChecks: success, failure, infra by state, infra by log tail, timeout', async () => {
  let t = 0;
  const clock = { now: () => t, sleep: async (ms) => { t += ms; } };
  const link = 'https://github.com/o/r/actions/runs/77/job/1';
  const mk = (checks, tail = '') => ({ checks: async () => checks, failedLogTail: async () => tail });
  const wait = (gh) => waitForChecks(1, { timeoutMs: 100000, intervalMs: 30000, gh, ...clock });

  assert.equal((await wait(mk(PASS_CHECK))).state, 'success');
  const failed = [{ name: 'unit', state: 'FAILURE', bucket: 'fail', link }];
  const f = await wait(mk(failed, 'assertion failed'));
  assert.deepEqual([f.state, f.failedJobs], ['failure', [{ name: 'unit', runId: '77' }]]);
  assert.equal((await wait(mk([{ name: 'unit', state: 'TIMED_OUT', bucket: 'fail', link }]))).state, 'infra_failure');
  assert.equal((await wait(mk([{ name: 'unit', state: 'STARTUP_FAILURE', bucket: 'fail', link }]))).state, 'infra_failure');
  assert.equal((await wait(mk(failed, 'The runner has received a shutdown signal'))).state, 'infra_failure');
  t = 0;
  const pending = await wait(mk([{ name: 'unit', state: 'PENDING', bucket: 'pending', link }]));
  assert.equal(pending.state, 'timeout');
  assert.ok(t >= 100000);
});

test('listAdrs reads accepted status from the ADR files', async () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'overnight-adr-'));
  fs.mkdirSync(path.join(dir, 'docs/specs/adr'), { recursive: true });
  fs.writeFileSync(path.join(dir, 'docs/specs/adr/0001-a.md'), '# 0001\n\nStatus: accepted\n');
  fs.writeFileSync(path.join(dir, 'docs/specs/adr/0002-b.md'), '# 0002\n\nStatus: proposed\n');
  assert.deepEqual(await listAdrs(dir), [
    { id: 'ADR-0001', path: 'docs/specs/adr/0001-a.md', accepted: true },
    { id: 'ADR-0002', path: 'docs/specs/adr/0002-b.md', accepted: false },
  ]);
  assert.deepEqual(await listAdrs(path.join(dir, 'nope')), []);
});

const headShas = (w, pr) => botBodies(w, pr).filter((b) => b.includes('agent-verdict')).map((b) => /"head_sha":"([^"]*)"/.exec(b)[1]);

test('update-branch moves the PR head: review and merge bind to the same head, no loop', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const createPr = world.gh.createPr;
  world.gh.createPr = async (a) => { const r = await createPr(a); w.prs.get(r.number).mergeStateStatus = 'BEHIND'; return r; };
  world.gh.updateBranch = async (n) => { const pr = w.prs.get(n); pr.headRefOid = 'sha2'; pr.mergeStateStatus = 'CLEAN'; w.remoteHead = 'sha2'; };
  await run(world);
  assert.deepEqual(w.mergeShas, ['sha2']);
  assert.deepEqual(w.resets, ['sha2']);
  assert.deepEqual(headShas(w, 100).sort(), ['sha1', 'sha1', 'sha2', 'sha2']);
  assert.ok(!labelsOf(w, 1).includes('needs-human'));
});

test('a later push with the same patch-id (whitespace) is not merged under the old verdict', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  let bumped = false;
  world.gh.checks = async (n) => {
    if (!bumped) { bumped = true; w.prs.get(n).headRefOid = 'sha-ws'; w.remoteHead = 'sha-ws'; }
    return PASS_CHECK;
  };
  await run(world);
  assert.deepEqual(w.mergeShas, ['sha-ws']);
  assert.deepEqual(headShas(w, 100).sort(), ['sha-ws', 'sha-ws', 'sha1', 'sha1']);
});

test('a head that keeps moving ends in needs-human after a bounded number of review cycles', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  let n = 0;
  world.gh.checks = async (pr) => { const sha = `sha-m${++n}`; w.prs.get(pr).headRefOid = sha; w.remoteHead = sha; return PASS_CHECK; };
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.equal(w.mergeShas.length, 0);
  assert.ok(botBodies(w, 1).some((b) => /cycled/.test(b)));
});

test('an ignored settings file planted by the builder is needs-human before verify', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.ignored = ['.claude/settings.local.json'];
  const ran = [];
  w.execFail = (a) => { ran.push(a[1]); return null; };
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.equal(issuePrs(w).length, 0);
  assert.ok(botBodies(w, 1).some((b) => /ignored files/.test(b)));
  assert.ok(!ran.includes('./gradlew test'));
});

test('an ignored file that appears before review stops the reviewers from running', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const createPr = world.gh.createPr;
  world.gh.createPr = async (a) => { const r = await createPr(a); w.ignored = ['CLAUDE.local.md']; return r; };
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.deepEqual(w.agents.filter((a) => a.role !== 'builder'), []);
});

test('guards diff against the base sha resolved from the remote before the builder started', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const bases = [];
  const stat = world.git.diffStat;
  world.git.diffStat = async (d, b, r) => { bases.push(b); return stat(d, b, r); };
  await run(world);
  assert.equal(bases[0], 'base-sha');
});

test('untracked files left by the builder are needs-human before verify and push', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.untracked = ['notes.txt'];
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.equal(issuePrs(w).length, 0);
  assert.deepEqual(w.pushes.filter((b) => !b.startsWith('agent/report-')), []);
  assert.ok(botBodies(w, 1).some((b) => /untracked files/.test(b)));
});

test('an untracked file that appears before review stops the reviewers from running', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const createPr = world.gh.createPr;
  world.gh.createPr = async (a) => { const r = await createPr(a); w.untracked = ['planted.txt']; return r; };
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.deepEqual(w.agents.filter((a) => a.role !== 'builder'), []);
});

test('the base is fetched by its exact sha', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  await run(world);
  assert.equal(w.fetchedShas[0], 'base-sha');
});

test('tracked files hidden from status stop the builder result and the reviewers', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.hidden = ['app/Hidden.kt'];
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.equal(issuePrs(w).length, 0);
  assert.ok(botBodies(w, 1).some((b) => /hidden from status/.test(b)));
});

test('reviewers run in a fresh detached checkout of the PR head, removed afterwards', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const cwds = [];
  const runAgent = world.runAgent;
  const removed = [];
  world.git.removeWorktree = async ({ dir }) => { removed.push(dir); fs.rmSync(dir, { recursive: true, force: true }); };
  await run(world, [], { deps: { runAgent: async (a) => { if (a.role !== 'builder') cwds.push(a.cwd); return runAgent(a); } } });
  assert.ok(cwds.length >= 2);
  assert.ok(cwds.every((c) => /review-pr-\d+-(security-)?reviewer$/.test(c)), cwds.join());
  assert.ok(w.detached.length >= 1 && w.detached.every((d) => d.sha === 'sha1'));
  assert.ok(removed.some((d) => /review-pr-/.test(d)));
});

test('the run report worktree is based on the exact resolved base sha', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  await run(world);
  assert.equal(w.baseRefs.report, 'base-sha');
});

test('the driver refuses to run with git older than 2.40', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.gitVersion = [2, 39];
  const res = await run(world);
  assert.equal(res.exitCode, 2);
  assert.equal(res.stopReason, 'git-version');
  assert.equal(w.agents.length, 0);
});

test('a change to the shared git config made during the builder run stops everything: git-dir-tampered', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.builder = () => { w.cfgHash = 'tampered'; return null; };
  const res = await run(world);
  assert.equal(res.stopReason, 'git-dir-tampered');
  assert.equal(res.exitCode, 3);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.equal(issuePrs(w).length, 0);
  assert.equal(w.pushes.filter((b) => !b.startsWith('agent/report-')).length, 0);
  assert.ok(botBodies(w, 1).some((b) => /git-dir-tampered/.test(b)));
});

test('a change to the lane gitdir files during the builder run is git-dir-tampered', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.builder = () => { w.ownHash = 'redirected'; return null; };
  const res = await run(world);
  assert.equal(res.stopReason, 'git-dir-tampered');
  assert.equal(issuePrs(w).length, 0);
});

test('a git dir change between the PR and the reviewers stops the reviewers from running', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const createPr = world.gh.createPr;
  world.gh.createPr = async (a) => { const r = await createPr(a); w.cfgHash = 'tampered'; return r; };
  const res = await run(world);
  assert.equal(res.stopReason, 'git-dir-tampered');
  assert.deepEqual(w.agents.filter((a) => a.role !== 'builder'), []);
});

test('a git dir change made by a reviewer is caught before the next reviewer attempt and before the verdict', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const runAgent = world.runAgent;
  const res = await run(world, [], { deps: { runAgent: async (a) => { const r = await runAgent(a); if (a.role === 'reviewer') w.cfgHash = 'tampered-by-reviewer'; return r; } } });
  assert.equal(res.stopReason, 'git-dir-tampered');
  assert.equal(w.mergeShas.length, 0);
});

test('a reviewer checkout that differs from the commit stops the reviewers, also on a retry attempt', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.checkoutBad = ['app/Grid.kt'];
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.deepEqual(w.agents.filter((a) => a.role !== 'builder'), []);
  assert.ok(botBodies(w, 1).some((b) => /checkout differs/.test(b)));

  const world2 = makeWorld();
  const w2 = world2.w;
  w2.addIssue(1);
  let calls = 0;
  world2.git.verifyCheckout = async () => (++calls > 1 ? ['app/Grid.kt'] : []);
  const runAgent = world2.runAgent;
  const seen = [];
  await run(world2, [], { deps: { runAgent: async (a) => { if (a.role === 'reviewer') seen.push(1); return a.role === 'reviewer' ? { ok: false, error: 'invalid_output: x', costUsd: 0 } : runAgent(a); } } });
  assert.ok(labelsOf(w2, 1).includes('needs-human'));
  assert.equal(seen.length, 1, 'the second reviewer attempt must not start on a changed checkout');
});

test('tracked files hidden from status stop the reviewers too', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const createPr = world.gh.createPr;
  world.gh.createPr = async (a) => { const r = await createPr(a); w.hidden = ['app/Hidden.kt']; return r; };
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.deepEqual(w.agents.filter((a) => a.role !== 'builder'), []);
});

test('a review checkout that git cannot remove is deleted and pruned', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const pruned = [];
  world.git.pruneWorktrees = async () => { pruned.push(1); };
  const remove = world.git.removeWorktree;
  world.git.removeWorktree = async (a) => { if (/review-pr-/.test(a.dir)) throw new Error('locked'); return remove(a); };
  const dirs = [];
  const runAgent = world.runAgent;
  await run(world, [], { deps: { runAgent: async (a) => { if (a.role !== 'builder') dirs.push(a.cwd); return runAgent(a); } } });
  assert.ok(dirs.length >= 2);
  assert.ok(dirs.every((d) => !fs.existsSync(d)), 'review checkouts are gone');
  assert.ok(pruned.length >= 2);
});

test('a parsed diff whose changed-line count differs from git numstat is needs-human', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.statLines = 5;
  await run(world);
  assert.ok(labelsOf(w, 1).includes('needs-human'));
  assert.equal(issuePrs(w).length, 0);
  assert.ok(botBodies(w, 1).some((b) => /diff-count-mismatch/.test(b)));
});

test('the origin url is pinned once at startup', async () => {
  const world = makeWorld();
  const pins = [];
  world.git.pinRemote = async (dir) => { pins.push(dir); return 'url'; };
  await run(world);
  assert.equal(pins.length, 1);
});

test('without --auto-merge a PR that passed the gate and CI is left open for a human', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const res = await run(world, [], { noAutoMerge: true });
  assert.equal(w.mergeShas.length, 0);
  assert.equal(w.issues.get(1).state, 'open');
  assert.ok(res.events.some((e) => e.kind === 'ready_to_merge'));
  assert.equal(issuePrs(w).length, 1);
  assert.equal(issuePrs(w)[0].state, 'OPEN');
});

test('startup refuses an unsafe git dir or a remote that is not the --repo slug', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.audit = ['config has a [filter] section'];
  const res = await run(world);
  assert.equal(res.exitCode, 2);
  assert.equal(res.stopReason, 'git-dir-unsafe');
  assert.match(res.lines, /\[filter\] section/);
  assert.equal(w.agents.length, 0);
  assert.equal(w.writes.length, 0);
});

test('after git-dir-tampered the shutdown does no git write and opens no report PR, only a file on disk', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.builder = () => { w.cfgHash = 'tampered'; return null; };
  const res = await run(world);
  assert.equal(res.stopReason, 'git-dir-tampered');
  assert.ok(!w.gitWrites.includes('commitAll'));
  assert.equal(w.pushes.length, 0);
  assert.ok(![...w.prs.values()].some((p) => p.headRefName.startsWith('agent/report-')));
  assert.ok(!w.gitWrites.includes('removeWorktree'), 'no worktree cleanup either');
  assert.ok(fs.readdirSync(res.wtRoot).some((n) => n.endsWith('-report.md')));
});

test('the git dir is checked before the lane worktree is created', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const remoteSha = world.git.remoteSha;
  world.git.remoteSha = async (...a) => { w.cfgHash = 'tampered'; return remoteSha(...a); };
  const res = await run(world);
  assert.equal(res.stopReason, 'git-dir-tampered');
  assert.ok(!w.gitWrites.includes('createWorktree'));
});

test('the git dir is checked before a review checkout is created', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const getPrDiff = world.gh.getPrDiff;
  world.gh.getPrDiff = async (...a) => { w.cfgHash = 'tampered'; return getPrDiff(...a); };
  const res = await run(world);
  assert.equal(res.stopReason, 'git-dir-tampered');
  assert.equal(w.detached, undefined);
});

test('re-adopting a lane worktree checks it first: a change between review and the next builder run is caught', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  w.reviewer = (issue, role, version) => (role === 'reviewer' && version === 1 ? 'FAIL' : 'PASS');
  const comment = world.gh.comment;
  world.gh.comment = async (n, body, o) => { if (/agent-iteration/.test(body)) w.ownHash = 'redirected'; return comment(n, body, o); };
  const res = await run(world);
  assert.equal(res.stopReason, 'git-dir-tampered');
  assert.equal(w.agents.filter((a) => a.role === 'builder').length, 1);
});

test('review checkouts are one per role, and git prune runs only when creation fails', async () => {
  const world = makeWorld();
  const { w } = world;
  w.addIssue(1);
  const pruned = [];
  world.git.pruneWorktrees = async () => { pruned.push(1); };
  const dirs = [];
  const runAgent = world.runAgent;
  await run(world, [], { deps: { runAgent: async (a) => { if (a.role !== 'builder') dirs.push(`${a.role}:${a.cwd}`); return runAgent(a); } } });
  const byRole = Object.fromEntries(dirs.map((d) => d.split(/:(.*)/s).slice(0, 2)));
  assert.match(byRole.reviewer, /review-pr-\d+-reviewer$/);
  assert.match(byRole['security-reviewer'], /review-pr-\d+-security-reviewer$/);
  assert.notEqual(byRole.reviewer, byRole['security-reviewer']);
  assert.equal(pruned.length, 0);

  const world2 = makeWorld();
  world2.w.addIssue(1);
  const prunes = [];
  world2.git.pruneWorktrees = async () => { prunes.push(1); };
  const create = world2.git.createDetachedWorktree;
  let failed = false;
  world2.git.createDetachedWorktree = async (a) => { if (!failed) { failed = true; throw new Error('already registered'); } return create(a); };
  await run(world2);
  assert.equal(prunes.length, 1);
  assert.ok(world2.w.detached.length >= 2);
});
