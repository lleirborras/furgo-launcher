# Driver specification

Precise behavior of the overnight driver described in `implementation-workflow.md`. An implementer should be able to build it from this file alone.

## Constraints

- Node.js ESM (`.mjs`), **zero npm dependencies**, built-in `node:test` for tests. Node is at `~/.local/bin/node`.
- All GitHub access through the `gh` CLI via `child_process`. All agent runs through `claude -p` via `child_process`. Both go through small adapters that take an injectable `exec` function, so tests never touch the network or a model.
- No LLM for anything the driver can do deterministically.
- Pure logic (parsing, scheduling, gate evaluation, stop conditions) lives in modules with no I/O so it is unit-tested.

## Layout

```
scripts/overnight/
  driver.mjs              CLI entry and main loop
  lib/yaml-lite.mjs       tiny YAML subset parser (scalars, inline arrays, block lists, nested one level)
  lib/issue.mjs           parseIssue(body), validateMeta(meta)
  lib/schedule.mjs        selectStartable(...), globsOverlap(a, b)
  lib/gate.mjs            encodeVerdict(v), decodeVerdict(body), evaluateGate(...)
  lib/guardrails.mjs      checkDiff({files, diffText, meta, adrs})
  lib/budget.mjs          createRunState(opts), shouldStop(state, now), recordOutcome(state, outcome)
  lib/gh.mjs              gh adapter (retries, backoff, JSON), injectable exec
  lib/claude.mjs          headless agent runner, injectable exec and clock
  lib/git.mjs             worktree create/remove, patch-id, diff, status
  lib/report.mjs          buildReport(state, events) -> markdown
  prompts/builder.md      prompt template (placeholders in {{double braces}})
  prompts/builder-iteration.md
  prompts/reviewer.md
  prompts/security-reviewer.md
  test/*.test.mjs         one test file per lib module
```

## `lib/yaml-lite.mjs`

Parses only what `agent-meta` blocks use: `key: scalar`, `key: [a, b, 7]`, `key:` followed by `- item` block lists, `# comments`, quoted strings. Scalars: `true`/`false`, integers, strings. Anything else throws `YamlLiteError` with a line number. Tests: each supported form, comments, quotes containing `:` and `#`, rejected forms (anchors, nested maps beyond one list level).

## `lib/issue.mjs`

`parseIssue(body: string) -> { ok: boolean, errors: string[], meta?: Meta, sections?: {goal, acceptance, outOfScope, notes} }`

- Extract the first fenced block whose info string is `agent-meta`. None → error.
- `validateMeta` rules (from `issue-schema.md`):
  - `id` matches `^T-\d{3,}$`; `spec` non-empty string; `requirements` array of `^REQ-[A-Z]+-\d+$` (may be empty only for `area: infra` or `type:spike`, caller passes `allowEmptyRequirements`)
  - `depends_on` array of positive integers, no duplicates
  - `area` in the allowed set (`core, widgets, plugins, media, nav, vehicle, system, design, infra`)
  - `size` in `S|M|L`; `risk` in `low|med|high`; `overnight` boolean; `files_hint` array of strings; `verify` array of at least one string
  - `overnight: true` with `size: L` or `risk: high` → error
- Acceptance section must contain at least one `- [ ]` item; each unchecked item is returned in `sections.acceptance` as an array.

Tests: valid body, missing block, each invalid field, L plus overnight, empty acceptance.

## `lib/schedule.mjs`

`selectStartable({ issues, closedNumbers, inFlight, maxParallel }) -> Issue[]`

Input issue: `{ number, labels: string[], meta, state: 'open'|'closed' }`. Returns issues to start now, in order, up to `maxParallel - inFlight.length`.

An issue is startable when **all** hold:
- open; has label `status:ready` and `overnight`; has none of `needs-human`, `blocked`, `status:in-progress`, `status:in-review`, `status:changes-requested`
- `meta.overnight === true`, `size !== 'L'`, `risk !== 'high'`
- every number in `meta.depends_on` is in `closedNumbers`
- its `area` is not the area of any in-flight issue, and its `files_hint` does not overlap any in-flight issue's `files_hint` (`globsOverlap`)
- it does not overlap an earlier selected issue in this same call

