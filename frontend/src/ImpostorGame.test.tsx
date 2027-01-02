// @vitest-environment jsdom
import { afterEach, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { ImpostorGame } from './ImpostorGame'
import type { GameView, Player } from './lobbyConnection'

const self: Player = { id: 'me', name: 'Io', ready: true, host: true, self: true, online: true, alcohol: false }
const other: Player = { ...self, id: 'other', name: 'Amico', host: false, self: false }
const game: GameView = { role: 'impostor', phase: 'clues', turn: 1, turnPlayerId: 'me', clues: [], votesCast: 0, hasVoted: false }

afterEach(cleanup)

it('shows only the private role and sends a clue during the correct turn', () => {
  const command = vi.fn(async () => {})
  const { rerender } = render(<ImpostorGame game={game} players={[self, other]} busy={false} roundNumber={1} command={command} />)
  expect(screen.queryByText('Sei l’impostore!')).toBeNull()
  fireEvent.click(screen.getByText('Gira la carta'))
  expect(screen.getByText('Sei l’impostore!')).toBeTruthy()
  fireEvent.click(screen.getByText('Copri la carta'))
  expect(screen.queryByText('Sei l’impostore!')).toBeNull()
  fireEvent.change(screen.getByRole('textbox'), { target: { value: 'luce' } })
  fireEvent.click(screen.getByRole('button', { name: 'Invia indizio' }))
  expect(command).toHaveBeenCalledWith('clue', { clue: 'luce' })
  rerender(<ImpostorGame game={{ ...game, turnPlayerId: 'other' }} players={[self, other]} busy={false} roundNumber={1} command={command} />)
  expect(screen.queryByRole('textbox')).toBeNull()
})

it('only lets the player vote for another member and hides controls after voting', () => {
  const command = vi.fn(async () => {})
  const voting: GameView = { ...game, phase: 'vote' }
  const { rerender } = render(<ImpostorGame game={voting} players={[self, other]} busy={false} roundNumber={1} command={command} />)
  expect(screen.queryByRole('button', { name: 'Io' })).toBeNull()
  fireEvent.click(screen.getByRole('button', { name: 'Amico' }))
  expect(command).toHaveBeenCalledWith('vote', { playerId: 'other' })
  rerender(<ImpostorGame game={{ ...voting, hasVoted: true }} players={[self, other]} busy={false} roundNumber={1} command={command} />)
  expect(screen.queryByRole('button', { name: 'Amico' })).toBeNull()
})
