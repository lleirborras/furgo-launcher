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

## Choose: machine-user account or GitHub App

| | Machine-user account (for example `furgo-agent`) | GitHub App |
|---|---|---|
| Effort | About 15 minutes: sign up, invite, token. | About 45 minutes: register App, generate private key, install on the repo, and the orchestrator must turn the key into short-lived tokens before each run. The orchestrator does not do that today. |
| Login that `AGENT_BOT_LOGIN` must hold | `furgo-agent` | `<app-slug>[bot]` (`scripts/gh-bootstrap.sh` accepts the `[bot]` suffix) |
| Can it approve PRs and satisfy CODEOWNERS? | It could review with Write access, but in this design it authors the PRs and cannot approve its own work. You approve. | An App can submit reviews, but an App can never be a code owner and its approval does not meet "code owner review required". You still approve. |
| Can it write verdict comments, push branches, open PRs? | Yes, with Write access and the token below. | Yes, with the permissions you grant the App (Contents, Pull requests, Issues: read and write; Metadata: read). |
| Token handling | One long-lived token you must rotate (set an expiry, 90 days is reasonable). Whoever holds it is that account. | Private key stays on your Mac; installation tokens last 1 hour. Smaller blast radius, more moving parts. |
| Cost | A free second account. GitHub terms allow one machine account per person if it is clearly a bot. | Free. |

Recommendation from issue #298: start with the machine-user account; the App is a later upgrade. The rest of this runbook is written for the account. App differences are noted where they matter.

One check before you start, because the issue text may not hold: GitHub fine-grained tokens belong to a "resource owner", and as far as the docs say they cannot reach a repository that another personal account owns (the bot would only be a collaborator). If, in step 3, the repository does not appear in the fine-grained token's repository list, use a classic token with the `repo` scope instead (wider than wanted; limit risk with a short expiry), or move the repository into a GitHub organization and invite the bot there, or use the GitHub App. Tell the assistant which path you took; the issue and this runbook should then be corrected.

## Steps

### 1. Create the account (you)

1. Open a private browser window. Sign up at github.com with a new email address you control (a plus-address of your own mailbox usually works: `you+furgo-agent@example.com`; check that your mail provider supports it).
2. Pick the username, for example `furgo-agent`. This is the value for `AGENT_BOT_LOGIN`; it is case-insensitive on GitHub but write it exactly as shown on the profile page.
3. Turn on two-factor authentication on this account. Store the recovery codes in your password manager.

### 2. Invite it and accept (you, two accounts)

1. As the owner: repository, Settings, Collaborators, Add people, pick the bot, role **Write**. (Not Admin. Write is enough to push branches, open PRs and comment.)
2. As the bot (private window): open the invite email or `https://github.com/lleirborras/furgo-launcher/invitations` and accept.

### 3. Make the token (you, as the bot)

1. As the bot: Settings, Developer settings, Personal access tokens, Fine-grained tokens, Generate new token.
2. Resource owner: the owner of the repo if offered (see the check above). Repository access: only `furgo-launcher`. Permissions: Contents, Pull requests, Issues: read and write; Metadata: read (added automatically). Nothing else. Do not grant Workflows (it would let the bot push workflow files), Administration or Actions.
3. Expiration: 90 days. Put a reminder in your calendar.
4. Generate, and copy the token once into the place described next. It is shown only once.

### Where tokens go

- Never in the repository, in `.env*` files that could be committed, in the chat, in issues or in shell history.
- On the Mac that runs the orchestrator: the macOS Keychain (Keychain Access, new password item named for example `furgo-agent-gh-token`), or a separate `gh` profile.
- To use it with `gh` without writing it down: `gh auth login --hostname github.com` as the bot, using a separate config directory so the owner login stays untouched (`GH_CONFIG_DIR=~/.config/gh-furgo-agent gh auth login`, then run the driver with the same `GH_CONFIG_DIR`). The interactive login asks you to paste the token into the terminal prompt, which does not echo it.
- GitHub Actions secrets are only needed if a workflow must use this token. None does today (`docs/workflow/ci-cd.md`, "Secrets and variables"). If that changes, add it under Settings, Secrets and variables, Actions, as a repository secret, never as a variable.
- GitHub App: the private key `.pem` file stays on the Mac, outside the repository, with file mode 600. Do not put it in Keychain notes that sync anywhere you would not trust.

### 4. Set the repository variable (you)

The login is not a secret, so it is a repository variable. The bootstrap script already does this and is a dry run until you pass `--apply`:

```bash
bash scripts/gh-bootstrap.sh --repo lleirborras/furgo-launcher --bot-login furgo-agent
```

Read the printed plan, then add `--apply`. This also re-applies labels, repository settings and branch protection, so read the whole plan first. To set only the variable:

```bash
gh variable set AGENT_BOT_LOGIN --repo lleirborras/furgo-launcher --body furgo-agent
```

Check: `gh variable list --repo lleirborras/furgo-launcher` shows `AGENT_BOT_LOGIN` with the bot's login. Use your own `gh` login (owner) for this, not the bot's.

### 5. Switch the orchestrator to the bot (you)

