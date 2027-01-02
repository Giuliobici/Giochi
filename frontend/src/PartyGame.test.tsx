// @vitest-environment jsdom
import { afterEach, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { PartyGame } from './PartyGame'
import type { LobbySnapshot, Panel } from './lobbyConnection'

const snapshot: LobbySnapshot = {
  lobby: { code: 'ABC234', hostPlayerId: 'me', mode: 'bomba', status: 'playing', version: 5, intensity: 'medium', rotation: 'bomba,eta' },
  players: [{ id: 'me', name: 'Giulio', self: true, host: true, ready: true, online: true, alcohol: false }],
}
const panel: Panel = { prompt: 'Capitali', hint: 'Tocca a te!', options: { pass: 'Passa a Elena' }, finished: false,
  lines: {}, penalties: [], token: 'current' }

afterEach(cleanup)

it('passes in one tap using the current turn token', () => {
  const command = vi.fn(async () => {})
  render(<PartyGame snapshot={snapshot} panel={panel} busy={false} command={command}/>)
  fireEvent.click(screen.getByText('Passa a Elena'))
  expect(command).toHaveBeenCalledWith('play', { value: 'pass', token: 'current' })
})

it('announces the next mode without drinking cues in points mode', () => {
  const result = { ...panel, finished: true, penalties: ['me'], options: {} }
  render(<PartyGame snapshot={snapshot} panel={result} busy={false} command={async () => {}}/>)
  expect(screen.getByText('Guess the Age')).toBeTruthy()
  expect(screen.queryByText(/sorso/i)).toBeNull()
})
