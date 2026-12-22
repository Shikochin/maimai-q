import assert from 'node:assert/strict'
import { readdirSync, readFileSync } from 'node:fs'
import { join, relative } from 'node:path'
import test from 'node:test'

import { TICK_PATH } from '../src/queue/tick.js'

// An operation that has an icon shows it on every button and title for it, on the website and in
// the web management app (maintainer 2026-11-28, and 2026-12-22 of 加入排队: “该有的地方就应该都有”).
// The Android clients have the same check: OperationIconUsageTest.
const NAMES = /^(完成并|为他人线上|为朋友)?加入排队$|^更改游玩偏好$|^转至|^延后游玩$|^退出排队$|^操作日志$|^查看日志$|^玩家资料库$|^(确认)?组成固定组合$|^解除固定组合$|^与朋友共同游玩$|^结束本轮$|^进入游玩位置$|^移除(登记|这组登记)$|^推进至此位置$|^撤回至等待顺序$|^补入至游玩位置$|^这(名|组)玩家未到场$|^(扫码|立即|现场)签到$/
const src = new URL('../src/', import.meta.url).pathname

function vueFiles(folder) {
  return readdirSync(folder, { withFileTypes: true }).flatMap(entry => entry.isDirectory()
    ? vueFiles(join(folder, entry.name))
    : entry.name.endsWith('.vue') ? [join(folder, entry.name)] : [])
}

function withoutIcon(source) {
  const template = source.slice(source.indexOf('<template>'))
  const found = []
  let checked = 0
  const element = /<(button|h1|h2|h3|h4)\b(?:[^>"]|"[^"]*")*>([\s\S]*?)<\/\1>/g
  const component = /<(FullPage|TabHeader|SheetTitle|BarButton|SheetPrimary|HeaderButton)\b((?:[^>"]|"[^"]*")*)>/g
  const see = (names, hasIcon) => {
    for (const name of names) {
      if (!NAMES.test(name.trim().replace(/？$/, ''))) continue
      checked += 1
      if (!hasIcon) found.push(name.trim())
    }
  }
  for (const [, , inner] of template.matchAll(element)) {
    const words = inner.replace(/<[^>]*>/g, ' ')
    const names = [...words.matchAll(/'([^']*)'/g)].map(match => match[1])
    names.push(words.replace(/\{\{[\s\S]*?\}\}/g, ' ').replace(/\s+/g, ' '))
    see(names, /<(OperationIcon|Icon)\b/.test(inner))
  }
  for (const [, , attributes] of template.matchAll(component)) {
    const names = [...attributes.matchAll(/\s:?(?:title|text)="([^"]*)"/g)]
      .flatMap(match => [match[1], ...[...match[1].matchAll(/'([^']*)'/g)].map(inner => inner[1])])
    see(names, /\s:?icon="/.test(attributes))
  }
  return { found, checked }
}

test('every button and title of an operation with an icon shows it', () => {
  const missing = []
  let checked = 0
  for (const file of vueFiles(src)) {
    const result = withoutIcon(readFileSync(file, 'utf8'))
    checked += result.checked
    missing.push(...result.found.map(name => `${relative(src, file)}: ${name}`))
  }
  assert.ok(checked >= 25, `only ${checked} places found: does the check still read the templates?`)
  assert.deepEqual(missing, [])
})

test('the check notices a button and a title without the icon', () => {
  assert.deepEqual(withoutIcon('<template><button type="button">加入排队</button><FullPage title="加入排队"></FullPage></template>').found,
    ['加入排队', '加入排队'])
})

// One tick on every client (maintainer 2026-12-22: a corner a little sharper than a right angle).
test('every tick is the same drawing', async () => {
  const read = (path) => readFileSync(new URL(path, import.meta.url), 'utf8')
  const kotlin = read('../../android/ui-common/src/main/java/com/abcccc/maimaiqueue/PathIconsAndTickBoxes.kt')
  assert.equal(kotlin.match(/const val TICK_PATH = "([^"]+)"/)[1], TICK_PATH)
  assert.ok(read('../src/manage/icons.js').includes(`"check": [["${TICK_PATH}", 1]]`))
  for (const name of ['PairedQueueTickBox', 'SoloPassTickBox']) {
    assert.ok(read(`../src/queue/${name}.vue`).includes(`d='${TICK_PATH}'`), name)
  }
  for (const folder of ['../src/', '../../android/']) {
    for (const file of readdirSync(new URL(folder, import.meta.url), { recursive: true })) {
      if (!/\.(vue|kt)$/.test(file) || /(^|\/)(build|node_modules)\//.test(file)) continue
      assert.doesNotMatch(read(folder + file), /<Check\b|M20 6 9 17|Icons\.\w+\.Check\b/, file)
    }
  }
})
