import { test } from 'node:test'
import assert from 'node:assert/strict'
import { checkDiff } from '../lib/guardrails.mjs'

const meta = { size: 'S', files_hint: ['app/src/main/java/**/home/**'] }
const HOME = 'app/src/main/java/x/home/Grid.kt'

function diff(file, added = [], removed = []) {
  return [
    `diff --git a/${file} b/${file}`,
    `--- a/${file}`,
    `+++ b/${file}`,
    `@@ -1,${removed.length} +1,${added.length} @@`,
    ...removed.map((l) => `-${l}`),
    ...added.map((l) => `+${l}`),
    '',
  ].join('\n')
}
const rules = (r) => r.violations.map((v) => v.rule)
const check = (o) => checkDiff({ files: [HOME], diffText: diff(HOME, ['val x = 1']), meta, acceptedAdrIds: [], ...o })

test('clean diff', () => {
  assert.deepEqual(check({}), { violations: [] })
})

test('empty inputs', () => {
  assert.deepEqual(checkDiff({ files: [], diffText: '', meta, acceptedAdrIds: [] }), { violations: [] })
})

test('protected paths', () => {
  const files = ['.github/workflows/x.yml', '.claude/agents/a.md', 'docs/workflow/x.md', 'scripts/a.sh', 'app/release.jks', 'k/debug.keystore', 'app/.env', '.env.local', HOME]
  const r = check({ files })
  const prot = r.violations.filter((v) => v.rule === 'protected-path')
  assert.equal(prot.length, 8)
  assert.ok(prot.every((v) => v.action === 'needs-human'))
  assert.equal(check({ files: ['docs/specs/a.md', 'app/scripts/x.kt', 'my.environment'] }).violations.length, 0)
})

test('.claude/ is protected at any depth', () => {
  const files = ['module/.claude/x', 'a/b/.CLAUDE/settings.json', './.claude/x']
  const prot = check({ files }).violations.filter((v) => v.rule === 'protected-path')
  assert.equal(prot.length, 3)
  assert.equal(check({ files: ['app/not.claude/x.kt', 'app/.claudex/y'] }).violations.length, 0)
})

test('non-ASCII paths fail closed', () => {
  for (const f of ['ſcripts/overnight/driver.mjs', 'gradle.propertieſ', 'app/é.kt']) {
    const r = check({ files: [f] })
    assert.ok(rules(r).includes('non-ascii-path'), f)
    assert.ok(r.violations.filter((v) => v.rule === 'non-ascii-path').every((v) => v.action === 'needs-human'))
  }
  assert.ok(!rules(check({})).includes('non-ascii-path'))
})

test('an added line that looks like a file header cannot re-attribute later lines', () => {
  const d = [
    'diff --git a/app/src/main/java/x/home/Grid.kt b/app/src/main/java/x/home/Grid.kt',
    '--- a/app/src/main/java/x/home/Grid.kt',
    '+++ b/app/src/main/java/x/home/Grid.kt',
    '@@ -1,1 +1,3 @@',
    '+++ b/README.md',
    '+@Ignore',
    ' ctx',
    '',
  ].join('\n')
  const r = check({ diffText: d })
  const m = r.violations.find((v) => v.rule === 'skip-or-stub-marker')
  assert.ok(m)
  assert.match(m.detail, /Grid\.kt/)
  assert.ok(!r.violations.some((v) => /README/.test(v.detail)))
  // an added line whose text starts with "+ b/" must not re-attribute later lines either
  const d2 = d.replace('+++ b/README.md', '++ b/README.md')
  assert.match(check({ diffText: d2 }).violations.find((v) => v.rule === 'skip-or-stub-marker').detail, /Grid\.kt/)
  // a removed line whose text starts with "-- " looks like a `--- ` header; it must still count toward the size limit
  const big = diff(HOME, [], Array.from({ length: 301 }, () => '- sql comment'))
  assert.ok(rules(check({ diffText: big })).includes('diff-size'))
})

test('a colored or otherwise unreadable diff fails closed', () => {
  const colored = ['\x1b[1mdiff --git a/x b/x\x1b[m', '\x1b[36m@@ -0,0 +1 @@\x1b[m', '\x1b[32m+@Ignore\x1b[m', ''].join('\n')
  const r = check({ diffText: colored })
  assert.ok(rules(r).includes('unparseable-diff'))
  assert.ok(r.violations.filter((v) => v.rule === 'unparseable-diff').every((v) => v.action === 'needs-human'))
  assert.ok(!rules(check({ diffText: diff(HOME, ['val x = 1']) })).includes('unparseable-diff'))
})

