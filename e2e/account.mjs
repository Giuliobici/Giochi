// Run only against the disposable Docker Compose stack.
import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'

const port = Number(process.env.PORT ?? 8080)
const origin = `http://localhost:${port}`
const api = `http://127.0.0.1:${port}/api/v1`
const username = 'test-' + randomUUID().replaceAll('-', '').slice(0, 16)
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
  const data = await result.json()
  assert.equal(data.username, '')
  return { cookie: extractCookie(result), csrf: data.csrf }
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
  if (response.ok && ['register', 'login', 'change-password'].includes(action)) {
    const body = await response.json()
    assert.equal(body.username, username)
    assert.ok(!('email' in body))
    return { cookie: extractCookie(response), csrf: body.csrf }
  }
  if (status === 400) {
    const body = await response.json()
    assert.deepEqual(Object.keys(body).sort(), ['error', 'field'])
    assert.ok(body.error.length > 0 && !body.error.includes(password))
    return body.field
  }
  assert.deepEqual(await response.json(), {})
}

const guest = await start()
await send(guest, 'register', { username, password }, 403, 'https://other.invalid')
await send({ ...guest, csrf: 'invalid' }, 'register', { username, password }, 403)
assert.equal(await send(guest, 'register', { username: 'mail@example.invalid', password }, 400), 'username')
assert.equal(await send(guest, 'register', { username, password: 'short' }, 400), 'password')
const member = await send(guest, 'register', { username, password }, 201)
await send(guest, 'logout', {}, 403)
const secondGuest = await start()
await send(secondGuest, 'register', { username, password }, 409)
await send(secondGuest, 'login', { username, password: 'wrong' }, 401)
const second = await send(secondGuest, 'login', { username: username.toUpperCase(), password }, 200)
assert.equal(await send(member, 'change-password', { password, newPassword: 'short' }, 400), 'newPassword')
const changed = await send(member, 'change-password', { password, newPassword: replacement }, 200)
await send(member, 'logout', {}, 403)
await send(second, 'logout', {}, 403)
await send(changed, 'logout', {}, 200)
const final = await send(await start(), 'login', { username, password: replacement }, 200)
await send(final, 'delete', { password: replacement }, 200)
await send(await start(), 'login', { username, password: replacement }, 401)
console.log('Immediate username registration, login, password change and session checks passed')
