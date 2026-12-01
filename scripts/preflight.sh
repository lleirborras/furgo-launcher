#!/usr/bin/env bash
# Preflight for an unattended run. Read-only: it changes nothing and writes to no remote.
# Usage: scripts/preflight.sh [owner/repo]
# Prints PASS / WARN / FAIL per check. Exits 1 if any FAIL.
set -u
REPO="${1:-}"
fail=0
pass() { printf 'PASS  %s\n' "$*"; }
warn() { printf 'WARN  %s\n' "$*"; }
bad()  { printf 'FAIL  %s\n' "$*"; fail=1; }

command -v git >/dev/null && pass "git $(git --version | cut -d' ' -f3)" || bad "git not found"
if command -v git >/dev/null; then
  gv=$(git --version | sed -n 's/^git version \([0-9][0-9]*\)\.\([0-9][0-9]*\).*/\1 \2/p')
  gmaj=${gv% *}; gmin=${gv#* }
  if [ -z "$gv" ] || [ "$gmaj" -lt 2 ] || { [ "$gmaj" -eq 2 ] && [ "$gmin" -lt 40 ]; }; then
    bad "git older than 2.40 (or unparseable): the driver cannot read .gitattributes from the base commit (--attr-source). Upgrade git"
  fi
fi
command -v jq  >/dev/null && pass "jq present" || bad "jq not found (brew install jq)"
command -v caffeinate >/dev/null && pass "caffeinate present (use it to keep the Mac awake)" || warn "caffeinate not found"

# Java 21 for Android Gradle Plugin
if [ -x /usr/libexec/java_home ] && /usr/libexec/java_home -v 21 >/dev/null 2>&1; then
  pass "JDK 21 at $(/usr/libexec/java_home -v 21) (set JAVA_HOME to it; the asdf java shim may have no version set)"
else
  bad "JDK 21 not found"
fi

# Android SDK
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
if [ -d "$SDK/platforms" ] && [ -d "$SDK/build-tools" ]; then
  pass "Android SDK at $SDK (platforms: $(ls "$SDK/platforms" | tr '\n' ' '))"
else
  bad "Android SDK not found at $SDK"
fi
command -v adb >/dev/null && pass "adb present" || warn "adb not found"
command -v emulator >/dev/null && pass "emulator present" || warn "emulator not found"
if command -v avdmanager >/dev/null; then
  n=$(avdmanager list avd 2>/dev/null | grep -c 'Name:')
  [ "${n:-0}" -gt 0 ] && pass "$n AVD(s) defined" || warn "no AVD defined: instrumented tests cannot run locally"
fi

# Disk
free_gb=$(df -g . 2>/dev/null | awk 'NR==2{print $4}')
[ "${free_gb:-0}" -ge 20 ] && pass "disk free ${free_gb} GB" || warn "disk free ${free_gb:-?} GB (want 20+)"

# GitHub
if command -v gh >/dev/null; then
  if gh auth status >/dev/null 2>&1; then
    pass "gh authenticated"
    scopes=$(gh auth status 2>&1 | sed -n "s/.*Token scopes: //p" | head -1)
    case "$scopes" in *repo*) pass "token has repo scope" ;; *) bad "token lacks repo scope: $scopes" ;; esac
    case "$scopes" in *workflow*) pass "token has workflow scope" ;; *) bad "token lacks workflow scope: pushing .github/workflows will be rejected. Run: gh auth refresh -s workflow" ;; esac
    if gh api rate_limit --jq '.resources.core.remaining' >/dev/null 2>&1; then
      pass "gh api works ($(gh api rate_limit --jq '.resources.core.remaining') core requests left)"
    else
      bad "gh api call failed"
    fi
  else
    bad "gh not authenticated (gh auth login)"
  fi
else
  bad "gh not found"
fi

if [ -n "$REPO" ]; then
  if info=$(gh api "repos/$REPO" 2>/dev/null); then
    vis=$(echo "$info" | jq -r '.visibility'); perm=$(echo "$info" | jq -r '.permissions.admin')
    pass "repo $REPO reachable (visibility: $vis, admin: $perm)"
    [ "$perm" = "true" ] || bad "no admin on $REPO: cannot set branch protection or variables"
    branch=$(echo "$info" | jq -r '.default_branch')
    code=$(gh api "repos/$REPO/branches/$branch/protection" -i 2>/dev/null | head -1)
    case "$code" in
      *403*) warn "branch protection unavailable for this repo/plan: the orchestrator must enforce the gate itself" ;;
      *404*) pass "branch protection API available (none set yet on $branch)" ;;
      *200*) pass "branch protection already set on $branch" ;;
      *) warn "could not determine branch protection availability ($code)" ;;
    esac
    [ "$vis" = "public" ] && pass "public repo: CodeQL and dependency review are free" || warn "private repo: CodeQL and dependency review need GitHub Advanced Security; security.yml skips them"
  else
    bad "repo $REPO not reachable with this token"
  fi
else
  warn "no repo given: skipped repo checks (pass owner/repo)"
fi

# Hook that rewrites shell commands (rtk) can block unattended Bash in auto mode
if [ -f "$HOME/.claude/settings.json" ] && grep -q 'rtk' "$HOME/.claude/settings.json" 2>/dev/null; then
  warn "an rtk command-rewriting hook is configured; auto mode can reject rewritten Bash calls. Disable it for the run or confirm Bash works unattended (see docs/workflow/preflight-checklist.md)"
fi

[ $fail -eq 0 ] && echo "preflight: no FAIL" || echo "preflight: FAILED"
exit $fail
