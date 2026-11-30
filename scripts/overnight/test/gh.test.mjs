import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createGh, GhError, runIdFromLink } from '../lib/gh.mjs';

const ok = (stdout = '') => ({ code: 0, stdout, stderr: '' });
const err = (stderr, code = 1) => ({ code, stdout: '', stderr });

function harness(handler) {
  const calls = [];
  const sleeps = [];
  const exec = async (cmd, args, opts = {}) => {
    calls.push({ cmd, args, input: opts.input });
    return handler(args, calls.length, opts);
  };
  const gh = createGh({ exec, repo: 'o/r', sleep: async (ms) => { sleeps.push(ms); }, random: () => 0.5 });
  return { gh, calls, sleeps };
}

test('runIdFromLink extracts the run id', () => {
  assert.equal(runIdFromLink('https://github.com/o/r/actions/runs/123/job/9'), '123');
  assert.equal(runIdFromLink('https://example.com'), null);
});

test('listIssues passes --repo and normalizes labels and state', async () => {
  const { gh, calls } = harness(() => ok(JSON.stringify([{ number: 1, title: 't', body: 'b', state: 'OPEN', labels: [{ name: 'overnight' }] }])));
  const issues = await gh.listIssues({ state: 'all' });
  assert.deepEqual(issues[0].labels, ['overnight']);
  assert.equal(issues[0].state, 'open');
  assert.equal(calls[0].cmd, 'gh');
  assert.ok(calls[0].args.includes('--repo') && calls[0].args.includes('o/r'));
});

test('retries rate limits with exponential backoff and jitter', async () => {
  const { gh, calls, sleeps } = harness((args, n) => (n < 4 ? err('HTTP 429: secondary rate limit') : ok('[]')));
  assert.deepEqual(await gh.listIssues(), []);
  assert.equal(calls.length, 4);
  assert.deepEqual(sleeps, [1500, 2500, 4500]);
});

test('gives up after 5 retries', async () => {
  const { gh, calls } = harness(() => err('HTTP 403: rate limit exceeded'));
  await assert.rejects(gh.listIssues(), GhError);
  assert.equal(calls.length, 6);
});

test('does not retry other failures', async () => {
  const { gh, calls } = harness(() => err('HTTP 404: Not Found'));
  await assert.rejects(gh.getIssue(5), /404/);
  assert.equal(calls.length, 1);
});

test('retries transient network errors', async () => {
  const { gh, calls } = harness((args, n) => (n === 1 ? err('dial tcp: i/o timeout') : ok('[]')));
  await gh.listPullRequests();
  assert.equal(calls.length, 2);
});

test('comment with a marker skips when the same marker and body exist', async () => {
  let posted = null;
  const { gh } = harness((args, n, opts) => {
    if (args[0] === 'api') return ok(JSON.stringify([posted ? [{ body: posted }] : []]));
    posted = opts.input;
    return ok();
  });
  assert.deepEqual(await gh.comment(7, 'hello', { marker: 'm1' }), { posted: true });
  assert.match(posted, /driver-marker:m1:/);
  assert.deepEqual(await gh.comment(7, 'hello', { marker: 'm1' }), { posted: false });
  assert.deepEqual(await gh.comment(7, 'changed', { marker: 'm1' }), { posted: true });
});

test('comment retry after a 429 on post does not duplicate', async () => {
  const bodies = [];
  let failedOnce = false;
  const { gh } = harness((args, n, opts) => {
    if (args[0] === 'api') return ok(JSON.stringify([bodies.map((b) => ({ body: b }))]));
    if (!failedOnce) { failedOnce = true; bodies.push(opts.input); return err('HTTP 429'); }
    bodies.push(opts.input);
    return ok();
  });
  const r = await gh.comment(7, 'x', { marker: 'm' });
  assert.deepEqual(r, { posted: false });
  assert.equal(bodies.length, 1);
});

test('comment without a marker is never retried', async () => {
  const { gh, calls } = harness(() => err('HTTP 429'));
  await assert.rejects(gh.comment(7, 'x'));
  assert.equal(calls.length, 1);
});