Order: fewer unmet transitive dependents first (issues that unblock the most go first), then lower `meta.id`.

`globsOverlap(a: string[], b: string[]) -> boolean`: two glob lists overlap when any pair share a literal path prefix up to the first wildcard segment (e.g. `app/src/**/home/**` vs `app/src/main/java/x/home/Grid.kt` overlap; `app/src/**/home/**` vs `core/**` do not). Empty list means unknown: overlaps with everything.

`promoteReady({ issues, closedNumbers }) -> number[]`: open issues that parse and validate, have no status label, are not `blocked` or `needs-human`, and whose dependencies are closed. Also returns `toBlock`: issues with an open dependency that lack `blocked`. Tests cover cycles (reported as errors, never started), area conflicts, overlap, ordering, maxParallel arithmetic.

## `lib/gate.mjs`

Verdict marker: `<!-- agent-verdict: {json} -->` where json is `{ role, verdict, patch_id, head_sha }`, followed by readable text.

- `encodeVerdict({ role, verdict, patchId, headSha, summary, findings }) -> string`
- `decodeVerdict(commentBody) -> { role, verdict, patch_id, head_sha } | null` (tolerates extra text, rejects bad JSON and unknown roles)
- `evaluateGate({ comments, botLogin, patchId, requiredRoles = ['reviewer','security-reviewer'] }) -> { state: 'success'|'pending'|'failure', description, latest }`
  - Only comments whose `user.login === botLogin` count. Comments are processed in order; the latest per role wins.
  - Missing role → `pending`; any latest verdict with a different `patch_id` → `pending`; any non-PASS → `failure`; else `success`.

This logic must match `.github/workflows/pr-gate.yml` exactly. Tests include forged comments by another user, stale patch-id, edited order, malformed JSON.

## `lib/guardrails.mjs`

`checkDiff({ files, diffText, meta, acceptedAdrIds }) -> { violations: [{ rule, detail, action }] }` where `action` is `needs-human` or `block`.

Rules from `implementation-workflow.md` §7: protected paths (`.github/`, `.claude/`, `docs/workflow/`, `scripts/`, `*.jks`, `*.keystore`, `.env*`); dependency changes (`gradle/libs.versions.toml`, any added line in `build.gradle*` matching `implementation|api|ksp|kapt|testImplementation(`) when the PR body lacks `ADR-NNNN` for an accepted ADR; diff size beyond 2× the size class (S 150, M 400 lines); more than 5 files outside `files_hint` and test directories; secret patterns (`AKIA[0-9A-Z]{16}`, `-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----`, `ghp_[A-Za-z0-9]{36}`, `gho_`, `sk-[A-Za-z0-9]{20,}`); added `@Ignore`, `@Disabled`, `assumeTrue(false`, `TODO(`, `NotImplementedError`, `TODO:` lines in added code. Tests: one case per rule plus a clean diff.

## `lib/budget.mjs`

`createRunState({ startMs, maxHours, maxPrs, budgetUsd, maxParallel })`.
`shouldStop(state, nowMs) -> { stop: boolean, reason?: string, softDeadline: boolean }`:
- hard stop at `maxHours`; `softDeadline` true in the last 30 minutes (do not start new builders)
- `prsOpened >= maxPrs`; `spentUsd >= budgetUsd`
- circuit breaker: 3 consecutive CI infrastructure failures, 3 consecutive agent crashes/timeouts, or 5 consecutive `needs-human`; the first trip returns `{ pause: 20*60*1000 }` and clears the counters; a second trip stops
- `stopFileExists` flag from the caller

`recordOutcome(state, { kind })` with kinds `merged`, `pr_opened`, `needs_human`, `agent_crash`, `ci_infra_failure`, `ci_failure`, `ok`; `ok`, `merged` reset the relevant consecutive counters. `recordSpend(state, usd)`. After 3 `needs_human` in one run, `state.maxParallel` becomes 1. Tests cover each stop reason and the pause-then-stop path.

## `lib/gh.mjs`

