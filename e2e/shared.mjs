import assert from "node:assert/strict"
import { randomUUID } from "node:crypto"

const port = Number(process.env.PORT ?? 8080)
const origin = `http://localhost:${port}`
const api = `http://127.0.0.1:${port}/api/v1`
const password = randomUUID()
const username = 'host-' + randomUUID().replaceAll('-', '').slice(0, 16)

async function request(path, { cookie = '', csrf, body, status = 200, method = body === undefined ? 'GET' : 'POST', key, from = origin } = {}) {
  const response = await fetch(api + path, {
    method,
    headers: { Origin: from, Cookie: cookie, ...(csrf ? { 'X-CSRF-Token': csrf } : {}),
      ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
      ...(key ? { 'Idempotency-Key': key } : {}) },
    ...(body === undefined ? {} : { body: JSON.stringify(body) }),
  })
  const data = await response.json()
  assert.equal(response.status, status, path)
  return { data, cookie: response.headers.get('set-cookie')?.split(';')[0] }
}

async function anonymous() {
  const r = await request('/session')
  return { cookie: r.cookie, csrf: r.data.csrf }
}
const temp = await anonymous()
const logged = await request('/auth/register', { ...temp, body: { username, password }, status: 201 })
assert.equal(logged.data.username, username)
const host = { cookie: logged.cookie, csrf: logged.data.csrf }
const created = await request('/lobbies', { ...host, method: 'POST', status: 201 })
const code = created.data.lobby.code
const room = '/lobbies/' + code
let state = created.data
async function cmd(action, fields = {}, status = 200) {
  const body = { version: state.lobby.version, ...fields }
  const res = await request(room + '/' + action, { ...host, body, key: randomUUID(), status })
  if (status === 200) state = res.data
}
for (const name of ['Tina', 'Luca', 'Bea', 'Gino']) await cmd('seat', { name, alcohol: false })
await request(room + '/join', { body: { name: 'Esterno', alcohol: false }, status: 409 })
await cmd('configure', { mode: 'eta', intensity: 'medium', rotation: 'eta,impostore' })
await cmd('start')
const seats = new Set()
for (let i=0; i<5; i++) {
  seats.add(state.lobby.passTo)
  assert.ok(state.lobby.passTo && !state.panel && !state.game)
  const version = state.lobby.version
  await cmd('reveal')
  await cmd('reveal', {version}, 409)
  assert.equal(state.panel.source, undefined)
  await cmd('play', { value: '38', token: state.panel.token })
}
assert.equal(seats.size, 5)
assert.equal(state.lobby.status, 'finished')
await cmd('again')
await cmd('ready', { ready: true })
await cmd('start')
assert.ok(state.lobby.passTo && !state.game)
// Everybody sees their card, then votes, then somebody who is not the impostor judges.
const people = state.players.map(p => p.id)
let spy
for (const id of people) {
  assert.ok(!state.game)
  assert.equal(state.lobby.passTo, id)
  await cmd('reveal')
  assert.equal(state.game.phase, 'talk')
  if (state.game.role === 'impostor') spy = id
  await cmd('talked')
}
for (const id of people) {
  await cmd('reveal')
  await cmd('vote', { playerId: id === spy ? people.find(p => p !== spy) : spy })
}
assert.ok(state.lobby.passTo && state.lobby.passTo !== spy)
await cmd('reveal')
await cmd('judge', { correct: false })
assert.equal(state.game.outcome, 'group')
await cmd('again')
await cmd('ready', { ready: true })
await cmd('start')
// One phone is one finger: a single tap drops the hand, card covered or not.
await cmd('skip')
assert.equal(state.lobby.status, 'finished')
await cmd('leave')
await request('/account', { ...host, method: 'DELETE', body: { password } })
console.log('Shared phone, private handover, rotation, stale actions and closed room passed')
