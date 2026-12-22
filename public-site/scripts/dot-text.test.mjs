import assert from 'node:assert/strict'
import test from 'node:test'
import { DOT, dotParts } from '../src/queue/dotText.js'

test('text without an interpunct stays one part', () => {
  assert.deepEqual(dotParts('机台 A'), [{ text: '机台 A' }])
  assert.deepEqual(dotParts(''), [])
})

test('the dot keeps the characters on either side on its line, and drops the written spaces', () => {
  assert.deepEqual(dotParts('左侧 · 机台 A'), [{ text: '左' }, { run: ['侧', DOT, '机'] }, { text: '台 A' }])
  assert.deepEqual(dotParts('左侧·机台 A'), [{ text: '左' }, { run: ['侧', DOT, '机'] }, { text: '台 A' }])
})

test('a one-character part between two dots joins both runs', () => {
  assert.deepEqual(dotParts('甲 · 乙 · 丙丁'), [{ run: ['甲', DOT, '乙', DOT, '丙'] }, { text: '丁' }])
})

test('several dots in a longer line', () => {
  assert.deepEqual(dotParts('2 台机台 · 当前共 12 份登记'), [
    { text: '2 台机' }, { run: ['台', DOT, '当'] }, { text: '前共 12 份登记' }
  ])
})
