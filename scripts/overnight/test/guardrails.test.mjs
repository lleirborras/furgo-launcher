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
    '@@ -1,1 +1,1 @@',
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

test('dependency: libs.versions.toml', () => {
  const r = check({ files: ['gradle/libs.versions.toml', HOME] })
  assert.deepEqual(rules(r), ['dependency-change'])
  assert.equal(r.violations[0].action, 'needs-human')
  // an accepted ADR clears the catalog rule but never the verification-metadata rule (ADR-0012)
  assert.deepEqual(check({ files: ['gradle/libs.versions.toml'], acceptedAdrIds: ['ADR-0003'] }).violations, [])
  assert.deepEqual(rules(check({ files: ['gradle/verification-metadata.xml'], acceptedAdrIds: ['ADR-0012'] })), ['dependency-change'])
})

test('dependency: added lines in build.gradle', () => {
  for (const line of ['    implementation("com.x:y:1.0")', "    implementation 'com.x:y:1.0'", '    api(libs.foo)', '    ksp(libs.room)', '    kapt libs.x', '    testImplementation(libs.junit)']) {
    const r = check({ diffText: diff('app/build.gradle.kts', [line]), files: ['app/build.gradle.kts'] })
    assert.deepEqual(rules(r).filter((x) => x === 'dependency-change'), ['dependency-change'], line)
  }
  const ok = check({ diffText: diff('app/build.gradle.kts', ['    implementation(libs.x)']), files: ['app/build.gradle.kts'], acceptedAdrIds: ['ADR-0001'] })
  assert.equal(ok.violations.length, 0)
})

test('dependency: removed lines, other lines and other files do not count', () => {
  const d = diff('app/build.gradle.kts', ['    minSdk = 26', '    buildConfigField("String", "api", "x")'], ['    implementation(libs.old)'])
  assert.equal(check({ diffText: d, files: ['app/build.gradle.kts'] }).violations.length, 0)
  const other = diff('app/src/main/java/x/home/Foo.kt', ['    implementation(libs.x)'])
  assert.equal(check({ diffText: other }).violations.length, 0)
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

test('unicode paths and content', () => {
  const f = 'app/src/main/java/x/home/Cuadrícula日本.kt'
  assert.deepEqual(checkDiff({ files: [f], diffText: diff(f, ['val s = "ñ ✓"']), meta, acceptedAdrIds: [] }), { violations: [] })
})

test('dependency: always-human build-integrity files', () => {
  for (const f of ['gradle.properties', 'gradle/wrapper/gradle-wrapper.properties', 'gradlew', 'gradlew.bat', 'buildSrc/src/main/kotlin/x.kt', 'build-logic/a/b.kt', 'gradle/extra.versions.toml', 'deps.gradle', 'app/gradle/verification-metadata.xml']) {
    assert.deepEqual(rules(check({ files: [f], acceptedAdrIds: ['ADR-0012'] })), ['dependency-change'], f)
  }
  for (const f of ['build.gradle', 'app/build.gradle.kts', 'settings.gradle.kts']) {
    assert.deepEqual(check({ files: [f], acceptedAdrIds: ['ADR-0012'] }).violations, [], f)
  }
})

test('dependency: settings.gradle include is fine, repository changes need a human', () => {
  const ok = check({ diffText: diff('settings.gradle.kts', ['include(":vehicle-obd")']), files: ['settings.gradle.kts'], acceptedAdrIds: ['ADR-0003'] })
  assert.deepEqual(ok.violations, [])
  for (const line of ['    maven { url = uri("https://x") }', '  repositories {', '  repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)', 'apply from: "x.gradle"']) {
    const r = check({ diffText: diff('settings.gradle.kts', [line]), files: ['settings.gradle.kts'], acceptedAdrIds: ['ADR-0003'] })
    assert.deepEqual(rules(r), ['dependency-change'], line)
  }
})

test('dependency: wider configuration names, fewer false positives', () => {
  for (const line of ['    runtimeOnly("x:y:1")', '    debugImplementation(libs.x)', '    classpath("x:y:1")', '    id("com.x.plugin")', '    kotlin("plugin.serialization")', '    alias(libs.plugins.x)', '    "implementation"("a:b:1")', '    add("implementation", "a:b:1")']) {
    const r = check({ diffText: diff('app/build.gradle.kts', [line]), files: ['app/build.gradle.kts'] })
    assert.deepEqual(rules(r).filter((x) => x === 'dependency-change'), ['dependency-change'], line)
  }
  for (const line of ['    // keep the id stable', '    // Only runs in release', '    readOnly(true)', '    targetApi(26)', '    * implementation notes', '    minSdk = 26']) {
    const r = check({ diffText: diff('app/build.gradle.kts', [line]), files: ['app/build.gradle.kts'] })
    assert.equal(r.violations.length, 0, line)
  }
})

test('dependency: comments cannot hide a dependency line', () => {
  for (const line of ['    /**/ implementation("evil:x:1")', '    /* x */ api("a:b:1")', '    implementation("a:b:1") // fine']) {
    const r = check({ diffText: diff('app/build.gradle.kts', [line]), files: ['app/build.gradle.kts'] })
    assert.deepEqual(rules(r).filter((x) => x === 'dependency-change'), ['dependency-change'], line)
  }
})

test('dependency: binaries, script plugins, file dependencies and extra repositories are always human', () => {
  for (const f of ['app/libs/evil.aar', 'libs/x.jar', 'app/src/main/jniLibs/x.so', 'x.apk']) {
    assert.deepEqual(rules(check({ files: [f], acceptedAdrIds: ['ADR-0003'] })), ['dependency-change'], f)
  }
  for (const line of ['apply(from = "https://x/y.gradle")', "apply from: 'deps.gradle'", '    implementation(files("libs/a.aar"))', '    implementation(fileTree("libs"))', '    repositories { maven { url = uri("x") } }', '    flatDir { dirs("libs") }']) {
    const r = check({ diffText: diff('app/build.gradle.kts', [line]), files: ['app/build.gradle.kts'], acceptedAdrIds: ['ADR-0003'] })
    assert.deepEqual(rules(r), ['dependency-change'], line)
  }
})

test('dependency: settings sources and removed guard lines need a human', () => {
  for (const line of ['sourceControl { gitRepository(uri("x")) }', 'buildCache { remote<HttpBuildCache> { } }', 'plugins { id("x") }', 'project(":a").projectDir = file("../a")', 'versionCatalogs { }']) {
    const r = check({ diffText: diff('settings.gradle.kts', [line]), files: ['settings.gradle.kts'], acceptedAdrIds: ['ADR-0003'] })
    assert.deepEqual(rules(r), ['dependency-change'], line)
  }
  const removed = check({ diffText: diff('settings.gradle.kts', [], ['    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)']), files: ['settings.gradle.kts'], acceptedAdrIds: ['ADR-0003'] })
  assert.deepEqual(rules(removed), ['dependency-change'])
})
