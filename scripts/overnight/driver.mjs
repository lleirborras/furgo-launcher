#!/usr/bin/env node
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseIssue } from './lib/issue.mjs';
import { selectStartable, promoteReady } from './lib/schedule.mjs';
import { decodeVerdict, encodeVerdict, evaluateGate } from './lib/gate.mjs';
import { checkDiff } from './lib/guardrails.mjs';
import { createRunState, shouldStop, recordOutcome, recordSpend } from './lib/budget.mjs';
import { createGh, GH_WRITE_METHODS, runIdFromLink } from './lib/gh.mjs';
import { createGit, diffSnapshots } from './lib/git.mjs';
import { runAgent as defaultRunAgent, defaultExec } from './lib/claude.mjs';
import { buildReport } from './lib/report.mjs';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const MIN_GIT = [2, 40];
const MAX_LOOPS = 2;
const MAX_REVIEW_CYCLES = 5;
const ROLES = ['reviewer', 'security-reviewer'];
const GATE_LABEL = { reviewer: 'gate:review-pass', 'security-reviewer': 'gate:security-pass' };
const AGENT_BUDGET_CAP_USD = { builder: 10, reviewer: 3, 'security-reviewer': 3 };
const TIMEOUT_MS = { builder: 45 * 60000, reviewer: 15 * 60000, 'security-reviewer': 15 * 60000 };
const INFRA_STATES = /^(CANCELLED|TIMED_OUT|STARTUP_FAILURE)$/i;
const RUNNER_ERROR = /runner has received a shutdown|lost communication|No space left on device|unable to download|ECONNRESET|The operation was canceled|Failed to (?:download|resolve) action/i;
const RETRY_REMINDER = '\n\nReminder: your previous answer was unusable. End with exactly one fenced json block that matches the schema above, and nothing after it.';

class NeedsHuman extends Error {}
class AgentFailure extends Error {
  constructor(message, crash) {
    super(message);
    this.crash = crash;
  }
}
class UsageError extends Error {}

const MAX_DIFF_LINES = 20000;
const MAX_DIFF_BYTES = 5 * 1024 * 1024;
const MAX_DIFF_FILES = 1000;

export function parseArgs(argv) {
  const o = { maxHours: 8, maxParallel: 1, maxPrs: 25, budgetUsd: 50, dryRun: false, once: false, autoMerge: false };
  const num = (flag, v) => {
    const n = Number(v);
    if (!Number.isFinite(n) || n <= 0) throw new UsageError(`${flag} needs a positive number`);
    return n;
  };
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    const val = () => {
      if (i + 1 >= argv.length) throw new UsageError(`${a} needs a value`);
      return argv[++i];
    };
    switch (a) {
      case '--repo': o.repo = val(); break;
      case '--repo-dir': o.repoDir = path.resolve(val()); break;
      case '--wt-root': o.wtRoot = path.resolve(val()); break;
      case '--bot-login': o.botLogin = val(); break;
      case '--max-hours': o.maxHours = num(a, val()); break;
      case '--max-parallel': o.maxParallel = num(a, val()); break;
      case '--max-prs': o.maxPrs = num(a, val()); break;
      case '--budget-usd': o.budgetUsd = num(a, val()); break;
      case '--dry-run': o.dryRun = true; break;
      case '--once': o.once = true; break;
      case '--auto-merge': o.autoMerge = true; break;
      default: throw new UsageError(`unknown argument ${a}`);
    }
  }
  if (!o.repo) throw new UsageError('--repo owner/name is required');
  if (!o.repoDir) throw new UsageError('--repo-dir is required');
  o.wtRoot ??= path.resolve(o.repoDir, '..', `${path.basename(o.repoDir)}-wt`);
  return o;
}

export function fillTemplate(template, vars) {
  return template.replace(/\{\{(\w+)\}\}/g, (_, k) => {
    if (!(k in vars)) throw new Error(`template placeholder {{${k}}} has no value`);
    return String(vars[k]);
  });
}

export function slugify(title) {
  return title.replace(/^\[[^\]]*\]\s*/, '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '').slice(0, 40) || 'work';
}

export async function listAdrs(repoDir) {
  const dir = path.join(repoDir, 'docs/specs/adr');
  let names;
  try { names = await fs.promises.readdir(dir); } catch { return []; }
  const out = [];
  for (const n of names.sort()) {
    const m = /^(\d{4})-.*\.md$/.exec(n);
    if (!m) continue;
    const text = await fs.promises.readFile(path.join(dir, n), 'utf8');
    out.push({ id: `ADR-${m[1]}`, path: `docs/specs/adr/${n}`, accepted: /^Status:\s*accepted/im.test(text) });
  }
  return out;
}

export async function waitForChecks(number, { timeoutMs, intervalMs, gh, sleep, now }) {
  const deadline = now() + timeoutMs;
  for (;;) {
    const checks = await gh.checks(number);
    const job = (c) => ({ name: c.name, runId: runIdFromLink(c.link) });
    const infra = checks.filter((c) => INFRA_STATES.test(c.state ?? '') || c.bucket === 'cancel');
    if (infra.length) return { state: 'infra_failure', failedJobs: infra.map(job) };
    const failed = checks.filter((c) => c.bucket === 'fail');
    if (failed.length) {
      const jobs = failed.map(job);
      for (const j of jobs) {
        if (!j.runId) continue;
        const tail = await gh.failedLogTail(j.runId).catch(() => '');
        if (RUNNER_ERROR.test(tail)) return { state: 'infra_failure', failedJobs: jobs };
      }
      return { state: 'failure', failedJobs: jobs };
    }
    if (checks.length > 0 && checks.every((c) => c.bucket === 'pass' || c.bucket === 'skipping')) {
      return { state: 'success', failedJobs: [] };
    }
    if (now() >= deadline) return { state: 'timeout', failedJobs: [] };
    await sleep(intervalMs);
  }
}

