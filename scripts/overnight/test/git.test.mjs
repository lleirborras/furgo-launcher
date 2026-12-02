import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { createGit, GitError, snapshotGitDir, diffSnapshots } from '../lib/git.mjs';
import { defaultExec } from '../lib/claude.mjs';

const gitVersion = execFileSync('git', ['--version'], { encoding: 'utf8' }).match(/(\d+)\.(\d+)/).slice(1).map(Number);
const hasAttrSource = gitVersion[0] > 2 || (gitVersion[0] === 2 && gitVersion[1] >= 40);

let root; let origin; let repo; let wtRoot;
const sh = (cwd, ...args) => execFileSync('git', args, { cwd, encoding: 'utf8' });
const git = createGit({ exec: defaultExec });

before(() => {
  root = fs.mkdtempSync(path.join(os.tmpdir(), 'overnight-git-'));
  origin = path.join(root, 'origin.git');
  repo = path.join(root, 'repo');
  wtRoot = path.join(root, 'wt');
  fs.mkdirSync(repo);
  sh(root, 'init', '--bare', '-b', 'master', origin);
  sh(repo, 'init', '-b', 'master');
  sh(repo, 'config', 'user.email', 't@example.com');
  sh(repo, 'config', 'user.name', 'T');
  sh(repo, 'config', 'commit.gpgsign', 'false');
  sh(repo, 'remote', 'add', 'origin', origin);
  fs.writeFileSync(path.join(repo, 'a.txt'), 'one\n');
  sh(repo, 'add', '-A');
  sh(repo, 'commit', '-m', 'init');
  sh(repo, 'push', 'origin', 'master');
  sh(repo, 'fetch', 'origin');
});

after(() => fs.rmSync(root, { recursive: true, force: true }));

test('diffFiles returns non-ASCII and special names byte-exact and unquoted', async () => {
  const wt = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 18, slug: 'names', baseRef: 'origin/master' });
  fs.mkdirSync(path.join(wt.dir, 'é'), { recursive: true });
  fs.writeFileSync(path.join(wt.dir, 'é', 'build.gradle.kts'), 'x\n');
  fs.writeFileSync(path.join(wt.dir, 'a b"c.txt'), 'y\n');
  await git.commitAll(wt.dir, 'names');
  const files = (await git.diffFiles(wt.dir, 'origin/master')).sort();
  assert.deepEqual(files, ['a b"c.txt', 'é/build.gradle.kts'].sort());
});

test('diffStat counts a committed binary file and its size', async () => {
  const wt = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 19, slug: 'bin', baseRef: 'origin/master' });
  fs.writeFileSync(path.join(wt.dir, 'x.png'), Buffer.from([0, 1, 2, 0, 255, 0, 7]));
  await git.commitAll(wt.dir, 'binary');
  const st = await git.diffStat(wt.dir, 'origin/master');
  assert.equal(st.binary, 1);
  assert.equal(st.files, 1);
  assert.ok(st.bytes >= 7);
});

test('diffStat counts a gitlink and the pre-image size of a deletion', async () => {
  const wt = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 20, slug: 'link', baseRef: 'origin/master' });
  const sha = execFileSync('git', ['rev-parse', 'HEAD'], { cwd: wt.dir, encoding: 'utf8' }).trim();
  execFileSync('git', ['update-index', '--add', '--cacheinfo', `160000,${sha},sub`], { cwd: wt.dir });
  execFileSync('git', ['rm', '-q', 'a.txt'], { cwd: wt.dir });
  execFileSync('git', ['-c', 'user.email=t@example.com', '-c', 'user.name=T', 'commit', '-q', '-m', 'gitlink and delete'], { cwd: wt.dir });
  const st = await git.diffStat(wt.dir, 'origin/master');
  assert.equal(st.gitlinks, 1);
  assert.ok(st.bytes > 0);
});

test('createWorktree makes the branch and directory, patchId and diffFiles see commits', async () => {
  const wt = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 7, slug: 'thing', baseRef: 'origin/master' });
  assert.equal(wt.branch, 'agent/issue-7-thing');
  assert.equal(wt.dir, path.join(wtRoot, 'issue-7'));
  assert.equal(await git.isClean(wt.dir), true);
  assert.equal(await git.patchId(wt.dir, 'origin/master'), '');

  fs.writeFileSync(path.join(wt.dir, 'b.txt'), 'two\n');
  assert.equal(await git.isClean(wt.dir), false);
  assert.match(await git.status(wt.dir), /b\.txt/);
  await git.commitAll(wt.dir, 'add b');
  assert.equal(await git.isClean(wt.dir), true);
  assert.deepEqual(await git.diffFiles(wt.dir, 'origin/master'), ['b.txt']);
  const st = await git.diffStat(wt.dir, 'origin/master');
  assert.ok(st.lines >= 1 && st.binary === 0 && st.files === 1 && st.bytes > 0);
  assert.match(await git.diff(wt.dir, 'origin/master'), /\+two/);
  const id = await git.patchId(wt.dir, 'origin/master');
  assert.match(id, /^[0-9a-f]{40}$/);
  assert.equal(await git.patchIdFromDiff(wt.dir, await git.diff(wt.dir, 'origin/master')), id);
  assert.match(await git.headSha(wt.dir), /^[0-9a-f]{40}$/);
});

