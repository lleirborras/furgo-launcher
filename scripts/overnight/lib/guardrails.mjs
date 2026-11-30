// Choices where the spec is silent:
// - acceptedAdrIds: ADR ids (e.g. 'ADR-0003') that the PR body references AND that are accepted;
//   the caller filters. A non-empty list clears only the build.gradle* dependency-line rule;
//   catalog, verification and build-config files always go to needs-human (ADR-0012).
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

const DEP_LINE = /(?<![\w"'.])(?:"?(?:\w*[Ii]mplementation|api|(?:debug|release|test|androidTest)Api|compileOnly|runtimeOnly|(?:debug|release|test|androidTest)(?:Compile|Runtime)Only|annotationProcessor|ksp|kapt|classpath|coreLibraryDesugaring)"?(?:\s*\(|\s+["'\w])|(?:kotlin|alias)\s*\(|add\s*\(\s*["']\w+["']\s*,|id\s*(?:\(\s*|\s+)["'])/

// Always needs a human, whatever ADR the issue cites (ADR-0012, supply-chain and build-integrity files).
const ALWAYS_HUMAN_FILE = /\.(jar|aar|so|dex|apk|zip|keystore|jks)$|(^|\/)(verification-metadata\.xml|gradle\.properties|gradlew(\.bat)?)$|^gradle\/wrapper\/|^(buildSrc|build-logic)\/|(^|\/)[\w.-]*\.versions\.toml$|(^|\/)(?!build\.gradle)[\w.-]+\.gradle(\.kts)?$/
// settings.gradle* may change modules; changes to repositories or resolution rules need a human.
const SETTINGS_FILE = /(^|\/)settings\.gradle(\.kts)?$/
const SETTINGS_RISK = /sourceControl|gitRepository|buildCache|plugins\s*\{|projectDir|versionCatalogs|startParameter|\burl\b|content\s*\{|includeGroup|exclusiveContent|repositories|dependencyResolutionManagement|pluginManagement|RepositoriesMode|maven\s*[({]|mavenLocal|google\s*\(|mavenCentral|gradlePluginPortal|includeBuild|apply\s+from|buildscript/

// Always a human in build.gradle*, whatever ADR the issue cites: remote or local script plugins, file dependencies, extra repositories.
const BUILD_ALWAYS_RISK = /\bapply\s*\(?\s*from|\bfiles\s*\(|\bfileTree\s*\(|\bflatDir\b|\brepositories\s*\{|\bmaven\s*[({]|\bmavenLocal\b/

const basename = (p) => p.slice(p.lastIndexOf('/') + 1)
const norm = (p) => p.replace(/^\.?\//, '')

function protectedReason(path) {
  const p = norm(path)
  const base = basename(p)
  if (p.startsWith('.github/')) return '.github/'
  if (p.startsWith('.claude/')) return '.claude/'
  if (p.startsWith('docs/workflow/')) return 'docs/workflow/'
  if (p.startsWith('scripts/')) return 'scripts/'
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

// Returns [{ file, text }] for every added line.
function addedLines(diffText) {
  const out = []
  let file = null
  for (const line of String(diffText ?? '').replace(/\r\n/g, '\n').split('\n')) {
    if (line.startsWith('+++ ')) {
      const t = line.slice(4).trim()
      file = t === '/dev/null' ? null : t.replace(/^b\//, '')
    } else if (line.startsWith('--- ')) {
      continue
    } else if (line.startsWith('+')) {
      out.push({ file, text: line.slice(1) })
    }
  }
  return out
}

// Returns [{ file, text }] for every removed line (file taken from the old path when the file is deleted).
function removedLines(diffText) {
  const out = []
  let oldFile = null
  let file = null
  for (const line of String(diffText ?? '').replace(/\r\n/g, '\n').split('\n')) {
    if (line.startsWith('--- ')) {
      const t = line.slice(4).trim()
      oldFile = t === '/dev/null' ? null : t.replace(/^a\//, '')
    } else if (line.startsWith('+++ ')) {
      const t = line.slice(4).trim()
      file = t === '/dev/null' ? oldFile : t.replace(/^b\//, '')
    } else if (line.startsWith('-')) {
      out.push({ file, text: line.slice(1) })
    }
  }
  return out
}

// Removes block-comment spans and a trailing // comment so a dependency line cannot hide behind one.
function stripComments(text) {
  const s = String(text).replace(/\/\*.*?\*\//g, ' ').replace(/\/\/.*$/, '').trim()
  return s.startsWith('*') || s.startsWith('/*') ? '' : s
}

function changedLineCount(diffText) {
  let n = 0
  for (const line of String(diffText ?? '').replace(/\r\n/g, '\n').split('\n')) {
    if (line.startsWith('+++ ') || line.startsWith('--- ')) continue
    if (line.startsWith('+') || line.startsWith('-')) n++
  }
  return n
}

export function checkDiff({ files, diffText, meta, acceptedAdrIds = [] }) {
  const violations = []
  const add = (rule, detail, action) => violations.push({ rule, detail, action })
  const added = addedLines(diffText)

  for (const f of files) {
    const why = protectedReason(f)
    if (why) add('protected-path', `${f} (${why})`, 'needs-human')
  }

  // ADR-0012: supply-chain and build-integrity files always need a human, whatever ADR the issue cites.
  // libs.versions.toml (the main catalog) is covered by the ADR rule below plus the verification-metadata rule.
  for (const f of files) {
    const n = norm(f)
    if (ALWAYS_HUMAN_FILE.test(n) && basename(n) !== 'libs.versions.toml' && !SETTINGS_FILE.test(n)) {
      add('dependency-change', `${f} changed (ADR-0012: needs a human)`, 'needs-human')
    }
  }
  const settingsSeen = new Set()
  for (const { file, text } of [...added, ...removedLines(diffText)]) {
    if (file && SETTINGS_FILE.test(norm(file)) && SETTINGS_RISK.test(stripComments(text)) && !settingsSeen.has(file)) {
      settingsSeen.add(file)
      add('dependency-change', `${file} changes repositories, resolution rules or build sources (ADR-0012: needs a human)`, 'needs-human')
    }
  }
  const buildSeen = new Set()
  for (const { file, text } of [...added, ...removedLines(diffText)]) {
    if (file && basename(file).startsWith('build.gradle') && BUILD_ALWAYS_RISK.test(stripComments(text)) && !buildSeen.has(file)) {
      buildSeen.add(file)
      add('dependency-change', `${file} adds a script plugin, file dependency or repository (ADR-0012: needs a human)`, 'needs-human')
    }
  }

  if (acceptedAdrIds.length === 0) {
    for (const f of files) {
      if (basename(norm(f)) === 'libs.versions.toml') add('dependency-change', `${f} changed without an accepted ADR`, 'needs-human')
    }
    const seen = new Set()
    for (const { file, text } of added) {
      if (file && basename(file).startsWith('build.gradle') && DEP_LINE.test(stripComments(text)) && !seen.has(file)) {
        seen.add(file)
        add('dependency-change', `${file} adds a dependency without an accepted ADR`, 'needs-human')
      }
    }
  }

  const limit = SIZE_LIMIT[meta?.size] ?? SIZE_LIMIT.M
  const changed = changedLineCount(diffText)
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
