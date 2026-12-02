# Runbook: create the second GitHub identity for the agent gate (issue #298)

Today `agent-gate` stays pending forever. The gate only trusts verdict comments written by the login in the repository variable `AGENT_BOT_LOGIN` (`.github/workflows/pr-gate.yml`), and no such second identity exists (decision HD-06). Agents also open PRs as your own account, so you cannot approve them, and every merge is an admin bypass. This runbook creates the identity and checks that the gate works. Background: `docs/workflow/implementation-workflow.md` section 5 (approval gate) and `docs/workflow/ci-cd.md` (required checks, secrets and variables).

## What the assistant cannot do, and you must

The assistant has no access to your GitHub account settings and must not hold your credentials. Only you can:

- create the second account or register the GitHub App (needs your email, a password or passkey, and sometimes a phone code);
- accept the repository invite as the new account;
- generate the token or the App private key (it is shown once, in your browser);
- store the token (see "Where tokens go");
- edit anything under `.github/` or merge a PR that does. These paths are protected: the driver stops with `needs-human` if a change touches them, and `.github/CODEOWNERS` assigns them to you.

Never paste a token or key into the chat, an issue, a PR, a commit or any file in the repository. If one leaks, revoke it at once (steps at the end).

## What the gate does and does not protect

Read this before choosing. `agent-gate` checks that the identity in `AGENT_BOT_LOGIN` posted PASS verdicts for the current diff. In the design of #298 that same bot identity also writes the code (it pushes the branches and opens the PRs). So the identity that writes the code also certifies it. `agent-gate` therefore does not protect against the bot itself, or against anyone holding its token. What protects app code is your approval: required approving reviews of at least 1, with code-owner review required, as set in step 7. Do not drop that to 0 (it removes the human gate for app code).

If you later want real separation, let a different identity post the verdicts than the one that authors the PRs (for example a GitHub App for verdicts). `AGENT_BOT_LOGIN` would hold the verdict identity. The driver uses one `gh` profile today, so this needs driver work first.

## Choose: machine-user account or GitHub App

| | Machine-user account (for example `furgo-agent`) | GitHub App |
|---|---|---|
| Effort | About 15 minutes: sign up, invite, token. | About 45 minutes: register the App, generate a private key, install on the repo, and the orchestrator must turn the key into short-lived tokens before each run. The orchestrator does not do that today. |
| Login that `AGENT_BOT_LOGIN` must hold | `furgo-agent` | `<app-slug>[bot]` (`scripts/gh-bootstrap.sh` accepts the `[bot]` suffix) |
| Can it approve PRs and satisfy CODEOWNERS? | It could review with Write access, but in this design it authors the PRs and cannot approve its own work. You approve. | An App can submit reviews, but an App can never be a code owner and its approval does not meet "code owner review required". You still approve. |
| Can it write verdict comments, push branches, open PRs? | Yes, with Write access and the token below. | Yes, with the permissions you grant the App (Contents, Pull requests, Issues: read and write; Metadata: read). |
| Token handling | One long-lived token you must rotate (expiry 30 days or less). Whoever holds it is that account. | Private key stays on your Mac; installation tokens last 1 hour. Smaller blast radius, more moving parts. |
| Cost | A free second account. GitHub terms allow one machine account per person if it is clearly a bot. | Free. |

Better options than a classic token, if you are willing to do more work: move the repository into a GitHub organization (then a fine-grained token scoped to this one repository works for the bot), or use the GitHub App. This runbook takes the machine-user account with a classic token as the primary path, because the repository belongs to a personal account and, to my knowledge, GitHub fine-grained tokens cannot reach a repository owned by another personal account (see "Corrections needed in issue #298"). If the repository does appear in a fine-grained token's list in step 3, you may use that instead, with the permissions named there.

## Steps

### 1. Create the account (you)

