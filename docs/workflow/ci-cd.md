# CI/CD

What runs on GitHub, what is required to merge, and what is deliberately not in CI. The files are in `.github/workflows/`. Status: written and YAML-validated, **not yet run**; nothing has been pushed.

## Principles

- CI is the judge. An agent claim never replaces a green check.
- **One required check** per concern, so branch protection stays small: `ci-ok` (build and tests) and `agent-gate` (reviewer verdicts, see `implementation-workflow.md` §5).
- Every Android job is skipped, not failed, until a `gradlew` exists, so CI can be turned on before the project does.
- Cost is bounded: the emulator job is the expensive one and runs only on `main` and on PRs labelled `ci:instrumented`.

## Workflows

| File | Trigger | Jobs | Notes |
|---|---|---|---|
| `ci.yml` | PR, push to main | `detect`, `repo-checks`, `android-unit`, `android-instrumented`, `ci-ok` | `ci-ok` aggregates and treats skipped as pass, failure or cancelled as fail. Concurrency cancels superseded runs. |
| `pr-gate.yml` | PR events, comments | `gate` | Sets the `agent-gate` commit status from verdict comments, bound to the PR's patch-id. Needs repo variable `AGENT_BOT_LOGIN`. |
| `nightly.yml` | cron 03:00 UTC, manual | `build`, `report-failure` | Lint, unit tests, debug APK artifact (14 days). Opens a `needs-human` issue on failure. |
| `security.yml` | PR, push, weekly | `dependency-review`, `codeql` | Only on public repositories (both need GitHub Advanced Security when private). The security-reviewer agent is the control otherwise. |
| `dependabot.yml` | weekly | Gradle and Actions updates | PRs go through the same gate. |

### `ci.yml` jobs

- `repo-checks`: `scripts/check-specs.sh` (every requirement has an Acceptance line; IDs unique) and `scripts/check-agents.sh` (agent frontmatter valid). Runs always, seconds.
- `android-unit`: JDK 21 (Temurin), Gradle setup action with its cache, `./gradlew lint testDebugUnitTest assembleDebug`, uploads reports and the debug APK. 30 minute timeout.
- `android-instrumented`: enables KVM on the runner, runs `connectedDebugAndroidTest` on an API 29 x86_64 emulator through `reactivecircus/android-emulator-runner`. 45 minute timeout.
- Static analysis (ktlint or detekt) is not wired yet: the choice needs an ADR. When chosen, add it to `android-unit` so `ci-ok` covers it.

### Action versions

Verified against GitHub releases on 2026-11-30 and pinned to major tags: `actions/checkout@v7`, `actions/setup-java@v6`, `gradle/actions/setup-gradle@v6`, `actions/upload-artifact@v7`, `actions/github-script@v9`, `reactivecircus/android-emulator-runner@v2`, `github/codeql-action@v4`, `actions/dependency-review-action@v5.0.1` (no moving major tag found). Dependabot keeps them current. Pinning to full commit SHAs is stricter and is the better practice for a repo that publishes releases; do it before any public release.

The KVM udev step is the one documented in the emulator-runner README.

## Required checks and branch protection

Applied by `scripts/gh-bootstrap.sh --apply` after the workflows have run once (a check must have reported before it can be required):

- required status checks: `ci-ok`, `agent-gate`, strict (branch must be up to date)
- pull request required, **0** required approvals (see the identity limit in the workflow doc)
- `enforce_admins: true`, linear history, no force pushes, no branch deletion
- repo settings: squash merge only, delete branch on merge, auto-merge off

If the API refuses (private repository on a plan without branch protection), the script says so and the driver enforces the same conditions itself before every merge.

## Secrets and variables

| Name | Kind | Purpose |
|---|---|---|
| `AGENT_BOT_LOGIN` | repository variable | Login the driver's token acts as; the gate trusts only its comments |
| (none else yet) | | CI needs no secrets for debug builds and unit tests |

Later, when releases are signed: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` as repository secrets, used only by a release workflow that runs on tags and never on pull requests. Agents must never touch signing files (protected path).

The gh token on the run machine currently lacks the `workflow` scope; pushing anything under `.github/workflows/` will be rejected until `gh auth refresh -s workflow` is run.

## What is not in CI

- **Performance budgets (NFR-PERF).** Macrobenchmark and frame-timing numbers from an emulator on a shared runner are not trustworthy for weak head units. Budgets are measured on real units, recorded by the tester or the user. CI can only guard cheap proxies later (APK size, method count, a startup test with a generous bound).
- **Hardware checklists** (steering-wheel keys, CAN, OBD with a real adapter, reverse camera): human-run, recorded in `docs/specs/test-plans/`.
- **Screenshot tests**: add once the first UI exists; keep them JVM-based (Paparazzi or Roborazzi style) so they run in `android-unit` without an emulator. Needs an ADR for the dependency.

## Releases (later)

- Version from a tag `vMAJOR.MINOR.PATCH`; `versionCode` from the workflow run number.
- Release workflow on tag: build signed release APK/AAB with R8 and baseline profile, attach to a GitHub Release, include the changelog from squash commit titles.
- Plugin SDK published as a separate artifact with its own semver (NFR-EXT-001).

## Cost and limits

- Linux runners; the emulator job dominates. Check the included minutes of your plan before the first long run and keep `android-instrumented` on `main` only if minutes are scarce.
- Each agent PR runs `android-unit` once per push. Two feedback loops mean up to three runs per issue; the driver counts this in the morning report.
- Concurrency cancels superseded runs on the same ref to save minutes when the driver pushes fix commits.

## Before the first run: checklist

1. Token has the `workflow` scope.
2. Repository created; `AGENT_BOT_LOGIN` variable set.
3. First push to `main` so `ci-ok` and `agent-gate` have reported at least once; then apply branch protection.
4. Issue #1 (bootstrap Android project) completed so `android-unit` actually runs.
5. A dry run of the driver reads the board without writing anything.
