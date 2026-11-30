import { test } from 'node:test'
import assert from 'node:assert/strict'
import { parse, YamlLiteError } from '../lib/yaml-lite.mjs'

test('scalars: strings, ints, booleans', () => {
  assert.deepEqual(parse('a: hello\nb: 42\nc: true\nd: false\ne: -3'), { a: 'hello', b: 42, c: true, d: false, e: -3 })
})

test('inline arrays', () => {
  assert.deepEqual(parse('r: [a, b, 7]'), { r: ['a', 'b', 7] })
  assert.deepEqual(parse('r: []'), { r: [] })
  assert.deepEqual(parse('r: [ REQ-A-1 ,REQ-B-2 ]'), { r: ['REQ-A-1', 'REQ-B-2'] })
})

test('inline array with quoted comma and bracket-free items', () => {
  assert.deepEqual(parse('r: ["a, b", \'c\']'), { r: ['a, b', 'c'] })
})

test('block lists', () => {
  const y = 'files_hint:\n  - app/src/**/home/**\n  - core/x.kt\nnext: 1'
  assert.deepEqual(parse(y), { files_hint: ['app/src/**/home/**', 'core/x.kt'], next: 1 })
})

test('block list at indent 0 and empty key', () => {
  assert.deepEqual(parse('a:\n- x\n- 2'), { a: ['x', 2] })
  assert.deepEqual(parse('a:\nb: 1'), { a: [], b: 1 })
})

test('comments and blank lines', () => {
  const y = '# top\n\na: 1 # trailing\nb:\n  # inside\n  - x # item\n'
  assert.deepEqual(parse(y), { a: 1, b: ['x'] })
})

test('quoted strings keep : and # and stay strings', () => {
  assert.deepEqual(parse('a: "x: y # z"\nb: \'it\'\'s: ok\'\nc: "42"\nd: "true"'), {
    a: 'x: y # z',
    b: "it's: ok",
    c: '42',
    d: 'true',
  })
  assert.deepEqual(parse('a: "q\\"uote\\n"'), { a: 'q"uote\n' })
})

test('plain scalars with colon without space, quotes mid-string, gradle commands', () => {
  const y = "verify:\n  - ./gradlew :app:testDebugUnitTest --tests '*Home*'\n  - ./gradlew :app:assembleDebug"
  assert.deepEqual(parse(y), {
    verify: ["./gradlew :app:testDebugUnitTest --tests '*Home*'", './gradlew :app:assembleDebug'],
  })
})

test('CRLF input', () => {
  assert.deepEqual(parse('a: 1\r\nb:\r\n  - x\r\n'), { a: 1, b: ['x'] })
})

test('empty input', () => {
  assert.deepEqual(parse(''), {})
})

test('rejects anchors, aliases, tags, block scalars, flow maps', () => {
  for (const bad of ['a: &x 1', 'a: *x', 'a: !!str x', 'a: |', 'a: >', 'a: {b: 1}']) {
    assert.throws(() => parse(bad), YamlLiteError, bad)
  }
})

test('rejects nested maps with line number', () => {
  assert.throws(() => parse('a: 1\nb:\n  c: 2'), (e) => e instanceof YamlLiteError && e.line === 3)
  assert.throws(() => parse('a:\n  - b: 1'), (e) => e instanceof YamlLiteError && e.line === 2)
  assert.throws(() => parse('a: b: c'), YamlLiteError)
})

test('rejects nested arrays, nested lists, tabs, duplicates, stray items, bad lines', () => {
  assert.throws(() => parse('a: [[1]]'), YamlLiteError)
  assert.throws(() => parse('a:\n  - [1]'), YamlLiteError)
  assert.throws(() => parse('a:\n  - - 1'), YamlLiteError)
  assert.throws(() => parse('a:\n\t- 1'), YamlLiteError)
  assert.throws(() => parse('a: 1\na: 2'), (e) => e.line === 2)
  assert.throws(() => parse('- x'), YamlLiteError)
  assert.throws(() => parse('just text'), YamlLiteError)
  assert.throws(() => parse('a: [1, 2'), YamlLiteError)
  assert.throws(() => parse('a: "open'), YamlLiteError)
  assert.throws(() => parse('a: "x" junk'), YamlLiteError)
})

test('unicode values', () => {
  assert.deepEqual(parse('t: Ünïcode ✓ 日本語\nl: [é, "ü"]'), { t: 'Ünïcode ✓ 日本語', l: ['é', 'ü'] })
})
