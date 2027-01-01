// Run only against the disposable Docker Compose stack.
import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { setTimeout as pause } from 'node:timers/promises'

const port = Number(process.env.PORT ?? 8080)
const origin = `http://localhost:${port}`
const api = `http://127.0.0.1:${port}/api/v1`
const mailbox = 'http://127.0.0.1:8025/api/v1'
const email = randomUUID() + '@example.invalid'
const password = randomUUID()
const replacement = randomUUID()

function extractCookie(response) {
  const cookie = response.headers.get('set-cookie')
  assert.ok(cookie?.startsWith('__Host-chibeve='))
  for (const flag of ['Secure', 'HttpOnly', 'SameSite=Lax', 'Path=/']) assert.ok(cookie.includes(flag))
  return cookie.split(';')[0]
}

async function start() {
  const result = await fetch(api + '/session')
  assert.equal(result.status, 200)
  return { cookie: extractCookie(result), csrf: (await result.json()).csrf }
}

async function send(session, action, data, status, from = origin) {
  const deleting = action === 'delete'
  const response = await fetch(api + (deleting ? '/account' : '/auth/' + action), {
    method: deleting ? 'DELETE' : 'POST',
    headers: {
      Origin: from, Cookie: session.cookie, 'X-CSRF-Token': session.csrf, 'Content-Type': 'application/json',
    },
    body: JSON.stringify(data),
  })
  assert.equal(response.status, status, action + ' returned ' + response.status)
  if (status === 200 && action === 'login') {
    return { cookie: extractCookie(response), csrf: (await response.json()).csrf }
  }
  assert.deepEqual(await response.json(), {})
}

async function receivedToken(purpose) {
  for (let attempt = 0; attempt < 30; attempt++) {
    const inbox = await (await fetch(mailbox + '/messages')).json()
    for (const mail of inbox.messages) {
      if (!mail.To.some(recipient => recipient.Address === email)) continue
      const message = await (await fetch(mailbox + '/message/' + mail.ID)).json()
      const prefix = origin + '/#' + purpose + '='
      const link = message.Text.split(/\s/).find(word => word.startsWith(prefix))
      if (link) return link.slice(prefix.length)
    }
    await pause(250)
  }
  assert.fail('Mailpit did not receive the ' + purpose + ' email')
}

const guest = await start()
await send(guest, 'register', { email, password }, 403, 'https://other.invalid')
await send({ ...guest, csrf: 'invalid' }, 'register', { email, password }, 403)
await send(guest, 'register', { email, password }, 202)
await send(guest, 'login', { email, password }, 401)
const token = await receivedToken('verify')
await send(guest, 'verify', { token }, 200)
await send(guest, 'verify', { token }, 400)
const member = await send(guest, 'login', { email, password }, 200)
await send(guest, 'logout', {}, 403)
await send(member, 'forgot', { email }, 202)
await send(member, 'reset', { token: await receivedToken('reset'), password: replacement }, 200)
await send(member, 'logout', {}, 403)
const final = await send(await start(), 'login', { email, password: replacement }, 200)
await send(final, 'delete', { password: replacement }, 200)
await send(await start(), 'login', { email, password: replacement }, 401)
console.log('Account, email, password and session checks passed')