1. Open a private browser window. Sign up at github.com with a new email address you control (a plus-address of your own mailbox usually works: `you+furgo-agent@example.com`; check that your mail provider supports it).
2. Pick the username, for example `furgo-agent`. This is the value for `AGENT_BOT_LOGIN`. The gate compares logins case-sensitively (`c.user.login !== bot` in `pr-gate.yml`), so copy the login exactly as shown on the profile page, with the same capital letters.
3. Turn on two-factor authentication on this account. Store the recovery codes in your password manager.

### 2. Invite it and accept (you, two accounts)

1. As the owner: repository, Settings, Collaborators, Add people, pick the bot, role **Write**. (Not Admin. Write is enough to push branches, open PRs and comment.)
2. As the bot (private window): open the invite email or `https://github.com/lleirborras/furgo-launcher/invitations` and accept.

The bot must be a collaborator on this repository only. Do not add it to anything else, because a classic token reaches every repository the account can reach.

### 3. Make the token (you, as the bot)

1. As the bot: Settings, Developer settings, Personal access tokens, Tokens (classic), Generate new token (classic).
2. Scopes: try `repo` and `read:org` first. The `gh` manual lists `repo`, `read:org` and `gist` as the minimum scopes for a classic token; add `gist` only if `gh auth login` refuses the token without it. Nothing else: in particular not `workflow`, so the bot cannot push workflow files, and not `admin:*` or `delete_repo`.
3. Expiration: 30 days or less. Put a reminder in your calendar and rotate when it expires.
4. Generate, and copy the token once into the place described next. It is shown only once.

If you can pick the repository in a fine-grained token instead, give it Contents, Pull requests and Issues read and write, Metadata read, and nothing else (no Workflows, Administration or Actions).

### Where tokens go

- Never in the repository, in `.env*` files that could be committed, in the chat, in issues or in shell history.
- On the Mac that runs the orchestrator: use a separate `gh` profile so your owner login stays untouched: `GH_CONFIG_DIR=~/.config/gh-furgo-agent gh auth login`, paste the token at the prompt (the terminal does not echo it), then run the driver with the same `GH_CONFIG_DIR`. On macOS `gh` normally stores the token in the Keychain; check where with `GH_CONFIG_DIR=~/.config/gh-furgo-agent gh auth status`. If you store it by hand in Keychain Access, choose the local **login** keychain, not iCloud Keychain, and do not use the Passwords app (it syncs to iCloud).
- GitHub Actions secrets are only needed if a workflow must use this token. None does today (`docs/workflow/ci-cd.md`, "Secrets and variables"). If that changes, add it under Settings, Secrets and variables, Actions, as a repository secret, never as a variable.
- GitHub App: the private key `.pem` file stays on the Mac, outside the repository, with file mode 600, and out of any synced folder.

### 4. Set the repository variable (you, as the owner)

Use one targeted command, as the owner, with the bot's exact login:

```bash
gh variable set AGENT_BOT_LOGIN --repo lleirborras/furgo-launcher --body furgo-agent
gh variable list --repo lleirborras/furgo-launcher
```

The list must show `AGENT_BOT_LOGIN` with the bot's login, in the right case.

Do not run `scripts/gh-bootstrap.sh --apply` for this. Without `--bot-login` it sets `AGENT_BOT_LOGIN` to the login of whoever runs it (`gh-bootstrap.sh` lines 23 and 46), which as you would be the owner, so the gate would trust your comments and ignore the bot. And `--apply` has other side effects that you do not want on a repository already set up: it creates a duplicate "[infra] Bootstrap Android project" `needs-human` issue (around line 107), force-updates all labels, re-applies the repository merge settings, and overwrites the branch protection with the script's `PROT` block (0 required approvals), which would undo step 7. If you ever do run it, pass `--bot-login furgo-agent` on every run, and only after reading the dry-run output.

### 5. Switch the orchestrator to the bot (you)

Run the driver with the bot's `gh` profile so that pushes, PRs and verdict comments come from the bot, not from you. Details of the driver are in `docs/workflow/orchestrator-spec.md`. Confirm with `GH_CONFIG_DIR=~/.config/gh-furgo-agent gh api user --jq .login`: it must print the bot login and not yours.

