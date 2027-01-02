import test from 'node:test'
import assert from 'node:assert/strict'
import { mergedPulls, plan, version } from './versions.mjs'

const pr = number => ({ number, merged_at: 'today', base: { ref: 'main' }, merge_commit_sha: 'commit' + number })
const history = new Set(['commit1', 'commit2'])

test('versione stabile anche per merge fuori ordine', () => {
  assert.equal(version(21), 'v0.21.0')
  assert.throws(() => version(-1))
  assert.deepEqual(plan([pr(2), pr(1)], new Map(), history), [
    { name: 'v0.2.0', sha: 'commit2' }, { name: 'v0.1.0', sha: 'commit1' },
  ])
})

test('paginazione, duplicati e PR chiuse senza merge o su altri branch', async () => {
  const rows = await mergedPulls(async page => page === 1 ? Array(100).fill(pr(2)) :
    [pr(1), { ...pr(3), merged_at: null }, { ...pr(4), base: { ref: 'dev' } }])
  assert.deepEqual(rows, [pr(1), pr(2)])
})

test('recupera solo tag mancanti, esclude commit successivi e blocca conflitti', () => {
  const existing = new Map([['v0.1.0', 'commit1']])
  assert.deepEqual(plan([pr(1), pr(3)], existing, history), [])
  assert.throws(() => plan([pr(2)], new Map([['v0.2.0', 'other']]), history), /altro commit/)
})

test('due PR integrate nello stesso commit ricevono tag distinti', () => {
  const tags = plan([pr(1), { ...pr(2), merge_commit_sha: 'commit1' }], new Map(), history)
  assert.deepEqual(tags.map(t => t.name), ['v0.1.0', 'v0.2.0'])
})