test('parsed changed lines must equal the count git reported', () => {
  const d = diff(HOME, ['val a = 1', 'val b = 2'], ['val old = 0'])
  assert.deepEqual(rules(check({ diffText: d, expectedChanged: 3 })), [])
  const r = check({ diffText: d, expectedChanged: 2 })
  assert.ok(rules(r).includes('diff-count-mismatch'))
  assert.ok(r.violations.every((v) => v.action === 'needs-human'))
})

test('diff size: S limit 300, M limit 800', () => {
  const lines = (n) => Array.from({ length: n }, (_, i) => `val a${i} = ${i}`)
  assert.equal(check({ diffText: diff(HOME, lines(300)) }).violations.length, 0)
  const big = check({ diffText: diff(HOME, lines(301)) })
  assert.deepEqual(rules(big), ['diff-size'])
  assert.equal(big.violations[0].action, 'block')
  const m = { size: 'M', files_hint: meta.files_hint }
  assert.equal(check({ meta: m, diffText: diff(HOME, lines(800)) }).violations.length, 0)
  assert.deepEqual(rules(check({ meta: m, diffText: diff(HOME, lines(400), lines(401).map((l) => 'old' + l)) })), ['diff-size'])
})

test('files outside files_hint: more than 5 flagged, tests excluded', () => {
  const outside = (n) => Array.from({ length: n }, (_, i) => `other/F${i}.kt`)
  assert.equal(check({ files: [HOME, ...outside(5)] }).violations.length, 0)
  const r = check({ files: [HOME, ...outside(6)] })
  assert.deepEqual(rules(r), ['outside-files-hint'])
  assert.equal(r.violations[0].action, 'needs-human')
  const tests = Array.from({ length: 10 }, (_, i) => `app/src/test/java/x/T${i}.kt`)
  assert.equal(check({ files: [HOME, ...outside(5), ...tests, 'app/src/androidTest/java/A.kt'] }).violations.length, 0)
})

test('files_hint glob matching and empty hint', () => {
  const m = { size: 'S', files_hint: ['app/src/**/home/**', 'core/*.kt', 'docs/x.md'] }
  const files = ['app/src/main/java/home/A.kt', 'app/src/home/B.kt', 'core/C.kt', 'docs/x.md']
  assert.equal(check({ meta: m, files }).violations.length, 0)
  const far = ['core/sub/D.kt', 'core/E.txt', 'docs/y.md', 'app/src/main/other/F.kt', 'z/G.kt', 'z/H.kt']
  assert.deepEqual(rules(check({ meta: m, files: [...files, ...far] })), ['outside-files-hint'])
  assert.equal(check({ meta: { size: 'S', files_hint: [] }, files: far }).violations.length, 0)
})

test('secrets', () => {
  const samples = [
    'val k = "AKIAABCDEFGHIJKLMNOP"',
    '-----BEGIN RSA PRIVATE KEY-----',
    '-----BEGIN PRIVATE KEY-----',
    '-----BEGIN OPENSSH PRIVATE KEY-----',
    'token = ghp_' + 'a'.repeat(36),
    'token = gho_' + 'B'.repeat(36),
    'key = sk-' + 'x'.repeat(24),
  ]
  for (const s of samples) {
    const r = check({ diffText: diff(HOME, [s]) })
    assert.deepEqual(rules(r), ['secret'], s)
    assert.equal(r.violations[0].action, 'block')
    assert.ok(!r.violations[0].detail.includes(s))
  }
  assert.equal(check({ diffText: diff(HOME, ['val k = "sk-short"', 'AKIA123']) }).violations.length, 0)
})

test('secrets: also in markdown and removed lines are ignored', () => {
  assert.deepEqual(rules(check({ diffText: diff('README.md', ['AKIAABCDEFGHIJKLMNOP']) })), ['secret'])
  assert.equal(check({ diffText: diff(HOME, [], ['AKIAABCDEFGHIJKLMNOP']) }).violations.length, 0)
})

test('skip and stub markers', () => {
  const samples = ['@Ignore', '@Ignore("flaky")', '@Disabled', 'assumeTrue(false)', 'TODO("later")', 'throw NotImplementedError()', '// TODO: fix']
  for (const s of samples) {
    const r = check({ diffText: diff(HOME, [s]) })
    assert.deepEqual(rules(r), ['skip-or-stub-marker'], s)
    assert.equal(r.violations[0].action, 'block')
  }
  assert.equal(check({ diffText: diff(HOME, ['@IgnoreThis', 'assumeTrue(ready)', 'todo list']) }).violations.length, 0)
  assert.equal(check({ diffText: diff('docs/notes.md', ['TODO: write this']) }).violations.length, 0)
  assert.equal(check({ diffText: diff(HOME, [], ['@Ignore']) }).violations.length, 0)
})

