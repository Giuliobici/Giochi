import test from 'node:test'
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { copyFileSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import historical from './historical-tags.json' with { type: 'json' }
import { mergedPulls, plan, version, publishTags } from './versions.mjs'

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

test('solo gli otto tag storici esatti sono separati dai nuovi e indicati nel riepilogo', () => {
  const legacy = Object.entries(historical).map(([name, sha]) => ({ name, sha }))
  assert.equal(legacy.length, 8)
  const refs = []
  const report = publishTags([...legacy, { name: 'v0.26.0', sha: 'new' }], ref => {
    refs.push(ref)
    return { status: 0 }
  })
  assert.deepEqual(refs, ['new:refs/tags/v0.26.0'])
  for (const { name } of legacy) assert.ok(report.join('\n').includes(name))
  assert.ok(!report.includes('Tag già aggiornati.'))
  assert.ok(publishTags([], assert.fail).includes('Tag già aggiornati.'))
})

test('anche un rifiuto per permessi blocca una versione inattesa', () => {
  for (const name of ['v0.1.0', 'v0.26.0']) {
    assert.throws(() => publishTags([{ name, sha: 'other' }], () => ({
      status: 1, stderr: 'refusing to allow a GitHub App to create or update workflow',
    })), /Push fallito/)
  }
})

test('ripristino su Git locale con anteprima, tag annotati, conflitto e seconda esecuzione', t => {
  const cwd = mkdtempSync(join(tmpdir(), 'giochi-tags-'))
  t.after(() => rmSync(cwd, { force: true, recursive: true }))
  const run = (cmd, ...args) => execFileSync(cmd, args, { cwd, encoding: 'utf8', stdio: 'pipe' }).trim()
  const git = (...args) => run('git', ...args)
  const restore = (...args) => run(process.execPath, 'versions.mjs', 'restore', ...args)
  git('init', '-b', 'main')
  git('config', 'user.name', 'Test')
  git('config', 'user.email', 'test@example.org')
  git('init', '--bare', 'remote.git')
  git('remote', 'add', 'origin', './remote.git')
  git('commit', '--allow-empty', '-m', 'first')
  const first = git('rev-parse', 'HEAD')
  git('tag', '-a', 'v0.1.0', '-m', 'existing')
  git('commit', '--allow-empty', '-m', 'second')
  const second = git('rev-parse', 'HEAD')
  git('push', 'origin', 'main', 'refs/tags/v0.1.0')
  copyFileSync(new URL('./versions.mjs', import.meta.url), join(cwd, 'versions.mjs'))
  const manifest = sha => writeFileSync(join(cwd, 'historical-tags.json'),
    JSON.stringify({ 'v0.1.0': sha, 'v0.2.0': second }))
  manifest(second)
  assert.throws(() => restore('--apply'), /altro commit/)
  manifest('a'.repeat(40))
  assert.throws(() => restore('--apply'), /assente da origin/)
  manifest(first)
  assert.match(restore(), /v0\.2\.0/)
  assert.equal(git('ls-remote', 'origin', 'refs/tags/v0.2.0'), '')
  assert.match(restore('--apply'), /verificati/)
  assert.equal(git('ls-remote', 'origin', 'refs/tags/v0.2.0'), second + '\trefs/tags/v0.2.0')
  assert.match(restore('--apply'), /già aggiornati/)
})