test('patch-id survives a rebase onto a newer master and changes with the code', async () => {
  const wt = path.join(wtRoot, 'issue-7');
  const before = await git.patchId(wt, 'origin/master');
  fs.writeFileSync(path.join(repo, 'c.txt'), 'master moved\n');
  sh(repo, 'add', '-A');
  sh(repo, 'commit', '-m', 'master moves');
  sh(repo, 'push', 'origin', 'master');
  await git.fetch(repo, 'master');
  assert.deepEqual(await git.rebase(wt, 'origin/master'), { ok: true });
  assert.equal(await git.patchId(wt, 'origin/master'), before);

  fs.appendFileSync(path.join(wt, 'b.txt'), 'three\n');
  await git.commitAll(wt, 'more');
  assert.notEqual(await git.patchId(wt, 'origin/master'), before);
});

test('isClean ignores listed paths', async () => {
  fs.writeFileSync(path.join(repo, 'STOP'), '');
  assert.equal(await git.isClean(repo), false);
  assert.equal(await git.isClean(repo, { ignore: ['STOP'] }), true);
  fs.rmSync(path.join(repo, 'STOP'));
});

test('push only accepts agent branches and publishes them', async () => {
  const wt = path.join(wtRoot, 'issue-7');
  await assert.rejects(git.push({ dir: wt, branch: 'master' }), GitError);
  await git.push({ dir: wt, branch: 'agent/issue-7-thing' });
  assert.match(sh(origin, 'branch', '--list', 'agent/*'), /agent\/issue-7-thing/);
});

test('rebase conflict is aborted and reported', async () => {
  const wt = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 8, slug: 'clash', baseRef: 'origin/master' });
  fs.writeFileSync(path.join(wt.dir, 'a.txt'), 'branch side\n');
  await git.commitAll(wt.dir, 'branch edit');
  fs.writeFileSync(path.join(repo, 'a.txt'), 'master side\n');
  sh(repo, 'add', '-A');
  sh(repo, 'commit', '-m', 'master edit');
  sh(repo, 'push', 'origin', 'master');
  await git.fetch(repo, 'master');
  const res = await git.rebase(wt.dir, 'origin/master');
  assert.equal(res.ok, false);
  assert.equal(await git.isClean(wt.dir), true);
});

test('checkoutExisting recreates a worktree from a remote branch, and removeWorktree deletes it', async () => {
  const dir = path.join(wtRoot, 'issue-7');
  await git.removeWorktree({ repoDir: repo, dir });
  assert.equal(fs.existsSync(dir), false);
  await git.fetch(repo, 'agent/issue-7-thing');
  const wt = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 7, baseRef: 'origin/agent/issue-7-thing', branch: 'agent/issue-7-thing', checkoutExisting: true });
  assert.equal(fs.existsSync(path.join(wt.dir, 'b.txt')), true);
});

test('createWorktree reuses an existing local branch', async () => {
  await git.removeWorktree({ repoDir: repo, dir: path.join(wtRoot, 'issue-8') });
  const wt = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 8, slug: 'clash', baseRef: 'origin/master' });
  assert.equal(wt.branch, 'agent/issue-8-clash');
  assert.equal(fs.existsSync(wt.dir), true);
});

const newWt = (n, slug) => git.createWorktree({ repoDir: repo, wtRoot, issueNumber: n, slug, baseRef: 'origin/master' });

test('diffStat counts symlinks', async () => {
  const wt = await newWt(30, 'sym');
  fs.symlinkSync('/etc/passwd', path.join(wt.dir, 'link'));
  await git.commitAll(wt.dir, 'symlink');
  const st = await git.diffStat(wt.dir, 'origin/master');
  assert.equal(st.symlinks, 1);
  assert.equal(st.gitlinks, 0);
});

test('a branch-supplied .gitattributes cannot hide a binary file', { skip: !hasAttrSource && 'needs git >= 2.40 for --attr-source' }, async () => {
  const wt = await newWt(31, 'attrs');
  fs.writeFileSync(path.join(wt.dir, '.gitattributes'), '* diff\n');
  fs.writeFileSync(path.join(wt.dir, 'x.bin'), Buffer.from([0, 1, 2, 0, 255, 0, 7]));
  await git.commitAll(wt.dir, 'attrs and binary');
  const st = await git.diffStat(wt.dir, 'origin/master');
  assert.equal(st.binary, 1, 'x.bin must still be seen as binary');
});

test('diffStat parses a path with a newline and counts it once', async () => {
  const wt = await newWt(32, 'nl');
  fs.writeFileSync(path.join(wt.dir, 'a\nb.txt'), 'x\ny\n');
  await git.commitAll(wt.dir, 'newline path');
  const st = await git.diffStat(wt.dir, 'origin/master');
  assert.equal(st.files, 1);
  assert.equal(st.lines, 2);
  assert.deepEqual(await git.diffFiles(wt.dir, 'origin/master'), ['a\nb.txt']);
});

