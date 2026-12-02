# Implementation workflow

How agents turn the backlog into merged code using GitHub issues and pull requests, with CI as the judge, for hours without a human.

Status: design, 2026-11-30. Nothing here has run yet. The precise driver behavior is in `orchestrator-spec.md`; the CI side is in `ci-cd.md`; what a human must do first is in `preflight-checklist.md`.

## 1. System at a glance

```
                      GitHub (system of record)
   issues = tasks · PRs = changes · labels = state · comments = verdicts · CI = judge
        ^                          ^                         ^
        | gh (all writes)         | push branches           | status checks
        |                          |                         |
   ┌────┴──────────────────────────┴───────────┐        ┌────┴─────┐
   │ driver (Node script, no LLM)              │        │ Actions  │
   │ picks issue → worktree → runs agents      │        │ ci-ok    │
   │ posts verdicts, labels, merges, reports   │        │ agent-   │
   └───┬───────────────┬───────────────┬───────┘        │ gate     │
       │ claude -p     │ claude -p     │ claude -p      └──────────┘
   ┌───▼────┐     ┌────▼─────┐   ┌─────▼──────────┐
   │builder │     │ reviewer │   │security-reviewer│   (headless, one task each,
   └────────┘     └──────────┘   └────────────────┘    own worktree, own process)
```

Three rules hold the design together:

1. **GitHub is the only memory.** The driver keeps no state that cannot be rebuilt from labels, issue bodies, PRs and comments. A crash, a reboot, or a new session resumes by reading GitHub.
2. **Agents never write to GitHub.** Each agent returns a structured result. The driver does every `gh` write. That gives one audit point, one retry policy, and no agent that can approve its own work.
3. **Agents never ask questions overnight.** If they cannot proceed they return `needs_human` with a reason, and the driver labels the issue and moves on.

## 2. Why a driver script and not a Workflow script or GitHub Actions agents

| Option | Good | Bad |
|---|---|---|
| **Driver script (chosen)**: Node, runs under `caffeinate`, spawns headless `claude -p --agent <role>` per task | Deterministic; cheap polling (no LLM for `gh` calls); each agent is a separate process so one crash is isolated; restartable from GitHub state; testable without any model | We must write and test it; permission and hook behavior of headless runs must be verified |
| Workflow script inside a Claude Code session | Built-in parallelism and progress UI; good for research and synthesis | Workflow scripts have no shell or filesystem access, so every `gh` call would be an agent call; resume is same-session only; one long interactive session is a single point of failure |
| `claude-code-action` in GitHub Actions | No laptop needed; native GitHub identity | Needs an API key secret and Actions minutes for hours of work; weaker control over cross-issue scheduling; harder to keep a serialized merge queue |

The Workflow tool stays in use for research and backlog synthesis. The driver runs implementation. The design keeps agents behind a small `runAgent()` function, so a later move to `claude-code-action` changes one module, not the workflow.

## 3. Issue lifecycle

State lives in labels. Exactly one `status:*` label per open issue.

| State | Label | Entered when | Left when |
|---|---|---|---|
| Ready | `status:ready` | Issue passes schema validation and all `depends_on` are closed (set by the driver) | Driver picks it |
| In progress | `status:in-progress` | Driver creates the worktree | Builder returns and PR opens |
| In review | `status:in-review` | PR opened or updated | Both verdicts arrive |
| Changes requested | `status:changes-requested` | Any reviewer verdict is FAIL | Builder pushes a fix → back to in review |
| Merged | closed | PR merged (`Closes #n`) | — |
| Blocked | `blocked` | A dependency is open, or the driver cannot proceed for a fact outside the issue | Dependency closed |
| Needs human | `needs-human` | Agent returned `needs_human`, loop cap reached, protected path touched, schema invalid | A human removes it |

The driver is the only writer of `status:*`, `blocked`, `gate:*`, and `needs-human` during a run.

## 4. The loop

Per run: `driver --repo owner/name --max-hours 8 --max-parallel 1 --max-prs 25 --budget-usd N [--auto-merge]`.