function formatFindings(findings) {
  const order = ['blocker', 'critical', 'major', 'high', 'medium', 'minor', 'low'];
  const sorted = [...findings].sort((a, b) => order.indexOf(a.severity) - order.indexOf(b.severity));
  return sorted.map((f) => `- [${f.severity}] ${f.file}${f.line ? `:${f.line}` : ''} (${f.requirement}): ${f.summary}\n  Suggested fix: ${f.fix}`).join('\n');
}

const blockerKeys = (findings) => new Set(findings
  .filter((f) => ['blocker', 'major', 'critical', 'high'].includes(f.severity))
  .map((f) => `${f.file}|${f.requirement}|${f.summary.toLowerCase().trim()}`));
const sameSet = (a, b) => a.size > 0 && a.size === b.size && [...a].every((x) => b.has(x));

function utcRunId(ms) {
  const d = new Date(ms).toISOString();
  return `run-${d.slice(0, 4)}${d.slice(5, 7)}${d.slice(8, 10)}-${d.slice(11, 13)}${d.slice(14, 16)}`;
}

export async function main(argv, deps = {}) {
  let opts;
  const out = deps.out ?? ((s) => process.stdout.write(s));
  try {
    opts = parseArgs(argv);
  } catch (e) {
    if (!(e instanceof UsageError)) throw e;
    out(`${e.message}\nusage: driver.mjs --repo owner/name --repo-dir <path> [--max-hours 8] [--max-parallel 1] [--max-prs 25] [--budget-usd N] [--wt-root <dir>] [--bot-login <login>] [--dry-run] [--once] [--auto-merge]\n(default: one lane at a time; PRs that pass the gate and CI are left open for a human unless --auto-merge is given)\n`);
    return { exitCode: 64, stopReason: 'usage' };
  }

  const now = deps.now ?? Date.now;
  const sleep = deps.sleep ?? ((ms) => new Promise((r) => setTimeout(r, ms)));
  const exec = deps.exec ?? defaultExec;
  const tickMs = deps.tickMs ?? 30000;
  const ciIntervalMs = deps.ciIntervalMs ?? 45000;
  const ciTimeoutMs = deps.ciTimeoutMs ?? 30 * 60000;
  const runAgent = deps.runAgent ?? ((args) => defaultRunAgent({ ...args, exec, now }));
  const git = deps.git ?? createGit({ exec });
  const { repoDir, wtRoot, dryRun } = opts;

  const startMs = now();
  const runId = utcRunId(startMs);
  const state = createRunState({ startMs, maxHours: opts.maxHours, maxPrs: opts.maxPrs, budgetUsd: opts.budgetUsd, maxParallel: opts.maxParallel });
  const events = [];
  const lanes = new Map();
  const finished = new Set();
  const loggedInvalid = new Set();
  let fatal = null;
  let stopReason = 'unknown';

  await fs.promises.mkdir(wtRoot, { recursive: true });
  const logPath = path.join(wtRoot, `${runId}.log`);
  const log = (line) => {
    const text = `${new Date(now()).toISOString()} ${line}\n`;
    out(text);
    fs.appendFileSync(logPath, text);
  };
  const ev = (kind, issue, detail, pr) => events.push({ ts: now(), kind, issue, detail, pr });

  const rawGh = deps.gh ?? createGh({ exec, repo: opts.repo, sleep });
  const gh = dryRun ? readOnly(rawGh, log) : rawGh;

  const pre = deps.preflight ?? (() => exec('bash', [path.join(repoDir, 'scripts/preflight.sh'), opts.repo], { cwd: repoDir }));
  const pf = await pre(opts.repo);
  if (pf.code !== 0) {
    log(`preflight failed:\n${pf.stdout ?? ''}${pf.stderr ?? ''}`);
    return { exitCode: 2, stopReason: 'preflight', state, events };
  }
  const gv = await git.version(repoDir);
  if (!gv || gv[0] < MIN_GIT[0] || (gv[0] === MIN_GIT[0] && gv[1] < MIN_GIT[1])) {
    log(`git ${gv ? gv.join('.') : '(unparseable)'} is older than ${MIN_GIT.join('.')}: the guards need --attr-source`);
    return { exitCode: 2, stopReason: 'git-version', state, events };
  }
  await git.pinRemote(repoDir);
  const unsafe = await git.auditRepo(repoDir, opts.repo);
  if (unsafe.length) {
    log(`the git dir is not safe for an unattended run:\n- ${unsafe.join('\n- ')}`);
    return { exitCode: 2, stopReason: 'git-dir-unsafe', state, events };
  }
  const commonBase = git.snapshotGitDir(repoDir).common;
  const botLogin = opts.botLogin ?? await gh.getViewerLogin();
  log(`${runId} start repo=${opts.repo} dryRun=${dryRun} maxParallel=${opts.maxParallel} budget=$${opts.budgetUsd}`);

  const templates = {};
  for (const n of ['builder', 'builder-iteration', 'reviewer', 'security-reviewer']) {
    templates[n] = await fs.promises.readFile(path.join(HERE, 'prompts', `${n}.md`), 'utf8');
  }

  // ---- issue model -------------------------------------------------------------------------

  const decorate = (i) => {
    const p = parseIssue(i.body ?? '', { allowEmptyRequirements: i.labels.includes('type:spike') });
    return { ...i, meta: p.ok ? p.meta : undefined, sections: p.sections, parseErrors: p.errors };
  };
  const setLabels = (issue, { add = [], remove = [] }) => {
    issue.labels = [...issue.labels.filter((l) => !remove.includes(l)), ...add.filter((l) => !issue.labels.includes(l))];
  };

  // ---- lane helpers ------------------------------------------------------------------------

  async function mainCheckoutClean() {
    if (!(await git.isClean(repoDir, { ignore: ['STOP'] }))) {
      fatal = 'main checkout modified during run';
      throw new NeedsHuman(fatal);
    }
  }

  async function agent(lane, role, prompt, { cwd, addDirs = [] }) {
    const phaseName = role === 'builder' ? 'builder' : role;
    let last = 'no attempt';
    let crash = false;
    for (let attempt = 0; attempt < 2; attempt++) {
      assertIntact(lane);
      if (role !== 'builder') await assertPristine(cwd, { checkout: true });
      const budget = Math.min(Math.max(state.budgetUsd - state.spentUsd, 0.5), AGENT_BUDGET_CAP_USD[role]);
      const res = await runAgent({
        role, prompt: attempt ? prompt + RETRY_REMINDER : prompt, cwd, addDirs,
        timeoutMs: deps.timeouts?.[role] ?? TIMEOUT_MS[role], maxBudgetUsd: budget, schemaName: role,
      });
      recordSpend(state, res.costUsd ?? 0);
      assertIntact(lane);
      if (res.ok) {
        await mainCheckoutClean();
        return res.result;
      }
      last = res.error;
      crash = !/^invalid_output/.test(res.error ?? '');
      log(`#${lane.number} ${phaseName} attempt ${attempt + 1} failed: ${last}`);
    }
    if (crash) {
      recordOutcome(state, { kind: 'agent_crash' });
      ev('agent_crash', lane.number, last);
    }
    throw new AgentFailure(`${role} failed twice: ${last}`, crash);
  }

  async function issueVars(lane) {
    const adrs = await listAdrs(repoDir);
    const accepted = adrs.filter((a) => a.accepted);
    const m = lane.issue.meta;
    return {
      issue_number: lane.number,
      issue_title: lane.issue.title,
      issue_body: lane.issue.body,
      spec_path: m.spec,
      adr_paths: accepted.length ? accepted.map((a) => `\`${a.path}\``).join(', ') : 'none accepted yet',
      design_paths: '`docs/specs/design/` (if present)',
      nfr_path: 'docs/specs/non-functional.md',
      verify_commands: m.verify.map((c) => `- \`${c}\``).join('\n'),
      branch: lane.branch ?? '',
      acceptedAdrIds: accepted.map((a) => a.id).filter((id) => (lane.issue.body ?? '').includes(id)),
    };
  }

  // The base the guards and the gate diff against: the remote's master, not a ref a builder can rewrite.
  async function resolveBase() {
    const sha = await git.remoteSha(repoDir, 'master');
    await git.fetchSha(repoDir, sha);
    return sha;
  }

  // The shared .git (config, info/, hooks, config.worktree) and this lane's gitdir pointers must hash the same as when
  // the run started / the lane was adopted. Any builder or reviewer can write there, and SAFE_FLAGS is only a blocklist.
  function assertIntact(lane = {}) {
    const cur = git.snapshotGitDir(repoDir, lane.dir);
    const changed = diffSnapshots(commonBase, cur.common);
    if (lane.ownBase && lane.dir) changed.push(...diffSnapshots(lane.ownBase, cur.own));
    if (changed.length) {
      fatal = 'git-dir-tampered';
      throw new NeedsHuman(`git-dir-tampered: ${changed.slice(0, 5).join(', ')} changed since it was recorded`);
    }
  }

  // Called when the worktree is in a state the driver trusts (just created, or just verified): records its gitdir files.
  async function adoptLane(lane, { fresh = false } = {}) {
    if (lane.ownBase && !fresh) assertIntact(lane);
    if (!lane.pinned) { await git.pinWorktree(lane.dir); lane.pinned = true; }
    lane.ownBase = git.snapshotGitDir(repoDir, lane.dir).own;
  }

  // dir is the builder's lane worktree or a reviewer checkout. checkout: also prove every tracked file matches its blob.
  async function assertPristine(dir, { checkout = false } = {}) {
    await assertNoUntracked(dir);
    await assertNoIgnored(dir);
    if (checkout) {
      const bad = await git.verifyCheckout(dir);
      if (bad.length) throw new NeedsHuman(`checkout differs from the commit (filter, sparse checkout or conversion): ${bad.slice(0, 5).join(', ')}`);
    }
  }

  async function assertNoUntracked(dir) {
    const extra = await git.untracked(dir);
    if (extra.length) throw new NeedsHuman(`untracked files in the worktree: ${extra.slice(0, 5).join(', ')}`);
    const hidden = await git.hiddenTracked(dir);
    if (hidden.length) throw new NeedsHuman(`tracked files hidden from status (skip-worktree or assume-unchanged): ${hidden.slice(0, 5).join(', ')}`);
  }

  async function assertNoIgnored(dir) {
    const extra = await git.unexpectedIgnored(dir);
    if (extra.length) throw new NeedsHuman(`ignored files in the worktree (they could change agent settings): ${extra.slice(0, 5).join(', ')}`);
  }

  // Makes the lane worktree match the PR head on GitHub and returns the PR. After update-branch or a push the
  // local checkout can lag, so review and merge would otherwise bind to different heads.
  async function syncLane(lane) {
    for (let i = 0; ; i++) {
      const pr = await gh.getPullRequest(lane.pr);
      if (!pr.headRefOid) throw new NeedsHuman('the PR head sha is unknown');
      const exists = lane.dir && fs.existsSync(lane.dir);
      if (exists && (await git.headSha(lane.dir)) === pr.headRefOid) { await adoptLane(lane); return pr; }
      await git.fetch(repoDir, lane.branch);
      const remote = await git.revParse(repoDir, `origin/${lane.branch}`);
      if (remote === pr.headRefOid) {
        assertIntact(lane);
        if (exists) await git.resetHard(lane.dir, remote);
        else lane.dir = (await git.createWorktree({ repoDir, wtRoot, issueNumber: lane.number, baseRef: `origin/${lane.branch}`, branch: lane.branch, checkoutExisting: true })).dir;
        if ((await git.headSha(lane.dir)) !== pr.headRefOid) throw new NeedsHuman('could not move the worktree to the PR head');
        await adoptLane(lane, { fresh: !exists });
        return pr;
      }
      if (i >= 4) throw new NeedsHuman('the PR head on GitHub does not match origin/' + lane.branch);
      await sleep(2000);
    }
  }

  async function currentPatchId(lane, prHeadSha) {
    const local = lane.dir && fs.existsSync(lane.dir);
    if (local && (prHeadSha === undefined || (await git.headSha(lane.dir)) === prHeadSha)) return git.patchId(lane.dir, await resolveBase());
    return git.patchIdFromDiff(repoDir, await gh.getPrDiff(lane.pr));
  }

  async function verifyAndGuard(lane, builderResult, vars) {
    // Guard first, so the driver itself never runs verify commands for a rejected diff. The builder session
    // can still run ./gradlew in the worktree before this point; that needs a sandbox (see INDEX Concerns).
    assertIntact(lane);
    const guardedSha = await git.headSha(lane.dir);
    await assertNoUntracked(lane.dir);
    if (!(await git.isClean(lane.dir))) throw new NeedsHuman('builder left uncommitted changes');
    const stat = await git.diffStat(lane.dir, lane.baseSha, guardedSha);
    if (stat.gitlinks > 0) throw new NeedsHuman('diff contains a gitlink (submodule); it needs a human');
    if (stat.symlinks > 0) throw new NeedsHuman('diff contains a symlink; it needs a human');
    if (stat.binary > 0) throw new NeedsHuman(`diff contains ${stat.binary} binary file(s); binary changes need a human`);
    if (stat.lines > MAX_DIFF_LINES || stat.bytes > MAX_DIFF_BYTES || stat.files > MAX_DIFF_FILES) {
      throw new NeedsHuman(`diff too large to guard: ${stat.lines} changed lines, ${stat.bytes} bytes, ${stat.files} files`);
    }
    assertIntact(lane);
    const files = await git.diffFiles(lane.dir, lane.baseSha, guardedSha);
    const diffText = await git.diff(lane.dir, lane.baseSha, guardedSha);
    if (files.length === 0) throw new NeedsHuman('builder produced no diff');
    const { violations } = checkDiff({ files, diffText, expectedChanged: stat.lines, meta: lane.issue.meta, acceptedAdrIds: vars.acceptedAdrIds });
    if (violations.length) {
      throw new NeedsHuman(`guardrail violation: ${violations.map((v) => `${v.rule} (${v.detail})`).join('; ')}`);
    }
    await assertNoIgnored(lane.dir);
    const tails = [];
    for (const cmd of lane.issue.meta.verify) {
      const r = await exec('bash', ['-lc', cmd], { cwd: lane.dir, timeoutMs: 30 * 60000 });
      const tail = `${r.stdout ?? ''}${r.stderr ?? ''}`.split('\n').slice(-15).join('\n');
      tails.push({ cmd, exit: r.code, tail });
      if (r.code !== 0) throw new NeedsHuman(`verify failed after builder reported done: \`${cmd}\` exit ${r.code}\n${tail}`);
    }
    // Verify runs builder-written code: anything it committed, moved or left behind was never guarded.
    assertIntact(lane);
    const changed = (why) => new NeedsHuman(`worktree changed during verify (${why}); it was not guarded`);
    if ((await git.headSha(lane.dir)) !== guardedSha) throw changed('new commit');
    if ((await git.symbolicRef(lane.dir).catch(() => null)) !== `refs/heads/${lane.branch}`) throw changed('HEAD left the branch');
    if ((await git.revParse(lane.dir, `refs/heads/${lane.branch}`)) !== guardedSha) throw changed('branch ref moved');
    if (!(await git.isClean(lane.dir))) throw changed('uncommitted files');
    lane.verification = tails;
    return guardedSha;
  }

  function prBody(lane, result) {
    const m = lane.issue.meta;
    const lines = [`Closes #${lane.number}`, '', `Issue id: ${m.id}`, `Requirements: ${m.requirements.join(', ') || 'none'}`, '', result.summary, '', '## Verification (re-run by the driver)', ''];
    for (const v of lane.verification) lines.push(`- \`${v.cmd}\` exit ${v.exit}`, '', '```', v.tail, '```', '');
    return lines.join('\n');
  }

  async function markNeedsHuman(lane, reason) {
    log(`#${lane.number} needs-human: ${reason.split('\n')[0]}`);
    const safe = async (fn) => { try { await fn(); } catch (e) { log(`#${lane.number} cleanup error: ${e.message}`); } };
    await safe(() => gh.addLabels(lane.number, ['needs-human']));
    await safe(() => gh.setStatusLabel(lane.number, null));
    await safe(() => gh.comment(lane.number, `Driver ${runId}: needs a human.\n\n${reason}`, { marker: 'needs-human' }));
    if (lane.pr) {
      await safe(() => gh.convertToDraft(lane.pr));
      await safe(() => gh.comment(lane.pr, `Driver ${runId}: stopped on this PR, needs a human.\n\n${reason}`, { marker: 'needs-human' }));
    }
    recordOutcome(state, { kind: 'needs_human' });
    ev('needs_human', lane.number, reason.split('\n')[0], lane.pr);
    await finish(lane);
  }

  async function finish(lane) {
    lane.phase = 'done';
    finished.add(lane.number);
    if (lane.pr && lane.dir && !dryRun) {
      try { await git.removeWorktree({ repoDir, dir: lane.dir }); } catch (e) { log(`#${lane.number} worktree not removed: ${e.message}`); }
    }
  }

  // ---- lane steps --------------------------------------------------------------------------

  async function stepBuild(lane) {
    await gh.setStatusLabel(lane.number, 'in-progress');
    log(`#${lane.number} ready -> in-progress`);
    ev('started', lane.number, lane.issue.title);
    lane.baseSha = await resolveBase();
    assertIntact();
    const wt = await git.createWorktree({ repoDir, wtRoot, issueNumber: lane.number, slug: slugify(lane.issue.title), baseRef: lane.baseSha });
    lane.dir = wt.dir;
    lane.branch = wt.branch;
    lane.pinned = true;
    await adoptLane(lane, { fresh: true });
    const vars = await issueVars(lane);
    const result = await agent(lane, 'builder', fillTemplate(templates.builder, vars), { cwd: lane.dir });
    if (result.status !== 'done') throw new NeedsHuman(`builder returned ${result.status}: ${result.reason ?? result.summary}`);
    const guardedSha = await verifyAndGuard(lane, result, vars);
    assertIntact(lane);
    await git.push({ dir: lane.dir, branch: lane.branch, sha: guardedSha });
    const pr = await gh.createPr({ branch: lane.branch, title: lane.issue.title, body: prBody(lane, result) });
    lane.pr = pr.number;
    recordOutcome(state, { kind: 'pr_opened' });
    recordOutcome(state, { kind: 'ok' });
    ev('pr_opened', lane.number, pr.url, pr.number);
    log(`#${lane.number} PR #${pr.number} opened`);
    await gh.setStatusLabel(lane.number, 'in-review');
    lane.phase = 'review';
  }

  async function dropReviewDir(dir) {
    if (!fs.existsSync(dir)) return;
    try {
      await git.removeWorktree({ repoDir, dir });
    } catch (e) {
      log(`review checkout ${dir} not removed by git (${e.message}); deleting it`);
      fs.rmSync(dir, { recursive: true, force: true });
      await git.pruneWorktrees(repoDir).catch((pe) => log(`worktree prune failed: ${pe.message}`));
    }
  }

  // A stale registration of a deleted checkout makes `worktree add` refuse; prune only then and retry once.
  async function createReviewDir(dir, sha) {
    try {
      await git.createDetachedWorktree({ repoDir, dir, sha });
    } catch (e) {
      log(`review checkout ${dir} not created (${e.message}); pruning stale worktree records and retrying`);
      await git.pruneWorktrees(repoDir);
      await git.createDetachedWorktree({ repoDir, dir, sha });
    }
    if ((await git.headSha(dir)) !== sha) throw new NeedsHuman('the review checkout is not at the PR head');
  }

  async function stepReview(lane) {
    lane.reviewCycles = (lane.reviewCycles ?? 0) + 1;
    if (lane.reviewCycles > MAX_REVIEW_CYCLES) throw new NeedsHuman(`review/merge cycled ${MAX_REVIEW_CYCLES} times without settling`);
    const headSha = (await syncLane(lane)).headRefOid;
    const patchId = await currentPatchId(lane, headSha);
    lane.patchId = patchId;
    const comments = await gh.listComments(lane.pr);
    const latest = {};
    for (const c of comments) {
      if (c.user?.login !== botLogin) continue;
      const v = decodeVerdict(c.body);
      if (v) latest[v.role] = v;
    }
    const todo = ROLES.filter((r) => latest[r]?.patch_id !== patchId || latest[r]?.head_sha !== headSha);
    const results = {};
    if (todo.length) {
      const scratch = path.join(wtRoot, 'scratch', `pr-${lane.pr}`);
      await fs.promises.mkdir(scratch, { recursive: true });
      const files = await gh.getPrFiles(lane.pr);
      await fs.promises.writeFile(path.join(scratch, 'diff.patch'), await gh.getPrDiff(lane.pr));
      await fs.promises.writeFile(path.join(scratch, 'files.txt'), `${files.join('\n')}\n`);
      const vars = {
        ...(await issueVars(lane)), pr_number: lane.pr, patch_id: patchId,
        diff_path: path.join(scratch, 'diff.patch'), files_path: path.join(scratch, 'files.txt'),
        files_list: files.map((f) => `- ${f}`).join('\n'),
      };
      // Each reviewer gets its own fresh detached checkout of the PR head, never the builder's worktree.
      const reviewDirs = todo.map((role) => path.join(wtRoot, `review-pr-${lane.pr}-${role}`));
      let settled;
      try {
        for (const dir of reviewDirs) {
          await dropReviewDir(dir);
          assertIntact(lane);
          await createReviewDir(dir, headSha);
        }
        settled = await Promise.allSettled(todo.map((role, k) => agent(lane, role, fillTemplate(templates[role], vars), { cwd: reviewDirs[k], addDirs: [scratch] })));
      } finally {
        for (const dir of reviewDirs) await dropReviewDir(dir);
      }
      for (const [i, role] of todo.entries()) {
        if (settled[i].status !== 'fulfilled') continue;
        const r = settled[i].value;
        results[role] = r;
        const body = encodeVerdict({ role, verdict: r.verdict, patchId, headSha, summary: `${r.findings.length} finding(s). Next owner: ${r.next_owner}`, findings: r.findings });
        await gh.comment(lane.pr, body, { marker: `verdict-${role}-${patchId}-${headSha}` });
        if (r.verdict === 'PASS') await gh.addLabels(lane.pr, [GATE_LABEL[role]]);
        else await gh.removeLabels(lane.pr, [GATE_LABEL[role]]);
        log(`#${lane.pr} ${role} ${r.verdict}${r.verdict === 'FAIL' ? ` (${r.findings.filter((f) => ['blocker', 'major', 'critical', 'high'].includes(f.severity)).length} blocking)` : ''}`);
      }
      const rejected = settled.find((s) => s.status === 'rejected');
      if (rejected) throw rejected.reason;
    }

    const gate = evaluateGate({ comments: await gh.listComments(lane.pr), botLogin, patchId, headSha });
    if (gate.state === 'success') {
      recordOutcome(state, { kind: 'ok' });
      lane.phase = 'ci';
      return;
    }
    if (gate.state === 'pending') throw new NeedsHuman(`gate still pending after reviews: ${gate.description}`);

    const failing = Object.values(results).filter((r) => r.verdict === 'FAIL');
    const findings = failing.flatMap((r) => r.findings.map((f) => ({ ...f, role: r.role })));
    await requestChanges(lane, findings.length ? `Reviewer findings:\n${formatFindings(findings)}` : null, findings);
  }

  async function requestChanges(lane, feedbackText, findings = []) {
    await gh.setStatusLabel(lane.number, 'changes-requested');
    const keys = blockerKeys(findings);
    if (lane.prevKeys && sameSet(keys, lane.prevKeys)) throw new NeedsHuman('same blocker returned after a feedback loop');
    if (findings.length) lane.prevKeys = keys;
    if (lane.loops >= MAX_LOOPS) throw new NeedsHuman(`loop cap reached after ${lane.loops} feedback iterations`);
    if (feedbackText) {
      lane.feedback = feedbackText;
      await gh.comment(lane.pr, `<!-- agent-feedback -->\n**Changes requested**\n\n${feedbackText}`, { marker: `feedback-${lane.patchId}` });
    }
    lane.phase = 'changes';
  }

  async function loadFeedback(lane) {
    if (lane.feedback) return lane.feedback;
    const comments = await gh.listComments(lane.pr);
    const c = [...comments].reverse().find((x) => x.user?.login === botLogin && x.body?.includes('<!-- agent-feedback -->'));
    if (!c) throw new NeedsHuman('changes requested but no feedback packet found on the PR');
    return c.body.replace('<!-- agent-feedback -->', '').trim();
  }

  async function stepChanges(lane) {
    if (lane.loops >= MAX_LOOPS) throw new NeedsHuman(`loop cap reached after ${lane.loops} feedback iterations`);
    const feedback = await loadFeedback(lane);
    lane.loops++;
    ev('iteration', lane.number, `loop ${lane.loops}`, lane.pr);
    log(`#${lane.number} feedback iteration ${lane.loops}/${MAX_LOOPS}`);
    await gh.comment(lane.pr, `<!-- agent-iteration: ${lane.loops} -->\nDriver ${runId}: starting feedback iteration ${lane.loops} of ${MAX_LOOPS}.`, { marker: `iteration-${lane.loops}` });
    await syncLane(lane);
    lane.baseSha = await resolveBase();
    const vars = { ...(await issueVars(lane)), loop: lane.loops, max_loops: MAX_LOOPS, feedback };
    const before = lane.patchId;
    const result = await agent(lane, 'builder', fillTemplate(templates['builder-iteration'], vars), { cwd: lane.dir });
    if (result.status !== 'done') throw new NeedsHuman(`builder iteration returned ${result.status}: ${result.reason ?? result.summary}`);
    const guardedSha = await verifyAndGuard(lane, result, vars);
    const after = await git.patchId(lane.dir, lane.baseSha, guardedSha);
    if (after === before) throw new NeedsHuman('feedback iteration changed nothing');
    assertIntact(lane);
    await git.push({ dir: lane.dir, branch: lane.branch, sha: guardedSha });
    lane.patchId = after;
    lane.feedback = null;
    lane.ciRerun = false;
    await gh.removeLabels(lane.pr, Object.values(GATE_LABEL));
    await gh.setStatusLabel(lane.number, 'in-review');
    lane.phase = 'review';
  }

  async function stepCi(lane) {
    const r = await waitForChecks(lane.pr, { timeoutMs: ciTimeoutMs, intervalMs: ciIntervalMs, gh, sleep, now });
    const runIds = [...new Set(r.failedJobs.map((j) => j.runId).filter(Boolean))];
    log(`#${lane.pr} checks ${r.state}`);
    if (r.state === 'success') { lane.phase = 'merge'; return; }
    if (r.state === 'timeout') throw new NeedsHuman('checks did not finish within the timeout');
    if (r.state === 'infra_failure') {
      recordOutcome(state, { kind: 'ci_infra_failure' });
      ev('ci_infra_failure', lane.number, r.failedJobs.map((j) => j.name).join(', '), lane.pr);
      if (lane.infraReruns >= 2) throw new NeedsHuman('CI infrastructure failed repeatedly');
      lane.infraReruns++;
      for (const id of runIds) await gh.rerunFailed(id);
      await sleep(ciIntervalMs);
      return;
    }
    if (!lane.ciRerun) {
      lane.ciRerun = true;
      for (const id of runIds) await gh.rerunFailed(id);
      await sleep(ciIntervalMs);
      return;
    }
    recordOutcome(state, { kind: 'ci_failure' });
    const tails = [];
    for (const j of r.failedJobs) {
      tails.push(`### ${j.name}\n\`\`\`\n${j.runId ? await gh.failedLogTail(j.runId).catch(() => '(log unavailable)') : '(no run id)'}\n\`\`\``);
    }
    await requestChanges(lane, `CI failed after one rerun:\n\n${tails.join('\n\n')}`);
  }

  async function stepMerge(lane) {
    const pr = await gh.getPullRequest(lane.pr);
    if (!pr.headRefOid) throw new NeedsHuman('cannot merge: the PR head sha is unknown');
    const patchId = await currentPatchId(lane, pr.headRefOid);
    const gate = evaluateGate({ comments: await gh.listComments(lane.pr), botLogin, patchId, headSha: pr.headRefOid });
    if (gate.state !== 'success') { lane.phase = 'review'; return; }
    if (pr.mergeStateStatus === 'BEHIND') {
      try { await gh.updateBranch(lane.pr); } catch (e) { throw new NeedsHuman(`update-branch failed: ${e.message}`); }
      log(`#${lane.pr} updated from master`);
      lane.phase = 'ci';
      return;
    }
    const checks = await gh.checks(lane.pr);
    if (!(checks.length && checks.every((c) => c.bucket === 'pass' || c.bucket === 'skipping'))) { lane.phase = 'ci'; return; }
    if (!opts.autoMerge) {
      ev('ready_to_merge', lane.number, 'gate and checks passed; merge left to a human (no --auto-merge)', lane.pr);
      log(`#${lane.number} PR #${lane.pr} is ready to merge; left open (no --auto-merge)`);
      await finish(lane);
      return;
    }
    await gh.mergePr(lane.pr, pr.headRefOid);
    for (let i = 0; i < 20; i++) {
      if ((await gh.getPullRequest(lane.pr)).state === 'MERGED') break;
      if (i === 19) throw new NeedsHuman('merge was not confirmed');
      await sleep(15000);
    }
    if ((await gh.getIssue(lane.number)).state === 'open') await gh.closeIssue(lane.number);
    recordOutcome(state, { kind: 'merged' });
    ev('merged', lane.number, '', lane.pr);
    log(`#${lane.number} PR #${lane.pr} merged`);
    await finish(lane);
  }

  const STEPS = { ready: stepBuild, review: stepReview, changes: stepChanges, ci: stepCi, merge: stepMerge };

  function startStep(lane) {
    lane.step = (async () => {
      try {
        await STEPS[lane.phase](lane);
      } catch (e) {
        await markNeedsHuman(lane, e.message ?? String(e));
      } finally {
        lane.step = null;
      }
    })();
  }

  // ---- reconcile ---------------------------------------------------------------------------

  async function reconcile(issues) {
    const prs = await gh.listPullRequests({ state: 'open' });
    const prByIssue = new Map();
    for (const p of prs) {
      const m = /^agent\/issue-(\d+)-/.exec(p.headRefName ?? '');
      if (m) prByIssue.set(Number(m[1]), p);
    }
    for (const issue of issues) {
      const status = issue.labels.find((l) => l.startsWith('status:'));
      if (!['status:in-progress', 'status:in-review', 'status:changes-requested'].includes(status)) continue;
      if (issue.labels.includes('needs-human')) continue;
      const pr = prByIssue.get(issue.number);
      if (!pr) {
        log(`#${issue.number} reconcile: ${status} without a PR -> status:ready`);
        if (!dryRun) {
          await gh.setStatusLabel(issue.number, 'ready');
          const dir = path.join(wtRoot, `issue-${issue.number}`);
          if (fs.existsSync(dir)) await git.removeWorktree({ repoDir, dir }).catch((e) => log(`#${issue.number} stale worktree not removed: ${e.message}`));
        }
        setLabels(issue, { add: ['status:ready'], remove: [status] });
        continue;
      }
      if (!issue.meta) { log(`#${issue.number} reconcile: PR #${pr.number} but issue meta is invalid, skipped`); continue; }
      const comments = await gh.listComments(pr.number);
      const loops = comments.filter((c) => c.user?.login === botLogin && /<!-- agent-iteration: \d+ -->/.test(c.body ?? '')).length;
      log(`#${issue.number} reconcile: resume PR #${pr.number} (${status}, ${loops} loop(s))`);
      if (dryRun) continue;
      lanes.set(issue.number, {
        number: issue.number, issue, pr: pr.number, branch: pr.headRefName, dir: path.join(wtRoot, `issue-${issue.number}`),
        phase: status === 'status:changes-requested' ? 'changes' : 'review', loops, infraReruns: 0, step: null,
      });
      ev('started', issue.number, 'resumed', pr.number);
    }
    const branches = await gh.listAgentBranches().catch(() => []);
    const withPr = new Set(prs.map((p) => p.headRefName));
    for (const b of branches.filter((x) => !withPr.has(x))) log(`reconcile: agent branch ${b} has no open PR (not deleted)`);
  }

  // ---- tick --------------------------------------------------------------------------------

  async function refresh() {
    const all = await gh.listIssues({ state: 'all' });
    const closedNumbers = all.filter((i) => i.state === 'closed').map((i) => i.number);
    const issues = all.filter((i) => i.state === 'open').map(decorate);
    return { closedNumbers, issues };
  }

  async function promote(issues, closedNumbers) {
    const { ready, toBlock, errors } = promoteReady({ issues: issues.map(({ meta, ...rest }) => rest), closedNumbers });
    for (const e of errors) {
      if (!loggedInvalid.has(e.number)) { loggedInvalid.add(e.number); log(`#${e.number} not schedulable: ${e.error}`); }
    }
    const byNumber = new Map(issues.map((i) => [i.number, i]));
    const closed = new Set(closedNumbers);
    for (const n of ready) {
      const i = byNumber.get(n);
      if (!i || finished.has(n) || lanes.has(n)) continue;
      await gh.setStatusLabel(n, 'ready');
      setLabels(i, { add: ['status:ready'] });
      log(`#${n} -> status:ready`);
    }
    for (const n of toBlock) {
      const i = byNumber.get(n);
      if (!i || i.labels.includes('needs-human') || i.labels.some((l) => l.startsWith('status:'))) continue;
      await gh.addLabels(n, ['blocked']);
      setLabels(i, { add: ['blocked'] });
      log(`#${n} -> blocked`);
    }
    for (const i of issues) {
      if (!i.labels.includes('blocked') || i.labels.includes('needs-human') || !i.meta) continue;
      if (!i.meta.depends_on.every((d) => closed.has(d))) continue;
      await gh.removeLabels(i.number, ['blocked']);
      await gh.setStatusLabel(i.number, 'ready');
      setLabels(i, { add: ['status:ready'], remove: ['blocked'] });
      log(`#${i.number} unblocked -> status:ready`);
    }
  }

  async function tick(stopInfo) {
    for (const lane of [...lanes.values()]) if (lane.phase === 'done') lanes.delete(lane.number);
    const { closedNumbers, issues } = await refresh();
    await promote(issues, closedNumbers);
    const startable = selectStartable({
      issues: issues.filter((i) => !finished.has(i.number) && !lanes.has(i.number)),
      closedNumbers,
      inFlight: [...lanes.values()].map((l) => l.issue),
      maxParallel: state.maxParallel,
    });
    const canStart = !stopInfo.stop && !stopInfo.softDeadline;
    for (const issue of startable) {
      if (!canStart) break;
      if (dryRun) { log(`#${issue.number} dry-run: would start builder (${issue.meta.id})`); continue; }
      lanes.set(issue.number, { number: issue.number, issue, phase: 'ready', loops: 0, infraReruns: 0, step: null });
    }
    if (dryRun) return { idle: true };

    const mergeBusy = [...lanes.values()].some((l) => l.step && l.phase === 'merge');
    const mergeCandidate = [...lanes.values()].filter((l) => l.phase === 'merge' && !l.step).sort((a, b) => a.pr - b.pr)[0];
    for (const lane of [...lanes.values()]) {
      if (lane.phase === 'done' || lane.step || stopInfo.stop) continue;
      if (lane.phase === 'merge' && (mergeBusy || lane !== mergeCandidate)) continue;
      startStep(lane);
    }
    return { idle: lanes.size === 0 && (startable.length === 0 || !canStart) };
  }

  // ---- main loop ---------------------------------------------------------------------------

  const stopFile = path.join(repoDir, 'STOP');
  try {
    const { issues } = await refresh();
    await reconcile(issues);

    for (;;) {
      state.stopFileExists = fs.existsSync(stopFile);
      const s = shouldStop(state, now());
      if (s.pause) {
        log(`circuit breaker: ${s.reason}; pausing ${Math.round(s.pause / 60000)} min`);
        await sleep(s.pause);
        continue;
      }
      if (fatal) { stopReason = fatal; break; }
      if (s.stop) { stopReason = s.reason; break; }
      const { idle } = await tick(s);
      if (fatal) { stopReason = fatal; break; }
      if (dryRun) { stopReason = 'dry-run'; break; }
      const active = [...lanes.values()].map((l) => l.step).filter(Boolean);
      if (opts.once) {
        await Promise.allSettled(active);
        stopReason = 'once';
        break;
      }
      if (idle && active.length === 0) { stopReason = 'no work left'; break; }
      await Promise.race([sleep(tickMs), ...active]);
    }
    log(`stopping: ${stopReason}`);
    await Promise.allSettled([...lanes.values()].map((l) => l.step).filter(Boolean));
  } finally {
    await shutdown();
  }

  async function shutdown() {
    if (events.length === 0) return;
    const report = buildReport({ runId, startMs, endMs: now(), spentUsd: state.spentUsd, prsOpened: state.prsOpened, stopReason }, events);
    if (dryRun) return;
    if (fatal === 'git-dir-tampered') {
      // The shared git dir can no longer be trusted: no git or gh write at all, the report goes to disk only.
      await fs.promises.writeFile(path.join(wtRoot, `${runId}-report.md`), report);
      log(`git dir tampered: no cleanup or report PR was attempted; the report is in ${wtRoot}`);
      return;
    }
    for (const lane of lanes.values()) {
      if (lane.phase === 'done') continue;
      try {
        if (lane.phase === 'ready' && !lane.pr) await gh.setStatusLabel(lane.number, 'ready');
        else if (lane.pr && lane.dir && fs.existsSync(lane.dir) && await git.isClean(lane.dir)) await git.removeWorktree({ repoDir, dir: lane.dir });
      } catch (e) { log(`#${lane.number} shutdown cleanup: ${e.message}`); }
    }
    await fs.promises.writeFile(path.join(wtRoot, `${runId}-report.md`), report);
    try {
      assertIntact();
      const wt = await git.createWorktree({ repoDir, wtRoot, issueNumber: 'report', baseRef: await resolveBase(), branch: `agent/report-${runId}` });
      await fs.promises.mkdir(path.join(wt.dir, 'docs/runs'), { recursive: true });
      await fs.promises.writeFile(path.join(wt.dir, `docs/runs/${runId}.md`), report);
      assertIntact();
      await git.commitAll(wt.dir, `docs: run report ${runId}`);
      assertIntact();
      await git.push({ dir: wt.dir, branch: wt.branch, sha: await git.headSha(wt.dir) });
      const pr = await gh.createPr({ branch: wt.branch, title: `docs: run report ${runId}`, body: `Morning report for ${runId}.` });
      await gh.createIssue({ title: `Nightly run ${runId}`, body: `${report}\n\nReport PR: #${pr.number}`, labels: ['type:chore'] });
      await git.removeWorktree({ repoDir, dir: wt.dir });
    } catch (e) {
      log(`report publish failed (report is in ${wtRoot}): ${e.message}`);
    }
  }

  return { exitCode: fatal ? 3 : 0, stopReason, state, events, runId };
}

function readOnly(gh, log) {
  const wrapped = { ...gh };
  for (const name of GH_WRITE_METHODS) {
    wrapped[name] = async (...args) => {
      log(`dry-run: would call gh.${name}(${JSON.stringify(args).slice(0, 120)})`);
      return { number: 0, url: '', posted: false };
    };
  }
  return wrapped;
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main(process.argv.slice(2)).then((r) => process.exit(r.exitCode), (e) => {
    process.stderr.write(`${e.stack}\n`);
    process.exit(1);
  });
}
