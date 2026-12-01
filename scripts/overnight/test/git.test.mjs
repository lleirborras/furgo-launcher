import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { createGit, GitError } from '../lib/git.mjs';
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
  sh(root, 'init', '--bare', '-b', 'main', origin);
  sh(repo, 'init', '-b', 'main');
  sh(repo, 'config', 'user.email', 't@example.com');
  sh(repo, 'config', 'user.name', 'T');
  sh(repo, 'config', 'commit.gpgsign', 'false');
  sh(repo, 'remote', 'add', 'origin', origin);
  fs.writeFileSync(path.join(repo, 'a.txt'), 'one\n');
  sh(repo, 'add', '-A');
  sh(repo, 'commit', '-m', 'init');
  sh(repo, 'push', 'origin', 'main');
  sh(repo, 'fetch', 'origin');
});

after(() => fs.rmSync(root, { recursive: true, force: true }));

test('diffFiles returns non-ASCII and special names byte-exact and unquoted', async () => {
  const wt = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 18, slug: 'names', baseRef: 'origin/main' });
  fs.mkdirSync(path.join(wt.dir, 'é'), { recursive: true });
  fs.writeFileSync(path.join(wt.dir, 'é', 'build.gradle.kts'), 'x\n');
  fs.writeFileSync(path.join(wt.dir, 'a b"c.txt'), 'y\n');
  await git.commitAll(wt.dir, 'names');
  const files = (await git.diffFiles(wt.dir, 'origin/main')).sort();
  assert.deepEqual(files, ['a b"c.txt', 'é/build.gradle.kts'].sort());
});

test('diffStat counts a committed binary file and its size', async () => {
  const wt = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 19, slug: 'bin', baseRef: 'origin/main' });
  fs.writeFileSync(path.join(wt.dir, 'x.png'), Buffer.from([0, 1, 2, 0, 255, 0, 7]));
  await git.commitAll(wt.dir, 'binary');
  const st = await git.diffStat(wt.dir, 'origin/main');
  assert.equal(st.binary, 1);
  assert.equal(st.files, 1);
  assert.ok(st.bytes >= 7);
});

test('diffStat counts a gitlink and the pre-image size of a deletion', async () => {
  const wt = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 20, slug: 'link', baseRef: 'origin/main' });
  const sha = execFileSync('git', ['rev-parse', 'HEAD'], { cwd: wt.dir, encoding: 'utf8' }).trim();
  execFileSync('git', ['update-index', '--add', '--cacheinfo', `160000,${sha},sub`], { cwd: wt.dir });
  execFileSync('git', ['rm', '-q', 'a.txt'], { cwd: wt.dir });
  execFileSync('git', ['-c', 'user.email=t@example.com', '-c', 'user.name=T', 'commit', '-q', '-m', 'gitlink and delete'], { cwd: wt.dir });
  const st = await git.diffStat(wt.dir, 'origin/main');
  assert.equal(st.gitlinks, 1);
  assert.ok(st.bytes > 0);
});

test('createWorktree makes the branch and directory, patchId and diffFiles see commits', async () => {
  const wt = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 7, slug: 'thing', baseRef: 'origin/main' });
  assert.equal(wt.branch, 'agent/issue-7-thing');
  assert.equal(wt.dir, path.join(wtRoot, 'issue-7'));
  assert.equal(await git.isClean(wt.dir), true);
  assert.equal(await git.patchId(wt.dir, 'origin/main'), '');

  fs.writeFileSync(path.join(wt.dir, 'b.txt'), 'two\n');
  assert.equal(await git.isClean(wt.dir), false);
  assert.match(await git.status(wt.dir), /b\.txt/);
  await git.commitAll(wt.dir, 'add b');
  assert.equal(await git.isClean(wt.dir), true);
  assert.deepEqual(await git.diffFiles(wt.dir, 'origin/main'), ['b.txt']);
  const st = await git.diffStat(wt.dir, 'origin/main');
  assert.ok(st.lines >= 1 && st.binary === 0 && st.files === 1 && st.bytes > 0);
  assert.match(await git.diff(wt.dir, 'origin/main'), /\+two/);
  const id = await git.patchId(wt.dir, 'origin/main');
  assert.match(id, /^[0-9a-f]{40}$/);
  assert.equal(await git.patchIdFromDiff(wt.dir, await git.diff(wt.dir, 'origin/main')), id);
  assert.match(await git.headSha(wt.dir), /^[0-9a-f]{40}$/);
});

