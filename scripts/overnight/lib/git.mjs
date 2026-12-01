import fs from 'node:fs';
import path from 'node:path';
import { createHash } from 'node:crypto';
import { defaultExec } from './claude.mjs';

export class GitError extends Error {}

// Every driver git call runs with these. This is a blocklist, not a proof: a builder that can write the shared .git
// (config, info/, worktrees/*/config.worktree) can still reach settings not listed here. The class is closed by
// snapshotGitDir (compared by the driver around every builder and reviewer run); these flags only cover the known keys.
// core.excludesFile=/dev/null drops the user's global ignore rules for driver calls only, so a global rule cannot hide
// a planted file; repo-level .gitignore and .git/info/exclude still apply and are covered by unexpectedIgnored.
// Network and commit calls (`config: true`) keep the user's global/system config for credentials.
const SAFE_FLAGS = [
  '-c', 'core.hooksPath=/dev/null', '-c', 'core.fsmonitor=false', '-c', 'diff.noprefix=false',
  '-c', 'diff.srcPrefix=a/', '-c', 'diff.dstPrefix=b/', '-c', 'diff.algorithm=myers',
  '-c', 'diff.renames=true', '-c', 'diff.context=3',
  '-c', 'status.showUntrackedFiles=normal', '-c', 'core.excludesFile=/dev/null', '-c', 'core.untrackedCache=false',
  '-c', 'color.ui=never', '-c', 'color.diff=never', '-c', 'diff.ignoreSubmodules=none',
  '-c', 'core.checkStat=default', '-c', 'core.trustctime=true', '-c', 'gc.auto=0', '-c', 'maintenance.auto=false',
];
const DIFF_SAFE = ['--no-color', '--ignore-submodules=none'];
const isolatedEnv = () => ({ ...process.env, GIT_NO_REPLACE_OBJECTS: '1', GIT_CONFIG_NOSYSTEM: '1', GIT_CONFIG_GLOBAL: '/dev/null' });
const configEnv = () => ({ ...process.env, GIT_NO_REPLACE_OBJECTS: '1' });

// Paths that are normally ignored and harmless; anything else ignored in a lane worktree is suspicious.
const IGNORED_OK = /^(build\/|(?![.]|buildSrc\/|build-logic\/|scripts\/|docs\/)[^/]+\/(build|\.cxx)\/|\.gradle\/|local\.properties|\.kotlin\/)$/;

function fileHash(p) {
  try {
    const st = fs.lstatSync(p);
    const data = st.isSymbolicLink() ? `link:${fs.readlinkSync(p)}` : fs.readFileSync(p);
    return createHash('sha256').update(data).digest('hex');
  } catch {
    return null;
  }
}
const listFiles = (dir) => { try { return fs.readdirSync(dir, { withFileTypes: true }).filter((e) => !e.isDirectory()).map((e) => e.name).sort(); } catch { return []; } };
const listDirs = (dir) => { try { return fs.readdirSync(dir, { withFileTypes: true }).filter((e) => e.isDirectory()).map((e) => e.name).sort(); } catch { return []; } };

// Files under info/ that change what git does. info/refs and the like are written by gc and server-info updates.
const INFO_FILES = ['exclude', 'attributes', 'sparse-checkout', 'grafts'];

function readGitFile(dotgit) {
  try { return /^gitdir:\s*(.+?)\s*$/m.exec(fs.readFileSync(dotgit, 'utf8'))?.[1] ?? null; } catch { return null; }
}

/** The shared git dir of a checkout: <repoDir>/.git, or its commondir when repoDir is itself a linked worktree. */
export function commonDirOf(repoDir) {
  const dotgit = path.join(repoDir, '.git');
  try {
    if (fs.statSync(dotgit).isDirectory()) return dotgit;
  } catch { return dotgit; }
  const gd = readGitFile(dotgit);
  if (!gd) return dotgit;
  const abs = path.resolve(repoDir, gd);
  try { return path.resolve(abs, fs.readFileSync(path.join(abs, 'commondir'), 'utf8').trim()); } catch { return abs; }
}

/**
 * Content hashes of the files in the shared git dir that change what git does: config, config.worktree, the
 * behavior-changing info/ files, hooks/*, objects/info/alternates, shallow, and every worktrees/<n>/config.worktree
 * and worktrees/<n>/info file. `own` adds the lane worktree's `.git` file and its own gitdir pointers and files. Only
 * files that exist are recorded, so a new file in any of these places is a difference.
 */