`createGh({ exec, repo, sleep })` returns functions, each calling `gh` with `--repo` and parsing JSON:
`listIssues`, `getIssue`, `listPullRequests`, `getPullRequest`, `getPrDiff(number)`, `getPrFiles(number)`, `listComments(number)`, `addLabels`, `removeLabels`, `setStatusLabel(number, status)` (removes other `status:*` labels), `comment(number, body, { marker })` (skips if a comment with the same marker and body hash exists), `createPr({ branch, title, body })` (returns the existing PR if one exists for the branch), `updateBranch(number)`, `mergePr(number)` (`--squash --delete-branch`), `checks(number)` (parsed `gh pr checks --json`), `rerunFailed(runId)`, `createIssue`, `closeIssue`.
Retry: on exit codes or stderr matching rate limit (`403`, `429`, `secondary rate limit`) or transient network errors, retry up to 5 times with exponential backoff and jitter via the injected `sleep`. Never retry non-idempotent calls unless the call has an idempotency guard (above). Tests use a fake exec that returns canned results and failures.

`waitForChecks(number, { timeoutMs, intervalMs })` is in `driver.mjs` and returns `{ state: 'success'|'failure'|'infra_failure'|'timeout', failedJobs }`; `infra_failure` = a check run with conclusion `cancelled`, `timed_out`, or `startup_failure`, or a failed run whose log tail matches runner-error patterns.

## `lib/claude.mjs`

`runAgent({ role, prompt, cwd, addDirs, allowedTools, timeoutMs, maxBudgetUsd, schemaName, exec, now }) -> { ok, result?, error?, costUsd, durationMs, raw }`

- Spawns `claude -p <prompt> --agent <role> --output-format json --permission-mode dontAsk --allowedTools "<list>" --max-budget-usd <n> --setting-sources project,local --no-session-persistence` with `cwd` set to the worktree, plus `--add-dir` for each extra directory.
- Kills the process group after `timeoutMs`; returns `{ ok: false, error: 'timeout' }`.
- Parses the JSON output; takes the agent's final text; extracts the **last** fenced `json` block or the whole text if it is JSON; validates against the named schema (below). On invalid output the caller may retry once with `prompts/*` plus a reminder; this module does not retry.
- Reads cost from the output JSON when present (field names to be confirmed in the smoke test; code must tolerate absence and report `costUsd: 0` with a warning).
- Role allowlists live in one table in this module:
  - `builder`: `Read Edit Write Glob Grep Bash(./gradlew:*) Bash(git status:*) Bash(git diff:*) Bash(git add:*) Bash(git commit:*) Bash(git log:*) Bash(ls:*) Bash(cat:*) Bash(find:*) Bash(grep:*) Bash(test:*)`
  - `reviewer`, `security-reviewer`: `Read Glob Grep Bash(git diff:*) Bash(git log:*) Bash(git show:*) Bash(./gradlew:*)` (security-reviewer additionally `WebFetch` only when the issue is dependency-related, caller decides)
  - No role gets `gh`, `git push`, `git checkout`, `rm`, `curl`, or `ssh`.

Result schemas (validated by hand, no libraries):
- `builder`: `{ status: 'done'|'needs_human'|'blocked', summary: string, commands: [{cmd, exit, tail}], files_changed: string[], reason?: string }`; `done` requires every command `exit === 0` and at least one command.
- `reviewer` and `security-reviewer`: `{ role, verdict: 'PASS'|'FAIL', findings: [{severity: 'blocker'|'major'|'minor'|'critical'|'high'|'medium'|'low', file, line, requirement, summary, fix}], next_owner }`; `FAIL` requires at least one finding of severity blocker/major (reviewer) or critical/high (security-reviewer); `PASS` must not carry blocker/major/critical/high.

## `lib/git.mjs`

`createWorktree({ repoDir, wtRoot, issueNumber, slug, baseRef })` → `git worktree add <wtRoot>/issue-<n> -b agent/issue-<n>-<slug> <baseRef>`; `removeWorktree`; `patchId(worktreeDir, baseRef)` → `git diff $(git merge-base HEAD baseRef) HEAD | git patch-id --stable`; `diffFiles`; `isClean(dir)`; `push(branch)` (the only git push, to the agent branch, never force except `--force-with-lease` on that same agent branch after a rebase). Tests use a temporary git repo.

## `driver.mjs`

