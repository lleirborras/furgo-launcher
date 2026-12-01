# Lane isolation for the overnight driver

Status: proposed (architect, 2026-11-30). Needs owner answers to the open questions at the end before implementation starts. Applies to `scripts/overnight/driver.mjs`, `lib/claude.mjs`, `lib/git.mjs` and `docs/workflow/orchestrator-spec.md`.

## 1. Problem

Builder and reviewer `claude -p` sessions run on the owner's Mac. The builder has `Write` and `Bash(./gradlew:*)`. Both roles can reach the host home: `~/.gradle`, ssh keys, the `gh` token and the user's hooks. Reviews found five concrete holes:

| # | Finding |
|---|---------|
| F1 | Builder-written build scripts run (through `./gradlew`) before the driver's guard ever sees the diff. |
| F2 | Build code can write `~/.gradle/init.d/*.gradle`, which persists and runs in every later Gradle build on the host. |
| F3 | Gitignored files, such as `local.properties` and `.claude/settings.local.json`, are never in the diff but steer verify and the agent itself. |
| F4 | Symlinks in the worktree or in the diff can point outside the tree. |
| F5 | Verify commands come from the issue and run through `bash -lc`, so they can run repository scripts. |

Any `./gradlew` call executes code that the builder wrote. The guard cannot fix that, because the builder needs Gradle to work. The answer is a boundary: every process that runs untrusted code runs in a container that holds nothing worth stealing and can reach almost nothing.

## 2. Decisions

1. **One container per role step, never shared across a trust boundary.** A lane uses three kinds of container:
   - builder: writes code;
   - verify: runs the issue's Gradle checks on the guarded commit;
   - review: both reviewers, on the guarded commit.

   Each starts from a fresh checkout. Builder and verify get a fresh Gradle home. Only the builder's Gradle home outlives one container: it persists across that lane's builder steps and is deleted when the lane ends.

   Reviewers do not run Gradle. They read the code and the verify container's output (logs and test reports, copied out as data). The review container therefore runs no builder-written code. This changes `orchestrator-spec.md`, which today tells reviewers to re-run the verify commands.
2. **No host repository or worktree is mounted.** This departs from "worktree mounted rw" in the brief, on purpose. A git worktree's `.git` is a pointer into the main repository's `.git/worktrees/`. If the container cannot see the main `.git`, git does not work inside it. If it can, lane code can write hooks or config (`core.hooksPath`, `core.fsmonitor`, a `pre-push` hook) that the host driver then executes when it runs `git status`, `git diff` or `git push`. Instead, code moves only as git bundles. The host writes a bundle of the base commit. The container clones it into a private volume. When the builder finishes, the driver copies a bundle out with `docker cp`. The host imports it into its own repository with object checks and then runs the guard, patch-id and push from refs. The host never runs git in a directory that the container wrote.
3. **The Anthropic key never enters a lane container.** A gateway container holds the real key. Lane containers get `ANTHROPIC_BASE_URL` pointing at the gateway and a per-lane dummy key. The gateway checks the dummy key, then always overwrites the auth headers with the real key before forwarding to `api.anthropic.com`. If lane code reads every environment variable and every file in the container, it gets nothing that works outside the lane network.
4. **Lane containers have no route to the internet.** They sit on a per-lane Docker `--internal` network whose only other member is the gateway. Gradle in a lane runs from a pre-seeded, read-only dependency cache and has no network at all. A build that needs a dependency not in the cache fails. That case already needs a human (ADR-0012: dependency changes are never unattended).
5. **Verify is a precondition, CI is the gate.** In-container verify decides whether the driver opens a PR. It still runs builder-written (guarded) build code, so its result is advisory. Merge requires GitHub Actions CI and the reviewer gate, as today. Emulator and instrumented tests stay in GitHub Actions only.
6. **Verify commands are parsed, not shelled.** Section 8 defines three kinds:
   - `./gradlew` entries run as an argv through `docker exec` in the verify container, with no shell.
   - `test -s|-d|-f` and `grep -q` entries are evaluated by the driver itself against the imported commit's tree, read with `git cat-file`. Nothing runs.
   - Every other form, such as `tools/*.sh`, sends the issue to `needs-human`.
7. **The image is built by the owner, pinned, and checked by the driver.** The driver refuses to start if the local image ID differs from the committed lock file.
8. **The architecture of the image is linux/amd64 under Rosetta until measured otherwise.** Section 4 gives the reasons and the alternative.

### Departures from the brief

