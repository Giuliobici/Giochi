import { execFileSync, spawnSync } from 'node:child_process'
import { appendFileSync } from 'node:fs'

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
  const names = git('tag', '--list', 'v0.*.0').split('\n').filter(n => /^v0\.\d+\.0$/.test(n))
  const tags = new Map(names.map(name => [name, git('rev-parse', name + '^{commit}')]))
  const pending = plan(pulls, tags, history)
  const report = publishTags(pending, ref => spawnSync('git', ['push', '--porcelain', 'origin', ref], { encoding: 'utf8' }))
  appendFileSync(GITHUB_STEP_SUMMARY, report.join('\n') + '\n')
}

export function publishTags(pending, push) {
  const report = ['## Versioni']
  for (const { name, sha } of [...pending].reverse()) {
    const result = push(sha + ':refs/tags/' + name)
    if (result.status === 0) {
      report.push('- ' + name + ' · ' + sha)
    } else if ((result.stdout + result.stderr).includes('refusing to allow a GitHub App to create or update workflow')) {
      console.warn('::warning::GitHub ha rifiutato il tag ' + name + ' per una revisione dei workflow.')
      report.push('- ' + name + ' · ' + sha + ' · tag non creato per permessi sui workflow')
    } else {
      throw Error('Push fallito per ' + name + '. Controllare i permessi e i tag esistenti.')
    }
  }
  if (!pending.length) report.push('Tag già aggiornati.')
  return report
}

if (import.meta.main) {
  if (process.argv[2] === 'preview') {
    appendFileSync(process.env.GITHUB_STEP_SUMMARY, 'Versione prevista al merge: ' + version(Number(process.argv[3])) + '\n')
  } else if (process.argv[2] === 'sync') await sync()
  else throw Error('Usa preview o sync')
}