```
startup
  preflight checks; reconcile (see §10); load labels; open run journal
loop until a stop condition (§8)
  1. refresh GitHub state: issues, open PRs, check runs
  2. promote: for each open issue with deps closed and valid schema → status:ready
  3. advance in-flight work (each in its own async lane, up to max-parallel):
       ready      → start builder
       in-review  → run reviewers (if no verdict for current patch-id)
       FAIL       → start builder iteration (max 2 per issue)
       both PASS + checks green → enqueue for merge
  4. merge queue: one PR at a time (§6)
  5. sleep with backoff, repeat
shutdown
  write run report (§9), reset orphaned labels, remove worktrees
```

### 4.1 Builder lane

1. Create worktree `../launcher-wt/issue-<n>` on branch `agent/issue-<n>-<slug>` from the current `master`.
2. Run the builder headless with the issue body, the spec file, relevant ADRs and design docs named in the prompt, and the rules from `.claude/agents/builder.md`.
3. Builder implements, writes unit tests, runs the issue's `verify` commands, commits, and returns a JSON result (`done` / `needs_human` / `blocked`) with real command output tails.
4. Driver re-runs the `verify` commands itself in the worktree. A builder claim without a green re-run is a failure.
5. Driver checks the diff against guardrails (§7). Violation → `needs-human`, no PR.
6. Driver pushes the branch and opens the PR from the template (`Closes #n`, requirement IDs, verification output).
7. Label → `status:in-review`.

### 4.2 Review lane