Run the driver with the bot's `gh` profile so that pushes, PRs and verdict comments come from the bot, not from you. Details of the driver are in `docs/workflow/orchestrator-spec.md`. Confirm with `GH_CONFIG_DIR=~/.config/gh-furgo-agent gh api user --jq .login`: it must print the bot login and not yours.

### 6. Enable the gate workflow from the default branch (you, one PR)

Today `pr-gate.yml` runs on `pull_request`, so a same-repo PR can rewrite the check that gates it. The fix in #298 is a PR that:

- changes the trigger to `pull_request_target` (types unchanged), keeps `issue_comment`, drops the checkout of the PR head, and computes the patch-id from the API diff instead (the issue gives the command shape: `gh api repos/{r}/pulls/{n} -H 'Accept: application/vnd.github.diff' | git patch-id --stable`);
- changes the `PROT` block in `scripts/gh-bootstrap.sh` (see step 7).

Both files are protected paths: you or an agent you direct writes it, and you merge it. The bot's token has no Workflows permission and cannot push `.github/workflows/` files; push that branch with your own login. Your own `gh` token also needs the `workflow` scope for it: `gh auth refresh -s workflow`.

After it is merged, both triggers run the workflow file from the default branch (`master`) and no PR code is executed by the gate. A PR can no longer weaken its own gate; it takes effect only after the change is on `master`.

Until this lands, the gate works but is weaker (see the trust limit in `docs/workflow/implementation-workflow.md` section 5).

### 7. Enforce CODEOWNERS (you)

`.github/CODEOWNERS` already lists you for `/.github/`, `/docs/workflow/`, `/.claude/`, `/scripts/`, the build files and the guard tests. It is advisory until branch protection requires it. In the same PR as step 6, set in the `PROT` block of `scripts/gh-bootstrap.sh`:

```json
"required_pull_request_reviews": { "required_approving_review_count": 1, "require_code_owner_reviews": true }
```

Keep `"enforce_admins": true`. Then apply with `bash scripts/gh-bootstrap.sh --repo lleirborras/furgo-launcher --apply` after merging. Meaning of the result: because the bot opens the PRs, you are a real second party. Every PR needs one approval, and a PR touching a CODEOWNERS path needs yours. If you prefer approval only for CODEOWNERS paths, use `"required_approving_review_count": 0` with `"require_code_owner_reviews": true` (the open question in #298).

Note: with `enforce_admins: true` you cannot bypass this as admin. The standing admin-merge steps need to be revisited after this lands, as #298 says.

## How verdict comments are bound to the PR patch-id

1. The driver runs the `reviewer` and `security-reviewer` agents on the PR diff.
2. It posts one comment per role, as the bot, with a hidden first line, for example `<!-- agent-verdict: {"role":"reviewer","verdict":"PASS","patch_id":"<hash>","head_sha":"<sha>"} -->`.
3. `patch_id` is `git patch-id --stable` of the PR's own diff: a hash of the changed lines, not of commit ids. A rebase onto a newer `master` keeps it, and any real code change gives a new one.
4. `pr-gate.yml` recomputes the patch-id on every PR event and every comment event, keeps only comments whose author equals `AGENT_BOT_LOGIN`, takes the latest verdict per role, and sets the status `agent-gate`: `success` when both roles are PASS for the current patch-id, `pending` when a verdict is missing or for an older diff, `failure` when any is FAIL.
5. A verdict comment from any other account is ignored. A comment from the bot's account can still forge a verdict, which is why the token must stay private.

## Verify with a test PR (you, or the bot on your instruction)

Use a throwaway change that touches nothing real, for example one line in a scratch file under `docs/`. Close the PR when done.

1. Open the PR as the bot: `GH_CONFIG_DIR=~/.config/gh-furgo-agent gh pr create ...` from a branch the bot pushed.
2. Wait for CI. Expect `ci-ok` green and `agent-gate` pending with description `waiting for verdict: reviewer, security-reviewer`. Check with `gh pr checks <number>` (the status shows up as a check line) or `gh api repos/lleirborras/furgo-launcher/commits/<head-sha>/status --jq '.statuses[] | [.context,.state,.description] | @tsv'`.
3. As the bot, post two verdict comments, one per role, with the real patch-id. Compute it from your clone: `git diff $(git merge-base origin/master HEAD) HEAD | git patch-id --stable`, the first word of the output. The driver normally does this; a manual comment is only for this test. Expected: `agent-gate` becomes `success` within a minute.
4. Push another commit that changes the diff. Expected: `agent-gate` goes back to `pending` with `verdict is for an older diff`.
5. Post a FAIL for one role with the current patch-id. Expected: `failure`, description `FAIL verdict from: <role>`.
6. A comment from your owner account with the same marker must not change the result.
7. Only after steps 6 and 7 above are applied: the PR must show "Review required" and, for a CODEOWNERS path, "Code owner review required" until you approve; the merge button stays disabled until `ci-ok` and `agent-gate` are green.
8. Close the PR and delete the branch.

## If the token leaks or you want to stop

1. As the bot: Settings, Developer settings, Personal access tokens, find the token, Revoke. (GitHub App: delete the private key on the App's page.)
2. Remove the bot from Settings, Collaborators in the repository.
3. Delete the Keychain item. Optionally set `AGENT_BOT_LOGIN` to an unused value: the gate then stays pending for everyone, which is the safe state.