### 6. Make the gate run from the default branch (you, one PR)

Today `pr-gate.yml` runs on `pull_request`, so a same-repo PR can rewrite the check that gates it. The fix in #298 is a PR that:

- changes the trigger to `pull_request_target` (types unchanged), keeps `issue_comment`, drops the checkout of the PR head, and computes the patch-id from the API diff instead (the issue gives the command shape: `gh api repos/{r}/pulls/{n} -H 'Accept: application/vnd.github.diff' | git patch-id --stable`);
- optionally updates the `PROT` block in `scripts/gh-bootstrap.sh` to match step 7, so a later bootstrap run does not undo it.

Both files are protected paths: you or an agent you direct writes it, and you merge it. The bot's token has no `workflow` scope and cannot push `.github/workflows/` files; push that branch with your own login. Your own `gh` token also needs the `workflow` scope for it: `gh auth refresh -s workflow`.

Do this PR **before** step 7, while the current protection (0 approvals) still lets you merge your own PR once `ci-ok` and `agent-gate` are green.

After it is merged, both triggers run the workflow file from the default branch (`master`) and no PR code is executed by the gate. A PR can no longer weaken its own gate; it takes effect only after the change is on `master`.

### 7. Enforce CODEOWNERS and your approval (you, after the step 6 PR is merged)

**Do not apply step 7 until you have read step 8.** Step 7 changes how every PR of yours merges.

Honest summary: with one human and one bot, this gate is friction on your own PRs by design. You cannot approve your own PR, and `enforce_admins` removes your bypass, so every PR you author on a protected path goes through the admin procedure of step 8. The alternative is to keep today's setup: 0 required approvals with `enforce_admins: true` and the two required checks. You then merge your own and the bot's PRs as soon as `ci-ok` and `agent-gate` are green. What you lose: no human approval is enforced, the bot identity (which writes and certifies the code, see above) can get app code merged with nobody looking, and CODEOWNERS stays advisory. Pick one consciously. The rest of this step assumes you chose enforcement.

`.github/CODEOWNERS` lists you for `/.github/`, `/docs/workflow/`, `/.claude/`, `/scripts/`, `/build-logic/`, `*.gradle.kts`, `/gradle/`, `/renovate.json`, the guard-test directories under `app/src/test/kotlin/com/furgo/launcher/` (harness, denylist, apksize, arch, hygiene, provenance), `/gradlew`, `/gradlew.bat` and `/gradle.properties`. Read the file for the live list. It is advisory until branch protection requires it. The current protection (`scripts/gh-bootstrap.sh`, `PROT` block) requires 0 approvals and no code-owner review. Replace it with this, using one explicit command (a full PUT replaces the whole protection, so everything not named here is reset; the values below keep the existing ones):

```bash
gh api -X PUT repos/lleirborras/furgo-launcher/branches/master/protection --input - <<'JSON'
{
  "required_status_checks": { "strict": true, "contexts": ["ci-ok", "agent-gate"] },
  "enforce_admins": true,
  "required_pull_request_reviews": {
    "required_approving_review_count": 1,
    "require_code_owner_reviews": true,
    "dismiss_stale_reviews": true,
    "require_last_push_approval": true
  },
  "restrictions": null,
  "required_linear_history": true,
  "allow_force_pushes": false,
  "allow_deletions": false
}
JSON
```

What it means:

- `required_approving_review_count: 1` and `require_code_owner_reviews: true`: every PR needs one approval, and a PR touching a CODEOWNERS path needs yours.
- `dismiss_stale_reviews: true`: a new push removes earlier approvals. This includes the bot's `gh pr update-branch`, so after each update you approve again.
- `require_last_push_approval: true`: the person who pushed last cannot be the approver.
- Do not use a count of 0 with code-owner reviews as the "only CODEOWNERS paths" option. It means app code merges with no human approval, and the bot would write and certify that code alone. #298 lists it as an open question; this runbook says no.