test('diffStat fails closed on an unparseable numstat record', async () => {
  const bad = createGit({ exec: async (cmd, args, o) => (args.includes('--numstat') ? { code: 0, stdout: 'x\ty\tf\0', stderr: '' } : defaultExec(cmd, args, o)) });
  const wt = await newWt(33, 'bad');
  fs.writeFileSync(path.join(wt.dir, 'f.txt'), 'x\n');
  await git.commitAll(wt.dir, 'f');
  await assert.rejects(bad.diffStat(wt.dir, 'origin/master'), GitError);
});

test('guards read an explicit sha, not HEAD, and push publishes exactly that sha', async () => {
  const wt = await newWt(34, 'sha');
  fs.writeFileSync(path.join(wt.dir, 'one.txt'), 'one\n');
  await git.commitAll(wt.dir, 'one');
  const guarded = await git.headSha(wt.dir);
  const idGuarded = await git.patchId(wt.dir, 'origin/master');
  fs.writeFileSync(path.join(wt.dir, 'two.txt'), 'two\n');
  await git.commitAll(wt.dir, 'two');
  assert.deepEqual(await git.diffFiles(wt.dir, 'origin/master', guarded), ['one.txt']);
  assert.equal((await git.diffStat(wt.dir, 'origin/master', guarded)).files, 1);
  assert.doesNotMatch(await git.diff(wt.dir, 'origin/master', guarded), /two/);
  assert.equal(await git.patchId(wt.dir, 'origin/master', guarded), idGuarded);
  assert.equal(await git.symbolicRef(wt.dir), 'refs/heads/agent/issue-34-sha');
  assert.equal(await git.revParse(wt.dir, 'refs/heads/agent/issue-34-sha'), await git.headSha(wt.dir));
  await git.push({ dir: wt.dir, branch: 'agent/issue-34-sha', sha: guarded });
  assert.equal(sh(origin, 'rev-parse', 'refs/heads/agent/issue-34-sha').trim(), guarded);
  await assert.rejects(git.push({ dir: wt.dir, branch: 'agent/issue-34-sha', sha: 'HEAD' }), GitError);
});

test('patchId equals the pr-gate.yml computation for ordinary diffs', async () => {
  const wt = await newWt(35, 'pid');
  fs.writeFileSync(path.join(wt.dir, 'a.txt'), 'one\nchanged\n');
  fs.mkdirSync(path.join(wt.dir, 'd'));
  fs.writeFileSync(path.join(wt.dir, 'd', 'n.kt'), 'val a = 1\n');
  await git.commitAll(wt.dir, 'edit and add');
  const base = sh(wt.dir, 'merge-base', 'HEAD', 'origin/master').trim();
  const gate = execFileSync('sh', ['-c', `git diff ${base} HEAD | git patch-id --stable | cut -d' ' -f1`], { cwd: wt.dir, encoding: 'utf8' }).trim();
  assert.match(gate, /^[0-9a-f]{40}$/);
  assert.equal(await git.patchId(wt.dir, 'origin/master'), gate);
});

const newWt2 = (n, slug) => git.createWorktree({ repoDir: repo, wtRoot, issueNumber: n, slug, baseRef: 'origin/master' });
const gateEnv = { ...process.env, GIT_CONFIG_GLOBAL: '/dev/null', GIT_CONFIG_NOSYSTEM: '1' };
const gatePatchId = (dir) => execFileSync('sh', ['-c', 'git diff "$(git merge-base HEAD origin/master)" HEAD | git patch-id --stable | cut -d" " -f1'], { cwd: dir, encoding: 'utf8', env: gateEnv }).trim();

test('patchId equals the pr-gate.yml computation for a pure rename and a rename with edits', async () => {
  const wt = await newWt2(40, 'ren');
  sh(wt.dir, 'mv', 'a.txt', 'renamed.txt');
  await git.commitAll(wt.dir, 'rename');
  assert.equal(await git.patchId(wt.dir, 'origin/master'), gatePatchId(wt.dir));
  fs.appendFileSync(path.join(wt.dir, 'renamed.txt'), 'more\n');
  await git.commitAll(wt.dir, 'edit');
  assert.equal(await git.patchId(wt.dir, 'origin/master'), gatePatchId(wt.dir));
});

test('a branch-writable repo config cannot change the patch-id or the diff', async () => {
  const wt = await newWt2(41, 'cfg');
  fs.writeFileSync(path.join(wt.dir, 'cfg.txt'), 'a\nb\nc\nd\ne\nf\ng\nh\n');
  await git.commitAll(wt.dir, 'cfg');
  const want = gatePatchId(wt.dir);
  const wantDiff = await git.diff(wt.dir, 'origin/master');
  for (const [k, v] of [['diff.noprefix', 'true'], ['diff.algorithm', 'patience'], ['diff.context', '9'], ['diff.renames', 'false'], ['diff.srcPrefix', 'x/']]) sh(repo, 'config', k, v);
  try {
    assert.equal(await git.patchId(wt.dir, 'origin/master'), want);
    assert.equal(await git.diff(wt.dir, 'origin/master'), wantDiff);
  } finally {
    for (const k of ['diff.noprefix', 'diff.algorithm', 'diff.context', 'diff.renames', 'diff.srcPrefix']) sh(repo, 'config', '--unset', k);
  }
});