export function snapshotGitDir(repoDir, laneDir) {
  const common = new Map();
  const own = new Map();
  const put = (map, label, p) => { const h = fileHash(p); if (h) map.set(label, h); };
  const putDir = (map, prefix, gd, { hooks = true } = {}) => {
    for (const n of INFO_FILES) put(map, `${prefix}info/${n}`, path.join(gd, 'info', n));
    if (hooks) for (const n of listFiles(path.join(gd, 'hooks'))) put(map, `${prefix}hooks/${n}`, path.join(gd, 'hooks', n));
    put(map, `${prefix}config.worktree`, path.join(gd, 'config.worktree'));
    put(map, `${prefix}shallow`, path.join(gd, 'shallow'));
  };
  const gd = commonDirOf(repoDir);
  put(common, 'config', path.join(gd, 'config'));
  put(common, 'objects/info/alternates', path.join(gd, 'objects', 'info', 'alternates'));
  putDir(common, '', gd);
  for (const w of listDirs(path.join(gd, 'worktrees'))) putDir(common, `worktrees/${w}/`, path.join(gd, 'worktrees', w), { hooks: false });
  if (laneDir) {
    const dotgit = path.join(laneDir, '.git');
    put(own, '.git', dotgit);
    const target = readGitFile(dotgit);
    if (target) {
      const abs = path.resolve(laneDir, target);
      for (const n of ['commondir', 'gitdir']) put(own, `gitdir/${n}`, path.join(abs, n));
      putDir(own, 'gitdir/', abs);
    }
  }
  return { common, own };
}

// Config sections and keys that make git run programs, redirect it, or alter credentials or attributes.
const BAD_SECTIONS = new Set(['include', 'includeif', 'url', 'filter', 'credential', 'gpg']);
const BAD_KEYS = { core: new Set(['sshcommand', 'fsmonitor', 'hookspath']), extensions: new Set(['worktreeconfig']) };

