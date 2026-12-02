import { createHash } from 'node:crypto';
import { defaultExec } from './claude.mjs';

const RETRYABLE = /\b(403|429|502|503|504)\b|rate limit|secondary rate limit|ETIMEDOUT|ECONNRESET|ENOTFOUND|EAI_AGAIN|connection reset|timeout|timed out|TLS handshake|unexpected EOF|temporarily unavailable/i;

export class GhError extends Error {
  constructor(args, result) {
    super(`gh ${args.slice(0, 3).join(' ')} failed (${result.code}): ${(result.stderr ?? '').trim().slice(0, 300)}`);
    this.name = 'GhError';
    this.code = result.code;
    this.stderr = result.stderr ?? '';
  }
}

export function runIdFromLink(link) {
  const m = /\/actions\/runs\/(\d+)/.exec(link ?? '');
  return m ? m[1] : null;
}

const ISSUE_FIELDS = 'number,title,body,labels,state';
const PR_FIELDS = 'number,title,body,headRefName,headRefOid,isDraft,labels,mergeable,mergeStateStatus,state,baseRefName,createdAt';

const normLabels = (labels) => (labels ?? []).map((l) => (typeof l === 'string' ? l : l.name));
const normIssue = (i) => ({ ...i, labels: normLabels(i.labels), state: String(i.state).toLowerCase() });
const normPr = (p) => ({ ...p, labels: normLabels(p.labels), state: String(p.state).toUpperCase() });