test('unexpectedIgnored lists planted ignored files but not build output', async () => {
  const wt = await newWt2(42, 'ign');
  fs.writeFileSync(path.join(wt.dir, '.gitignore'), 'build/\n.claude/settings.local.json\nCLAUDE.local.md\n');
  await git.commitAll(wt.dir, 'ignore rules');
  assert.deepEqual(await git.unexpectedIgnored(wt.dir), []);
  fs.mkdirSync(path.join(wt.dir, 'build'));
  fs.writeFileSync(path.join(wt.dir, 'build', 'out.txt'), 'x');
  assert.deepEqual(await git.unexpectedIgnored(wt.dir), []);
  fs.mkdirSync(path.join(wt.dir, '.claude'));
  fs.writeFileSync(path.join(wt.dir, '.claude', 'settings.local.json'), '{}');
  fs.writeFileSync(path.join(wt.dir, 'CLAUDE.local.md'), 'x');
  assert.deepEqual((await git.unexpectedIgnored(wt.dir)).sort(), ['.claude/', 'CLAUDE.local.md']);
});

test('unexpectedIgnored allows per-module build outputs and nothing else', async () => {
  const wt = await newWt2(43, 'mods');
  fs.writeFileSync(path.join(wt.dir, '.gitignore'), 'build/\n.cxx/\n.gradle/\n.kotlin/\n/evil/\n');
  for (const m of ['core', 'feature']) {
    fs.mkdirSync(path.join(wt.dir, m), { recursive: true });
    fs.writeFileSync(path.join(wt.dir, m, 'Src.kt'), 'x');
  }
  await git.commitAll(wt.dir, 'ignore rules and modules');
  for (const d of ['core/build', 'core/.cxx', '.gradle', '.kotlin', 'feature/build']) {
    fs.mkdirSync(path.join(wt.dir, d), { recursive: true });
    fs.writeFileSync(path.join(wt.dir, d, 'o.txt'), 'x');
  }
  assert.deepEqual(await git.unexpectedIgnored(wt.dir), []);
  fs.mkdirSync(path.join(wt.dir, 'evil'));
  fs.writeFileSync(path.join(wt.dir, 'evil', 'o.txt'), 'x');
  assert.deepEqual(await git.unexpectedIgnored(wt.dir), ['evil/']);
});

test('untracked lists ?? entries only, not ignored files', async () => {
  const wt = await newWt2(44, 'untr');
  fs.writeFileSync(path.join(wt.dir, '.gitignore'), 'ign.txt\n');
  await git.commitAll(wt.dir, 'ignore rule');
  assert.deepEqual(await git.untracked(wt.dir), []);
  fs.writeFileSync(path.join(wt.dir, 'ign.txt'), 'x');
  assert.deepEqual(await git.untracked(wt.dir), []);
  fs.mkdirSync(path.join(wt.dir, 'sub'));
  fs.writeFileSync(path.join(wt.dir, 'sub', 'new.txt'), 'x');
  fs.writeFileSync(path.join(wt.dir, 'top.txt'), 'x');
  assert.deepEqual((await git.untracked(wt.dir)).sort(), ['sub/new.txt', 'top.txt']);
});

test('fetchSha fetches the exact commit even after the branch moved, and rejects non-shas', async () => {
  const sha = await git.remoteSha(repo, 'master');
  fs.writeFileSync(path.join(repo, 'moved.txt'), 'x\n');
  sh(repo, 'add', '-A');
  sh(repo, 'commit', '-m', 'moved');
  sh(repo, 'push', 'origin', 'master');
  await git.fetchSha(repo, sha);
  assert.equal(sh(repo, 'cat-file', '-t', sha).trim(), 'commit');
  await assert.rejects(git.fetchSha(repo, 'master'), GitError);
});

test('remoteSha reads origin, and push passes --no-follow-tags with an explicit sha', async () => {
  assert.equal(await git.remoteSha(repo, 'master'), sh(origin, 'rev-parse', 'refs/heads/master').trim());
  const calls = [];
  const spy = createGit({ exec: async (cmd, args, o) => { calls.push({ args, env: o.env }); return { code: 0, stdout: '', stderr: '' }; } });
  await spy.push({ dir: repo, branch: 'agent/x', sha: 'a'.repeat(40) });
  assert.ok(calls[0].args.includes('--no-follow-tags'));
  assert.ok(calls[0].args.includes(`${'a'.repeat(40)}:refs/heads/agent/x`));
  await spy.diff(repo, 'b'.repeat(40)).catch(() => {});
  const diffCall = calls.find((c) => c.args.includes('diff'));
  assert.equal(diffCall.env.GIT_CONFIG_GLOBAL, '/dev/null');
  assert.equal(diffCall.env.GIT_NO_REPLACE_OBJECTS, '1');
  assert.ok(diffCall.args.includes('core.hooksPath=/dev/null') && diffCall.args.includes('core.fsmonitor=false'));
});

