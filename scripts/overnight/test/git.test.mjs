import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { createGit, GitError } from '../lib/git.mjs';
import { defaultExec } from '../lib/claude.mjs';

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

test('a branch-supplied .gitattributes cannot hide a binary file', async () => {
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
