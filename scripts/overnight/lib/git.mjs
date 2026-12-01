import path from 'node:path';
import { defaultExec } from './claude.mjs';

export class GitError extends Error {}

// Every driver git call runs with these, so a builder-writable config, hook or replace ref cannot change what the
// guards read. Network and commit calls (`config: true`) keep the user's global/system config for credentials.
const SAFE_FLAGS = [
  '-c', 'core.hooksPath=/dev/null', '-c', 'core.fsmonitor=false', '-c', 'diff.noprefix=false',
  '-c', 'diff.srcPrefix=a/', '-c', 'diff.dstPrefix=b/', '-c', 'diff.algorithm=myers',
  '-c', 'diff.renames=true', '-c', 'diff.context=3',
  '-c', 'status.showUntrackedFiles=normal', '-c', 'core.excludesFile=/dev/null', '-c', 'core.untrackedCache=false',
];
const isolatedEnv = () => ({ ...process.env, GIT_NO_REPLACE_OBJECTS: '1', GIT_CONFIG_NOSYSTEM: '1', GIT_CONFIG_GLOBAL: '/dev/null' });
const configEnv = () => ({ ...process.env, GIT_NO_REPLACE_OBJECTS: '1' });

// Paths that are normally ignored and harmless; anything else ignored in a lane worktree is suspicious.
const IGNORED_OK = /^(build\/|(?![.]|buildSrc\/|build-logic\/|scripts\/|docs\/)[^/]+\/(build|\.cxx)\/|\.gradle\/|local\.properties|\.kotlin\/)$/;

