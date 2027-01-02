// Run only against the disposable Compose stack. Five distinct identities and sockets.
import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { execFileSync } from 'node:child_process'
import { setTimeout as pause } from 'node:timers/promises'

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
const own = snapshot => snapshot.players.find(p => p.self)
host.id = own(created.data).id
const guests = await Promise.all(Array.from({ length: 4 }, async (_, i) => {
  const anon = await anonymous()
  const joined = await request(room + '/join', { ...anon, body: { name: 'Ospite ' + i, alcohol: false }, status: 201 })
  return { cookie: anon.cookie + '; ' + joined.cookie, csrf: own(joined.data).csrfToken, id: own(joined.data).id }
}))
const clients = [host, ...guests]
const sockets = new Set()

// A photo: put by its owner, seen by the table, by nobody else, and gone when taken away.
{
  const bytes = (w, h) => Buffer.from([0xff, 0xd8, 0xff, 0xc0, 0, 11, 8, h >> 8, h & 255, w >> 8, w & 255, 1, 1, 0x11, 0])
  const put = (fields, status = 200) => request(room + '/photo', { ...guests[0], body: fields, key: randomUUID(), status })
  const see = (path, cookie = '') => fetch(`http://127.0.0.1:${port}${path}`, { headers: { Cookie: cookie } })
  await put({ image: bytes(5000, 5000).toString('base64') }, 400)
  await put({ image: 'non è una foto' }, 400)
  await put({ image: 'A'.repeat(60000) }, 413)
  const photoOf = async () => (await request(room, host)).data.players.find(p => p.id === guests[0].id).photo
  assert.equal(await photoOf(), undefined)
  await put({ image: bytes(192, 192).toString('base64') })
  const photo = await photoOf()
  const seen = await see(photo, guests[1].cookie)
  assert.equal(seen.status, 200)
  assert.equal(seen.headers.get('content-type'), 'image/jpeg')
  assert.deepEqual(Buffer.from(await seen.arrayBuffer()), bytes(192, 192))
  assert.equal((await see(photo)).status, 403)
  await put({})
  assert.equal(await photoOf(), undefined)
  assert.equal((await see(photo, guests[1].cookie)).status, 404)
}

async function waitFor(get, label, timeout = 16000) {
  const end = Date.now() + timeout
  do {
    const result = get()
    if (result) return result
    await pause(100)
  } while (Date.now() < end)
  assert.fail('Timeout: ' + label)
}

function connect(client) {
  const ws = new WebSocket(`ws://127.0.0.1:${port}/api/v1${room}/events`, { headers: { Origin: origin, Cookie: client.cookie } })
  sockets.add(ws)
  client.latest = undefined
  client.socket = ws
  client.protocolError = undefined
  ws.addEventListener('message', event => {
    try {
      const envelope = JSON.parse(event.data)
      assert.equal(envelope.protocolVersion, 1)
      assert.equal(envelope.type, 'snapshot')
      assert.equal(envelope.version, envelope.data.lobby.version)
      assert.equal(own(envelope.data).id, client.id)
      assert.equal(envelope.data.players.filter(p => p.csrfToken).length, 1)
      client.latest = envelope.data
    } catch (error) {
      client.protocolError = error
    }
  })
}
function observe(client, predicate, timeout) {
  return waitFor(() => {
    if (client.protocolError) throw client.protocolError
    return client.latest && predicate(client.latest) ? client.latest : null
  }, 'snapshot for ' + client.id, timeout)
}
async function cmd(client, action, body = {}, status = 200, key = randomUUID()) {
  return (await request(room + '/' + action, { ...client, body, status, key })).data
}

