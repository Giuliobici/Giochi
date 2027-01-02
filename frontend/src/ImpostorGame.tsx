import { SecretCard } from './SecretCard'
import { useState, type FormEvent } from 'react'
import { Button, Field } from './ui/Controls'
import type { GameView, Player } from './lobbyConnection'
import s from './Lobby.module.css'

type Props = {
  game: GameView
  players: Player[]
  roundNumber: number
  busy: boolean
  next?: string
  command: (action: string, fields?: Record<string, unknown>) => Promise<void | boolean>
}

export function ImpostorGame({ game, players, roundNumber, busy, command, next }: Props) {
  const self = players.find(p => p.self)
  const [word, setWord] = useState('')
  const playerName = (id?: string) => players.find(p => p.id === id)?.name ?? 'Giocatore uscito'
  const ownTurn = game.turnPlayerId === self?.id
  const canGuess = game.phase === 'guess' && game.role === 'impostor'

  function sendWord(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const value = word.trim()
    const action = canGuess ? 'guess' : 'clue'
    void command(action, { [action]: value }).then(ok => {
      if (ok) setWord(current => current.trim() === value ? '' : current)
    })
  }

  return (
    <section className={s.game} aria-labelledby="round-title">
      <div className={s.playerHeading}><h3 id="round-title">Impostore</h3><span>#{roundNumber}</span></div>
      {game.phase !== 'result' && (
        <SecretCard key={game.phase}>
          <strong>{game.role === 'impostor' ? 'Sei l’impostore!' : game.word}</strong>
          <span>{game.role === 'impostor' ? 'Ascolta gli indizi e cerca di confonderti nel gruppo.' : 'Non mostrare la parola agli altri.'}</span>
        </SecretCard>
      )}
      {game.phase === 'clues' && <p role="status">Giro {game.turn}/2 · {ownTurn ? 'Tocca a te!' : 'Tocca a ' + playerName(game.turnPlayerId)}</p>}
      {game.clues.length > 0 && (
        <ul className={s.clues} aria-label="Indizi">
          {game.clues.map((clue, index) => <li key={index}><strong>{playerName(clue.playerId)}:</strong> {clue.clue}</li>)}
        </ul>
      )}
      {((game.phase === 'clues' && ownTurn) || canGuess) && (
        <form noValidate className={s.join} onSubmit={sendWord}>
          <Field label={canGuess ? 'Qual è la parola segreta?' : 'Il tuo indizio (una parola)'} name="word"
            value={word} onChange={event => setWord(event.target.value)} autoComplete="off" />
          <Button type="submit" disabled={busy}>{canGuess ? 'Indovina' : 'Invia indizio'}</Button>
        </form>
      )}
      {game.phase === 'vote' && (
        <>
          <h4>Chi è l’impostore?</h4>
          <p role="status">{game.votesCast}/{players.length} voti · {game.hasVoted ? 'Voto registrato.' : 'Il tuo voto è segreto.'}</p>
          {!game.hasVoted && <div className={s.voteOptions}>{players.filter(p => !p.self).map(player => (
            <Button key={player.id} variant="surface" disabled={busy} onClick={() => void command('vote', { playerId: player.id })}>{player.name}</Button>
          ))}</div>}
        </>
      )}
      {game.phase === 'guess' && <p role="status">L’impostore è stato scoperto! {canGuess ? 'Hai un ultimo tentativo.' : 'Ora può provare a indovinare la parola.'}</p>}
      {game.phase === 'result' ? (
        <div className={s.result}>
          <h4>{game.outcome === 'skipped' ? 'Manche saltata' : game.outcome === 'group' ? 'Il gruppo ha vinto!' : 'L’impostore ha vinto!'}</h4>
          {game.outcome !== 'skipped' && <><p>Impostore: <strong>{playerName(game.impostorId)}</strong></p><p>Parola: <strong>{game.word}</strong></p>
            {game.guess && <p>Tentativo: {game.guess}</p>}</>}
          <h4>Punteggi</h4>
          <ul className={s.clues}>{[...players].sort((a, b) => (a.points ?? 0) - (b.points ?? 0)).map(player =>
            <li key={player.id}>{player.name}: {player.points ?? 0}</li>)}</ul>
          <small>Vince chi accumula meno punti.</small>
          {roundNumber % 15 === 0 && <p role="status">Pausa acqua! Prendetevi un momento prima di ripartire.</p>}
          {next && <p>Prossimo gioco · <b>{next}</b></p>}
          {self?.host ? <Button disabled={busy} onClick={() => void command('again')}>Prepara nuova manche</Button> : <p>In attesa dell’host.</p>}
        </div>
      ) : <Button variant="subtle" disabled={busy} onClick={() => void command('skip')}>Salta la manche</Button>}
    </section>
  )
}
