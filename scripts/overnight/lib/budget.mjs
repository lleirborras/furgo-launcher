// Choices where the spec is silent:
// - shouldStop mutates state when the circuit breaker trips (clears counters, counts the trip), as the
//   spec requires. First trip returns { stop: false, pause: 20 min }; the second returns stop: true.
// - The caller sets state.stopFileExists before calling shouldStop.
// - `ok` and `merged` reset all three consecutive counters; `ci_failure` (a real test failure) and
//   `pr_opened` touch no breaker counter.

const HOUR_MS = 3600 * 1000
const SOFT_MS = 30 * 60 * 1000
export const PAUSE_MS = 20 * 60 * 1000
const LIMITS = { ciInfra: 3, crash: 3, needsHuman: 5 }

export function createRunState({ startMs, maxHours, maxPrs, budgetUsd, maxParallel }) {
  return {
    startMs,
    maxHours,
    maxPrs,
    budgetUsd,
    maxParallel,
    prsOpened: 0,
    merged: 0,
    spentUsd: 0,
    needsHumanTotal: 0,
    consecutive: { ciInfra: 0, crash: 0, needsHuman: 0 },
    breakerTrips: 0,
    stopFileExists: false,
  }
}

export function shouldStop(state, nowMs) {
  const elapsed = nowMs - state.startMs
  const limitMs = state.maxHours * HOUR_MS
  const softDeadline = elapsed >= limitMs - SOFT_MS
  const stop = (reason) => ({ stop: true, reason, softDeadline })

  if (state.stopFileExists) return stop('stop-file')
  if (elapsed >= limitMs) return stop('max-hours')
  if (state.prsOpened >= state.maxPrs) return stop('max-prs')
  if (state.spentUsd >= state.budgetUsd) return stop('budget')

  const c = state.consecutive
  const tripped =
    c.ciInfra >= LIMITS.ciInfra ? 'ci-infra-failures'
    : c.crash >= LIMITS.crash ? 'agent-crashes'
    : c.needsHuman >= LIMITS.needsHuman ? 'needs-human-streak'
    : null
  if (tripped) {
    state.breakerTrips++
    state.consecutive = { ciInfra: 0, crash: 0, needsHuman: 0 }
    const reason = `circuit-breaker: ${tripped}`
    if (state.breakerTrips >= 2) return stop(reason)
    return { stop: false, pause: PAUSE_MS, reason, softDeadline }
  }
  return { stop: false, softDeadline }
}

export function recordOutcome(state, { kind }) {
  const c = state.consecutive
  switch (kind) {
    case 'merged':
      state.merged++
      c.ciInfra = c.crash = c.needsHuman = 0
      break
    case 'ok':
      c.ciInfra = c.crash = c.needsHuman = 0
      break
    case 'pr_opened':
      state.prsOpened++
      break
    case 'needs_human':
      c.needsHuman++
      state.needsHumanTotal++
      if (state.needsHumanTotal >= 3) state.maxParallel = 1
      break
    case 'agent_crash':
      c.crash++
      break
    case 'ci_infra_failure':
      c.ciInfra++
      break
    case 'ci_failure':
      break
    default:
      throw new Error(`unknown outcome kind: ${kind}`)
  }
  return state
}

export function recordSpend(state, usd) {
  state.spentUsd += usd
  return state
}