Save a copy first so you can restore: `gh api repos/lleirborras/furgo-launcher/branches/master/protection > ~/furgo-protection-backup.json` (outside the repository; it holds no secrets). Verify after the PUT: `gh api repos/lleirborras/furgo-launcher/branches/master/protection --jq '.required_pull_request_reviews'` shows the four values above.

### 8. Which PRs merge how after step 7, and the admin procedure

After step 7 nobody can approve an owner-authored PR: the author cannot approve it, the bot is not allowed to (see case 2), and `enforce_admins` removes the admin bypass. The driver never opens PRs on `.github/`, `.claude/`, `docs/workflow/` or `scripts/` (it stops with `needs-human`), and the bot has no `workflow` scope, so those PRs are always yours.

Cases:

1. **You author a PR that touches any CODEOWNERS path** (`.github/`, `.claude/`, `docs/workflow/`, `scripts/`, `build-logic/`, `*.gradle.kts`, `gradle/`, `renovate.json`, the guard tests, `gradlew*`, `gradle.properties`; the real list is `.github/CODEOWNERS`). Use the admin procedure below every time.
2. **You author a PR on unowned paths.** Do not let the bot approve it, even though GitHub would allow it: the bot's token certifies code (it also posts the verdicts), so its approval adds nothing. Route it through the admin procedure too.
3. **The bot authors a PR and you pushed last**, including pressing "Update branch" in the web page. `require_last_push_approval` then makes your approval not count, and the bot cannot approve its own PR. Never push to bot branches and never press "Update branch" on a bot PR. The driver updates branches itself with `gh pr update-branch` as the bot; each update dismisses earlier approvals, so you approve again. Recovery if it happens: the bot pushes a new commit (for example an empty commit through the driver), then you approve.
4. **Owner-authored PRs still need `agent-gate` green.** The verdict comments are posted as the bot, with the separate profile: `GH_CONFIG_DIR=~/.config/gh-furgo-agent gh pr comment <number> --body-file <file>`, where the file starts with the `<!-- agent-verdict: ... -->` line described below, one comment per role. The driver does this on its own for PRs it knows; for your own PRs you or a reviewer run it by hand.
5. **Any habit of admin-merging reviewed PRs ends at step 7**, except through this procedure.

Admin procedure, per PR (read the diff yourself first):

1. Confirm `ci-ok` success and `agent-gate` success by hand, because the admin merge skips the required checks: `gh pr checks <number>`.
2. Relax: `gh api -X DELETE repos/lleirborras/furgo-launcher/branches/master/protection/enforce_admins`
3. Merge: `gh pr merge <number> --squash --admin`
4. Restore at once: `gh api -X POST repos/lleirborras/furgo-launcher/branches/master/protection/enforce_admins`
5. Verify: `gh api repos/lleirborras/furgo-launcher/branches/master/protection/enforce_admins --jq .enabled` must print `true`.

If the merge in step 3 fails, run steps 4 and 5 (enforce_admins back on, verify prints `true`) BEFORE anything else, then look at why it failed. If the protection looks wrong at any point, re-run the PUT from step 7 or restore from `~/furgo-protection-backup.json`.

This is the "documented admin steps" that #298 item 5 refers to. The alternative of a second code owner is not recommended: the only other account is the bot, and letting it approve changes to its own gate defeats the point.

## How verdict comments are bound to the PR patch-id

