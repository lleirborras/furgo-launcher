// Mirrors .github/workflows/pr-gate.yml: same marker regex, same precedence (missing, stale, failing)
// and same description strings. encodeVerdict throws on an unknown role or verdict.

export const ROLES = ['reviewer', 'security-reviewer']
const MARKER = /<!-- agent-verdict: (\{.*?\}) -->/s

function neutralize(text) {
  return String(text ?? '').replaceAll('<!--', '&lt;!--')
}

export function encodeVerdict({ role, verdict, patchId, headSha, summary, findings = [] }) {
  if (!ROLES.includes(role)) throw new Error(`unknown role: ${role}`)
  if (verdict !== 'PASS' && verdict !== 'FAIL') throw new Error(`unknown verdict: ${verdict}`)
  const json = JSON.stringify({ role, verdict, patch_id: patchId, head_sha: headSha })
  const lines = [`<!-- agent-verdict: ${json} -->`, '', `**${role}: ${verdict}**`]
  if (summary) lines.push('', neutralize(summary))
  if (findings.length) {
    lines.push('')
    for (const f of findings) {
      const where = f.file ? ` \`${f.file}${f.line ? `:${f.line}` : ''}\`` : ''
      lines.push(`- ${neutralize(f.severity)}${where}: ${neutralize(f.summary)}${f.fix ? ` Fix: ${neutralize(f.fix)}` : ''}`)
    }
  }
  return lines.join('\n')
}

export function decodeVerdict(commentBody) {
  if (typeof commentBody !== 'string') return null
  const m = commentBody.match(MARKER)
  if (!m) return null
  let v
  try {
    v = JSON.parse(m[1])
  } catch {
    return null
  }
  if (v === null || typeof v !== 'object' || !ROLES.includes(v.role)) return null
  return { role: v.role, verdict: v.verdict, patch_id: v.patch_id, head_sha: v.head_sha }
}

export function evaluateGate({ comments, botLogin, patchId, headSha, requiredRoles = ROLES }) {
  if (!botLogin) {
    return { state: 'failure', description: 'repository variable AGENT_BOT_LOGIN is not set', latest: {} }
  }
  const latest = {}
  for (const c of comments) {
    if (c?.user?.login !== botLogin) continue
    const v = decodeVerdict(c.body)
    if (!v || !requiredRoles.includes(v.role)) continue
    latest[v.role] = v
  }
  const missing = requiredRoles.filter((r) => !latest[r])
  const stale = requiredRoles.filter((r) => latest[r] && (latest[r].patch_id !== patchId || (headSha !== undefined && latest[r].head_sha !== headSha)))
  const failing = requiredRoles.filter((r) => latest[r] && latest[r].verdict !== 'PASS')
  let state = 'success'
  let description = 'reviewer and security-reviewer PASS on current diff'
  if (missing.length) {
    state = 'pending'
    description = 'waiting for verdict: ' + missing.join(', ')
  } else if (stale.length) {
    state = 'pending'
    description = 'verdict is for an older diff: ' + stale.join(', ')
  } else if (failing.length) {
    state = 'failure'
    description = 'FAIL verdict from: ' + failing.join(', ')
  }
  return { state, description, latest }
}