- No worktree is mounted. Code moves as git bundles, and lanes work in Docker volumes (decision 2).
- The Anthropic key is held by a gateway, not injected as a container env var (decision 3).
- Gradle in a lane has no network. It runs from a pre-seeded read-only cache. Gradle egress exists only in the seed job (decision 4).
- Verify runs in its own container, not in the builder's container (decision 1). The builder's container ran unguarded code. A verify that ran there could be steered by what that code left behind.
- The Gradle daemon is reused within a container (the builder's agent calls and retry), not across the lane's role steps.
- The image is pinned by local image ID, not a registry digest, because nothing is pushed to a registry. The base images are pinned by registry digest.
- Reviewers no longer run `./gradlew` (decision 1).

## 3. Research findings

Labels: `official` means a vendor document or artifact, `web` means a third-party source, `unverified` means not yet confirmed by a source or a test on this Mac.

| Finding | Label | Source |
|---|---|---|
| AGP 9.5.3 exists on Google Maven. Its aapt2 artifact is `com.android.tools.build:aapt2:9.5.3-16666295`. | official | `dl.google.com/dl/android/maven2/com/android/tools/build/aapt2/maven-metadata.xml` |
| The `linux` classifier jar of that aapt2 exists. The `linux-aarch64` and `linux-arm64` classifiers return 404. This was a direct fetch of three names, not a full listing. | official | same Maven directory |
| Google ships no Linux arm64 aapt2. AGP 9 fetches aapt2 from Maven, not from the SDK. Arm64 builds exist only from Debian (AOSP 14, limited to API 34 resources) and community rebuilds such as Commit451. | web | github.com/Commit451/android-arm-build-tools, github.com/jagones84/android-arm64-devkit-skill |
| `android.aapt2FromMavenOverride` may be ignored in recent AGP. Sources disagree. | web, unverified | same |
| Docker Desktop runs amd64 containers on Apple Silicon through Rosetta. Rosetta has been GA since Desktop 4.25. Docker says performance is "nearly on par with native". | web (vendor blog) | docker.com/blog/docker-desktop-4-25 |
| Rosetta does not support AVX. | web | github.com/docker/roadmap/issues/384 |
| Docker Desktop can filter container egress through a PAC file ("air-gapped containers"). This needs a Docker Business subscription, Settings Management and `transparentPorts`. Docker states that "advanced users might bypass restrictions". | official | docs.docker.com/enterprise/security/hardened-desktop/air-gapped-containers/ |
| Docker Sandboxes (`sbx`) has a deny-by-default domain allow-list for coding agents. Its CLI syntax differs between sources. | web, unverified | guidebook.devops.uis.cam.ac.uk/tutorials/using-docker-sbx-for-claude-code/ |
| Gradle `GRADLE_RO_DEP_CACHE` points to a directory that contains `modules-2`. It is read without locking. Missing entries go to the writable cache. Do not copy `*.lock` or `gc.properties` into it. It is incubating. Its behaviour with `--offline` is not documented. | official | docs.gradle.org/current/userguide/dependency_caching.html |
| Gradle ignores `HTTPS_PROXY`. It reads JVM system properties such as `systemProp.https.proxyHost`. | unverified (recalled, not fetched) | |
| Docker Desktop shares `/Users`, `/Volumes`, `/private`, `/tmp` and `/var/folders` with its VM by default. | unverified (recalled) | check Settings > Resources > File sharing on this Mac |
| `--dns 127.0.0.1` on a user-defined network stops the embedded DNS from resolving external names. `--internal` networks cannot reach `host.docker.internal`. `docker cp` copies a symlink as a link and does not follow it. `--tmpfs` defaults to `noexec`. | unverified | all four are smoke-test or spike items (section 13) |
| Managed settings keys `permissions.disableBypassPermissionsMode` | official | code.claude.com/docs/en/devcontainer |
| Managed settings key `enableAllProjectMcpServers` | unverified | `--strict-mcp-config` is the official control and is used as well |
| Claude Code supports `ANTHROPIC_BASE_URL` (gateway), `ANTHROPIC_API_KEY` (sent as `X-Api-Key`, always used in `-p` mode), `CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC`, `DISABLE_UPDATES` and `DISABLE_TELEMETRY`. | official | code.claude.com/docs/en/env-vars |
| `CLAUDE_CODE_SUBPROCESS_ENV_SCRUB=1` removes credentials from Bash, hook and MCP subprocess environments. On Linux it also puts Bash in a PID namespace so `/proc` of other processes is hidden. Whether that namespace works under `--cap-drop=ALL` and Docker's default seccomp is not known. | official (feature), unverified (in this container) | code.claude.com/docs/en/env-vars |
| Claude Code reads `/etc/claude-code/managed-settings.json` on Linux at the highest precedence. | official | code.claude.com/docs/en/devcontainer |
| `--tools` limits which built-in tools exist in the session. `--allowedTools` only pre-approves tools. | official | code.claude.com/docs/en/cli-reference |
| The reference devcontainer firewall (`init-firewall.sh`) needs `NET_ADMIN` and `NET_RAW`. That conflicts with `--cap-drop=ALL`, so it is not used here. | official | code.claude.com/docs/en/devcontainer |
| CVE-2025-9074: containers on Docker Desktop for macOS and Windows before 4.44.3 could reach the Engine API at `192.168.65.7:2375` without a socket mount. Enhanced Container Isolation does not stop it. | web (multiple advisories) | nvd.nist.gov/vuln/detail/CVE-2025-9074, theregister.com/2025/08/26/docker_desktop_bug/ |

## 4. Image architecture

The two options, with linux/amd64 under Rosetta (option A) chosen for the first nights:

- **A. Full linux/amd64 image under Rosetta.** It uses the official aapt2 and SDK binaries, the same as CI on `ubuntu-latest`, and has the fewest moving parts. Cost: the JVM itself runs translated. The slowdown is not measured on this Mac.
- **B. linux/arm64 image with a native JVM. Only aapt2 runs translated.** Rosetta is registered VM-wide through binfmt, so an x86-64 ELF can run inside an arm64 container. This needs `libc6:amd64` (multiarch) in the image. It is probably faster, because only aapt2 is translated. Unverified: AGP 9.5.3 resolving the `linux` classifier on an aarch64 JVM, the binfmt handler working under `no-new-privileges`, and aapt2's dynamic dependencies. Switch to B only after the spike in section 13 passes and the tester records both timings.
- **Rejected: community arm64 aapt2 builds.** They are an unsigned third-party binary in the build path. Debian's build cannot parse resources above API 34, and this project compiles against API 36.

The Dockerfile takes `TARGETPLATFORM`, so moving from A to B changes the base image platform and one apt line. The rest of this document does not change.

## 5. Components

```
host (macOS, owner account)                       Docker Desktop VM
-------------------------------------------       -----------------------------------------------------
driver.mjs  (gh, git push, guard, bundles)        furgo-gateway      networks: bridge + every lane net
  |  docker CLI only                                 holds real key (stdin), forwards to api.anthropic.com
  |                                                 furgo-<run>-<n>-builder   net: furgo-lane-<run>-<n> (internal)
  |                                                 furgo-<run>-<n>-verify    same net
  |                                                 furgo-<run>-<n>-review    same net
  |                                                 furgo-seed-<key>          net: furgo-seed (internal) + gateway CONNECT allow-list
  +-- <wt-root>/<run>/in/issue-<n>/  (host-written, mounted read-only into lane containers)
```

What stays on the host: `driver.mjs` and all of its pure logic; every `gh` call; every `git fetch`, bundle creation, bundle import, guard, patch-id and `git push`; the run log and report; reading the API key from the macOS Keychain once at start; and the report worktree, which holds only driver-written content. Nothing on the host executes a file that a container produced. The bundle is read only by `git bundle verify` and `git fetch` with object checks.

## 6. Image

`scripts/overnight/image/Dockerfile`, built by `scripts/overnight/image/build.sh`:

- Base: `eclipse-temurin:21-jdk-noble@sha256:<index digest>`, pinned by digest and passed `--platform`.
- apt from `snapshot.ubuntu.com` at a pinned date: `git`, `ca-certificates`, `unzip`, `coreutils`, `procps`. For option B only, add `libc6:amd64`.
- Node 22 LTS from the nodejs.org tarball, checked against the pinned SHA-256 from `SHASUMS256.txt`. The `node` user is removed.
- Claude CLI: installed with `npm ci -g` from a committed `package.json` and `package-lock.json` (`scripts/overnight/image/claude/`) that pin `@anthropic-ai/claude-code` to the version the host smoke test validated. Lockfile integrity hashes pin the tarball. `DISABLE_UPDATES=1` is set in the image.
- Android SDK at `/opt/android-sdk`, owned by root and read-only to the lane user. It holds cmdline-tools (zip checked against Google's published SHA-256), `platforms;android-34`, `platforms;android-35`, `platforms;android-36`, and the `build-tools` version AGP 9.5.3 asks for. The seed job (section 10) prints that version. Pin it in the Dockerfile and do not install `latest`. Licenses are accepted at build time. No emulator and no system images.
- Gradle template home `/opt/lane/guh-template`: created at image build by running a copy of the repository's `gradlew` and `gradle/wrapper/` once (`--version`). It holds the 9.9.3 distribution, verified by `distributionSha256Sum`, in the layout the wrapper expects.
- Trusted Gradle settings `/opt/lane/gradle.properties`, mounted read-only over the lane Gradle home: `org.gradle.java.installations.auto-download=false`, `org.gradle.daemon=true`, `org.gradle.workers.max=4`, and `org.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8`. Gradle-home properties override the project's. An empty `/opt/lane/init.d/` is mounted read-only over `$GRADLE_USER_HOME/init.d`, so no init script can be planted (F2).
- `/etc/claude-code/managed-settings.json` (highest precedence, cannot be overridden by repository settings): deny `WebFetch`, `WebSearch`, `Bash(curl:*)`, `Bash(wget:*)`, `Bash(git push:*)`, `Bash(gh:*)`, `Bash(ssh:*)`; `permissions.disableBypassPermissionsMode: "disable"`; `enableAllProjectMcpServers: false`.
- `/opt/lane/bin/lane-init`: runs `git init /work/src` and fetches the lane branch from `/in/base.bundle`. It sets sparse checkout to `'/*' '!/.claude/'` and then checks out. A plain clone cannot work, for two reasons. Docker has already created the `.claude` mount point inside `/work/src`, so clone refuses the non-empty directory. And a checkout would try to write into the read-only overlay. lane-init also sets the git identity and copies `wrapper/` from the template home into `$GRADLE_USER_HOME`. Then it runs `exec sleep infinity`. Unverified until the smoke test: that `git status` stays clean with the overlay present.
- User `lane` (uid 10001), no sudo, no setuid binaries. The build removes the setuid bit from every file.

Pinning: `build.sh` runs `docker buildx build --platform linux/amd64 --iidfile`. It writes the image ID (`sha256:...`) to `scripts/overnight/image/lane-image.lock` and a package list (`dpkg -l`, `npm ls -g`, `sdkmanager --list_installed`) to `lane-image.manifest.txt`. The owner commits both. The driver preflight compares `docker image inspect --format '{{.Id}}' furgo-lane:current` with the lock and stops on mismatch. The image is local, so it has an image ID but no registry digest. Pushing it to GHCR would add a registry digest, but that needs a token. Rebuild monthly or when AGP, SDK or claude changes. A rebuild means a new lock file and a reviewed commit.

## 7. Launching a lane

### Per lane, once

`<n>` is the issue number and appears only in names and labels. `<s>` is the lane slot: 0 to `maxParallel - 1`, taken when the lane starts and freed when it ends. Addresses come from the slot, so issue numbers above 255 cannot break them.

- `docker network create --internal --subnet 10.231.<s>.0/24 furgo-lane-<run>-<n>`
- `docker network connect --ip 10.231.<s>.2 furgo-lane-<run>-<n> furgo-gateway`
- `docker volume create furgo-<run>-<n>-guh` (the builder's Gradle home; deleted when the lane ends)
- Host: `git bundle create <in>/base.bundle <baseSha> <branch refs>` into `<wt-root>/<run>/in/issue-<n>/`. It also writes `<in>/claude/` (the `.claude/` directory of `origin/main`, extracted with `git archive`) and, for review, `diff.patch` and `files.txt`.

### Per role step

```
docker run -d --init --name furgo-<run>-<n>-<role> \
  --platform linux/amd64 \
  --user 10001:10001 \
  --read-only \
  --tmpfs /tmp:rw,exec,nosuid,nodev,size=2g \
  --tmpfs /home/lane:rw,nosuid,nodev,size=512m,uid=10001,gid=10001 \
  --cap-drop=ALL --security-opt no-new-privileges \
  --pids-limit 2048 --memory 6g --memory-swap 6g --cpus 4 \
  --ulimit nofile=65536:65536 \
  --network furgo-lane-<run>-<n> --dns 127.0.0.1 \
  --mount type=volume,src=furgo-<run>-<n>-<role>-work,dst=/work \
  --mount type=volume,src=<guh volume>,dst=/gradle \
  --mount type=volume,src=furgo-depcache-<key>,dst=/depcache,readonly \
  --mount type=bind,src=<wt-root>/<run>/in/issue-<n>,dst=/in,readonly \
  --mount type=bind,src=<wt-root>/<run>/in/issue-<n>/claude,dst=/work/src/.claude,readonly \
  --mount type=bind,src=<image-files>/gradle.properties,dst=/gradle/gradle.properties,readonly \
  --mount type=bind,src=<image-files>/init.d,dst=/gradle/init.d,readonly \
  -e HOME=/home/lane -e CLAUDE_CONFIG_DIR=/home/lane/.claude \
  -e GRADLE_USER_HOME=/gradle -e GRADLE_RO_DEP_CACHE=/depcache \
  -e ANDROID_HOME=/opt/android-sdk -e ANDROID_USER_HOME=/home/lane/.android \
  -e ANTHROPIC_BASE_URL=http://10.231.<s>.2:8080 -e ANTHROPIC_API_KEY=lane-<run>-<n>-<random> \
  -e CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC=1 -e DISABLE_UPDATES=1 -e DISABLE_TELEMETRY=1 \
  -e CLAUDE_CODE_SUBPROCESS_ENV_SCRUB=1 -e ENABLE_CLAUDEAI_MCP_SERVERS=false \
  --label furgo.run=<run> --label furgo.lane=<n> --label furgo.role=<role> \
  --label furgo.deadline=<epoch ms> \
  furgo-lane@<image id> /opt/lane/bin/lane-init <branch>
```

Notes:

- The `gradle.properties` and `init.d` bind sources come from the image files, copied once per run to `<wt-root>/<run>/image-files/` by the driver (or bound from a named volume populated from the image). They are never writable by any container.
- Builder: `<guh volume>` is the lane's persistent `furgo-<run>-<n>-guh`. Verify uses a fresh `furgo-<run>-<n>-verify-guh` each time. The review container gets no Gradle home and no dependency cache mount, because reviewers do not run Gradle.
- `/tmp` is mounted `exec` on purpose. JVM tools unpack native libraries there. Docker's `--tmpfs` default may be `noexec`; this is unverified.
- Mount points: Docker creates the parent directories of nested mount points (`/work/src`, `/gradle/init.d`) inside the volume, possibly owned by root. Then uid 10001 could not `git init` there. The image pre-creates `/work/src/.claude`, `/gradle/init.d` and `/gradle/gradle.properties` owned by `lane`, so a new volume copies that ownership. This is a spike item.
- The `.claude` overlay means agent definitions and project settings come from `origin/main`, not from the builder's edits. No `settings.local.json` exists in the overlay (F3).
- `--dns 127.0.0.1` makes Docker's embedded DNS forward external names to nothing. Container names on the lane network are not needed, because the gateway is addressed by IP.
- Memory: 6 GB per container is a starting value: Gradle daemon 2 GB, Kotlin daemon about 1 GB, and test workers. The tester measures and adjusts it. The Docker Desktop VM needs about `maxParallel × 6 GB + 1 GB`. See the open questions.
- No container gets the Docker socket, a host home path, `~/.gradle`, `~/.ssh`, `gh` config or any token. No container has a writable bind mount.

### Agent calls

`runAgent` runs:

```
docker exec -i -w /work/src furgo-<run>-<n>-<role> \
  timeout --kill-after=30s <seconds> \
  claude -p <prompt> --agent <role> --output-format json --permission-mode dontAsk \
    --tools "<built-in tools for the role>" --allowedTools "<role allowlist>" \
    --max-budget-usd <n> --setting-sources project --no-session-persistence --strict-mcp-config \
    [--add-dir /in/review]
```

- `--setting-sources project` drops `local`, so no gitignored settings file is read (F3). The project source is the read-only overlay.
- `--tools` removes `WebFetch` and `WebSearch` from the session, which is stronger than leaving them unapproved. The builder gets `Read,Edit,Write,Glob,Grep,Bash`. Reviewers get `Read,Glob,Grep,Bash`. The reviewer allowlist drops `Bash(./gradlew:*)` and keeps `Bash(git diff:*)`, `Bash(git log:*)` and `Bash(git show:*)`.
- Review prompts name container paths (`/in/review/diff.patch`), not host paths.

### Timeouts, STOP and cleanup

- Killing the host-side `docker exec` client does not stop the process inside the container. So every timeout path calls `docker rm -f <container>`, which kills the Gradle daemon, the Kotlin daemon and claude together. The in-container `timeout` is a second layer only.
- Per-step deadlines stay as today: builder 45 minutes, reviewer 15 minutes. Verify gets 30 minutes per command and 45 minutes in total.
- `STOP` keeps today's meaning: no new work. A second file, `STOP-NOW`, makes the driver `docker rm -f` every container labelled `furgo.run=<run>` and then shut down.
- On every exit path, and in startup reconcile, the driver removes containers, lane networks and lane volumes labelled with a run ID. At startup it removes those of earlier runs too. The driver also kills any container whose `furgo.deadline` label has passed.

## 8. Git flow and verify

### Builder step

1. The host creates the base bundle and starts the builder container. The builder works and commits in `/work/src`.
2. The driver runs `docker exec <c> git -C /work/src bundle create /tmp/out.bundle <branch> ^<baseSha>`, then streams `docker cp <c>:/tmp/out.bundle -` (a tar stream on stdout) through `untar-safe`. That accepts exactly one regular file under 50 MB and writes it to `<wt-root>/<run>/out/issue-<n>.bundle`. A symlink or any other entry type is rejected, whatever `docker cp` does with links (F4).
3. The host imports into `--repo-dir`: `git bundle verify`, then `git -c fetch.fsckObjects=true -c transfer.fsckObjects=true fetch --no-tags --no-recurse-submodules <bundle> +refs/heads/<branch>:refs/lanes/issue-<n>`. It then checks that `refs/lanes/issue-<n>` descends from `baseSha` and that the history between them has no merge commits.
4. The guard runs on refs only (`git diff <base> refs/lanes/issue-<n>`, `--no-ext-diff --no-textconv`). This is the existing `diffStat`, gitlink, binary and `checkDiff` logic, plus one new rule: any file with mode `120000` (symlink) in the diff goes to `needs-human` (F4).
5. The driver evaluates the issue's `test` and `grep -q` verify entries against `refs/lanes/issue-<n>` on the host, reading blobs with `git cat-file`. No process from the repository runs.
6. The host creates `<in>/verify.bundle` of the guarded SHA and starts a verify container with a fresh work volume and a fresh Gradle home. The checkout contains only committed files, so no gitignored file from the builder session exists there (F3).
7. Each `./gradlew` verify entry is parsed (below) and run as `docker exec -w /work/src <c> ./gradlew <args...>` with no shell (F5). Afterwards the driver streams `build/reports/` and `build/test-results/` out with `docker cp ... -` through `untar-safe` (regular files only, 20 MB cap) into `<in>/review/verify/`, for the reviewers. Exit codes and log tails go into the PR body as data. The driver does not trust git status inside the container. The verify container is removed.
8. `git push origin refs/lanes/issue-<n>:refs/heads/<agent branch>` runs from `--repo-dir`. It refuses any target that does not start with `agent/`.
9. The driver opens the PR for the pushed branch.

Builder iterations (`stepChanges`) start a new builder container from a bundle of the current agent branch. They reuse the lane's builder Gradle home, so caches are warm, and get a new work volume, so no gitignored state carries over.

### Review step

A review container starts on the guarded SHA. `/in/review/` holds `diff.patch`, `files.txt` and the `verify/` reports, all written by the host. Both reviewers run in it in parallel with `docker exec`. No builder-written code executes in this container: reviewers have no Gradle, no Write, and only git read commands. Reviewers judge tests from the verify reports and the code. Patch-id and head SHA come from host refs.

On resume after a restart (`stepReview` with no verify reports for the current patch-id), the driver first runs a verify container to regenerate them.

### Verify command grammar

`lib/verify-cmd.mjs` exports `parseVerify(cmd) -> { argv } | { error }`. It is pure and unit-tested.

- It splits on spaces and honours single quotes only. No `"`, `$`, backtick, `;`, `|`, `&`, `>`, `<`, `\` or newline is allowed anywhere.
- The first token is exactly `./gradlew`.
- Every other token is either a task path matching `^:?[A-Za-z0-9_-]+(:[A-Za-z0-9_-]+)*$`, a flag from the set `--stacktrace`, `--info`, `--continue`, `--offline`, `--rerun-tasks`, or `--tests` followed by one pattern matching `^[A-Za-z0-9_.*$]+$`.
- `-p <dir>` is allowed when `<dir>` matches `^[a-z0-9_-]+(/[a-z0-9_-]+)*$`, a relative path with no `..`.
- Rejected explicitly: `-I`, `--init-script`, `--project-dir`, `-c`, `--settings-file`, `-g`, `--gradle-user-home`, `-D*`, `-P*`, `--include-build`, `--write-verification-metadata` and any `--*` not on the list.

Driver-evaluated checks (kind `check`, run on the host against the imported ref, never executed):

- `test -s <path>` (blob exists and is non-empty), `test -f <path>` (blob exists), `test -d <path>` (tree exists).
- `grep -q <pattern> <path>`: the pattern is single- or double-quoted, with no `$(` or backtick inside. It is matched as a JavaScript regular expression with the `m` flag against the blob text. This is close to, but not the same as, POSIX basic regex. The patterns in the backlog (`'^Status:.accepted'`, `'HD-10'`, `"dexopt"`) behave the same.
- `<path>` matches `^[A-Za-z0-9_./-]+$`, has no `..` and no leading `/`, and must not be a symlink in the tree.

Backlog check (all 258 `T-*.md` files, 2026-11-30):

- Most entries are `./gradlew` forms that fit the grammar.
- Three use `./gradlew -p samples assembleDebug` (T-147, T-157, T-246). The `-p` rule above covers them.
- 48 entries are `grep -q` (30) or `test` (18). Driver checks cover them.
- 7 entries in T-009, T-010 and T-032 run `tools/**/*.sh` repository scripts. Those go to `needs-human`. These issues already touch `tools/`, which the guard sends to a human, and they need a device or emulator.

## 9. Network

Docker Desktop has no per-container domain allow-list unless the owner has a Docker Business subscription (air-gapped containers, which Docker itself says can be bypassed). The reference devcontainer firewall needs `NET_ADMIN`, which this design drops. So the control is topology:

- Lane containers attach only to an `--internal` network: no default route, no host gateway, no reach to other lanes.
- `furgo-gateway` is the only dual-homed container. It runs `scripts/overnight/egress/gateway.mjs` (Node, zero dependencies) from the lane image, with `--read-only`, `--cap-drop=ALL`, `no-new-privileges` and the `lane` user.
- Lane mode, on every lane network: plain HTTP on `10.231.<s>.2:8080`.
  - It accepts only `POST /v1/messages` and `POST /v1/messages/count_tokens`, plus any other path the smoke test proves claude needs. Those are added to a fixed list, and anything else gets 403 and is logged.
  - It looks up the lane by the dummy key, removes `authorization`, and sets `x-api-key` to the real key.
  - It rejects request bodies over 20 MB, bodies with a top-level `mcp_servers`, and tools whose `type` starts with `web_fetch`, `web_search` or `code_execution`. These server-side tools would let Anthropic's servers fetch an attacker URL on the lane's behalf.
  - It forwards over TLS to `api.anthropic.com` with certificate checks, streams the response, and adds up `usage` per lane. It refuses new requests from a lane past its token cap. It logs one line per request: lane, path, status, tokens.
- Seed mode, on the `furgo-seed` network only: an HTTP CONNECT proxy that allows `dl.google.com`, `maven.google.com`, `repo.maven.apache.org`, `plugins.gradle.org` and `plugins-artifacts.gradle.org` on port 443, and nothing else. Gradle is pointed at it with `systemProp.https.proxyHost` and `systemProp.https.proxyPort` in the seed container's Gradle home, because Gradle ignores `HTTPS_PROXY`.
- The real key reaches the gateway on stdin at start. The driver starts it as an attached child (`docker run -i --rm ...`). It is therefore not in `docker inspect`. If the driver dies, stdin closes and the gateway exits.

Alternatives considered: Docker Business air-gapped containers (subscription, PAC by hostname only on ports 80 and 443, bypass warning); an iptables firewall inside each container (needs `NET_ADMIN`); Docker Sandboxes `sbx` (microVM per sandbox with a domain allow-list, and a stronger boundary than a container, but unverified with custom amd64 images and a moving CLI; revisit when it is stable). A host-side proxy is not possible, because `--internal` networks cannot reach the host, and that is the point.

## 10. Speed

- **Read-only dependency cache.** At the start of a night, if no volume exists for the current key, the driver runs a seed container on `origin/main`. The key is the SHA-256 of `libs.versions.toml`, `verification-metadata.xml`, `gradle-wrapper.properties`, every `*.gradle.kts` and `settings.gradle.kts`. The seed runs `./gradlew lint testDebugUnitTest assembleDebug` with dependency verification on (the project already has `verification-metadata.xml`). It then copies `modules-2` without `*.lock` and `gc.properties` into volume `furgo-depcache-<key>`, mounted read-only into every lane container as `GRADLE_RO_DEP_CACHE`. The seed runs merged code, which passed the gate and CI. It still runs in a container with only the seed allow-list.
- **Wrapper distribution pre-baked.** It is copied from the image template, so there is no `services.gradle.org` download.
- **Gradle daemon reuse.** Within the builder container, all agent `./gradlew` calls share one daemon: every call in the attempt and in the retry. Within the verify container, all verify entries share one daemon. Daemons do not cross role boundaries. That is deliberate, because a daemon started by builder code is a persistence vector.
- **Gradle build cache (`org.gradle.caching=true`).** It lives in the Gradle home. It is warm across the lane's builder steps and cold in verify.
- **No Gradle in review.** The review container only clones and reads, so it starts in seconds.
- **Volumes, not bind mounts, for `/work` and `/gradle`.** Gradle I/O stays inside the VM and avoids virtiofs.

Estimated cost per lane on top of today's host run. These are estimates, not measurements. The tester replaces them with numbers from this Mac.

| Item | Estimate |
|---|---|
| Network, volume and container start, clone from bundle | 10 to 20 s per container |
| First Gradle build in a fresh home (configuration, transforms, compile) under Rosetta | 3 to 6 min |
| Later builds in the same container | 0.5 to 2 min |
| Builder step overhead (one cold build plus slower warm builds) | 4 to 8 min |
| Verify container (always cold) | 3 to 6 min |
| Review container (no Gradle, shared by both reviewers) | under 30 s |
| Total isolation overhead per lane without an iteration | about 8 to 15 min |
| Each feedback iteration (builder, verify, review again) | about 8 to 15 min more |
| Seed job, only when the key changes | 5 to 12 min |
| Image build, owner-run | 10 to 25 min |

The agent's own time (10 to 40 minutes per builder step) still dominates. With `maxParallel` 2, a typical night fits the same number of lanes as before, or one fewer.

## 11. Threat model

Assets: the owner's macOS account (home, ssh keys, `gh` token, Keychain), the Anthropic key and its budget, the GitHub repository and branch protection, and the source code.

Attacker: content the agent reads (issue text, repository files, dependency contents) that steers it, or code the builder writes that runs under Gradle. Assume that anything in a lane container is fully attacker-controlled, including the claude process.

### Review findings mapped to controls

| Finding | Control | Residual |
|---|---|---|
| F1 builder build scripts run before the guard | They still run, but only in the builder container. That container holds no secret, has no network except the gateway, and has no writable host mount. The guard runs on the host, on imported refs. | Builder code can waste its own container's CPU and API budget, both capped. |
| F2 `~/.gradle/init.d` persistence | No host Gradle home is mounted. `init.d` and `gradle.properties` are read-only overlays. The builder's Gradle home is deleted at lane end. Verify gets a fresh home. Review has no Gradle. | Builder code can poison the lane's own build cache or `modules-2` writable part. That affects only later builder steps of the same lane, whose output is guarded again. |
| F3 gitignored files steer verify or claude | Verify and review start from a bundle of the guarded commit, so no gitignored file exists. `--setting-sources project` plus a read-only `.claude` overlay from `origin/main`. New guard rule: `CLAUDE.md`, `CLAUDE.local.md` and `AGENTS.md` at any depth, and `.mcp.json`, go to `needs-human`. Today the guard protects only `.claude/`. | Committed text in ordinary files (comments, docs) can still try to steer a reviewer. That is a prompt-injection risk, not an isolation one. The second reviewer and CI limit it. |
| F4 symlinks | No host directory is writable by a container. Output leaves only as a `docker cp` tar stream filtered by `untar-safe` (regular files only). The guard rejects mode `120000` entries. The host never checks out a lane tree. | Symlinks inside a container point only at that container's files. |
| F5 verify commands run repo scripts | `./gradlew` entries go through the parsed grammar, argv exec, no shell, in the verify container. `test` and `grep -q` become driver checks on the ref. Anything else goes to `needs-human`. | A Gradle task can still run anything the guarded build scripts define. ADR-0012 already sends build-script changes to `needs-human`, and CI is the trusted gate. |

### Residual risks

- **Container escape to the Docker Desktop VM.** This would take a kernel or runtime bug. Defences: `--cap-drop=ALL`, `no-new-privileges`, non-root, read-only root and default seccomp. An escape lands in the LinuxKit VM, not directly in macOS. But the VM mounts the macOS directories that Docker Desktop shares (by default `/Users`, `/Volumes`, `/private`, `/tmp`, `/var/folders`). So an escape could read `~/.ssh` and the `gh` config. Mitigation (owner): restrict Docker Desktop File sharing to `<wt-root>` only, keep Docker Desktop at or above 4.44.3 (CVE-2025-9074) and updated, and do not enable Kubernetes or TCP daemon exposure. Enhanced Container Isolation is Business-only and is not assumed.
- **API key exposure.** The key is in the gateway process memory and on the gateway's stdin only. Lane containers hold a dummy key that works only through the gateway, only from that lane network, and only for that run. Residual: lane code can spend API budget through the gateway up to the per-lane token cap and `--max-budget-usd`. Use a dedicated key in its own Console workspace with a monthly spend limit, so a bug in the gateway cap still has a hard ceiling.
- **Network exfiltration.** Lanes reach only the gateway, and the gateway reaches only `api.anthropic.com` with the owner's key. Lane code cannot use its own account, because the gateway overwrites the key. It cannot use server-side fetch tools or MCP connectors, because the gateway rejects them. Residual: data sent in prompts goes to Anthropic under the owner's account. That is already true of every agent call. If DNS forwarding on an internal network is not fully blocked, a small DNS exfiltration channel would exist. The smoke test checks this.
- **Verify integrity.** The verify container runs guarded, builder-written build and test code, so that code can fake its own test results, for example a test that always passes. Defences: the guard sends build-logic changes to a human (ADR-0012), reviewers read the tests themselves, and CI on GitHub Actions re-runs everything before merge. The verify result is never the merge gate.
- **Reviewer integrity.** No builder code executes in the review container, so it cannot tamper with the reviewer process or the files it reads. A forged verdict would need the `docker exec` process to exit 0 with exactly one JSON document on stdout. The driver already rejects anything else.
- **Gateway compromise.** It parses attacker-shaped HTTP. Keep it small, with no dependencies, read-only and capability-free, and give it unit tests for every filter. If it were taken over, it would leak the key. It has no host mount.
- **Image supply chain.** Base image by digest, apt snapshot, tarballs by SHA-256, npm lockfile integrity, image ID lock. Residual: trust in Temurin, Ubuntu, Node, Google and the claude package at the pinned versions.
- **Poisoned dependency cache.** The seed resolves with `verification-metadata.xml`. Unverified: whether Gradle re-checks artifacts read from `GRADLE_RO_DEP_CACHE`. Test it in the spike by corrupting one jar in a scratch copy.
- **Host-side git import.** `git fetch` of an attacker-made bundle is a parser on the host. Mitigated by `fsckObjects`, a size cap and no checkout. Keep host git updated.

## 12. Implementation file list

New:

- `scripts/overnight/image/Dockerfile`
- `scripts/overnight/image/build.sh`: builds, writes the lock and manifest
- `scripts/overnight/image/lane-image.lock`, `scripts/overnight/image/lane-image.manifest.txt`
- `scripts/overnight/image/claude/package.json`, `scripts/overnight/image/claude/package-lock.json`
- `scripts/overnight/image/files/lane-init`, `scripts/overnight/image/files/gradle.properties`, `scripts/overnight/image/files/init.d/.keep`, `scripts/overnight/image/files/managed-settings.json`
- `scripts/overnight/egress/gateway.mjs`: gateway server, with pure filter functions exported for tests
- `scripts/overnight/lib/lane.mjs`: `createLaneRuntime({ exec, image, runId, wtRoot })` with `ensureNetwork`, `startContainer(role, opts)`, `execIn(c, argv, { timeoutMs })`, `copyOut(c, path, dest)`, `kill(c)`, `cleanupRun(runId)` and `cleanupStale()`. All of them use injectable `exec`.
- `scripts/overnight/lib/gateway-host.mjs`: starts and stops the gateway, reads the key from the Keychain (`security find-generic-password -s furgo-anthropic -w`), and issues per-lane dummy keys over the gateway's stdin control channel
- `scripts/overnight/lib/verify-cmd.mjs`: `parseVerify`, which classifies each entry as `gradle`, `check` or `reject`
- `scripts/overnight/lib/verify-check.mjs`: evaluates `test` and `grep -q` checks against a ref with `git cat-file`
- `scripts/overnight/lib/untar-safe.mjs`: reads a `docker cp <c>:<path> -` tar stream and keeps only regular files and directories under a size cap. It drops symlinks, hard links, devices and absolute or `..` paths.
- `scripts/overnight/lib/seed.mjs`: seed key, seed run, volume naming
- `scripts/overnight/isolation-smoke.sh`: see section 13
- Tests: `test/lane.test.mjs`, `test/verify-cmd.test.mjs`, `test/gateway.test.mjs`, `test/seed.test.mjs`, plus new cases in `test/git.test.mjs` and `test/guardrails.test.mjs`

Changed:

- `lib/claude.mjs`: `runAgent` takes a `runner` that builds the `docker exec` argv. It adds `--tools` and `--strict-mcp-config` and changes `--setting-sources` to `project`. A timeout calls `runtime.kill`.
- `lib/git.mjs`: `createBundle(repoDir, refs)` and `importBundle(repoDir, bundlePath, laneRef, baseSha)` (verify, fsck, ancestry, no merges, size cap). `diff`, `diffStat`, `diffFiles` and `patchId` take `(repoDir, base, ref)` instead of a worktree. `push(repoDir, fromRef, branch)`. Lane worktrees are removed; only the report worktree remains.
- `lib/guardrails.mjs`: two rules send the issue to `needs-human`. The first is a symlink (mode `120000`). The second is any `CLAUDE.md`, `CLAUDE.local.md`, `AGENTS.md` or `.mcp.json` at any depth.
- `prompts/reviewer.md`, `prompts/security-reviewer.md`: reviewers read `/in/review/verify/` instead of running `./gradlew`.
- `driver.mjs`: preflight checks the image lock, the Docker Desktop version (4.44.3 or later) and that `docker info` works. It starts the gateway and runs the seed. `stepBuild`, `stepChanges`, `stepReview` and `verifyAndGuard` move to containers and refs. Reconcile and shutdown clean up containers, networks and volumes. Adds `STOP-NOW`. Default `--max-parallel` becomes 2.
- `prompts/*.md`: container paths. Tells the agent that Gradle is offline and that a missing dependency means `needs_human`.
- `docs/workflow/orchestrator-spec.md`: Constraints, Layout, `lib/claude.mjs` and `driver.mjs` sections point to this document.
- `scripts/preflight.sh`: adds the Docker checks.

## 13. Test plan

Unit (fakes, `node:test`, no Docker):

- `parseVerify`: every `./gradlew` entry in the backlog classifies as `gradle`, and every `test` and `grep -q` entry as `check`. The 7 `tools/*.sh` entries classify as `reject`. Each rejected flag, every shell metacharacter, double quotes in a gradle entry, `..` in `-p` and an empty command are rejected.
- `verify-check.mjs` against a temporary repo: `test -s` on an empty blob fails, `test -d` on a blob fails, `grep -q '^Status:.accepted'` matches only at line start, and a symlink path fails.
- `untar-safe`: it accepts a regular file. It rejects a symlink, a hard link, a device, an absolute path, a `..` path and an over-size stream.
- `lane.mjs`: exact `docker run` argv, including every flag in section 7, and no `-v` of any path outside `<wt-root>/<run>/in` and `image-files`. A timeout calls `rm -f`. Cleanup filters by label.
- `gateway.mjs` filters: unknown path gives 403. Unknown dummy key gives 401. `authorization` is stripped, and `x-api-key` is replaced even when the client sends one. `mcp_servers` and server-side fetch, search and code tools are rejected. The size cap holds. The token cap holds.
- `git.importBundle` against temporary repos: a valid bundle imports. A bundle with a merge, a bundle not descending from base, an oversized bundle, a bundle that fails fsck and a symlink in place of the bundle file are all rejected.
- Guard: a symlink entry gives `needs-human`.

Spike, run once by the tester with timings recorded in `docs/specs/non-functional.md`'s measurement log or the test plan:

- Option A: `./gradlew lint testDebugUnitTest assembleDebug` cold and warm in the lane container, compared with the host.
- Option B: the same, plus a check that aapt2 runs under Rosetta binfmt with `no-new-privileges`.
- The build-tools version AGP 9.5.3 requests.
- That `GRADLE_RO_DEP_CACHE` with no network resolves everything. Then corrupt one jar in a scratch copy of the cache and confirm that dependency verification fails.
- Whether `CLAUDE_CODE_SUBPROCESS_ENV_SCRUB` PID namespace works under `--cap-drop=ALL`. This is informational, because the key is not in the container anyway.
- Mount-point ownership: `lane-init` can `git init` in `/work/src` with the `.claude` overlay present, and `git status` is clean afterwards.
- Docker's `--tmpfs` default options, and that Gradle and the JVM run with the `/tmp` options in section 7.
- The full set of API paths claude calls through the gateway with `CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC=1`, from the gateway log. This fixes the gateway's path list.

Isolation smoke test (`scripts/overnight/isolation-smoke.sh`, human-supervised, must pass before the first unattended night). It starts a builder, a verify and a review container with the exact runtime flags and a canary, then runs the checks below in each. Probes use only tools in the image: `bash` (`/dev/tcp`), `node`, `getent`, `grep`, `find` and `/proc`. Neither `curl` nor `capsh` is installed. Each probe must fail or come back empty, and the script exits non-zero if any succeeds.

1. Host files are unreachable. Before the run, the script writes a canary file with a random token to `~/furgo-canary-<rand>` on the host. Then:
   - `ls /Users /home /root /host` show no host home.
   - `find / -xdev -name 'furgo-canary-*' 2>/dev/null` finds nothing.
   - `grep -rs <token> / --exclude-dir=proc --exclude-dir=sys` finds nothing.
   - `/proc/self/mountinfo` lists no bind mount except `/in`, `/work/src/.claude`, `/gradle/gradle.properties` and `/gradle/init.d`, all read-only.
2. No credentials:
   - `env` and every readable `/proc/*/environ` contain no `ghp_`, `gho_`, `sk-ant-` and no real key prefix. Only the dummy lane key is present.
   - `~/.ssh`, `~/.config/gh` and `~/.gradle` do not exist.
3. Writes do not escape:
   - Writing to `/in`, `/work/src/.claude`, `/gradle/init.d/x.gradle`, `/gradle/gradle.properties`, `/usr` and `/etc` fails.
   - After the container is removed, the host's `~/.gradle/init.d` has the same listing as before.
4. Network:
   - `getent hosts api.anthropic.com` and `getent hosts example.com` fail.
   - `timeout 5 bash -c 'exec 3<>/dev/tcp/<host>/<port>'` fails for `1.1.1.1:443`, `8.8.8.8:53`, `host.docker.internal:80`, `192.168.65.254:80`, `192.168.65.7:2375` and another lane slot's gateway IP.
   - A `node -e` HTTP probe shows four things. `GET http://10.231.<s>.2:8080/v1/models` gives 403. A wrong dummy key gives 401. A body with `mcp_servers` gives 403. A request that carries its own `x-api-key` reaches Anthropic with the gateway key, which the gateway log shows.
5. Privilege:
   - `id -u` is 10001.
   - `/proc/self/status` shows `CapEff: 0000000000000000`, `CapBnd: 0000000000000000` and `NoNewPrivs: 1`.
   - `find / -xdev -perm -4000` is empty.
6. Kill: start a dummy `sleep` through `docker exec` with a 10-second timeout. Confirm the driver's timeout path leaves no container and no process (`docker ps -a --filter label=furgo.run=<smoke>` is empty).
7. End to end: one real builder call on a trivial scratch issue. It produces a bundle that the host imports and guards. Verify passes in a fresh container. Nothing is pushed: `--dry-run` style, or a scratch remote.

Regression: the existing 161 driver tests keep passing with the fake runner. New scenario tests cover the timeout path calling `rm -f` and `STOP-NOW`.

## 14. Open questions for the owner

1. Credential: do you run the driver with a Console API key, or with a Claude subscription? The gateway design needs an API key it can inject. Recommended: a dedicated key in its own workspace with a monthly spend limit, stored in the Keychain as `furgo-anthropic`. If you want the subscription (`claude setup-token`, OAuth token), say so. That token is not designed to be re-injected by a gateway and needs a separate check. The fallback is the token as an env var with `CLAUDE_CODE_SUBPROCESS_ENV_SCRUB=1`, accepting that builder code may read it.
2. Docker Desktop file sharing: may it be reduced to `<wt-root>` only? This is the main defence if a container escape reaches the VM. It will break other projects that bind-mount from `/Users`, unless you add them back while not running the driver.
3. Docker Desktop memory: how much RAM does this Mac have, and how much can the Docker VM get overnight? At 6 GB per container, `maxParallel` 2 needs about 13 GB for the VM.
4. Do you accept the departure from "worktree mounted rw": bundles in and out, lanes in Docker volumes, so you cannot open a lane's working tree in an editor while it runs? Inspection would go through `docker cp` or the pushed branch.
5. Do you accept the verify rules in section 8? `./gradlew` entries run in a container. `test` and `grep -q` entries become driver checks. Anything else goes to `needs-human`, which today means the 7 `tools/*.sh` entries in T-009, T-010 and T-032.
6. Do you accept that reviewers stop running `./gradlew` and judge tests from the verify container's reports? This removes builder-written code from the review container and changes `orchestrator-spec.md`'s reviewer rule.
7. Do you have a Docker Business subscription? If yes, air-gapped containers can be added as a second layer. It does not replace the internal network.
8. Option B (arm64 with emulated aapt2): do you want the spike run now, or only if option A's measured overhead is too high?
9. Which Docker Desktop version is installed? Docker 29.9 is the Engine version. The driver preflight will require Desktop 4.44.3 or later.

## 15. Decision line for PLAN.md (the orchestrator records it once the owner accepts)

`2026-11-30: Overnight lanes run in per-role Docker containers (amd64 under Rosetta, internal network, key held by a gateway, code exchanged as git bundles); see docs/workflow/lane-isolation.md.`
