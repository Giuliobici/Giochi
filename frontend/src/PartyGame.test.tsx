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

it('resolves finalists to names and submits a secret vote with the new token', () => {
  const command = vi.fn(async () => {})
  const id = '00000000-0000-4000-8000-000000000001'
  const room = { lobby: { ...snapshot.lobby, mode: 'propenso' }, players: [{ ...snapshot.players[0], id }] }
  const vote = { ...panel, hint: 'Ballottaggio', token: 'runoff', options: { [id]: '{' + id + '}' } }
  render(<PartyGame snapshot={room} panel={vote} busy={false} command={command}/>)
  fireEvent.click(screen.getByRole('button', { name: 'Giulio' }))
  expect(command).toHaveBeenCalledWith('play', { value: id, token: 'runoff' })
})

it('keeps the file picker on the DJ screen and sends only the title', () => {
  const command = vi.fn(async () => {})
  const room = { ...snapshot, lobby: { ...snapshot.lobby, mode: 'musica' } }
  const dj = { ...panel, options: {}, input: 'Titolo segreto' }
  const { rerender } = render(<PartyGame snapshot={room} panel={dj} busy={false} command={command}/>)
  expect(screen.getByLabelText('Brano dal dispositivo')).toBeTruthy()
  fireEvent.change(screen.getByLabelText('Titolo segreto'), { target: { value: 'Città di carta' } })
  expect(command).not.toHaveBeenCalled()
  fireEvent.click(screen.getByText('Apri le risposte'))
  expect(command).toHaveBeenCalledWith('play', { value: 'Città di carta', token: 'current' })
  rerender(<PartyGame key="guess" snapshot={room} panel={{ ...dj, token: 'guess', input: 'Il tuo titolo' }}
    busy={false} command={command}/>)
  expect(screen.queryByLabelText('Brano dal dispositivo')).toBeNull()
  expect(screen.queryByDisplayValue('Città di carta')).toBeNull()
})
