import { execFileSync, spawnSync } from 'node:child_process'
import { appendFileSync } from 'node:fs'
import historical from './historical-tags.json' with { type: 'json' }

export function version(number) {
  if (!Number.isSafeInteger(number) || number < 1) throw Error('Numero di PR non valido')
  return 'v0.' + number + '.0'
}

export async function mergedPulls(getPage) {
  const merged = new Map()
  for (let page = 1; ; page++) {
    const rows = await getPage(page)
    for (const pr of rows) {
      if (pr.merged_at && pr.base.ref === 'main') merged.set(pr.number, pr)
    }
    if (rows.length < 100) return [...merged.values()].sort((a, b) => a.number - b.number)
  }
}

export function plan(pulls, tags, history) {
  const pending = []
  for (const pr of pulls) {
    const name = version(pr.number)
    const sha = pr.merge_commit_sha
    // A newer push can arrive while this job is reading the API.
    if (!history.has(sha)) continue
    if (!tags.has(name)) pending.push({ name, sha })
    else if (tags.get(name) !== sha) throw Error('Tag già assegnato a un altro commit: ' + name)
  }
  return pending
}

const git = (...args) => execFileSync('git', args, { encoding: 'utf8', maxBuffer: 32 << 20 }).trim()

async function sync() {
  const { GITHUB_TOKEN, GITHUB_REPOSITORY, GITHUB_STEP_SUMMARY, GITHUB_REF } = process.env
  if (GITHUB_REF !== 'refs/heads/main' || !GITHUB_TOKEN) throw Error('Richiesto il workflow su main')
  const pulls = await mergedPulls(async page => {
    const url = 'https://api.github.com/repos/' + GITHUB_REPOSITORY +
      '/pulls?state=closed&base=main&per_page=100&page=' + page
    const response = await fetch(url, { headers: { Authorization: 'Bearer ' + GITHUB_TOKEN } })
    if (!response.ok) throw Error('GitHub API HTTP ' + response.status)
    return response.json()
  })
  const history = new Set(git('rev-list', 'HEAD').split('\n'))
  const tags = remoteTags()
  const pending = plan(pulls, tags, history)
  const report = publishTags(pending, ref => spawnSync('git', ['push', '--no-follow-tags', '--porcelain', 'origin', ref], { encoding: 'utf8' }))
  appendFileSync(GITHUB_STEP_SUMMARY, report.join('\n') + '\n')
}

// Read the destination itself, including peeled annotated tags, even in a stale checkout.
function remoteTags() {
  const refs = git('ls-remote', '--tags', 'origin', 'refs/tags/v0.*').split('\n')
  const tags = new Map()
  for (const row of refs) {
    const match = row.match(/^([a-f0-9]{40})\s+refs\/tags\/(v0\.\d+\.0)(\^\{\})?$/)
    if (match && (match[3] || !tags.has(match[2]))) tags.set(match[2], match[1])
  }
  return tags
}

export function publishTags(pending, push) {
  const report = ['## Versioni']
  const deferred = []
  for (const { name, sha } of [...pending].reverse()) {
    // Only the exact historical revisions rejected by GitHub need a maintainer.
    if (historical[name] === sha) {
      deferred.push(name)
      continue
    }
    const result = push(sha + ':refs/tags/' + name)
    if (result.status !== 0) throw Error('Push fallito per ' + name + '. Controllare i permessi e i tag esistenti.')
    report.push('- ' + name + ' · ' + sha)
  }
  if (deferred.length) {
    report.push('', '### Tag storici da ripristinare', deferred.join(', '),
      '', 'Da un clone autorizzato esegui `node scripts/versions.mjs restore` per vedere il piano. Istruzioni in VERSIONI.md.')
  }
  if (!pending.length) report.push('Tag già aggiornati.')
  return report
}

function restore(apply) {
  const tags = remoteTags()
  const history = new Set(git('rev-list', 'origin/main').split('\n'))
  const pulls = Object.entries(historical).map(([name, sha]) => {
    if (!/^v0\.[1-9]\d*\.0$/.test(name) || !/^[a-f0-9]{40}$/.test(sha) || !history.has(sha)) {
      throw Error('Revisione storica non valida o assente da origin/main: ' + name + '. Esegui git fetch origin main.')
    }
    return { number: Number(name.split('.')[1]), merge_commit_sha: sha }
  })
  const pending = plan(pulls, tags, history)
  if (!pending.length) return console.log('Tag storici già aggiornati.')
  for (const { name, sha } of pending) console.log(name, sha)
  if (!apply) return console.log('Anteprima. Usa restore --apply per pubblicare i tag mancanti.')
  git('push', '--atomic', '--no-follow-tags', 'origin', ...pending.map(({ name, sha }) => sha + ':refs/tags/' + name))
  const published = remoteTags()
  if (plan(pulls, published, history).length) throw Error('Ripristino incompleto su origin.')
  console.log('Tag storici verificati su origin.')
}

if (import.meta.main) {
  if (process.argv[2] === 'preview') {
    appendFileSync(process.env.GITHUB_STEP_SUMMARY, 'Versione prevista al merge: ' + version(Number(process.argv[3])) + '\n')
  } else if (process.argv[2] === 'sync') await sync()
  else if (process.argv[2] === 'restore' && (process.argv.length === 3 ||
    (process.argv.length === 4 && process.argv[3] === '--apply'))) restore(process.argv[3] === '--apply')
  else throw Error('Usa preview, sync o restore [--apply]')
}
