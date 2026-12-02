# Preflight checklist

What must be true before the first unattended run. Items marked **you** need the human; the rest are done or automatable. Run `scripts/preflight.sh owner/repo` to re-check the machine items.

Last machine check (2026-11-30, no repository yet): JDK 21, Android SDK (platforms 34–36), adb, emulator, jq, caffeinate, gh authentication, gh API all pass. Three findings below.

## Blockers found

| # | Finding | Fix | Who |
|---|---|---|---|
| 1 | gh token has `repo` but not `workflow` scope | `gh auth refresh -s workflow` (browser step). Without it, pushes that touch `.github/workflows/` are rejected | **you** |
| 2 | No Android Virtual Device defined | Create one: `avdmanager create avd -n api29 -k "system-images;android-29;google_apis;x86_64"` after installing the image with `sdkmanager`, or create it in Android Studio. Only needed for local emulator runs; CI uses its own | **you**, optional |
| 3 | An rtk command-rewriting hook is configured; in auto mode it made some of this session's Bash calls fail classification | Before a run: confirm headless runs are unaffected (the smoke test below uses `--setting-sources project,local`, which skips user-level hooks) or disable the hook for the night | **you** confirm |

Also: the asdf `java` shim has no version set. Use `JAVA_HOME=$(/usr/libexec/java_home -v 21)` for Gradle, or set a version with asdf. The driver's builder runs inherit `JAVA_HOME` from the environment you launch it in.

## Decisions owed before the first night

The builder cannot choose these (new dependencies need an accepted ADR). Recommendation first.

1. **Repository** — a new private repo, or public? Recommend **private** until the first release. Private plans may lack branch protection, CodeQL and dependency review; the driver and the security-reviewer cover the gap. Public gives all of them for free.
2. **applicationId** — for example `com.<you>.launcher`. Cannot change cheaply after release.
3. **minSdk** — recommend 26 (Android 8.0), lower only if a unit you own needs it.
4. **UI toolkit** — recommend the home screen on Views/custom drawing and secondary screens on Compose, decided by a prototype benchmark on your weakest unit. Until the benchmark exists, the bootstrap issue should create a toolkit-neutral module and nothing else.
5. **License** — recommend a decision before the repo is public (GPL, Apache-2.0, or proprietary), since OBD libraries and widget plugin ecosystems care.
6. **Spend limits** — total `--budget-usd` for the night and per-agent caps. Recommend a hard total you are comfortable losing, and a per-builder cap about one tenth of it.
7. **Reviewer identity** — single identity with the label/verdict gate now (recommended for night one), or a second GitHub account or App for real approvals later.
8. **Unit models** — which radios do you own? They define the reference devices and the first hardware adapter.

## Machine setup (automatable)

- [ ] `caffeinate -dimsu` wrapper in the launch command so the Mac does not sleep; power connected; display sleep irrelevant
- [ ] Stable network; Wi-Fi power saving off
- [ ] A dedicated clone directory for the run, separate from any working copy you edit; worktrees under a sibling directory (`../launcher-wt`)
- [ ] `JAVA_HOME` set for JDK 21; `ANDROID_HOME` set to `~/Library/Android/sdk`
- [ ] Disk: at least 20 GB free (717 GB now)
- [ ] `claude` CLI available to the shell the driver runs in, authenticated; version 2.1.332 supports `-p`, `--agent`, `--permission-mode dontAsk`, `--allowedTools`, `--max-budget-usd`, `--setting-sources`

## GitHub setup (after the repo is shared)

Dry-run first; each step prints before it acts.

1. `scripts/preflight.sh owner/repo` — admin rights, visibility, branch protection availability
2. `scripts/gh-bootstrap.sh --repo owner/repo` (dry run), review, then `--apply`: labels, squash-only settings, `AGENT_BOT_LOGIN`, CODEOWNERS owner, branch protection, bootstrap issue
3. Push the repository (agents, docs, `.github/`, scripts). First push to `master` makes `ci-ok` and `agent-gate` report
4. Apply branch protection again if it was skipped because the checks did not exist yet
5. Create the backlog issues from the synthesis output

## Smoke tests (human-supervised, before the first night)

1. `node --test scripts/overnight/test/` — all unit tests pass
2. `scripts/overnight/smoke.sh` — one headless `claude -p --agent triage` call. Confirm: JSON output shape and cost field, user hooks do not break it, the agent's pinned model and tool list are honored, `dontAsk` with the allowlist runs `./gradlew` and `git diff` and denies the rest without hanging
3. `driver.mjs --dry-run --once` against the real repo: reads issues and PRs, prints the plan, writes nothing
4. One supervised issue end to end with `--max-prs 1`: builder, two reviewers, CI, merge. Watch the log live
5. Only then, the unattended run

## Run command (target)

```
caffeinate -dimsu node scripts/overnight/driver.mjs \
  --repo owner/name --repo-dir /path/to/run-clone \
  --max-hours 8 --max-parallel 1 --max-prs 25 --budget-usd <N>   # add --auto-merge only if you want the driver to merge
```

Stop at any time: `touch STOP` in the run clone. The driver finishes in-flight reviews, writes the report, and resets labels.

## Morning after

1. Read the `Nightly run` issue and `docs/runs/<run-id>.md`
2. Triage `needs-human` issues first
3. Spot-check the merged PRs list against the checks they passed
4. Pull `master`, run the app on a unit or emulator