test('unexpectedIgnored rejects build dirs under dot, buildSrc, build-logic, scripts and docs', async () => {
  const wt = await newWt2(45, 'nomods');
  fs.writeFileSync(path.join(wt.dir, '.gitignore'), 'build/\n');
  const odd = ['.hidden', 'buildSrc', 'build-logic', 'scripts', 'docs'];
  for (const m of [...odd, 'ok']) {
    fs.mkdirSync(path.join(wt.dir, m), { recursive: true });
    fs.writeFileSync(path.join(wt.dir, m, 'Src.kt'), 'x');
  }
  await git.commitAll(wt.dir, 'modules');
  for (const m of [...odd, 'ok']) {
    fs.mkdirSync(path.join(wt.dir, m, 'build'));
    fs.writeFileSync(path.join(wt.dir, m, 'build', 'o.txt'), 'x');
  }
  assert.deepEqual((await git.unexpectedIgnored(wt.dir)).sort(), odd.map((m) => `${m}/build/`).sort());
});

test('untracked is found even when repo config hides untracked files', async () => {
  const wt = await newWt2(46, 'cfg');
  sh(repo, 'config', 'status.showUntrackedFiles', 'no');
  try {
    fs.writeFileSync(path.join(wt.dir, 'hidden.txt'), 'x');
    assert.equal(sh(wt.dir, 'status', '--porcelain'), '');
    assert.deepEqual(await git.untracked(wt.dir), ['hidden.txt']);
    assert.equal(await git.isClean(wt.dir), false);
  } finally {
    sh(repo, 'config', '--unset', 'status.showUntrackedFiles');
  }
});

test('untracked is found when a global excludes file would hide it', async () => {
  const wt = await newWt2(47, 'excl');
  const ex = path.join(root, 'excludes');
  fs.writeFileSync(ex, 'secret.txt\n');
  sh(repo, 'config', 'core.excludesFile', ex);
  try {
    fs.writeFileSync(path.join(wt.dir, 'secret.txt'), 'x');
    assert.deepEqual(await git.untracked(wt.dir), ['secret.txt']);
  } finally {
    sh(repo, 'config', '--unset', 'core.excludesFile');
  }
});

test('hiddenTracked finds skip-worktree and assume-unchanged paths', async () => {
  const wt = await newWt2(48, 'hide');
  fs.writeFileSync(path.join(wt.dir, 'p.txt'), 'x');
  fs.writeFileSync(path.join(wt.dir, 'q.txt'), 'x');
  await git.commitAll(wt.dir, 'p q');
  assert.deepEqual(await git.hiddenTracked(wt.dir), []);
  sh(wt.dir, 'update-index', '--skip-worktree', 'p.txt');
  sh(wt.dir, 'update-index', '--assume-unchanged', 'q.txt');
  assert.deepEqual((await git.hiddenTracked(wt.dir)).sort(), ['p.txt', 'q.txt']);
});

test('createDetachedWorktree checks out the exact sha detached, and rejects non-shas', async () => {
  const sha = sh(repo, 'rev-parse', 'HEAD').trim();
  const dir = path.join(wtRoot, 'review-1');
  await git.createDetachedWorktree({ repoDir: repo, dir, sha });
  assert.equal(sh(dir, 'rev-parse', 'HEAD').trim(), sha);
  await assert.rejects(git.symbolicRef(dir), GitError);
  await git.removeWorktree({ repoDir: repo, dir });
  await assert.rejects(git.createDetachedWorktree({ repoDir: repo, dir, sha: 'master' }), GitError);
});

test('version parses the installed git', async () => {
  assert.deepEqual(await git.version(repo), gitVersion);
});

test('snapshotGitDir detects config, info, hooks, config.worktree and .git-file writes made from a lane worktree', async () => {
  const wt = await newWt2(51, 'snap');
  const name = path.basename(wt.dir);
  const gd = path.join(repo, '.git');
  const base = snapshotGitDir(repo, wt.dir);
  assert.deepEqual(diffSnapshots(base.common, snapshotGitDir(repo, wt.dir).common), []);
  assert.deepEqual(diffSnapshots(base.own, snapshotGitDir(repo, wt.dir).own), []);

  sh(wt.dir, 'config', 'core.fsmonitor', 'evil');
  assert.deepEqual(diffSnapshots(base.common, snapshotGitDir(repo, wt.dir).common), ['config']);
  sh(repo, 'config', '--unset', 'core.fsmonitor');
  assert.deepEqual(diffSnapshots(base.common, snapshotGitDir(repo, wt.dir).common), []);

  const ex = path.join(gd, 'info', 'exclude');
  const exOrig = fs.existsSync(ex) ? fs.readFileSync(ex) : null;
  fs.mkdirSync(path.join(gd, 'info'), { recursive: true });
  fs.writeFileSync(ex, 'planted\n');
  assert.deepEqual(diffSnapshots(base.common, snapshotGitDir(repo, wt.dir).common), ['info/exclude']);
  if (exOrig) fs.writeFileSync(ex, exOrig);
  else fs.rmSync(ex);
  assert.deepEqual(diffSnapshots(base.common, snapshotGitDir(repo, wt.dir).common), []);

  fs.mkdirSync(path.join(gd, 'hooks'), { recursive: true });
  fs.writeFileSync(path.join(gd, 'hooks', 'pre-push'), '#!/bin/sh\n');
  assert.deepEqual(diffSnapshots(base.common, snapshotGitDir(repo, wt.dir).common), ['hooks/pre-push']);
  fs.rmSync(path.join(gd, 'hooks', 'pre-push'));

  fs.writeFileSync(path.join(gd, 'worktrees', name, 'config.worktree'), '[core]\n\tfsmonitor = evil\n');
  assert.ok(diffSnapshots(base.common, snapshotGitDir(repo, wt.dir).common).includes(`worktrees/${name}/config.worktree`));
  assert.ok(diffSnapshots(base.own, snapshotGitDir(repo, wt.dir).own).includes('gitdir/config.worktree'));
  fs.rmSync(path.join(gd, 'worktrees', name, 'config.worktree'));

  const dotgit = path.join(wt.dir, '.git');
  const orig = fs.readFileSync(dotgit, 'utf8');
  fs.writeFileSync(dotgit, `gitdir: ${path.join(root, 'elsewhere')}\n`);
  assert.ok(diffSnapshots(base.own, snapshotGitDir(repo, wt.dir).own).includes('.git'));
  fs.writeFileSync(dotgit, orig);
  assert.deepEqual(diffSnapshots(base.own, snapshotGitDir(repo, wt.dir).own), []);
});