Triggered whenever the PR has no verdict for its current **patch-id** (the stable hash of the PR's own diff; a rebase onto a newer `master` keeps it, a code change does not).

1. Driver writes the PR diff and file list to files in a scratch directory.
2. `reviewer` and `security-reviewer` run **in parallel**, read-only, each with the diff, the issue, the spec and the NFR doc, and each returns a verdict JSON.
3. Driver posts one comment per verdict with a hidden machine marker bound to the patch-id (§5), and applies `gate:review-pass` / `gate:security-pass` on PASS.
4. Any FAIL: driver posts findings as one readable comment, sets `status:changes-requested`.

### 4.3 Feedback loop

On FAIL, the driver builds a **feedback packet** (the findings, grouped by severity, each with file, line, requirement ID and the reviewer's suggested fix) and starts a builder iteration in the **same worktree**, so context from the first attempt is on disk. The builder fixes only what the findings name. Then CI runs, the patch-id changes, and both reviewers run again.

Caps: **2 feedback loops per issue.** After the second FAIL, or if two consecutive loops return the same blocker, the driver labels `needs-human`, leaves the PR open as a draft with a summary comment, and moves on. After 3 `needs-human` outcomes in one run, parallelism drops to 1 for the rest of the run (something systematic is wrong).

### 4.4 Parallelism

- Up to `max-parallel` builders (default 1; merging is left to a human unless `--auto-merge` is given), each in its own worktree.
- Never two builders in the same `area`, and never two whose `files_hint` globs overlap.
- Reviewers run concurrently with builders; they are read-only.
- Merges are serialized (§6).

## 5. Approval gate

One GitHub identity cannot approve its own PR, and the driver acts as one identity. So approval is a **status check**, not a GitHub review:

- Verdict comment format (posted by the driver as the bot login):

  ```
  <!-- agent-verdict: {"role":"reviewer","verdict":"PASS","patch_id":"<hash>","head_sha":"<sha>"} -->
  **reviewer: PASS** — summary and findings in plain text here
  ```

- `.github/workflows/pr-gate.yml` computes the patch-id of the PR diff itself, takes the **latest** verdict per role from comments by `vars.AGENT_BOT_LOGIN`, and sets the commit status `agent-gate`:
  - `success`: both roles PASS and both patch-ids match the PR's current diff
  - `pending`: a verdict is missing or for an older diff
  - `failure`: any FAIL
- Branch protection requires `ci-ok` and `agent-gate`, linear history, no force pushes, `enforce_admins: true`, and a PR, with zero required human approvals.
- **Trust limit, stated plainly:** anyone who can post comments as the bot login can forge a verdict. The control is that the token lives only on the run machine. For real separation, use a second GitHub account or a GitHub App as the reviewer identity and require its approval; the gate then becomes redundant defense. Recommended later, not required for the first night.
- **If branch protection is unavailable** (private repository on a plan without it), the driver enforces the same conditions before every merge by querying statuses and refuses otherwise.

## 6. Merge queue

One PR merges at a time:

1. Candidate = PR with `gate:review-pass`, `gate:security-pass`, green `ci-ok`, `agent-gate = success`, oldest first.
2. If behind `master`: `gh pr update-branch`; wait for CI. Patch-id is unchanged, so verdicts stay valid. If the update conflicts, the builder gets a rebase-conflict iteration (counts toward the loop cap, and a changed patch-id means new review).
3. `gh pr merge --squash --delete-branch`.
4. Poll until merged; then close issue if still open; promote dependents to `status:ready`.
5. Remaining open PRs are now behind `master`; they update on their turn.

Squash-only keeps history linear and each PR one revertable commit.

## 7. Guardrails

Checked by the driver on every PR diff, not trusted to agents.

| Guardrail | Action on violation |
|---|---|
| Protected paths: `.github/`, `.claude/`, `docs/workflow/`, `scripts/`, signing files, `*.jks`, `*.keystore`, any file named `.env*` | `needs-human`, no merge |
| Any change to a build or supply-chain file: `*.gradle`, `*.gradle.kts`, `*.versions.toml`, `verification-metadata.xml`, `gradle.properties`, `gradle/wrapper/**`, `gradlew*`, `buildSrc/**`, `build-logic/**`, `.gitattributes`, `.gitmodules`, `tools/**`, `local.properties`, lint, R8, detekt and ktlint configs, `gradle-daemon-jvm.properties`, or a committed binary or key file (jar, aar, so, keystore, p12 and similar). Matching is case-insensitive and uses unquoted names (`git diff -z`). The regex `ALWAYS_HUMAN_FILE` in `scripts/overnight/lib/guardrails.mjs` is the source of truth; it also covers `.editorconfig`, `*.main.kts`, `consumer-rules.pro`, `*proguard*.pro` and archive and bytecode extensions. Binary files, over 20000 changed lines, over 5 MiB of changed blobs, or over 1000 files go to `needs-human` before the diff is read. Fails closed whatever ADR is cited; line-matching on build scripts was tried and abandoned (ADR-0012) | `needs-human` |
| Diff larger than 2× the issue's size class | Block; ask the builder to split via `needs_human` |
| Files outside `files_hint` and tests | Warn in the PR; if more than 5 files, `needs-human` |
| Any secret pattern in the diff (token, key block) | Block, `needs-human`, never push |
| Skipped or disabled tests, `TODO` placeholders, stub branches in the diff | Reviewer FAIL (also grepped by the driver) |
| Force-push, history rewrite, deleting remote branches other than the agent's own | Never done by the driver; agents have no `gh` access |

Agent permissions: each headless run uses `--permission-mode dontAsk` with an explicit `--allowedTools` allowlist per role (builder: edit, `./gradlew`, `git` in its worktree; reviewers: read, `git diff`, build/test only). No agent gets `gh`. Web access only for researcher-class agents, never in the implementation loop.

## 8. Budgets and stop conditions

The run stops cleanly (finish in-flight reviews, write the report) when **any** of these hits:

- wall clock `max-hours` reached (default 8; a soft deadline 30 minutes before stops starting new builders)
- `max-prs` merged or opened (default 25)
- spend reaches `budget-usd` (sum of per-agent `--max-budget-usd`, tracked from each JSON result)
- no ready, overnight-eligible issue and nothing in flight
- **circuit breaker:** 3 consecutive CI infrastructure failures (runner errors, not test failures), 3 consecutive agent process crashes or timeouts, or 5 `needs-human` outcomes in a row → pause 20 minutes once, then stop
- file `STOP` exists at the repo root of the run directory (the human's kill switch)

Per-agent limits: a wall-clock timeout (builder 45 minutes, reviewer 15 minutes), a `--max-budget-usd`, and one retry on process crash or malformed output.

## 9. Observability and the morning report

- Console log with one line per transition: `#12 ready → in-progress`, `#12 PR #31 opened`, `#31 reviewer FAIL (2 major)`.
- `docs/runs/<run-id>.md`, committed in a final docs-only PR (the only direct write the driver makes to the repo): issues attempted, merged, needs-human with reasons, loop counts, spend, CI minutes, time per issue, and a short list of "what to look at first".
- A GitHub issue `Nightly run <date>` linking the report, labelled `type:chore`, as the notification surface.

## 10. Recovery and idempotency

On startup (and after any crash) the driver **reconciles** before doing anything:

- Issue labelled `status:in-progress` with no open PR and no live worktree owned by this run → reset to `status:ready`, delete the stale worktree.
- Issue labelled `status:in-review` with an open PR → resume the review lane for that PR.
- PR whose latest verdict patch-id differs from its current diff → treat as unreviewed.
- Agent branches (`agent/issue-*`) with no PR and older than 24 h → report, do not delete.

Every write is safe to repeat: labels are set to a target state, comments carry a marker so duplicates are detected, `gh pr create` checks for an existing PR for the branch first.

## 11. CI interaction

- The driver waits on `gh pr checks` with a timeout (30 minutes), polling every 30 to 60 seconds with exponential backoff on API 403 or 429.
- A failed job is retried once (`gh run rerun --failed`). A second failure is a real failure and feeds the feedback loop with the failing job's log tail.
- Details of jobs, required checks, caching and cost are in `ci-cd.md`.

## 12. Failure modes

| Failure | What happens |
|---|---|
| Agent returns malformed JSON | One retry with a stricter prompt; then `needs-human` |
| Agent edits outside its worktree | Run uses a per-worktree `--add-dir` only; a post-run `git status` of the main checkout must be clean, else stop the run |
| Build toolchain breaks (JDK, SDK) | First two builds fail the same way → circuit breaker; report points at preflight |
| GitHub rate limit | Backoff, lower polling rate; stop if blocked longer than 30 minutes |
| Laptop sleeps or loses network | `caffeinate` prevents sleep; on reconnect the loop continues; per-agent timeouts clean stuck children |
| Two PRs conflict | Serialized merges; the second gets a conflict iteration |
| Reviewer disagrees forever with builder | Loop cap, `needs-human` |
| A bad PR merges | Single squash commit; revert PR labelled `type:bug`; the report lists every merge with its checks |
| Hook or permission prompt blocks a headless call | Preflight smoke test must pass; otherwise the run does not start |

## 13. What is eligible overnight

Only issues with `overnight: true` (see `issue-schema.md`). In practice, work that the JVM, Robolectric and an emulator can verify: pure logic, data models, settings storage, widget host plumbing with fake providers, plugin SDK contracts, the OBD protocol layer against a recorded ELM327 transcript, CAN decoding against recorded frames, token and theme code, screenshot tests. Not overnight: real hardware, benchmarks on a real head unit, steering-wheel keys on a real MCU, anything needing a stack or product decision, and the Compose-versus-Views prototype comparison.

## 14. Backlog flow before the first night

1. Research and synthesis (Workflow tool) produce specs and the ADR proposals.
2. A human accepts the stack ADRs (applicationId, minSdk, UI toolkit, dependency list).
3. The analyst agent emits the backlog as issues in `issue-schema.md` form; `scripts/gh-bootstrap.sh --apply` creates labels, settings, protection and issue #1 (bootstrap).
4. Issue #1 is done first and by a human-supervised run: JDK, Gradle wrapper, empty module, green CI.
5. Only then is the driver started for the overnight set.

## 15. Open decisions for the human

Listed with a recommendation in `preflight-checklist.md`.
