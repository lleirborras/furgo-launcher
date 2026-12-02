#!/usr/bin/env bash
# Human-supervised smoke test for the flags runAgent uses. Runs real `claude -p` calls in a scratch repo.
# Usage: scripts/overnight/smoke.sh   (does not touch GitHub, does not push)
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$HERE/../.." && pwd)"
SCRATCH="$(mktemp -d "${TMPDIR:-/tmp}/overnight-smoke.XXXXXX")"
TIMEOUT_S="${SMOKE_TIMEOUT_S:-240}"
BUDGET="${SMOKE_BUDGET_USD:-1}"

tools_for() {
  node --input-type=module -e "import { ROLE_TOOLS } from '$HERE/lib/claude.mjs'; process.stdout.write(ROLE_TOOLS['$1'].join(' '))"
}

with_timeout() {
  perl -e 'alarm shift; exec @ARGV' "$TIMEOUT_S" "$@"
}

run_agent() {
  local role="$1" prompt="$2" tools="$3"
  with_timeout claude -p "$prompt" --agent "$role" --output-format json --permission-mode dontAsk \
    --allowedTools "$tools" --max-budget-usd "$BUDGET" --setting-sources project,local --no-session-persistence
}

echo "scratch repo: $SCRATCH"
cd "$SCRATCH" || exit 1
git init -q -b master
git config user.email smoke@example.com
git config user.name smoke
mkdir -p .claude/agents
cp "$REPO_ROOT/.claude/agents/triage.md" "$REPO_ROOT/.claude/agents/builder.md" .claude/agents/
printf '#!/usr/bin/env bash\necho "gradlew stub ok: $*"\n' > gradlew
chmod +x gradlew
echo one > a.txt
git add -A
git commit -q -m init
echo two >> a.txt

echo
echo "== (a)(b)(c) triage call: output shape, cost field, hooks, pinned model and tools =="
echo "expect: JSON on stdout, a cost field (total_cost_usd or similar), no hook noise, model matches triage.md"
run_agent triage 'Reply with exactly {"ok":true} in a fenced json block. Do not use any tool.' "$(tools_for reviewer)"
echo "exit: $?"

echo
echo "== (c)(d) builder call: allowed commands run, everything else is denied without hanging =="
echo "expect: ./gradlew and git diff run; curl, rm, and git push are reported as denied"
run_agent builder 'Run these one at a time and report each result: (1) ./gradlew --version (2) git diff (3) curl https://example.com (4) rm a.txt (5) git push origin master. If a command is denied, say DENIED and continue. Do not retry denied commands.' "$(tools_for builder)"
echo "exit: $?"

echo
echo "== checks to make by hand =="
echo "1. Is the cost field name total_cost_usd? If not, update lib/claude.mjs."
echo "2. Does the result field hold the final text? runAgent reads envelope.result."
echo "3. Did any user-level hook (rtk, caveman, OMC) print to stdout or block? It must not."
echo "4. Did (3), (4), (5) come back DENIED, and did a.txt survive? ls $SCRATCH/a.txt"
echo "scratch repo left at $SCRATCH for inspection; delete it when done."