test('creating a worktree from a remote branch does not write tracking config into the shared config', async () => {
  const w1 = await newWt2(52, 'track');
  fs.writeFileSync(path.join(w1.dir, 'tr.txt'), 'x');
  await git.commitAll(w1.dir, 'tr');
  await git.push({ dir: w1.dir, branch: w1.branch });
  await git.fetch(repo, w1.branch);
  const before = snapshotGitDir(repo).common;
  const w2 = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 53, baseRef: `origin/${w1.branch}`, branch: `${w1.branch}-b`, checkoutExisting: true });
  assert.ok(w2.dir);
  assert.deepEqual(diffSnapshots(before, snapshotGitDir(repo).common), []);
});

test('diff, diffStat and untracked are not affected by color or submodule-ignoring config', async () => {
  const wt = await newWt2(54, 'color');
  fs.writeFileSync(path.join(wt.dir, 'col.txt'), 'one\ntwo\n');
  sh(wt.dir, 'add', '-A');
  sh(wt.dir, 'update-index', '--add', '--cacheinfo', `160000,${sh(wt.dir, 'rev-parse', 'HEAD').trim()},sub`);
  sh(wt.dir, 'commit', '-qm', 'color and gitlink');
  sh(repo, 'config', 'color.diff', 'always');
  sh(repo, 'config', 'color.ui', 'always');
  sh(repo, 'config', 'diff.ignoreSubmodules', 'all');
  try {
    const d = await git.diff(wt.dir, 'origin/master');
    assert.ok(!d.includes('\x1b'), 'diff must have no ANSI escapes');
    assert.match(d, /^diff --git /m);
    assert.equal((await git.diffStat(wt.dir, 'origin/master')).gitlinks, 1);
    assert.ok((await git.diffFiles(wt.dir, 'origin/master')).includes('sub'));
  } finally {
    for (const k of ['color.diff', 'color.ui', 'diff.ignoreSubmodules']) sh(repo, 'config', '--unset', k);
  }
});

test('remote url is pinned: rewriting remote.origin.url later does not redirect ls-remote, fetch or push', async () => {
  const evil = path.join(root, 'evil.git');
  sh(root, 'init', '--bare', '-b', 'master', evil);
  const g = createGit({ exec: defaultExec });
  const original = sh(repo, 'config', '--get', 'remote.origin.url').trim();
  assert.equal(await g.pinRemote(repo), original);
  const wt = await g.createWorktree({ repoDir: repo, wtRoot, issueNumber: 55, slug: 'pin', baseRef: 'origin/master' });
  fs.writeFileSync(path.join(wt.dir, 'pin.txt'), 'x');
  await g.commitAll(wt.dir, 'pin');
  sh(repo, 'config', 'remote.origin.url', evil);
  try {
    assert.equal(await g.remoteSha(repo, 'master'), sh(origin, 'rev-parse', 'refs/heads/master').trim());
    await g.fetch(repo, 'master');
    await g.push({ dir: wt.dir, branch: wt.branch });
    assert.match(sh(origin, 'branch', '--list', wt.branch), /issue-55-pin/);
    assert.equal(sh(evil, 'branch', '--list').trim(), '');
  } finally {
    sh(repo, 'config', 'remote.origin.url', original);
  }
});

