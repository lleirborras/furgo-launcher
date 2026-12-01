import { spawn } from 'node:child_process';

const BUILDER_TOOLS = [
  'Read', 'Edit', 'Write', 'Glob', 'Grep',
  'Bash(./gradlew:*)', 'Bash(git status:*)', 'Bash(git diff:*)', 'Bash(git add:*)',
  'Bash(git commit:*)', 'Bash(git log:*)', 'Bash(ls:*)', 'Bash(cat:*)', 'Bash(find:*)',
  'Bash(grep:*)', 'Bash(test:*)',
];
const REVIEWER_TOOLS = [
  'Read', 'Glob', 'Grep', 'Bash(git diff:*)', 'Bash(git log:*)', 'Bash(git show:*)', 'Bash(./gradlew:*)',
];

export const ROLE_TOOLS = Object.freeze({
  builder: BUILDER_TOOLS,
  reviewer: REVIEWER_TOOLS,
  'security-reviewer': REVIEWER_TOOLS,
});

// Deny rules win over the allowed `git diff/log/show/...` prefixes: these flags write files, run configured programs
// or read outside the repository. The glob form `Bash(git * --flag*)` is the one `claude --help` documents; whether
// Claude Code matches it on a given version is not verified here.
export const DENIED_GIT = Object.freeze([
  'Bash(git * --output*)', 'Bash(git * --ext-diff*)', 'Bash(git * --textconv*)', 'Bash(git * --no-index*)',
  'Bash(git * -c *)', 'Bash(git -c *)', 'Bash(git * --exec-path*)', 'Bash(git --exec-path*)',
]);

