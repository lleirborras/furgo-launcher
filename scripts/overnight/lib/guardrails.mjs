// Choices where the spec is silent:
// - acceptedAdrIds: ADR ids (e.g. 'ADR-0003') that the PR body references AND that are accepted;
//   the caller filters. It no longer relaxes anything: build and supply-chain files always go to needs-human (ADR-0012).
// - Actions follow implementation-workflow.md section 7: protected paths, dependencies and
//   out-of-hint files -> needs-human; size, secrets and skip/TODO markers -> block.
// - Size limits: S 300, M 800 changed lines (added + removed); any other size uses the M limit.
// - Empty meta.files_hint means unknown, so the outside-hint rule is skipped.
// - Marker rule ignores .md files. One violation per rule and file (and marker/pattern).

const SIZE_LIMIT = { S: 300, M: 800 }
const MAX_OUTSIDE = 5

const SECRETS = [
  ['aws access key', /AKIA[0-9A-Z]{16}/],
  ['private key block', /-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----/],
  ['github token ghp_', /ghp_[A-Za-z0-9]{36}/],
  ['github token gho_', /gho_[A-Za-z0-9]{36}/],
  ['api key sk-', /sk-[A-Za-z0-9]{20,}/],
]

const MARKERS = [
  ['@Ignore', /@Ignore\b/],
  ['@Disabled', /@Disabled\b/],
  ['assumeTrue(false', /assumeTrue\(false/],
  ['TODO(', /TODO\(/],
  ['NotImplementedError', /NotImplementedError/],
  ['TODO:', /TODO:/],
]

// ADR-0012, fail closed: build and supply-chain files are never changed unattended. Line-matching on build
// scripts was tried and abandoned: every review pass found another way to hide a dependency, a repository
// or a remote script. Relax this only once CI verifies dependencies (gradle/verification-metadata.xml on master).
const ALWAYS_HUMAN_FILE = new RegExp([
  '\\.(jar|aar|so|dex|apk|aab|class|war|klib|oat|vdex|odex|zip|tar|tgz|gz|7z|keystore|jks|p12|pfx|bks|pem|pk8|p8|key|der|crt|cer)$',
  '(^|/)(verification-metadata\\.xml|gradle\\.properties|gradle-daemon-jvm\\.properties|gradlew(\\.bat)?|\\.gitattributes|\\.gitmodules|libs\\.versions\\.toml)$',
  '^gradle/wrapper/',
  '(^|/)([^/]*\\.lockfile|\\.java-version|\\.tool-versions|mise\\.toml|\\.mise\\.toml|\\.sdkmanrc)$',
  '^tools/',
  '(^|/)(local\\.properties|lint(-baseline)?\\.xml|detekt[^/]*\\.(yml|yaml|xml)|\\.editorconfig|\\.ktlint[^/]*)$',
  '[^/]*proguard[^/]*\\.pro$|(^|/)consumer-rules\\.pro$|\\.main\\.kts$',
  '^(buildSrc|build-logic)/',
  '(^|/)[^/]*\\.versions\\.toml$',
  '(^|/)[^/]+\\.gradle(\\.kts)?$',
].join('|'), 'i')

const basename = (p) => p.slice(p.lastIndexOf('/') + 1)
const norm = (p) => p.replace(/^\.?\//, '')

function protectedReason(path) {
  const p = norm(path).toLowerCase()
  const base = basename(p)
  if (p.startsWith('.github/')) return '.github/'
  if (/(^|\/)\.claude\//.test(p)) return '.claude/'
  if (p.startsWith('docs/workflow/')) return 'docs/workflow/'
  if (p.startsWith('scripts/')) return 'scripts/'
  if (['claude.md', 'claude.local.md', 'agents.md', '.mcp.json'].includes(base)) return 'agent instruction/config file'
  if (base.endsWith('.jks') || base.endsWith('.keystore')) return 'signing file'
  if (base.startsWith('.env')) return '.env file'
  return null
}

function globToRegExp(glob) {
  let re = ''
  const g = norm(glob)
  for (let i = 0; i < g.length; i++) {
    const c = g[i]
    if (c === '*') {
      if (g[i + 1] === '*') {
        i++
        if (g[i + 1] === '/') {
          i++
          re += '(?:.*/)?'
        } else re += '.*'
      } else re += '[^/]*'
    } else if (c === '?') re += '[^/]'
    else re += c.replace(/[.+^${}()|[\]\\]/g, '\\$&')
  }
  return new RegExp(`^${re}$`)
}

function isTestPath(path) {
  const segs = norm(path).split('/')
  return segs.slice(0, -1).some((s) => ['test', 'tests', 'androidTest', 'testFixtures'].includes(s))
}

// Parses a unified diff by its structure: the current file comes from `diff --git` / `+++` headers, and inside a
// hunk exactly the counted number of lines is consumed, so an added line like `++ b/x` or `+++ b/x` is content.
// Returns { added: [{ file, text }], changed } where changed counts added and removed lines.
const DIFF_HEADER = /^(--- |index |old mode|new mode|new file mode|deleted file mode|similarity index|dissimilarity index|rename (from|to)|copy (from|to)|Binary files |GIT binary patch)/

function parseDiff(diffText) {
  const added = []
  let changed = 0
  let hunks = 0
  let unknown = 0
  let file = null
  let oldLeft = 0
  let newLeft = 0
  for (const line of String(diffText ?? '').replace(/\r\n/g, '\n').split('\n')) {
    if (oldLeft > 0 || newLeft > 0) {
      if (line.startsWith('+')) {
        added.push({ file, text: line.slice(1) })
        changed++
        newLeft--
      } else if (line.startsWith('-')) {
        changed++
        oldLeft--
      } else if (line.startsWith('\\')) {
        // "\ No newline at end of file"
      } else {
        oldLeft--
        newLeft--
      }
      continue
    }
    const hunk = /^@@ -\d+(?:,(\d+))? \+\d+(?:,(\d+))? @@/.exec(line)
    if (hunk) {
      hunks++
      oldLeft = hunk[1] === undefined ? 1 : Number(hunk[1])
      newLeft = hunk[2] === undefined ? 1 : Number(hunk[2])
      continue
    }
    const head = /^diff --git a\/.* b\/(.*)$/.exec(line)
    if (head) file = head[1]
    else if (line.startsWith('+++ ')) {
      const t = line.slice(4).trim()
      file = t === '/dev/null' ? null : t.replace(/^b\//, '')
    } else if (line !== '' && !DIFF_HEADER.test(line)) unknown++
  }
  return { added, changed, hunks, unknown }
}

// expectedChanged: the changed-line count git reported separately (numstat). A different parsed count, or a diff the
// parser cannot read at all, fails closed: the content rules below would otherwise run on lines they never saw.
export function checkDiff({ files, diffText, meta, acceptedAdrIds = [], expectedChanged }) {
  const violations = []
  const add = (rule, detail, action) => violations.push({ rule, detail, action })
  const { added, changed, hunks, unknown } = parseDiff(diffText)
  if (hunks === 0 && unknown > 0) add('unparseable-diff', 'the diff has content but no hunk header the guards can read', 'needs-human')
  if (expectedChanged !== undefined && expectedChanged !== changed) add('diff-count-mismatch', `parsed ${changed} changed lines, git reported ${expectedChanged}`, 'needs-human')

  for (const f of files) {
    // Look-alike letters (U+017F long s and the like) can fold onto real paths on case-insensitive filesystems.
    if (/[^\x00-\x7f]/.test(f)) add('non-ascii-path', `${f} (non-ASCII paths need a human)`, 'needs-human')
  }

  for (const f of files) {
    const why = protectedReason(f)
    if (why) add('protected-path', `${f} (${why})`, 'needs-human')
  }

  for (const f of files) {
    if (ALWAYS_HUMAN_FILE.test(norm(f))) add('dependency-change', `${f} changed (ADR-0012: build and supply-chain files need a human)`, 'needs-human')
  }

  const limit = SIZE_LIMIT[meta?.size] ?? SIZE_LIMIT.M
  if (changed > limit) add('diff-size', `${changed} changed lines exceeds limit ${limit} for size ${meta?.size}`, 'block')

  const hints = meta?.files_hint ?? []
  if (hints.length > 0) {
    const regs = hints.map(globToRegExp)
    const outside = files.filter((f) => !isTestPath(f) && !regs.some((r) => r.test(norm(f))))
    if (outside.length > MAX_OUTSIDE) {
      add('outside-files-hint', `${outside.length} files outside files_hint: ${outside.join(', ')}`, 'needs-human')
    }
  }

  const seenSecret = new Set()
  const seenMarker = new Set()
  for (const { file, text } of added) {
    for (const [name, re] of SECRETS) {
      const key = `${file}|${name}`
      if (re.test(text) && !seenSecret.has(key)) {
        seenSecret.add(key)
        add('secret', `${file ?? 'unknown file'}: ${name}`, 'block')
      }
    }
    if (file?.endsWith('.md')) continue
    for (const [name, re] of MARKERS) {
      const key = `${file}|${name}`
      if (re.test(text) && !seenMarker.has(key)) {
        seenMarker.add(key)
        add('skip-or-stub-marker', `${file ?? 'unknown file'}: ${name}`, 'block')
      }
    }
  }

  return { violations }
}