test('multiple violations and dedup per file', () => {
  const d = diff(HOME, ['@Ignore', '@Ignore', 'TODO: a', 'TODO: b'])
  const r = check({ diffText: d, files: [HOME, '.github/x.yml'] })
  assert.deepEqual(rules(r).sort(), ['protected-path', 'skip-or-stub-marker', 'skip-or-stub-marker'])
})

test('CRLF diff text and multi-file attribution', () => {
  const d = (diff(HOME, ['val ok = 1']) + diff('app/src/main/java/x/home/Other.kt', ['@Ignore'])).replace(/\n/g, '\r\n')
  const r = check({ diffText: d })
  assert.equal(r.violations.length, 1)
  assert.match(r.violations[0].detail, /Other\.kt/)
})

test('unicode content is fine; a non-ASCII path needs a human', () => {
  assert.deepEqual(checkDiff({ files: [HOME], diffText: diff(HOME, ['val s = "ñ ✓"']), meta, acceptedAdrIds: [] }), { violations: [] })
  const f = 'app/src/main/java/x/home/Cuadrícula日本.kt'
  assert.deepEqual(rules(checkDiff({ files: [f], diffText: diff(f, ['val s = 1']), meta, acceptedAdrIds: [] })), ['non-ascii-path'])
})

test('dependency: build and supply-chain files always need a human, whatever ADR is cited', () => {
  const files = ['build.gradle', 'app/build.gradle.kts', 'settings.gradle.kts', 'deps.gradle', 'gradle/libs.versions.toml', 'gradle/extra.versions.toml',
    'gradle/verification-metadata.xml', 'gradle.properties', 'gradle/gradle-daemon-jvm.properties', 'gradle/wrapper/gradle-wrapper.properties', 'gradlew', 'gradlew.bat',
    'buildSrc/src/main/kotlin/x.kt', 'build-logic/a/b.kt', '.gitattributes', '.gitmodules', 'app/libs/evil.aar', 'libs/X.JAR', 'app/release.AAB', 'signing/release.p12', 'x.keystore', 'tools/wake/scenario.sh', 'local.properties', 'app/lint-baseline.xml', 'app/proguard-rules.pro', 'x.main.kts', 'signing/app.pk8', 'certs/ca.CRT', 'gradle.lockfile', 'app/dependencies.lockfile', '.tool-versions', '.java-version', 'mise.toml']
  for (const f of files) {
    const r = check({ files: [f], acceptedAdrIds: ['ADR-0003', 'ADR-0012'] })
    assert.ok(rules(r).includes('dependency-change'), f)
    assert.ok(r.violations.every((v) => v.action === 'needs-human'), f)
  }
})

test('dependency: ordinary source, resources and docs are unaffected', () => {
  for (const f of ['app/src/main/java/x/home/Foo.kt', 'app/src/test/java/x/FooTest.kt', 'app/src/main/res/xml/network_security_config.xml', 'docs/specs/a.md', 'app/gradle_notes.txt', 'my.gradle.notes.md']) {
    assert.equal(check({ files: [f] }).violations.length, 0, f)
  }
})

test('non-ASCII paths: names from git -z reach the rules unquoted', () => {
  for (const f of ['libs/é.jar', 'buildSrc/é/x.kt', 'ünï/build.gradle.kts', '.github/workflows/é.yml']) {
    assert.ok(check({ files: [f] }).violations.length > 0, f)
  }
})

test('protected paths match case-insensitively', () => {
  for (const f of ['Scripts/overnight/x.mjs', '.GitHub/workflows/ci.yml', '.Claude/agents/a.md', 'Docs/Workflow/x.md']) {
    assert.ok(rules(check({ files: [f] })).includes('protected-path'), f)
  }
})

test('agent instruction and config files are protected, case-insensitively', () => {
  for (const f of ['CLAUDE.md', 'claude.md', 'Claude.MD', 'AGENTS.md', 'agents.MD', '.mcp.json', 'app/CLAUDE.md', 'a/b/claude.md', './CLAUDE.md', 'docs/agents.md', 'app/.mcp.json', 'CLAUDE.local.md', 'x/Claude.Local.md']) {
    const { violations } = checkDiff({ files: [f], diffText: '', meta: { size: 'S' } });
    assert.ok(violations.some((v) => v.rule === 'protected-path' && v.action === 'needs-human'), f);
  }
  assert.equal(checkDiff({ files: ['app/MYCLAUDE.md', 'docs/my-agents.md', 'app/mcp.json'], diffText: '', meta: { size: 'S' } }).violations.filter((v) => v.rule === 'protected-path').length, 0);
});