const FORBIDDEN = /^Bash\((gh|git push|git checkout|rm|curl|ssh)\b/;

const REVIEW_SEVERITIES = ['blocker', 'major', 'minor', 'critical', 'high', 'medium', 'low'];
const BLOCKING = {
  reviewer: ['blocker', 'major'],
  'security-reviewer': ['critical', 'high'],
};

/** Spawns a process in its own group so a timeout can kill the whole tree. */
export function defaultExec(cmd, args, { cwd, input, timeoutMs, env } = {}) {
  return new Promise((resolve) => {
    const child = spawn(cmd, args, {
      cwd,
      env: env ?? process.env,
      detached: true,
      stdio: [input === undefined ? 'ignore' : 'pipe', 'pipe', 'pipe'],
    });
    let stdout = '';
    let stderr = '';
    let timedOut = false;
    let timer;
    if (timeoutMs) {
      timer = setTimeout(() => {
        timedOut = true;
        try { process.kill(-child.pid, 'SIGKILL'); } catch { /* already gone */ }
      }, timeoutMs);
    }
    child.stdout.setEncoding('utf8');
    child.stderr.setEncoding('utf8');
    child.stdout.on('data', (d) => { stdout += d; });
    child.stderr.on('data', (d) => { stderr += d; });
    child.on('error', (e) => {
      clearTimeout(timer);
      resolve({ code: -1, stdout, stderr: stderr + String(e), timedOut });
    });
    child.on('close', (code) => {
      clearTimeout(timer);
      resolve({ code: code ?? -1, stdout, stderr, timedOut });
    });
    if (input !== undefined) child.stdin.end(input);
  });
}

export function validateResult(schemaName, r) {
  const errors = [];
  if (r === null || typeof r !== 'object' || Array.isArray(r)) return ['result is not an object'];
  const isStr = (v) => typeof v === 'string';
  if (schemaName === 'builder') {
    if (!['done', 'needs_human', 'blocked'].includes(r.status)) errors.push('status must be done|needs_human|blocked');
    if (!isStr(r.summary)) errors.push('summary must be a string');
    if (!Array.isArray(r.files_changed) || !r.files_changed.every(isStr)) errors.push('files_changed must be string[]');
    if ('reason' in r && !isStr(r.reason)) errors.push('reason must be a string');
    if (!Array.isArray(r.commands)) {
      errors.push('commands must be an array');
    } else {
      r.commands.forEach((c, i) => {
        if (!c || !isStr(c.cmd) || typeof c.exit !== 'number' || !isStr(c.tail)) {
          errors.push(`commands[${i}] needs cmd:string, exit:number, tail:string`);
        }
      });
      if (r.status === 'done') {
        if (r.commands.length === 0) errors.push('done requires at least one command');
        if (r.commands.some((c) => c && c.exit !== 0)) errors.push('done requires every command exit 0');
      }
    }
    return errors;
  }
  if (!BLOCKING[schemaName]) return [`unknown schema ${schemaName}`];
  if (r.role !== schemaName) errors.push(`role must be ${schemaName}`);
  if (!['PASS', 'FAIL'].includes(r.verdict)) errors.push('verdict must be PASS|FAIL');
  if (!isStr(r.next_owner)) errors.push('next_owner must be a string');
  if (!Array.isArray(r.findings)) {
    errors.push('findings must be an array');
    return errors;
  }
  r.findings.forEach((f, i) => {
    if (!f || !REVIEW_SEVERITIES.includes(f.severity)) errors.push(`findings[${i}].severity invalid`);
    else if (!isStr(f.file) || !isStr(f.requirement) || !isStr(f.summary) || !isStr(f.fix)) {
      errors.push(`findings[${i}] needs file, requirement, summary, fix strings`);
    }
    if (f && !(f.line === null || typeof f.line === 'number' || isStr(f.line))) errors.push(`findings[${i}].line invalid`);
  });
  const allBlocking = new Set([...BLOCKING.reviewer, ...BLOCKING['security-reviewer']]);
  const sev = r.findings.map((f) => f?.severity);
  if (r.verdict === 'PASS' && sev.some((s) => allBlocking.has(s))) errors.push('PASS must not carry blocker/major/critical/high findings');
  if (r.verdict === 'FAIL' && !sev.some((s) => BLOCKING[schemaName].includes(s))) {
    errors.push(`FAIL requires a ${BLOCKING[schemaName].join('/')} finding`);
  }
  return errors;
}

/** Returns the parsed object from the whole text or its last ```json fence, or null. */
export function extractJson(text) {
  const t = String(text ?? '').trim();
  try {
    const v = JSON.parse(t);
    if (v && typeof v === 'object') return v;
  } catch { /* fall through to fences */ }
  const fences = [...t.matchAll(/```json\s*\n([\s\S]*?)```/g)];
  if (fences.length === 0) return null;
  try { return JSON.parse(fences[fences.length - 1][1]); } catch { return null; }
}

export async function runAgent({
  role, prompt, cwd, addDirs = [], allowedTools, timeoutMs, maxBudgetUsd,
  schemaName = role, exec = defaultExec, now = Date.now,
}) {
  const tools = allowedTools ?? ROLE_TOOLS[role];
  if (!tools) return fail(`unknown role ${role}`, 0);
  const bad = tools.find((t) => FORBIDDEN.test(t));
  if (bad) return fail(`forbidden tool ${bad}`, 0);

  const args = [
    '-p', prompt,
    '--agent', role,
    '--output-format', 'json',
    '--permission-mode', 'dontAsk',
    '--allowedTools', tools.join(' '),
    '--disallowedTools', DENIED_GIT.join(' '),
  ];
  if (maxBudgetUsd !== undefined) args.push('--max-budget-usd', String(maxBudgetUsd));
  args.push('--setting-sources', 'project,local', '--no-session-persistence');
  for (const d of addDirs) args.push('--add-dir', d);

  const start = now();
  const out = await exec('claude', args, { cwd, timeoutMs });
  const durationMs = now() - start;
  const raw = out.stdout ?? '';
  const warnings = [];

  const base = { costUsd: 0, durationMs, raw, warnings };
  if (out.timedOut) return { ok: false, error: 'timeout', ...base };
  let envelope = null;
  try { envelope = JSON.parse(raw); } catch { /* handled below */ }
  if (envelope && typeof envelope === 'object') {
    const cost = envelope.total_cost_usd ?? envelope.cost_usd;
    if (typeof cost === 'number') base.costUsd = cost;
    else warnings.push('cost field absent in claude output');
  }
  if (out.code !== 0) return { ok: false, error: `exit ${out.code}: ${(out.stderr ?? '').slice(-300)}`, ...base };
  if (!envelope) return { ok: false, error: 'invalid_output: stdout is not JSON', ...base };
  if (envelope.is_error) return { ok: false, error: `agent_error: ${String(envelope.result ?? envelope.subtype ?? '').slice(0, 300)}`, ...base };

  const result = extractJson(envelope.result);
  if (!result) return { ok: false, error: 'invalid_output: no JSON in final text', ...base };
  const errors = validateResult(schemaName, result);
  if (errors.length) return { ok: false, error: `invalid_output: ${errors.join('; ')}`, result, ...base };
  return { ok: true, result, ...base };

  function fail(error, ms) {
    return { ok: false, error, costUsd: 0, durationMs: ms, raw: '', warnings: [] };
  }
}