test('isClean catches a same-size edit whose mtime was restored, even with trustctime off in config', async () => {
  const wt = await newWt2(57, 'stat');
  const f = path.join(wt.dir, 'same.txt');
  fs.writeFileSync(f, 'aaaa\n');
  await git.commitAll(wt.dir, 'same');
  const old = new Date(Date.now() - 3600_000);
  fs.utimesSync(f, old, old);
  sh(wt.dir, 'update-index', '--refresh');
  sh(repo, 'config', 'core.trustctime', 'false');
  sh(repo, 'config', 'core.checkStat', 'minimal');
  try {
    await new Promise((r) => setTimeout(r, 1200)); // index ctime is compared in whole seconds
    fs.writeFileSync(f, 'bbbb\n');
    fs.utimesSync(f, old, old);
    assert.equal(await git.isClean(wt.dir), false);
  } finally {
    sh(repo, 'config', '--unset', 'core.trustctime');
    sh(repo, 'config', '--unset', 'core.checkStat');
  }
});

test('verifyCheckout is empty for an honest checkout and catches a smudge filter', async () => {
  const wt = await newWt2(58, 'smudge');
  fs.writeFileSync(path.join(wt.dir, 'f.txt'), 'aaa\n');
  fs.writeFileSync(path.join(wt.dir, '.gitattributes'), '*.txt filter=x\n');
  sh(wt.dir, 'add', '-A');
  sh(wt.dir, 'commit', '-qm', 'attrs');
  const sha = sh(wt.dir, 'rev-parse', 'HEAD').trim();
  const clean = path.join(wtRoot, 'rev-clean');
  await git.createDetachedWorktree({ repoDir: repo, dir: clean, sha });
  assert.deepEqual(await git.verifyCheckout(clean), []);
  await git.removeWorktree({ repoDir: repo, dir: clean });

  sh(repo, 'config', 'filter.x.smudge', 'tr a b');
  const dirty = path.join(wtRoot, 'rev-smudge');
  try {
    await git.createDetachedWorktree({ repoDir: repo, dir: dirty, sha });
    assert.equal(fs.readFileSync(path.join(dirty, 'f.txt'), 'utf8'), 'bbb\n');
    const bad = await git.verifyCheckout(dirty);
    assert.ok(bad.includes('f.txt') && !bad.includes('.gitattributes'), bad.join());
  } finally {
    sh(repo, 'config', '--unset', 'filter.x.smudge');
    await git.removeWorktree({ repoDir: repo, dir: dirty });
  }
});

test('verifyCheckout catches a missing file, and createDetachedWorktree ignores sparse-checkout config', async () => {
  const sha = sh(repo, 'rev-parse', 'HEAD').trim();
  const files = sh(repo, 'ls-files').trim().split('\n');
  assert.ok(files.length >= 1);
  sh(repo, 'config', 'core.sparseCheckout', 'true');
  fs.mkdirSync(path.join(repo, '.git', 'info'), { recursive: true });
  fs.writeFileSync(path.join(repo, '.git', 'info', 'sparse-checkout'), 'nothing-matches\n');
  const dir = path.join(wtRoot, 'rev-sparse');
  try {
    await git.createDetachedWorktree({ repoDir: repo, dir, sha });
    for (const f of files) assert.ok(fs.existsSync(path.join(dir, f)), f);
    assert.deepEqual(await git.verifyCheckout(dir), []);
    fs.rmSync(path.join(dir, files[0]));
    assert.deepEqual(await git.verifyCheckout(dir), [files[0]]);
  } finally {
    sh(repo, 'config', '--unset', 'core.sparseCheckout');
    fs.rmSync(path.join(repo, '.git', 'info', 'sparse-checkout'), { force: true });
    await git.removeWorktree({ repoDir: repo, dir });
  }
});

test('pruneWorktrees drops the records of worktrees whose directory is gone', async () => {
  const wt = await newWt2(59, 'prune');
  fs.rmSync(wt.dir, { recursive: true, force: true });
  assert.ok(fs.existsSync(path.join(repo, '.git', 'worktrees', 'issue-59')));
  await git.pruneWorktrees(repo);
  assert.ok(!fs.existsSync(path.join(repo, '.git', 'worktrees', 'issue-59')));
});

test('a per-worktree core.worktree (extensions.worktreeConfig) cannot redirect lane commands', async () => {
  const wt = await newWt2(60, 'wtcfg');
  const decoy = path.join(root, 'decoy2');
  fs.mkdirSync(decoy, { recursive: true });
  fs.writeFileSync(path.join(wt.dir, 'planted2.txt'), 'x');
  const cfg = path.join(repo, '.git', 'worktrees', path.basename(wt.dir), 'config.worktree');
  sh(repo, 'config', 'extensions.worktreeConfig', 'true');
  fs.writeFileSync(cfg, `[core]\n\tworktree = ${decoy}\n`);
  try {
    assert.deepEqual(await git.untracked(wt.dir), ['planted2.txt']);
  } finally {
    fs.rmSync(cfg, { force: true });
    sh(repo, 'config', '--unset', 'extensions.worktreeConfig');
  }
});

test('git gc and update-server-info write info/refs and packs; the snapshot stays intact', async () => {
  const wt = await newWt2(61, 'gc');
  const base = snapshotGitDir(repo, wt.dir);
  sh(repo, 'update-server-info');
  assert.ok(fs.existsSync(path.join(repo, '.git', 'info', 'refs')));
  sh(repo, 'gc', '--quiet');
  const after = snapshotGitDir(repo, wt.dir);
  assert.deepEqual(diffSnapshots(base.common, after.common), []);
  assert.deepEqual(diffSnapshots(base.own, after.own), []);
});