try {
  clients.forEach(connect)
  await Promise.all(clients.map(client => observe(client, s => s.players.length === 5)))
  await request(room, { status: 403 })
  await request(room + '/join', { body: { name: {}, alcohol: false }, status: 400 })
  await request(room + '/join', { ...guests[0], body: { name: 'Ospite 0', alcohol: false } })
  await cmd(guests[0], 'start', {}, 403)
  const blocked = await cmd(host, 'start', {}, 409)
  assert.match(blocked.error, /Manca la conferma di .*Ospite/)
  await cmd(host, 'transfer', { playerId: guests[0].id })
  await observe(guests[0], s => own(s).host)
  await cmd(guests[0], 'transfer', { playerId: host.id })
  const key = randomUUID()
  await Promise.all([cmd(guests[0], 'ready', { ready: true }, 200, key), cmd(guests[0], 'ready', { ready: true }, 200, key)])
  await Promise.all(guests.slice(1).map(guest => cmd(guest, 'ready', { ready: true })))
  await observe(host, s => s.players.every(p => p.ready))
  await cmd(host, 'start')
  const views = await Promise.all(clients.map(client => observe(client, s => s.game?.phase === 'talk')))
  const spy = clients[views.findIndex(s => s.game.role === 'impostor')]
  assert.ok(spy)
  assert.equal(views.filter(s => s.game.role === 'impostor').length, 1)
  assert.ok(!('word' in spy.latest.game))
  const word = views.find(s => s.game.role === 'civilian').game.word
  for (const s of views) assert.ok(!('impostorId' in s.game))
  // Restore the same room and individual view after closing and reopening a connection.
  spy.socket.close()
  connect(spy)
  assert.equal((await observe(spy, s => s.game?.phase === 'talk')).game.role, 'impostor')
  if (process.env.RESTART_APP === '1') {
    for (const client of clients) client.socket.close()
    execFileSync('docker', ['compose', 'restart', 'app'], { stdio: 'inherit' })
    let healthy = false
    for (let i = 0; i < 60 && !healthy; i++) {
      healthy = await fetch(`http://127.0.0.1:${port}/health`).then(r => r.ok).catch(() => false)
      if (!healthy) await pause(500)
    }
    assert.ok(healthy, 'Application after restart')
    clients.forEach(connect)
    await Promise.all(clients.map(client => observe(client, s => s.game?.phase === 'talk')))
    assert.equal(spy.latest.game.role, 'impostor')
    assert.ok(!('word' in spy.latest.game))
  }
  // Aloud: nobody writes, and the vote opens when the last one is done.
  await cmd(host, 'vote', { playerId: guests[0].id }, 409)
  for (const client of clients) await cmd(client, 'talked')
  assert.equal((await observe(host, s => s.game?.phase === 'vote')).lobby.sips, 4)
  await Promise.all(clients.map(client => cmd(client, 'vote', { playerId: client === spy ? clients.find(c => c !== spy).id : spy.id })))
  await observe(spy, s => s.game?.phase === 'guess')
  await cmd(spy, 'judge', { correct: true }, 403)
  const judge = clients.find(c => c !== spy)
  const judgeKey = randomUUID()
  await Promise.all([cmd(judge, 'judge', { correct: true }, 200, judgeKey), cmd(judge, 'judge', { correct: true }, 200, judgeKey)])
  const result = await observe(host, s => s.game?.phase === 'result')
  assert.equal(result.game.outcome, 'impostor')
  assert.equal(result.game.impostorId, spy.id)
  assert.ok(result.players.every(p => p.points === (p.id === spy.id ? 0 : 1)))
  await cmd(host, 'again')
  await observe(host, s => s.lobby.status === 'waiting')
  await cmd(host, 'configure', { mode: 'stima', rotation: 'stima,impostore', intensity: 'medium' })
  await Promise.all(clients.map(c => cmd(c, 'ready', { ready: true })))
  const second = await cmd(host, 'start')
  assert.equal(second.lobby.roundNumber, 2)
  assert.equal(second.panel.source, undefined)
  for (const [i,c] of clients.entries()) {
    const next = await cmd(c, 'play', { token: second.panel.token, value: String(100+i) })
    if (i < 4) {
      assert.deepEqual(next.panel.lines, {})
      assert.equal(next.panel.source, undefined)
    } else {
      assert.equal(next.lobby.status, 'finished')
      assert.equal(Object.keys(next.panel.lines).length, 5)
    }
  }
  const rotated = await cmd(host, 'again')
  assert.equal(rotated.lobby.rotation, 'impostore,stima')
  assert.equal(rotated.lobby.code, second.lobby.code)
  await cmd(guests[0], 'card', { text: 'Una sfida' }, 403)
  await cmd(host, 'card', { text: 'A'.repeat(121) }, 400)
  const custom = await cmd(host, 'card', { text: '@ imita un gatto' })
  assert.equal(custom.lobby.cardCount, 1)
  // A table: the host arranges it, everybody sees it, the turn goes to one's neighbour.
  const seats = [guests[2], host, guests[0], guests[3], guests[1]].map(c => c.id)
  await cmd(guests[0], 'seats', { order: seats.join(',') }, 403)
  await cmd(host, 'seats', { order: seats.slice(1).join(',') }, 409)
  await cmd(host, 'seats', { order: seats.join(',') })
  await observe(guests[3], s => s.players.map(p => p.id).join() === seats.join())
  // Three of five drop a hand, and nobody pays; a vote can be taken back.
  await Promise.all(clients.map(c => cmd(c, 'ready', { ready: true })))
  const before = (await cmd(host, 'start')).players.map(p => p.points)
  await cmd(guests[0], 'skip')
  assert.deepEqual((await cmd(guests[0], 'skip')).lobby.skip, { votes: 0, needed: 3, mine: false })
  await cmd(guests[0], 'skip')
  assert.deepEqual((await cmd(guests[1], 'skip')).lobby.skip, { votes: 2, needed: 3, mine: true })
  const dropped = await cmd(host, 'skip')
  assert.equal(dropped.lobby.status, 'finished')
  assert.deepEqual(dropped.players.map(p => p.points), before)
  await cmd(host, 'again')
  const queue = ['eta', 'bugiardo', 'storia', 'bluff', 'musica', 'propenso', 'copione', 'classico', 'bomba']
  await cmd(host, 'configure', { mode: queue[0], rotation: queue.join(','), intensity: 'intense' })
  const read = async c => (await request(room, c)).data.panel
  for (const mode of queue) {
    await Promise.all(clients.map(c => cmd(c, 'ready', { ready: true })))
    let state = await cmd(host, 'start')
    assert.equal(state.lobby.mode, mode)
    const panels = await Promise.all(clients.map(read))
    const play = async (c, value) => {
      state = await cmd(c, 'play', { value, token: state.panel.token })
    }
    const owner = key => clients[panels.findIndex(p => key in p.options)]
    if (mode === 'eta') {
      const rejected = await cmd(host, 'play', { token: state.panel.token, value: '170' }, 400)
      assert.match(rejected.error, /da 0 a 120/)
    }
    if (mode === 'bugiardo') {
      assert.equal(new Set(panels.map(p => p.secret)).size, 2)
      assert.ok(panels.every(p => !p.input))
      for (const c of clients) await play(c, 'read')
      await play(guests[1], 'open')
      for (const c of clients) {
        const panel = await read(c)
        assert.ok(!panel.secret)
        await play(c, Object.keys(panel.options)[0])
      }
    } else if (mode === 'eta' || mode === 'bluff') {
      for (const [i,c] of clients.entries()) {
        assert.deepEqual(state.panel.lines, {})
        assert.equal(state.panel.source, undefined)
        await play(c, String(34 + i))
      }
      if (mode === 'eta') {
        assert.match(state.panel.source, /^https:\/\/www.wikidata.org\/wiki\/Q/)
        const age = Number.parseInt(state.panel.prompt, 10)
        const off = Object.entries(state.panel.lines).map(([id, value]) => [id, Math.abs(value - age)])
        const best = Math.min(...off.map(([, d]) => d))
        assert.deepEqual(state.panel.winners.toSorted(), off.filter(([, d]) => d === best).map(([id]) => id).sort())
        assert.equal(state.panel.winners.length + state.panel.penalties.length, clients.length)
        assert.equal(state.lobby.sips, best === 0 ? 2 : 1)
      }
      else for (const c of clients) {
        const panel = await read(c)
        assert.ok(!panel.secret)
        if (mode === 'bluff') assert.deepEqual(panel.lines, {})
        await play(c, Object.keys(panel.options)[0])
      }
    } else if (mode === 'musica') {
      assert.equal((await read(host)).input, 'Titolo segreto')
      assert.equal(panels.filter(p => p.input).length, 1)
      await play(host, 'Piccola città!')
      for (const [i,c] of guests.entries()) {
        const panel = await read(c)
        assert.deepEqual(panel.lines, {})
        assert.doesNotMatch(JSON.stringify(panel), /Piccola città|Risposta errata/)
        await play(c, i === 0 ? 'Risposta errata' : 'piccola CITTA')
      }
      assert.equal(state.panel.penalties.length, 1)
      assert.equal(Object.keys(state.panel.lines).length, 5)
    } else if (mode === 'propenso') {
      for (const [i,c] of clients.entries()) await play(c, i === 1 ? 'soft' : 'adult')
      const options = Object.keys(state.panel.options)
      assert.equal(options.length, 5)
      const initial = state.panel.token
      for (const [i,c] of clients.entries()) {
        assert.deepEqual((await read(c)).lines, {})
        await play(c, options[[0,0,1,1,2][i]])
      }
      assert.notEqual(state.panel.token, initial)
      assert.deepEqual(Object.keys(state.panel.options).sort(), options.slice(0, 2).sort())
      for (const c of clients) await play(c, options[1])
      assert.deepEqual(state.panel.penalties, [options[1]])
      assert.equal(state.panel.lines[options[1]], '5 voti')
    } else if (mode === 'storia') {
      const storyteller = owner('open')
      assert.equal(panels.filter(p => p.secret).length, 1)
      await play(storyteller, 'open')
      for (const c of clients.filter(c => c !== storyteller)) await play(c, 'true')
    } else if (mode === 'copione') {
      const current = owner('dare')
      await play(current, 'dare')
      await play(current, 'done')
    } else if (mode === 'classico') {
      if (owner('ok')) await play(owner('ok'), 'ok')
      else for (const [i,c] of clients.entries()) await play(c, Object.keys(panels[i].options)[0])
    } else {
      assert.equal(panels.filter(p => p.options.pass).length, 1)
      assert.ok(panels.every(p => !('deadline' in p)))
      const holder = owner('pass')
      await play(holder, 'pass')
      const next = seats[(seats.indexOf(holder.id) + 1) % seats.length]
      assert.ok((await read(clients.find(c => c.id === next))).options.pass)
      assert.ok(!(await read(holder)).options.pass)
      state = await observe(host, s => s.lobby.mode === 'bomba' && s.panel?.finished, 35000)
    }
    assert.equal(state.lobby.status, 'finished', mode)
    assert.equal(state.lobby.code, code)
    await cmd(host, 'again')
  }
  // In the middle of a hand: a guest goes, another is sent away, the evening goes on.
  await Promise.all(clients.map(c => cmd(c, 'ready', { ready: true })))
  const scores = (await cmd(host, 'start')).players
  await cmd(guests[0], 'remove', { playerId: guests[1].id }, 403)
  await cmd(host, 'remove', { playerId: guests[3].id })
  let after = await observe(guests[0], s => s.players.length === 4 && s.lobby.status === 'finished')
  for (const p of after.players) assert.equal(p.points, scores.find(q => q.id === p.id).points)
  await request(room, { ...guests[3], status: 403 })
  await cmd(host, 'again')
  await Promise.all(clients.slice(0, 4).map(c => cmd(c, 'ready', { ready: true })))
  await cmd(host, 'start')
  await cmd(guests[2], 'leave')
  after = await observe(host, s => s.players.length === 3 && s.lobby.status === 'finished')
  guests.splice(2, 2)
  await cmd(host, 'leave')
  await waitFor(() => guests.some(g => g.latest?.players.length === 2 && own(g.latest).host), 'host handoff')
  for (const guest of guests) await cmd(guest, 'leave')
  await request(room, { ...host, status: 404 })
  await request('/account', { ...host, method: 'DELETE', body: { password } })
  console.log('Five-client lobby, WebSocket privacy, reconnect, eleven modes in one room and concurrent replay passed')
} finally {
  for (const ws of sockets) ws.close()
}