test('patch-id survives a rebase onto a newer main and changes with the code', async () => {
  const wt = path.join(wtRoot, 'issue-7');
  const before = await git.patchId(wt, 'origin/main');
  fs.writeFileSync(path.join(repo, 'c.txt'), 'main moved\n');
  sh(repo, 'add', '-A');
  sh(repo, 'commit', '-m', 'main moves');
  sh(repo, 'push', 'origin', 'main');
  await git.fetch(repo, 'main');
  assert.deepEqual(await git.rebase(wt, 'origin/main'), { ok: true });
  assert.equal(await git.patchId(wt, 'origin/main'), before);

  fs.appendFileSync(path.join(wt, 'b.txt'), 'three\n');
  await git.commitAll(wt, 'more');
  assert.notEqual(await git.patchId(wt, 'origin/main'), before);
});

test('isClean ignores listed paths', async () => {
  fs.writeFileSync(path.join(repo, 'STOP'), '');
  assert.equal(await git.isClean(repo), false);
  assert.equal(await git.isClean(repo, { ignore: ['STOP'] }), true);
  fs.rmSync(path.join(repo, 'STOP'));
});

test('push only accepts agent branches and publishes them', async () => {
  const wt = path.join(wtRoot, 'issue-7');
  await assert.rejects(git.push({ dir: wt, branch: 'main' }), GitError);
  await git.push({ dir: wt, branch: 'agent/issue-7-thing' });
  assert.match(sh(origin, 'branch', '--list', 'agent/*'), /agent\/issue-7-thing/);
});

test('rebase conflict is aborted and reported', async () => {
  const wt = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 8, slug: 'clash', baseRef: 'origin/main' });
  fs.writeFileSync(path.join(wt.dir, 'a.txt'), 'branch side\n');
  await git.commitAll(wt.dir, 'branch edit');
  fs.writeFileSync(path.join(repo, 'a.txt'), 'main side\n');
  sh(repo, 'add', '-A');
  sh(repo, 'commit', '-m', 'main edit');
  sh(repo, 'push', 'origin', 'main');
  await git.fetch(repo, 'main');
  const res = await git.rebase(wt.dir, 'origin/main');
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
  const wt = await git.createWorktree({ repoDir: repo, wtRoot, issueNumber: 8, slug: 'clash', baseRef: 'origin/main' });
  assert.equal(wt.branch, 'agent/issue-8-clash');
  assert.equal(fs.existsSync(wt.dir), true);
});

const newWt = (n, slug) => git.createWorktree({ repoDir: repo, wtRoot, issueNumber: n, slug, baseRef: 'origin/main' });

test('diffStat counts symlinks', async () => {
  const wt = await newWt(30, 'sym');
  fs.symlinkSync('/etc/passwd', path.join(wt.dir, 'link'));
  await git.commitAll(wt.dir, 'symlink');
  const st = await git.diffStat(wt.dir, 'origin/main');
  assert.equal(st.symlinks, 1);
  assert.equal(st.gitlinks, 0);
});

test('a branch-supplied .gitattributes cannot hide a binary file', { skip: !hasAttrSource && 'needs git >= 2.40 for --attr-source' }, async () => {
  const wt = await newWt(31, 'attrs');
  fs.writeFileSync(path.join(wt.dir, '.gitattributes'), '* diff\n');
  fs.writeFileSync(path.join(wt.dir, 'x.bin'), Buffer.from([0, 1, 2, 0, 255, 0, 7]));
  await git.commitAll(wt.dir, 'attrs and binary');
  const st = await git.diffStat(wt.dir, 'origin/main');
  assert.equal(st.binary, 1, 'x.bin must still be seen as binary');
});

test('diffStat parses a path with a newline and counts it once', async () => {
  const wt = await newWt(32, 'nl');
  fs.writeFileSync(path.join(wt.dir, 'a\nb.txt'), 'x\ny\n');
  await git.commitAll(wt.dir, 'newline path');
  const st = await git.diffStat(wt.dir, 'origin/main');
  assert.equal(st.files, 1);
  assert.equal(st.lines, 2);
  assert.deepEqual(await git.diffFiles(wt.dir, 'origin/main'), ['a\nb.txt']);
});

test('diffStat fails closed on an unparseable numstat record', async () => {
  const bad = createGit({ exec: async (cmd, args, o) => (args.includes('--numstat') ? { code: 0, stdout: 'x\ty\tf\0', stderr: '' } : defaultExec(cmd, args, o)) });
  const wt = await newWt(33, 'bad');
  fs.writeFileSync(path.join(wt.dir, 'f.txt'), 'x\n');
  await git.commitAll(wt.dir, 'f');
  await assert.rejects(bad.diffStat(wt.dir, 'origin/main'), GitError);
});