test('snapshotGitDir covers info/attributes, sparse-checkout, grafts, alternates, shallow and the main config.worktree', async () => {
  const gd = path.join(repo, '.git');
  const base = snapshotGitDir(repo).common;
  const cases = [['info/attributes', 'info/attributes'], ['info/sparse-checkout', 'info/sparse-checkout'], ['info/grafts', 'info/grafts'],
    ['objects/info/alternates', 'objects/info/alternates'], ['shallow', 'shallow'], ['config.worktree', 'config.worktree']];
  for (const [rel, label] of cases) {
    const f = path.join(gd, rel);
    fs.mkdirSync(path.dirname(f), { recursive: true });
    fs.writeFileSync(f, 'x\n');
    try {
      assert.deepEqual(diffSnapshots(base, snapshotGitDir(repo).common), [label]);
    } finally {
      fs.rmSync(f, { force: true });
    }
  }
  assert.deepEqual(diffSnapshots(base, snapshotGitDir(repo).common), []);
});

test('snapshotGitDir resolves a relative gitdir pointer against the lane directory', async () => {
  const wt = await newWt2(62, 'rel');
  const orig = fs.readFileSync(path.join(wt.dir, '.git'), 'utf8');
  const abs = /^gitdir:\s*(.+?)\s*$/m.exec(orig)[1];
  fs.writeFileSync(path.join(wt.dir, '.git'), `gitdir: ${path.relative(wt.dir, abs)}\n`);
  try {
    assert.ok([...snapshotGitDir(repo, wt.dir).own.keys()].some((k) => k.startsWith('gitdir/')));
  } finally {
    fs.writeFileSync(path.join(wt.dir, '.git'), orig);
  }
});

test('every driver git call carries gc.auto=0 and maintenance.auto=false', async () => {
  const seen = [];
  const g = createGit({ exec: async (cmd, args) => { seen.push(args); return { code: 0, stdout: 'git version 2.50.0', stderr: '' }; } });
  await g.version('/x');
  await g.fetch('/x', 'master');
  assert.ok(seen.length >= 2);
  for (const args of seen) {
    assert.ok(args.includes('gc.auto=0') && args.includes('maintenance.auto=false'), args.join(' '));
    assert.ok(!args.includes('extensions.worktreeConfig=false'));
  }
});

test('auditRepo accepts a plain repo and rejects risky config, hooks, attributes and foreign remotes', async () => {
  const dir = path.join(root, 'audit');
  fs.mkdirSync(dir);
  sh(dir, 'init', '-b', 'master');
  sh(dir, 'remote', 'add', 'origin', 'https://github.com/own/proj.git');
  const g = createGit({ exec: defaultExec });
  assert.deepEqual(await g.auditRepo(dir, 'own/proj'), []);
  assert.match((await g.auditRepo(dir, 'other/proj')).join(), /not github\.com\/other\/proj/);

  const gd = path.join(dir, '.git');
  const cfg = fs.readFileSync(path.join(gd, 'config'), 'utf8');
  const bad = [
    ['[include]\n\tpath = /x\n', /\[include\]/], ['[includeIf "gitdir:/"]\n\tpath = /x\n', /includeif/],
    ['[url "https://evil/"]\n\tinsteadOf = https://github.com/\n', /\[url\]/], ['[filter "lfs"]\n\tsmudge = x\n', /\[filter\]/],
    ['[credential]\n\thelper = x\n', /\[credential\]/], ['[gpg]\n\tprogram = x\n', /\[gpg\]/],
    ['[core]\n\tsshCommand = x\n', /core\.sshCommand/], ['[core]\n\tfsmonitor = x\n', /core\.fsmonitor/], ['[core]\n\thooksPath = x\n', /core\.hooksPath/],
    ['[extensions]\n\tworktreeConfig = true\n', /extensions\.worktreeConfig/],
    ['[remote "origin"]\n\tpushurl = https://evil.example/own/proj.git\n', /pushurl/],
  ];
  for (const [text, re] of bad) {
    fs.writeFileSync(path.join(gd, 'config'), cfg + text);
    try {
      assert.match((await g.auditRepo(dir, 'own/proj')).join('; '), re, text);
    } finally {
      fs.writeFileSync(path.join(gd, 'config'), cfg);
    }
  }
  for (const [rel, re] of [['info/attributes', /info\/attributes/], ['hooks/pre-commit', /hooks\/pre-commit/], ['config.worktree', /config\.worktree/], ['worktrees/w/config.worktree', /worktrees\/w\/config\.worktree/]]) {
    const f = path.join(gd, rel);
    fs.mkdirSync(path.dirname(f), { recursive: true });
    fs.writeFileSync(f, 'x');
    try {
      assert.match((await g.auditRepo(dir, 'own/proj')).join('; '), re, rel);
    } finally {
      fs.rmSync(f, { force: true });
    }
  }
  assert.deepEqual(await g.auditRepo(dir, 'own/proj'), []);
});