CLI: `node scripts/overnight/driver.mjs --repo owner/name --repo-dir <path> [--max-hours 8] [--max-parallel 1] [--max-prs 25] [--budget-usd N] [--wt-root <dir>] [--bot-login <login>] [--dry-run] [--once] [--auto-merge]`. Without `--auto-merge` a PR that passed the gate and CI is left open (event `ready_to_merge`). Startup refuses (exit 2, `git-dir-unsafe`) when the shared .git has include, url, filter, credential, gpg, core.sshCommand/fsmonitor/hooksPath or extensions.worktreeConfig config, info/attributes, non-sample hooks or a config.worktree, or when `remote.origin.url` or `pushurl` is not github.com/<--repo>.

- `--dry-run`: runs reconcile and scheduling against real GitHub state, prints what it would do, spawns no agents, writes nothing to GitHub.
- `--once`: one pass of the loop, then exit (smoke testing).
- Startup: preflight (`scripts/preflight.sh <repo>` must exit 0), reconcile (§10 of the workflow doc), create run id `run-<YYYYMMDD-HHMM>` from the injected clock.
- Lanes are async functions per issue; the main loop holds a map `issueNumber -> lane state` and advances each tick. A lane exception marks that issue `needs-human` with the error and never crashes the loop.
- The kill switch is a file `STOP` in `--repo-dir`; checked every tick.
- Logging: one line per transition to stdout and to `<wt-root>/<run-id>.log`.
- On exit (any reason), always run shutdown: report, label reset, worktree removal.

## Prompt templates

Each prompt names: the role's agent file, the issue body, spec path, ADRs, design docs, the NFR doc, the exact `verify` commands, the output schema, and the hard rules (no questions, return `needs_human` instead; do not touch protected paths; do not add dependencies). Reviewer prompts receive the diff file path, the file list, and the patch-id; reviewers must verify claims by reading code and running the issue's verify commands, never by trusting the PR text. Templates use `{{placeholders}}` filled by `driver.mjs`.

## Smoke test before first use (human-supervised)

A script `scripts/overnight/smoke.sh` (to write after the driver) runs, in a scratch repo: one headless `claude -p --agent triage` call with the same flags as `runAgent` and prints the raw JSON, to confirm (a) the output shape and cost field, (b) that user-level hooks (rtk, caveman, OMC) do not break headless runs when `--setting-sources project,local` is used, (c) that `--agent` honors the agent's pinned model and tool list, (d) that `dontAsk` plus the allowlist lets `./gradlew` and `git diff` run and denies everything else without hanging.

## Implementation notes (where the built driver differs from this spec)

Built and tested 2026-11-30: 161 unit and scenario tests pass against fakes. Not yet run against real GitHub or a real `claude`.

- A builder result `blocked` is routed to `needs-human`, not the `blocked` label, because the unblock rule would restart it every tick.
- A failed `gh pr update-branch` (conflict) goes to `needs-human`. The builder allowlist has no `git rebase`, so the rebase-conflict iteration in the workflow doc §6 is not automated yet.
- Patch-id: the driver and `pr-gate.yml` both hash `git diff $(git merge-base HEAD origin/<default>) HEAD | git patch-id --stable`, first field. Verified by reading both.
- The driver treats every check in `gh pr checks` as required, not only `ci-ok`. An optional failing check (for example CodeQL) blocks a merge.
- Reconcile reports all agent branches without a PR, not only those older than 24 hours.
- `STOP` stops new work but does not kill running agents; the worst-case wait is the agent timeout (about 45 minutes).
- Cost: the code reads `total_cost_usd` or `cost_usd` and reports 0 with a warning when absent, so the spend cap does not work until the smoke test confirms the field name.
- Defaults chosen without guidance: `--budget-usd` 50; per-agent caps $10 builder, $3 each reviewer.
- The security-reviewer prompt says it has no network; no caller path grants `WebFetch` yet, so dependency CVE checks come back `unverified`.
- Report publishing (a docs-only PR plus a `Nightly run` issue) is only exercised through fakes.
- Exec contract: `exec(cmd, args, {cwd, input, timeoutMs}) -> {code, stdout, stderr, timedOut}`; `git push` refuses any branch not starting with `agent/`.
