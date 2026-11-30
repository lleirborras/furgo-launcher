import path from 'node:path';
import { defaultExec } from './claude.mjs';

export class GitError extends Error {}

export function createGit({ exec = defaultExec } = {}) {
  async function git(dir, args, { input, allowFail = false } = {}) {
    const res = await exec('git', args, { cwd: dir, input });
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

  async function mergeBase(dir, baseRef) {
    return (await git(dir, ['merge-base', 'HEAD', baseRef])).stdout.trim();
  }

  async function branchExists(repoDir, branch) {
    const res = await git(repoDir, ['rev-parse', '--verify', '--quiet', `refs/heads/${branch}`], { allowFail: true });
    return res.code === 0;
  }

  return {
    patchIdFromDiff,

    async fetch(repoDir, ref) {
      await git(repoDir, ['fetch', 'origin', ref]);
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

    async removeWorktree({ repoDir, dir }) {
      await git(repoDir, ['worktree', 'remove', '--force', dir]);
    },

    async patchId(dir, baseRef) {
      const base = await mergeBase(dir, baseRef);
      const diff = (await git(dir, ['diff', base, 'HEAD'])).stdout;
      return patchIdFromDiff(dir, diff);
    },

    async diff(dir, baseRef) {
      const base = await mergeBase(dir, baseRef);
      return (await git(dir, ['diff', '--text', '--no-ext-diff', '--no-textconv', '--no-renames', base, 'HEAD'])).stdout;
    },

    // Cheap size check before the full diff is read into memory: changed lines, binary files, file count
    // and the total size of the changed blobs (so one huge single-line file is caught as well).
    async diffStat(dir, baseRef) {
      const base = await mergeBase(dir, baseRef);
      const out = (await git(dir, ['-c', 'core.quotePath=false', 'diff', '--numstat', '--text', '--no-ext-diff', '--no-textconv', '--no-renames', base, 'HEAD'])).stdout;
      let lines = 0;
      let binary = 0;
      let files = 0;
      for (const l of out.split('\n').filter(Boolean)) {
        files++;
        const [x, y] = l.split('\t');
        if (x === '-' || y === '-') binary++;
        else lines += Number(x) + Number(y);
      }
      const raw = (await git(dir, ['diff', '--raw', '-z', '--no-renames', '--no-abbrev', base, 'HEAD'])).stdout;
      const shas = [];
      let gitlinks = 0;
      for (const rec of raw.split('\0')) {
        const m = /^:(\d+) (\d+) ([0-9a-f]+) ([0-9a-f]+) /.exec(rec);
        if (!m) continue;
        if (m[1] === '160000' || m[2] === '160000') gitlinks++;
        for (const sha of [m[3], m[4]]) if (!/^0+$/.test(sha)) shas.push(sha);
      }
      let bytes = 0;
      if (shas.length) {
        const sizes = (await git(dir, ['cat-file', '--batch-check=%(objectsize)'], { input: `${shas.join('\n')}\n` })).stdout;
        for (const s of sizes.split('\n').filter(Boolean)) bytes += Number(s) || 0;
      }
      return { lines, binary, files, bytes, gitlinks };
    },

    async diffFiles(dir, baseRef) {
      const base = await mergeBase(dir, baseRef);
      const out = (await git(dir, ['-c', 'core.quotePath=false', 'diff', '--name-only', '-z', '--no-renames', base, 'HEAD'])).stdout;
      return out.split('\0').filter(Boolean);
    },

    async status(dir) {
      return (await git(dir, ['status', '--porcelain'])).stdout;
    },

    async isClean(dir, { ignore = [] } = {}) {
      const out = (await git(dir, ['status', '--porcelain'])).stdout;
      return out.split('\n').filter(Boolean).every((l) => ignore.includes(l.slice(3).trim()));
    },

    async headSha(dir) {
      return (await git(dir, ['rev-parse', 'HEAD'])).stdout.trim();
    },

    async commitAll(dir, message) {
      await git(dir, ['add', '-A']);
      await git(dir, ['commit', '-m', message]);
    },

    /** The only push in the driver: agent branches only, force only with lease. */
    async push({ dir, branch, forceWithLease = false }) {
      if (!branch.startsWith('agent/')) throw new GitError(`refusing to push non-agent branch ${branch}`);
      const args = ['push', ...(forceWithLease ? ['--force-with-lease'] : []), 'origin', branch];
      await git(dir, args);
    },

    async rebase(dir, ref) {
      const res = await git(dir, ['rebase', ref], { allowFail: true });
      if (res.code === 0) return { ok: true };
      await git(dir, ['rebase', '--abort'], { allowFail: true });
      return { ok: false, error: (res.stderr ?? '').trim().slice(0, 300) };
    },
  };
}