/** Problems that make an unattended run unsafe in this shared git dir (empty list = fine). */
export function auditGitDir(repoDir) {
  const problems = [];
  const gd = commonDirOf(repoDir);
  let section = '';
  let text = '';
  try { text = fs.readFileSync(path.join(gd, 'config'), 'utf8'); } catch { problems.push('cannot read the shared git config'); }
  for (const line of text.split(/\r?\n/)) {
    const h = /^\s*\[\s*([A-Za-z0-9.-]+)(?:\s+"[^"]*")?\s*\]\s*(.*)$/.exec(line);
    if (h) {
      section = h[1].toLowerCase();
      if (BAD_SECTIONS.has(section)) problems.push(`config has a [${section}] section`);
      const rest = /^([A-Za-z][A-Za-z0-9-]*)\s*=/.exec(h[2]);
      if (rest && BAD_KEYS[section]?.has(rest[1].toLowerCase())) problems.push(`config sets ${section}.${rest[1]}`);
      continue;
    }
    const k = /^\s*([A-Za-z][A-Za-z0-9-]*)\s*(=|$)/.exec(line);
    if (k && BAD_KEYS[section]?.has(k[1].toLowerCase())) problems.push(`config sets ${section}.${k[1]}`);
  }
  if (fs.existsSync(path.join(gd, 'info', 'attributes'))) problems.push('info/attributes exists');
  for (const n of listFiles(path.join(gd, 'hooks'))) if (!n.endsWith('.sample')) problems.push(`hooks/${n} exists`);
  if (fs.existsSync(path.join(gd, 'config.worktree'))) problems.push('config.worktree exists');
  for (const w of listDirs(path.join(gd, 'worktrees'))) {
    if (fs.existsSync(path.join(gd, 'worktrees', w, 'config.worktree'))) problems.push(`worktrees/${w}/config.worktree exists`);
  }
  return problems;
}

/** Labels that differ between two snapshot maps (added, removed or changed). */
export function diffSnapshots(a, b) {
  const out = [];
  for (const k of new Set([...a.keys(), ...b.keys()])) if (a.get(k) !== b.get(k)) out.push(k);
  return out;
}

export function createGit({ exec = defaultExec, remoteUrl = null } = {}) {
  // Worktree dir -> its gitdir, resolved when the worktree was created. Later calls pass --git-dir/--work-tree
  // explicitly, so a changed core.worktree or .git pointer cannot redirect them.
  const pinnedDirs = new Map();
  let pinnedRemote = remoteUrl;
  const remote = () => pinnedRemote ?? 'origin';

  async function git(dir, args, { input, allowFail = false, config = false } = {}) {
    const pin = pinnedDirs.get(dir);
    const where = pin ? ['--git-dir', pin, '--work-tree', dir] : [];
    const res = await exec('git', [...SAFE_FLAGS, ...where, ...args], { cwd: dir, input, env: config ? configEnv() : isolatedEnv() });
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

  async function pinWorktree(dir) {
    pinnedDirs.delete(dir);
    pinnedDirs.set(dir, (await git(dir, ['rev-parse', '--absolute-git-dir'])).stdout.trim());
  }

  return {
    patchIdFromDiff,
    pinWorktree,
    snapshotGitDir,

    /** Read origin's URL once (at a trusted moment) and use it for every ls-remote, fetch and push after. */
    async pinRemote(repoDir) {
      if (pinnedRemote) return pinnedRemote;
      const url = (await git(repoDir, ['config', '--get', 'remote.origin.url'])).stdout.trim();
      if (!url) throw new GitError('remote.origin.url is not set');
      pinnedRemote = url;
      return url;
    },

    /**
     * Startup audit: the pinned fetch URL and any remote.origin.pushurl must be github.com/<slug>, and the shared git
     * dir must hold none of the config, hooks or attribute files that change what git runs. Returns the problems.
     */
    async auditRepo(repoDir, slug) {
      const problems = auditGitDir(repoDir);
      const esc = slug.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
      const ok = new RegExp(`^(?:https://(?:[^@/]+@)?github\\.com/|git@github\\.com:|ssh://git@github\\.com/)${esc}(?:\\.git)?/?$`, 'i');
      const url = pinnedRemote ?? (await git(repoDir, ['config', '--get', 'remote.origin.url'], { allowFail: true })).stdout.trim();
      if (!ok.test(url)) problems.push(`remote.origin.url ${url || '(unset)'} is not github.com/${slug}`);
      const push = (await git(repoDir, ['config', '--get-all', 'remote.origin.pushurl'], { allowFail: true })).stdout.trim();
      for (const u of push.split('\n').filter(Boolean)) if (!ok.test(u)) problems.push(`remote.origin.pushurl ${u} is not github.com/${slug}`);
      return problems;
    },

    async fetch(repoDir, ref) {
      if (!/^[A-Za-z0-9._/-]+$/.test(ref ?? '') || ref.startsWith('-')) throw new GitError(`refusing to fetch odd ref ${ref}`);
      await git(repoDir, ['fetch', remote(), `+refs/heads/${ref}:refs/remotes/origin/${ref}`], { config: true });
    },

    /** Fetch one exact commit, so a ref that moves after remoteSha cannot change the base. */
    async fetchSha(repoDir, sha) {
      if (!/^[0-9a-f]{40}([0-9a-f]{24})?$/.test(sha ?? '')) throw new GitError(`refusing to fetch non-sha ${sha}`);
      await git(repoDir, ['fetch', remote(), sha], { config: true });
    },

    async createWorktree({ repoDir, wtRoot, issueNumber, slug, baseRef, branch, checkoutExisting = false }) {
      const dir = path.join(wtRoot, `issue-${issueNumber}`);
      const name = branch ?? `agent/issue-${issueNumber}-${slug}`;
      let args;
      if (checkoutExisting) args = ['worktree', 'add', '-B', name, dir, baseRef];
      else if (await branchExists(repoDir, name)) args = ['worktree', 'add', dir, name];
      else args = ['worktree', 'add', dir, '-b', name, baseRef];
      if (args.includes('-b') || args.includes('-B')) args.splice(2, 0, '--no-track');
      await git(repoDir, args);
      await pinWorktree(dir);
      return { dir, branch: name };
    },

    /** Fresh detached checkout of an exact commit, for read-only reviewer runs. */
    async createDetachedWorktree({ repoDir, dir, sha }) {
      if (!/^[0-9a-f]{40}([0-9a-f]{24})?$/.test(sha ?? '')) throw new GitError(`refusing to check out non-sha ${sha}`);
      // Checkout without sparse patterns, global attributes or eol conversion; verifyCheckout then proves the bytes.
      await git(repoDir, ['-c', 'core.sparseCheckout=false', '-c', 'core.attributesFile=/dev/null', '-c', 'core.autocrlf=false', '-c', 'core.eol=lf',
        'worktree', 'add', '--detach', dir, sha]);
      await pinWorktree(dir);
      return { dir };
    },

    /** Tracked files whose bytes differ from their index blob (smudge filter, sparse checkout, eol conversion, missing file). */
    async verifyCheckout(dir) {
      const out = (await git(dir, ['ls-files', '-s', '-z'])).stdout;
      const bad = [];
      for (const rec of out.split('\0').filter(Boolean)) {
        const m = /^(\d+) ([0-9a-f]+) \d\t(.*)$/s.exec(rec);
        if (!m) { bad.push(rec.slice(0, 80)); continue; }
        const [, mode, oid, file] = m;
        if (mode === '160000') continue;
        const abs = path.join(dir, file);
        let data;
        try {
          const st = fs.lstatSync(abs);
          data = st.isSymbolicLink() ? Buffer.from(fs.readlinkSync(abs)) : fs.readFileSync(abs);
        } catch { bad.push(file); continue; }
        const algo = oid.length === 64 ? 'sha256' : 'sha1';
        const h = createHash(algo).update(`blob ${data.length}\0`).update(data).digest('hex');
        if (h !== oid) bad.push(file);
      }
      return bad;
    },

    async pruneWorktrees(repoDir) {
      await git(repoDir, ['worktree', 'prune']);
    },

    async removeWorktree({ repoDir, dir }) {
      await git(repoDir, ['worktree', 'remove', '--force', dir]);
      pinnedDirs.delete(dir);
    },

    // Same bytes as .github/workflows/pr-gate.yml (`git diff base HEAD | git patch-id --stable`) for ordinary
    // diffs. Renames stay enabled for that reason; ext-diff/textconv/--text only change binary or driver-converted files.
    async patchId(dir, baseRef, ref = 'HEAD') {
      const base = await mergeBase(dir, baseRef, ref);
      const diff = (await git(dir, ['diff', '--no-ext-diff', '--no-textconv', ...DIFF_SAFE, '--text', base, ref])).stdout;
      return patchIdFromDiff(dir, diff);
    },

    async diff(dir, baseRef, ref = 'HEAD') {
      const base = await mergeBase(dir, baseRef, ref);
      const pre = await trustedAttrArgs(dir, base);
      return (await git(dir, [...pre, 'diff', '--text', '--no-ext-diff', '--no-textconv', ...DIFF_SAFE, '--no-renames', base, ref])).stdout;
    },

    // Cheap size check before the full diff is read into memory: changed lines, binary files, file count
    // and the total size of the changed blobs (so one huge single-line file is caught as well).
    // Attributes come from the base commit, never from the branch under test.
    async diffStat(dir, baseRef, ref = 'HEAD') {
      const base = await mergeBase(dir, baseRef, ref);
      const pre = await trustedAttrArgs(dir, base);
      const out = (await git(dir, [...pre, 'diff', '--numstat', '-z', '--no-ext-diff', '--no-textconv', ...DIFF_SAFE, '--no-renames', base, ref])).stdout;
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
      const raw = (await git(dir, [...pre, 'diff', '--raw', '-z', '--no-ext-diff', '--no-textconv', ...DIFF_SAFE, '--no-renames', '--no-abbrev', base, ref])).stdout;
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
      const out = (await git(dir, ['-c', 'core.quotePath=false', 'diff', '--name-only', '-z', '--no-ext-diff', '--no-textconv', ...DIFF_SAFE, '--no-renames', base, ref])).stdout;
      return out.split('\0').filter(Boolean);
    },

    async status(dir) {
      return (await git(dir, ['status', '--porcelain', '--ignore-submodules=none'])).stdout;
    },

    async isClean(dir, { ignore = [] } = {}) {
      await git(dir, ['update-index', '--really-refresh'], { allowFail: true });
      const out = (await git(dir, ['status', '--porcelain', '--ignore-submodules=none'])).stdout;
      return out.split('\n').filter(Boolean).every((l) => ignore.includes(l.slice(3).trim()));
    },

    /** Untracked, not-ignored paths (`??` entries of status --porcelain). */
    async untracked(dir) {
      const out = (await git(dir, ['status', '--porcelain', '--untracked-files=all', '--ignore-submodules=none', '-z'])).stdout;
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
      const out = (await git(dir, ['ls-remote', remote(), `refs/heads/${branch}`], { config: true })).stdout.trim();
      const sha = out.split(/\s+/)[0];
      if (!/^[0-9a-f]{40}([0-9a-f]{24})?$/.test(sha ?? '')) throw new GitError(`origin has no ${branch}`);
      return sha;
    },

    async resetHard(dir, ref) {
      await git(dir, ['reset', '--hard', '-q', ref]);
    },

    /** Ignored paths (status --ignored) outside the harmless build-output allowlist. */
    async unexpectedIgnored(dir) {
      const out = (await git(dir, ['status', '--porcelain', '--ignored', '--ignore-submodules=none', '-z'])).stdout;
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
      const args = ['push', '--no-follow-tags', ...(forceWithLease ? ['--force-with-lease'] : []), remote(), sha ? `${sha}:refs/heads/${branch}` : branch];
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
