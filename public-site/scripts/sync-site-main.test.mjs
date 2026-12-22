import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'

// Eight files were missing from the list by 1.6.0: a listed file that imports an unlisted one
// cannot be built on the main site.
test('every file the shared files import is shared too', () => {
  const script = readFileSync(new URL('./sync-site-main.mjs', import.meta.url), 'utf8')
  const shared = new Set([...script.matchAll(/^  '([^']+)',?$/gm)].map((match) => match[1]))
  assert.ok(shared.size > 50)
  const missing = []
  for (const file of shared) {
    const source = readFileSync(new URL(`../src/queue/${file}`, import.meta.url), 'utf8')
    for (const [, name] of source.matchAll(/(?:from|import)\s*\(?\s*['"]\.\/([^'"?]+)/g)) {
      if (!shared.has(name)) missing.push(`${file} → ${name}`)
    }
  }
  assert.deepEqual(missing, [])
})
