#!/usr/bin/env bash
# One-time GitHub setup for the agent workflow. Idempotent. DRY RUN BY DEFAULT.
# Usage: scripts/gh-bootstrap.sh --repo owner/name [--bot-login login] [--apply]
# Without --apply it only prints what it would do. Nothing is created, pushed, or labelled until --apply.
set -eu
cd "$(dirname "$0")/.."

REPO=""; BOT=""; APPLY=0
while [ $# -gt 0 ]; do
  case "$1" in
    --repo) REPO="$2"; shift 2 ;;
    --bot-login) BOT="$2"; shift 2 ;;
    --apply) APPLY=1; shift ;;
    *) echo "unknown arg: $1" >&2; exit 2 ;;
  esac
done
[ -n "$REPO" ] || { echo "--repo owner/name is required" >&2; exit 2; }
OWNER="${REPO%%/*}"
case "$OWNER" in *[!A-Za-z0-9-]*|-*|*-|"") echo "invalid owner login: $OWNER" >&2; exit 64;; esac
NAME="${REPO#*/}"
case "$REPO" in */*) ;; *) echo "--repo must be owner/name" >&2; exit 64;; esac
case "$NAME" in *[!A-Za-z0-9._-]*|.|..|"") echo "invalid repo name: $NAME" >&2; exit 64;; esac
[ -n "$BOT" ] || BOT="$(gh api user --jq .login)"
BOTCHK="${BOT%\[bot\]}"
case "$BOTCHK" in *[!A-Za-z0-9-]*|-*|*-|"") echo "invalid bot login: $BOT" >&2; exit 64;; esac

run() {
  if [ "$APPLY" -eq 1 ]; then "$@"; else printf '+ '; printf '%q ' "$@"; printf '\n'; fi
}

BRANCH="$(gh api "repos/$REPO" --jq .default_branch)"
echo "repo=$REPO default_branch=$BRANCH bot=$BOT apply=$APPLY"

echo "== labels"
jq -c '.[]' .github/labels.json | while read -r l; do
  name=$(echo "$l" | jq -r .name); color=$(echo "$l" | jq -r .color); desc=$(echo "$l" | jq -r .description)
  run gh label create "$name" --repo "$REPO" --color "$color" --description "$desc" --force
done

echo "== repository settings (squash only, delete branch on merge)"
run gh api -X PATCH "repos/$REPO" \
  -F allow_squash_merge=true -F allow_merge_commit=false -F allow_rebase_merge=false \
  -F delete_branch_on_merge=true -F allow_auto_merge=false

echo "== variable AGENT_BOT_LOGIN (login the orchestrator's token acts as; the gate trusts only its comments)"
run gh variable set AGENT_BOT_LOGIN --repo "$REPO" --body "$BOT"

echo "== CODEOWNERS placeholder (edits the local file; commit it yourself)"
if [ "$APPLY" -eq 1 ]; then sed -i '' "/^#/!s/@REPO_OWNER/@$OWNER/g" .github/CODEOWNERS; else echo "+ sed -i '' '/^#/!s/@REPO_OWNER/@$OWNER/g' .github/CODEOWNERS"; fi

echo "== branch protection on $BRANCH (requires the workflows to have run once so the checks exist)"
PROT=$(cat <<'JSON'
{
  "required_status_checks": { "strict": true, "contexts": ["ci-ok", "agent-gate"] },
  "enforce_admins": true,
  "required_pull_request_reviews": { "required_approving_review_count": 0 },
  "restrictions": null,
  "required_linear_history": true,
  "allow_force_pushes": false,
  "allow_deletions": false
}
JSON
)
if [ "$APPLY" -eq 1 ]; then
  echo "$PROT" | gh api -X PUT "repos/$REPO/branches/$BRANCH/protection" --input - \
    || echo "branch protection not applied (plan/visibility may not allow it). The orchestrator must enforce the gate itself."
else
  echo "+ PUT repos/$REPO/branches/$BRANCH/protection <<< $(echo "$PROT" | jq -c .)"
fi

echo "== bootstrap issue (milestone zero: toolchain and green CI)"
BODY=$(cat <<'MD'
```agent-meta
id: T-001
spec: docs/specs/architecture.md
requirements: []
depends_on: []
area: infra
size: M
risk: low
overnight: false
files_hint:
  - settings.gradle.kts
  - build.gradle.kts
  - gradle/**
  - app/**
verify:
  - ./gradlew :app:assembleDebug
  - ./gradlew :app:testDebugUnitTest
```

## Goal
Create the empty Android project so CI can run: JDK 21 toolchain, Gradle wrapper, version catalog, an empty `app` module that builds, one passing unit test, and a green CI run.

## Acceptance criteria
- [ ] `./gradlew :app:assembleDebug` and `:app:testDebugUnitTest` pass locally and in CI
- [ ] `ci-ok` and `agent-gate` checks are reported on a PR
- [ ] applicationId (com.furgo.launcher), minSdk 26 and the build baseline are taken from accepted ADRs, not chosen by the builder

## Out of scope
Any feature code.

## Notes
Wait for the T-002 issue (ADR-0003, 0012, 0016 accepted) before starting. See docs/workflow/preflight-checklist.md.
MD
)
run gh issue create --repo "$REPO" --title "[infra] Bootstrap Android project and green CI" \
  --label "type:chore" --label "area:infra" --label "size:M" --label "risk:low" --label "needs-human" --body "$BODY"

echo "done (apply=$APPLY)"