test('guards read an explicit sha, not HEAD, and push publishes exactly that sha', async () => {
  const wt = await newWt(34, 'sha');
  fs.writeFileSync(path.join(wt.dir, 'one.txt'), 'one\n');
  await git.commitAll(wt.dir, 'one');
  const guarded = await git.headSha(wt.dir);
  const idGuarded = await git.patchId(wt.dir, 'origin/main');
  fs.writeFileSync(path.join(wt.dir, 'two.txt'), 'two\n');
  await git.commitAll(wt.dir, 'two');
  assert.deepEqual(await git.diffFiles(wt.dir, 'origin/main', guarded), ['one.txt']);
  assert.equal((await git.diffStat(wt.dir, 'origin/main', guarded)).files, 1);
  assert.doesNotMatch(await git.diff(wt.dir, 'origin/main', guarded), /two/);
  assert.equal(await git.patchId(wt.dir, 'origin/main', guarded), idGuarded);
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
  const base = sh(wt.dir, 'merge-base', 'HEAD', 'origin/main').trim();
  const gate = execFileSync('sh', ['-c', `git diff ${base} HEAD | git patch-id --stable | cut -d' ' -f1`], { cwd: wt.dir, encoding: 'utf8' }).trim();
  assert.match(gate, /^[0-9a-f]{40}$/);
  assert.equal(await git.patchId(wt.dir, 'origin/main'), gate);
});

const newWt2 = (n, slug) => git.createWorktree({ repoDir: repo, wtRoot, issueNumber: n, slug, baseRef: 'origin/main' });
const gateEnv = { ...process.env, GIT_CONFIG_GLOBAL: '/dev/null', GIT_CONFIG_NOSYSTEM: '1' };
const gatePatchId = (dir) => execFileSync('sh', ['-c', 'git diff "$(git merge-base HEAD origin/main)" HEAD | git patch-id --stable | cut -d" " -f1'], { cwd: dir, encoding: 'utf8', env: gateEnv }).trim();

test('patchId equals the pr-gate.yml computation for a pure rename and a rename with edits', async () => {
  const wt = await newWt2(40, 'ren');
  sh(wt.dir, 'mv', 'a.txt', 'renamed.txt');
  await git.commitAll(wt.dir, 'rename');
  assert.equal(await git.patchId(wt.dir, 'origin/main'), gatePatchId(wt.dir));
  fs.appendFileSync(path.join(wt.dir, 'renamed.txt'), 'more\n');
  await git.commitAll(wt.dir, 'edit');
  assert.equal(await git.patchId(wt.dir, 'origin/main'), gatePatchId(wt.dir));
});

test('a branch-writable repo config cannot change the patch-id or the diff', async () => {
  const wt = await newWt2(41, 'cfg');
  fs.writeFileSync(path.join(wt.dir, 'cfg.txt'), 'a\nb\nc\nd\ne\nf\ng\nh\n');
  await git.commitAll(wt.dir, 'cfg');
  const want = gatePatchId(wt.dir);
  const wantDiff = await git.diff(wt.dir, 'origin/main');
  for (const [k, v] of [['diff.noprefix', 'true'], ['diff.algorithm', 'patience'], ['diff.context', '9'], ['diff.renames', 'false'], ['diff.srcPrefix', 'x/']]) sh(repo, 'config', k, v);
  try {
    assert.equal(await git.patchId(wt.dir, 'origin/main'), want);
    assert.equal(await git.diff(wt.dir, 'origin/main'), wantDiff);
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
  const sha = await git.remoteSha(repo, 'main');
  fs.writeFileSync(path.join(repo, 'moved.txt'), 'x\n');
  sh(repo, 'add', '-A');
  sh(repo, 'commit', '-m', 'moved');
  sh(repo, 'push', 'origin', 'main');
  await git.fetchSha(repo, sha);
  assert.equal(sh(repo, 'cat-file', '-t', sha).trim(), 'commit');
  await assert.rejects(git.fetchSha(repo, 'main'), GitError);
});

test('remoteSha reads origin, and push passes --no-follow-tags with an explicit sha', async () => {
  assert.equal(await git.remoteSha(repo, 'main'), sh(origin, 'rev-parse', 'refs/heads/main').trim());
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
  await assert.rejects(git.createDetachedWorktree({ repoDir: repo, dir, sha: 'main' }), GitError);
});

test('version parses the installed git', async () => {
  assert.deepEqual(await git.version(repo), gitVersion);
});