test('createPr returns an existing PR for the branch', async () => {
  const { gh, calls } = harness(() => ok(JSON.stringify([{ number: 9, url: 'https://github.com/o/r/pull/9' }])));
  const pr = await gh.createPr({ branch: 'agent/issue-1-x', title: 't', body: 'b' });
  assert.deepEqual(pr, { number: 9, url: 'https://github.com/o/r/pull/9', existing: true });
  assert.equal(calls.length, 1);
});

test('createPr creates and parses the number', async () => {
  const { gh, calls } = harness((args) => (args[1] === 'list' ? ok('[]') : ok('https://github.com/o/r/pull/12\n')));
  const pr = await gh.createPr({ branch: 'agent/issue-1-x', title: 't', body: 'the body' });
  assert.equal(pr.number, 12);
  assert.equal(calls[1].input, 'the body');
});

test('setStatusLabel removes other status labels in one edit', async () => {
  const { gh, calls } = harness((args) => (args[1] === 'view'
    ? ok(JSON.stringify({ number: 3, title: '', body: '', state: 'OPEN', labels: [{ name: 'status:ready' }, { name: 'overnight' }] }))
    : ok()));
  await gh.setStatusLabel(3, 'in-progress');
  const edit = calls[1].args;
  assert.equal(edit[edit.indexOf('--add-label') + 1], 'status:in-progress');
  assert.equal(edit[edit.indexOf('--remove-label') + 1], 'status:ready');
});

test('setStatusLabel is a no-op when already set', async () => {
  const { gh, calls } = harness(() => ok(JSON.stringify({ number: 3, title: '', body: '', state: 'OPEN', labels: [{ name: 'status:ready' }] })));
  await gh.setStatusLabel(3, 'ready');
  assert.equal(calls.length, 1);
});

test('mergePr squashes and deletes the branch, and skips an already merged PR', async () => {
  let state = 'OPEN';
  const { gh, calls } = harness((args) => {
    if (args[1] === 'view') return ok(JSON.stringify({ state }));
    state = 'MERGED';
    return ok();
  });
  const sha = 'a'.repeat(40);
  assert.equal((await gh.mergePr(4, sha)).already, false);
  const merge = calls.find((c) => c.args[1] === 'merge').args;
  assert.ok(merge.includes('--squash') && merge.includes('--delete-branch'));
  assert.equal(merge[merge.indexOf('--match-head-commit') + 1], sha);
  assert.equal((await gh.mergePr(4, sha)).already, true);
  await assert.rejects(gh.mergePr(4), /head sha/);
});

test('checks parses JSON even when gh exits non-zero', async () => {
  const rows = [{ name: 'ci-ok', state: 'PENDING', bucket: 'pending', link: '' }];
  const { gh } = harness(() => ({ code: 8, stdout: JSON.stringify(rows), stderr: '' }));
  assert.deepEqual(await gh.checks(4), rows);
});

test('checks returns [] when none are reported', async () => {
  const { gh } = harness(() => err("no checks reported on the 'x' branch"));
  assert.deepEqual(await gh.checks(4), []);
});

test('createIssue is not retried', async () => {
  const { gh, calls } = harness(() => err('HTTP 429'));
  await assert.rejects(gh.createIssue({ title: 't', body: 'b' }));
  assert.equal(calls.length, 1);
});

test('listComments flattens paginated pages', async () => {
  const { gh } = harness(() => ok(JSON.stringify([[{ id: 1 }], [{ id: 2 }]])));
  assert.deepEqual((await gh.listComments(1)).map((c) => c.id), [1, 2]);
});

test('rerunFailed and updateBranch build the expected commands', async () => {
  const { gh, calls } = harness(() => ok());
  await gh.rerunFailed('55');
  await gh.updateBranch(6);
  assert.deepEqual(calls[0].args.slice(0, 3), ['run', 'rerun', '55']);
  assert.ok(calls[0].args.includes('--failed'));
  assert.deepEqual(calls[1].args.slice(0, 3), ['pr', 'update-branch', '6']);
});