export function createGh({ exec = defaultExec, repo, sleep, random = Math.random, maxRetries = 5, baseDelayMs = 1000 }) {
  async function once(args, { input } = {}) {
    const res = await exec('gh', args, { input });
    if (res.code !== 0) throw new GhError(args, res);
    return res.stdout;
  }

  async function withRetry(fn) {
    for (let attempt = 0; ; attempt++) {
      try {
        return await fn();
      } catch (e) {
        const retryable = e instanceof GhError && RETRYABLE.test(e.stderr);
        if (!retryable || attempt >= maxRetries) throw e;
        await sleep(baseDelayMs * 2 ** attempt + random() * baseDelayMs);
      }
    }
  }

  const run = (args, opts) => withRetry(() => once(args, opts));
  const json = async (args) => JSON.parse(await run(args));
  const R = ['--repo', repo];

  const getIssue = async (number) => normIssue(await json(['issue', 'view', String(number), ...R, '--json', ISSUE_FIELDS]));
  const listComments = async (number) => {
    const pages = await json(['api', `repos/${repo}/issues/${number}/comments`, '--paginate', '--slurp']);
    return pages.flat();
  };

  async function editLabels(number, { add = [], remove = [] }) {
    if (add.length === 0 && remove.length === 0) return;
    const args = ['issue', 'edit', String(number), ...R];
    if (add.length) args.push('--add-label', add.join(','));
    if (remove.length) args.push('--remove-label', remove.join(','));
    await run(args);
  }

  return {
    async listIssues({ state = 'open', labels = [], limit = 300 } = {}) {
      const args = ['issue', 'list', ...R, '--state', state, '--limit', String(limit), '--json', ISSUE_FIELDS];
      for (const l of labels) args.push('--label', l);
      return (await json(args)).map(normIssue);
    },
    getIssue,
    async listPullRequests({ state = 'open', limit = 100 } = {}) {
      const prs = await json(['pr', 'list', ...R, '--state', state, '--limit', String(limit), '--json', PR_FIELDS]);
      return prs.map(normPr);
    },
    async getPullRequest(number) {
      return normPr(await json(['pr', 'view', String(number), ...R, '--json', PR_FIELDS]));
    },
    getPrDiff: (number) => run(['pr', 'diff', String(number), ...R]),
    async getPrFiles(number) {
      const pr = await json(['pr', 'view', String(number), ...R, '--json', 'files']);
      return pr.files.map((f) => f.path);
    },
    listComments,
    async getViewerLogin() {
      return (await run(['api', 'user', '--jq', '.login'])).trim();
    },
    async listAgentBranches() {
      const refs = await json(['api', `repos/${repo}/git/matching-refs/heads/agent/`, '--paginate', '--slurp']);
      return refs.flat().map((r) => r.ref.replace('refs/heads/', ''));
    },
    addLabels: (number, labels) => editLabels(number, { add: labels }),
    removeLabels: (number, labels) => editLabels(number, { remove: labels }),
    async setStatusLabel(number, status) {
      const issue = await getIssue(number);
      const target = status ? (status.startsWith('status:') ? status : `status:${status}`) : null;
      const current = issue.labels.filter((l) => l.startsWith('status:'));
      await editLabels(number, {
        add: target && !current.includes(target) ? [target] : [],
        remove: current.filter((l) => l !== target),
      });
    },
    async comment(number, body, { marker } = {}) {
      if (!marker) {
        await once(['issue', 'comment', String(number), ...R, '--body-file', '-'], { input: body });
        return { posted: true };
      }
      const tag = `<!-- driver-marker:${marker}:${createHash('sha1').update(body).digest('hex').slice(0, 12)} -->`;
      return withRetry(async () => {
        const existing = await listComments(number);
        if (existing.some((c) => c.body?.includes(tag))) return { posted: false };
        await once(['issue', 'comment', String(number), ...R, '--body-file', '-'], { input: `${body}\n${tag}` });
        return { posted: true };
      });
    },
    async createPr({ branch, title, body, base = 'master' }) {
      return withRetry(async () => {
        const found = JSON.parse(await once(['pr', 'list', ...R, '--head', branch, '--state', 'open', '--json', 'number,url']));
        if (found.length) return { number: found[0].number, url: found[0].url, existing: true };
        const out = await once(['pr', 'create', ...R, '--head', branch, '--base', base, '--title', title, '--body-file', '-'], { input: body });
        const url = out.trim().split('\n').pop();
        const m = /\/pull\/(\d+)/.exec(url);
        if (!m) throw new Error(`cannot parse PR number from: ${url}`);
        return { number: Number(m[1]), url, existing: false };
      });
    },
    convertToDraft: (number) => run(['pr', 'ready', String(number), ...R, '--undo']),
    updateBranch: (number) => run(['pr', 'update-branch', String(number), ...R]),
    async mergePr(number, sha) {
      if (!/^[0-9a-f]{40}([0-9a-f]{24})?$/.test(sha ?? '')) throw new Error('mergePr needs the head sha the gate evaluated');
      return withRetry(async () => {
        const pr = JSON.parse(await once(['pr', 'view', String(number), ...R, '--json', 'state']));
        if (String(pr.state).toUpperCase() === 'MERGED') return { merged: true, already: true };
        await once(['pr', 'merge', String(number), ...R, '--squash', '--delete-branch', '--match-head-commit', sha]);
        return { merged: true, already: false };
      });
    },
    async checks(number) {
      // gh pr checks exits non-zero while checks are pending or failing but still prints the JSON
      const res = await exec('gh', ['pr', 'checks', String(number), ...R, '--json', 'name,state,bucket,link,workflow,completedAt'], {});
      try {
        const parsed = JSON.parse(res.stdout);
        if (Array.isArray(parsed)) return parsed;
      } catch { /* fall through */ }
      if (res.code === 0 || /no checks reported/i.test(res.stderr ?? '')) return [];
      throw new GhError(['pr', 'checks', String(number)], res);
    },
    rerunFailed: (runId) => run(['run', 'rerun', String(runId), ...R, '--failed']),
    async failedLogTail(runId, lines = 60) {
      const out = await run(['run', 'view', String(runId), ...R, '--log-failed']);
      return out.split('\n').slice(-lines).join('\n');
    },
    async createIssue({ title, body, labels = [] }) {
      const args = ['issue', 'create', ...R, '--title', title, '--body-file', '-'];
      for (const l of labels) args.push('--label', l);
      const out = await once(args, { input: body });
      const m = /\/issues\/(\d+)/.exec(out);
      return { number: m ? Number(m[1]) : null, url: out.trim() };
    },
    closeIssue: (number) => run(['issue', 'close', String(number), ...R]),
  };
}

export const GH_WRITE_METHODS = [
  'addLabels', 'removeLabels', 'setStatusLabel', 'comment', 'createPr', 'convertToDraft',
  'updateBranch', 'mergePr', 'rerunFailed', 'createIssue', 'closeIssue',
];