export function createGit({ exec = defaultExec } = {}) {
  async function git(dir, args, { input, allowFail = false, config = false } = {}) {
    const res = await exec('git', [...SAFE_FLAGS, ...args], { cwd: dir, input, env: config ? configEnv() : isolatedEnv() });
    if (res.code !== 0 && !allowFail) {
      throw new GitError(`git ${args.join(' ')} failed (${res.code}): ${(res.stderr ?? '').trim().slice(0, 300)}`);
    }
    return res;
  }

  async function patchIdFromDiff(dir, diff) {
    if (!diff.trim()) return '';
    const res = await git(dir, ['patch-id', '--stable'], { input: diff });
    return res.stdout.trim().split(/\s+/)[0] ?? '';
  }

  async function mergeBase(dir, baseRef, ref = 'HEAD') {
    return (await git(dir, ['merge-base', ref, baseRef])).stdout.trim();
  }

  // Ignore the global attributes file, and on git >= 2.40 read .gitattributes from the base commit instead of the branch.
  let attrSource;
  async function trustedAttrArgs(dir, base) {
    if (attrSource === undefined) {
      const v = /(\d+)\.(\d+)/.exec((await git(dir, ['--version'])).stdout);
      attrSource = !!v && (Number(v[1]) > 2 || (Number(v[1]) === 2 && Number(v[2]) >= 40));
    }
    return ['-c', 'core.attributesFile=/dev/null', ...(attrSource ? [`--attr-source=${base}`] : [])];
  }

  async function branchExists(repoDir, branch) {
    const res = await git(repoDir, ['rev-parse', '--verify', '--quiet', `refs/heads/${branch}`], { allowFail: true });
    return res.code === 0;
  }

  return {
    patchIdFromDiff,

    async fetch(repoDir, ref) {
      await git(repoDir, ['fetch', 'origin', ref], { config: true });
    },

    /** Fetch one exact commit, so a ref that moves after remoteSha cannot change the base. */
    async fetchSha(repoDir, sha) {
      if (!/^[0-9a-f]{40}([0-9a-f]{24})?$/.test(sha ?? '')) throw new GitError(`refusing to fetch non-sha ${sha}`);
      await git(repoDir, ['fetch', 'origin', sha], { config: true });
    },

    async createWorktree({ repoDir, wtRoot, issueNumber, slug, baseRef, branch, checkoutExisting = false }) {
      const dir = path.join(wtRoot, `issue-${issueNumber}`);
      const name = branch ?? `agent/issue-${issueNumber}-${slug}`;
      let args;
      if (checkoutExisting) args = ['worktree', 'add', '-B', name, dir, baseRef];
      else if (await branchExists(repoDir, name)) args = ['worktree', 'add', dir, name];
      else args = ['worktree', 'add', dir, '-b', name, baseRef];
      await git(repoDir, args);
      return { dir, branch: name };
    },

    /** Fresh detached checkout of an exact commit, for read-only reviewer runs. */
    async createDetachedWorktree({ repoDir, dir, sha }) {
      if (!/^[0-9a-f]{40}([0-9a-f]{24})?$/.test(sha ?? '')) throw new GitError(`refusing to check out non-sha ${sha}`);
      await git(repoDir, ['worktree', 'add', '--detach', dir, sha]);
      return { dir };
    },

    async removeWorktree({ repoDir, dir }) {
      await git(repoDir, ['worktree', 'remove', '--force', dir]);
    },

    // Same bytes as .github/workflows/pr-gate.yml (`git diff base HEAD | git patch-id --stable`) for ordinary
    // diffs. Renames stay enabled for that reason; ext-diff/textconv/--text only change binary or driver-converted files.
    async patchId(dir, baseRef, ref = 'HEAD') {
      const base = await mergeBase(dir, baseRef, ref);
      const diff = (await git(dir, ['diff', '--no-ext-diff', '--no-textconv', '--text', base, ref])).stdout;
      return patchIdFromDiff(dir, diff);
    },

    async diff(dir, baseRef, ref = 'HEAD') {
      const base = await mergeBase(dir, baseRef, ref);
      const pre = await trustedAttrArgs(dir, base);
      return (await git(dir, [...pre, 'diff', '--text', '--no-ext-diff', '--no-textconv', '--no-renames', base, ref])).stdout;
    },

    // Cheap size check before the full diff is read into memory: changed lines, binary files, file count
    // and the total size of the changed blobs (so one huge single-line file is caught as well).
    // Attributes come from the base commit, never from the branch under test.
    async diffStat(dir, baseRef, ref = 'HEAD') {
      const base = await mergeBase(dir, baseRef, ref);
      const pre = await trustedAttrArgs(dir, base);
      const out = (await git(dir, [...pre, 'diff', '--numstat', '-z', '--no-ext-diff', '--no-textconv', '--no-renames', base, ref])).stdout;
      let lines = 0;
      let binary = 0;
      let files = 0;
      for (const rec of out.split('\0').filter(Boolean)) {
        files++;
        const [x, y] = rec.split('\t');
        if (x === '-' && y === '-') binary++;
        else {
          const n = Number(x) + Number(y);
          if (!/^\d+$/.test(x) || !/^\d+$/.test(y) || !Number.isFinite(n)) throw new GitError(`unparseable numstat record: ${JSON.stringify(rec.slice(0, 80))}`);
          lines += n;
        }
      }
      const raw = (await git(dir, [...pre, 'diff', '--raw', '-z', '--no-ext-diff', '--no-textconv', '--no-renames', '--no-abbrev', base, ref])).stdout;
      const shas = [];
      let gitlinks = 0;
      let symlinks = 0;
      for (const rec of raw.split('\0')) {
        const m = /^:(\d+) (\d+) ([0-9a-f]+) ([0-9a-f]+) /.exec(rec);
        if (!m) continue;
        if (m[1] === '160000' || m[2] === '160000') gitlinks++;
        if (m[1] === '120000' || m[2] === '120000') symlinks++;
        for (const sha of [m[3], m[4]]) if (!/^0+$/.test(sha)) shas.push(sha);
      }
      let bytes = 0;
      if (shas.length) {
        const sizes = (await git(dir, ['cat-file', '--batch-check=%(objectsize)'], { input: `${shas.join('\n')}\n` })).stdout;
        for (const s of sizes.split('\n').filter(Boolean)) bytes += Number(s) || 0;
      }
      return { lines, binary, files, bytes, gitlinks, symlinks };
    },

    async diffFiles(dir, baseRef, ref = 'HEAD') {
      const base = await mergeBase(dir, baseRef, ref);
      const out = (await git(dir, ['-c', 'core.quotePath=false', 'diff', '--name-only', '-z', '--no-ext-diff', '--no-textconv', '--no-renames', base, ref])).stdout;
      return out.split('\0').filter(Boolean);
    },

    async status(dir) {
      return (await git(dir, ['status', '--porcelain'])).stdout;
    },

    async isClean(dir, { ignore = [] } = {}) {
      const out = (await git(dir, ['status', '--porcelain'])).stdout;
      return out.split('\n').filter(Boolean).every((l) => ignore.includes(l.slice(3).trim()));
    },

    /** Untracked, not-ignored paths (`??` entries of status --porcelain). */
    async untracked(dir) {
      const out = (await git(dir, ['status', '--porcelain', '--untracked-files=all', '-z'])).stdout;
      return out.split('\0').filter((r) => r.startsWith('?? ')).map((r) => r.slice(3));
    },

    /** Tracked paths hidden from `status` by skip-worktree (S) or assume-unchanged (lowercase tag, e.g. h). */
    async hiddenTracked(dir) {
      const out = (await git(dir, ['ls-files', '-v', '-z'])).stdout;
      return out.split('\0').filter((r) => /^[Sa-z] /.test(r)).map((r) => r.slice(2));
    },

    /** [major, minor] of the installed git, or null when unparseable. */
    async version(dir) {
      const v = /(\d+)\.(\d+)/.exec((await git(dir, ['--version'])).stdout);
      return v ? [Number(v[1]), Number(v[2])] : null;
    },

    async headSha(dir) {
      return (await git(dir, ['rev-parse', 'HEAD'])).stdout.trim();
    },

    /** Sha of refs/heads/<branch> on origin, read from the remote itself, not from refs a builder can rewrite. */
    async remoteSha(dir, branch) {
      const out = (await git(dir, ['ls-remote', 'origin', `refs/heads/${branch}`], { config: true })).stdout.trim();
      const sha = out.split(/\s+/)[0];
      if (!/^[0-9a-f]{40}([0-9a-f]{24})?$/.test(sha ?? '')) throw new GitError(`origin has no ${branch}`);
      return sha;
    },

    async resetHard(dir, ref) {
      await git(dir, ['reset', '--hard', '-q', ref]);
    },

    /** Ignored paths (status --ignored) outside the harmless build-output allowlist. */
    async unexpectedIgnored(dir) {
      const out = (await git(dir, ['status', '--porcelain', '--ignored', '-z'])).stdout;
      return out.split('\0').filter((r) => r.startsWith('!! ')).map((r) => r.slice(3)).filter((p) => !IGNORED_OK.test(p));
    },

    async revParse(dir, ref) {
      return (await git(dir, ['rev-parse', '--verify', ref])).stdout.trim();
    },

    /** Full ref HEAD points at, e.g. refs/heads/agent/issue-1-x; throws when HEAD is detached. */
    async symbolicRef(dir) {
      return (await git(dir, ['symbolic-ref', 'HEAD'])).stdout.trim();
    },

    async commitAll(dir, message) {
      await git(dir, ['add', '-A']);
      await git(dir, ['commit', '-m', message], { config: true });
    },

    /** The only push in the driver: agent branches only, force only with lease. */
    async push({ dir, branch, sha, forceWithLease = false }) {
      if (!branch.startsWith('agent/')) throw new GitError(`refusing to push non-agent branch ${branch}`);
      if (sha !== undefined && !/^[0-9a-f]{40}([0-9a-f]{24})?$/.test(sha)) throw new GitError(`refusing to push non-sha ${sha}`);
      const args = ['push', '--no-follow-tags', ...(forceWithLease ? ['--force-with-lease'] : []), 'origin', sha ? `${sha}:refs/heads/${branch}` : branch];
      await git(dir, args, { config: true });
    },

    async rebase(dir, ref) {
      const res = await git(dir, ['rebase', ref], { allowFail: true });
      if (res.code === 0) return { ok: true };
      await git(dir, ['rebase', '--abort'], { allowFail: true });
      return { ok: false, error: (res.stderr ?? '').trim().slice(0, 300) };
    },
  };
}
