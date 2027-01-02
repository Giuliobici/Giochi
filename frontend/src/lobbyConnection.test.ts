// @vitest-environment jsdom
import { afterEach, expect, it } from 'vitest'
import { decodeEvent, decodeSnapshot, invitedCode, inviteUrl, mergeSnapshot, type LobbySnapshot } from './lobbyConnection'

const snapshot: LobbySnapshot = {
  lobby: { code: 'ABC234', status: 'waiting', mode: 'impostore', intensity: 'medium', version: 3, hostPlayerId: 'host' },
  players: [{ id: 'host', name: 'Host', ready: true, alcohol: false, host: true, self: true, online: true, csrfToken: 'private' }],
}

afterEach(() => window.history.replaceState(null, '', '/'))

it('round trips a shareable code without copying credentials or other URL parameters', () => {
  window.history.replaceState(null, '', '/?secret=ignored#private')
  const url = inviteUrl(snapshot.lobby.code)
  expect(new URL(url).search).toBe('?lobby=ABC234')
  expect(new URL(url).hash).toBe('')
  window.history.replaceState(null, '', '/?lobby=abc234')
  expect(invitedCode()).toBe('ABC234')
  window.history.replaceState(null, '', '/?lobby=INVALID')
  expect(invitedCode()).toBe('')
})

it('validates versioned events and rejects malformed snapshots', () => {
  const event = { protocolVersion: 1, type: 'snapshot', version: 3, data: snapshot }
  expect(decodeEvent(JSON.stringify(event), 'ABC234')).toEqual(snapshot)
  for (const invalid of [{ ...event, version: 2 }, { ...event, protocolVersion: 2 }, { ...event, data: {} }]) {
    expect(() => decodeEvent(JSON.stringify(invalid), 'ABC234')).toThrow()
  }
  expect(() => decodeEvent(JSON.stringify(event), 'DEF234')).toThrow()
  expect(() => decodeSnapshot({ ...snapshot, players: [{ ...snapshot.players[0], self: false }] })).toThrow()
})

it('ignores stale responses while allowing presence changes at the same state version', () => {
  expect(mergeSnapshot(snapshot, { ...snapshot, lobby: { ...snapshot.lobby, version: 2 } })).toBe(snapshot)
  const offline = { ...snapshot, players: [{ ...snapshot.players[0], online: false }] }
  expect(mergeSnapshot(snapshot, offline)).toBe(offline)
})

it('preserves React state identity for an unchanged heartbeat', () => {
  expect(mergeSnapshot(snapshot, structuredClone(snapshot))).toBe(snapshot)
})
