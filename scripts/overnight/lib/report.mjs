const iso = (ms) => new Date(ms).toISOString().replace('.000Z', 'Z');
const minutes = (ms) => `${Math.round(ms / 60000)} min`;

/**
 * state: { runId, startMs, endMs, spentUsd, prsOpened, stopReason }
 * events: [{ ts, issue, kind, detail?, pr? }] with kind in
 *   started | pr_opened | iteration | merged | needs_human | agent_crash | ci_infra_failure
 */
export function buildReport(state, events) {
  const byIssue = new Map();
  for (const e of events) {
    if (e.issue === undefined || e.issue === null) continue;
    if (!byIssue.has(e.issue)) byIssue.set(e.issue, []);
    byIssue.get(e.issue).push(e);
  }
  const last = (list, kind) => [...list].reverse().find((e) => e.kind === kind);
  const rows = [...byIssue.entries()].sort((a, b) => a[0] - b[0]).map(([issue, list]) => {
    const merged = last(list, 'merged');
    const human = last(list, 'needs_human');
    const pr = [...list].reverse().find((e) => e.pr)?.pr;
    const end = (merged ?? human ?? list[list.length - 1]).ts;
    return {
      issue, pr,
      iterations: list.filter((e) => e.kind === 'iteration').length,
      outcome: merged ? 'merged' : human ? 'needs-human' : 'in flight',
      reason: human?.detail ?? '',
      duration: end - list[0].ts,
    };
  });

  const merged = rows.filter((r) => r.outcome === 'merged');
  const human = rows.filter((r) => r.outcome === 'needs-human');
  const inFlight = rows.filter((r) => r.outcome === 'in flight');
  const crashes = events.filter((e) => e.kind === 'agent_crash').length;
  const infra = events.filter((e) => e.kind === 'ci_infra_failure').length;

  const out = [];
  out.push(`# Run ${state.runId}`, '');
  out.push(`- Started: ${iso(state.startMs)}`);
  out.push(`- Ended: ${iso(state.endMs)} (${minutes(state.endMs - state.startMs)})`);
  out.push(`- Stop reason: ${state.stopReason ?? 'unknown'}`);
  out.push(`- Issues attempted: ${rows.length}; merged: ${merged.length}; needs-human: ${human.length}; unfinished: ${inFlight.length}`);
  out.push(`- PRs opened: ${state.prsOpened ?? 0}`);
  out.push(`- Spend: $${(state.spentUsd ?? 0).toFixed(2)}`);
  out.push(`- Agent crashes or timeouts: ${crashes}; CI infrastructure failures: ${infra}`, '');

  out.push('## Merged', '');
  out.push(...(merged.length
    ? merged.map((r) => `- #${r.issue} via PR #${r.pr}: ${r.iterations} feedback loop(s), ${minutes(r.duration)}`)
    : ['None.']), '');

  out.push('## Needs human', '');
  out.push(...(human.length
    ? human.map((r) => `- #${r.issue}${r.pr ? ` (PR #${r.pr})` : ''}: ${r.reason} [${r.iterations} loop(s)]`)
    : ['None.']), '');

  if (inFlight.length) {
    out.push('## Unfinished', '');
    out.push(...inFlight.map((r) => `- #${r.issue}${r.pr ? ` (PR #${r.pr})` : ''}: ${r.iterations} loop(s)`), '');
  }

  out.push('## Look at first', '');
  const first = [
    ...human.map((r) => `- Resolve needs-human #${r.issue}: ${r.reason}`),
    ...inFlight.map((r) => `- Check unfinished #${r.issue}${r.pr ? ` (PR #${r.pr})` : ''}`),
    ...(crashes + infra >= 3 ? ['- Repeated agent or CI infrastructure failures: rerun `scripts/preflight.sh`'] : []),
  ];
  out.push(...(first.length ? first : ['- Nothing flagged. Skim the merged PRs.']), '');
  return out.join('\n');
}
