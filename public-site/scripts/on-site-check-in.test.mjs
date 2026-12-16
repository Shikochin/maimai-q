import assert from 'node:assert/strict'
import test from 'node:test'
import { followOnSiteCheckIn } from '../src/queue/onSiteCheckIn.js'

test('a private result that is no longer readable is not a pending or failed check-in', async (t) => {
  globalThis.window = { setTimeout: (done) => done() }
  t.after(() => { delete globalThis.window })
  for (const status of [401, 404]) {
    let reads = 0
    const result = await followOnSiteCheckIn(async () => {
      reads++
      throw Object.assign(new Error(), { status })
    })
    assert.equal(result.kind, 'UNKNOWN')
    assert.equal(reads, 1)
  }
})

test('the last readable command status determines the check-in result', async (t) => {
  globalThis.window = { setTimeout: (done) => done() }
  t.after(() => { delete globalThis.window })
  const follow = (read) => followOnSiteCheckIn(read)
  assert.equal((await follow(() => ({ status: 'PENDING' }))).kind, 'PENDING')
  assert.equal((await follow(() => { throw new Error() })).kind, 'UNKNOWN')
  assert.equal((await follow(() => ({}))).kind, 'UNKNOWN')
  for (const status of ['REJECTED', 'CANCELLED']) {
    assert.equal((await follow(() => ({ status, result_detail: '原因' }))).detail, '原因')
  }
  let reads = 0
  const result = await follow(() => {
    if (++reads === 1) throw new Error()
    return { status: reads === 2 ? 'PENDING' : 'APPLIED' }
  })
  assert.equal(result.kind, 'DONE')
  assert.equal(reads, 3)
})