1. The driver runs the `reviewer` and `security-reviewer` agents on the PR diff.
2. It posts one comment per role, as the bot, with a hidden first line, for example `<!-- agent-verdict: {"role":"reviewer","verdict":"PASS","patch_id":"<hash>","head_sha":"<sha>"} -->`.
3. `patch_id` is `git patch-id --stable` of the PR's own diff: a hash of the changed lines, not of commit ids. A rebase onto a newer `master` keeps it, and any real code change gives a new one.
4. `pr-gate.yml` recomputes the patch-id on every PR event and every comment event, keeps only comments whose author equals `AGENT_BOT_LOGIN` exactly, takes the latest verdict per role, and sets the status `agent-gate`. It decides in this order: `pending` if a verdict is missing; else `pending` if a verdict is for an older diff; else `failure` if any verdict is FAIL; else `success`. So `failure` appears only when both roles have a verdict for the current diff and at least one is FAIL.
5. A verdict comment from any other account is ignored. A comment from the bot's account can still forge a verdict, which is why the token must stay private.

## Verify with a test PR (you, or the bot on your instruction)

Use a throwaway change that touches nothing real, for example one line in a scratch file under `docs/`. Close the PR when done.

1. Open the PR as the bot: `GH_CONFIG_DIR=~/.config/gh-furgo-agent gh pr create ...` from a branch the bot pushed.
2. Wait for CI. Expect `ci-ok` green and `agent-gate` pending with description `waiting for verdict: reviewer, security-reviewer`. Check with `gh pr checks <number>` or `gh api repos/lleirborras/furgo-launcher/commits/<head-sha>/status --jq '.statuses[] | [.context,.state,.description] | @tsv'`.
3. Compute the patch-id from your clone: `git diff $(git merge-base origin/master HEAD) HEAD | git patch-id --stable`, the first word of the output. As the bot, post two verdict comments, one per role (`reviewer` and `security-reviewer`), both PASS with that patch-id. The driver normally does this; a manual comment is only for this test. Expected: `agent-gate` becomes `success` within a minute.
4. Push another commit that changes the diff. Expected: `agent-gate` goes back to `pending` with `verdict is for an older diff: reviewer, security-reviewer`.
5. Compute the new patch-id. As the bot, post `reviewer` FAIL and `security-reviewer` PASS, both with the new current patch-id. Expected: `failure`, description `FAIL verdict from: reviewer`. (A FAIL alone would show `pending` while the other role is missing or stale, because those are checked first.)
6. A comment from your owner account with the same marker must not change the result.
7. Only after steps 6 and 7 of "Steps" above are applied: the PR must show a review requirement, and for a CODEOWNERS path "Code owner review required", until you approve. The merge button stays disabled until `ci-ok` and `agent-gate` are green and the approval exists.
8. Close the PR and delete the branch.

## Corrections needed in issue #298

The issue text should be updated by the owner or the architect; this runbook already follows the corrected version.

- It proposes a fine-grained PAT "for this repo only". For a repository owned by another personal account, GitHub fine-grained tokens, to my knowledge, cannot select it. Use a classic token (scopes `repo`, `read:org`, 30 days at most), an organization-owned repository, or a GitHub App. Verify on the token page; I could not.
- Item 3 says the workflow runs "from `main`". The default branch is `master`.
- Item 2 says `scripts/gh-bootstrap.sh --bot-login furgo-agent --apply` needs no change. It is correct only if `--bot-login` is passed on every run, and `--apply` also creates a duplicate bootstrap issue, re-applies labels and repository settings, and overwrites branch protection. Prefer the targeted commands in steps 4 and 7.
- Items 4 and 5 miss the deadlock: with CODEOWNERS paths owned by you, you authoring those PRs, and `enforce_admins: true`, nobody can approve any owner-authored PR. Step 8 documents the per-PR temporary `enforce_admins` relaxation and the bot-PR cases. The protection JSON should also carry `dismiss_stale_reviews` and `require_last_push_approval`, and the open question about a count of 0 should be closed as "no".

## If the token leaks or you want to stop

1. As the bot: Settings, Developer settings, Personal access tokens, find the token, Revoke. (GitHub App: delete the private key on the App's page.)
2. Remove the bot from Settings, Collaborators in the repository.
3. Delete the Keychain item or the `GH_CONFIG_DIR` profile. Optionally set `AGENT_BOT_LOGIN` to an unused value: the gate then stays pending for everyone, which is the safe state.
