import { LocalClip } from "./LocalClip"
import { useState } from 'react'
import { icons } from './modeIcons'
import { ArrowRight, Check, Trophy, Sparkles } from 'lucide-react'
import type { LobbySnapshot, Panel } from './lobbyConnection'
import { Button, Field } from './ui/Controls'
import { SecretCard } from './SecretCard'
import modes from './content/modalita.json'
import s from './Lobby.module.css'

type Props = {
  snapshot: LobbySnapshot
  panel: Panel
  busy: boolean
  command: (action: string, fields?: Record<string, unknown>) => Promise<void | boolean>
}

export function PartyGame({ snapshot: { lobby, players }, panel, busy, command }: Props) {
  const [answer, setAnswer] = useState('')
  const self = players.find(p => p.self)!
  const name = (id: string) => players.find(p => p.id === id)?.name ?? 'Giocatore uscito'
  const mode = modes.find(m => m.id === lobby.mode)
  const Icon = panel.finished ? Trophy : icons[lobby.mode as keyof typeof icons] ?? Sparkles
  const queue = lobby.rotation?.split(',') ?? []
  const next = modes.find(m => m.id === (queue[1] ?? queue[0]))
  const pass = panel.options.pass
  const play = (value: string) => void command('play', { value, token: panel.token })
  const label = (value: string) => value.replace(/\{([a-f0-9-]{36})\}/g, (_, id) => name(id))
  const dj = lobby.mode === "musica" && panel.input === "Titolo segreto"
  const waiting = !panel.input && Object.keys(panel.options).length === 0
  return <section className={s.game}>
    <div className={s.playerHeading}><h3>{mode?.title}</h3><span>#{lobby.roundNumber}</span></div>
    <div className={s.prompt} aria-live="polite">
      <span className={s.medallion}><Icon size={pass ? 64 : 34} strokeWidth={2.2} aria-hidden /></span>
      <strong>{label(panel.prompt)}</strong>
      {panel.hint && <span>{label(panel.hint)}</span>}
      {panel.source && <a href={panel.source} rel="noreferrer" target="_blank">Fonte della risposta</a>}
    </div>
    {panel.secret && <SecretCard><strong>{panel.secret}</strong></SecretCard>}
    {Object.keys(panel.lines).length > 0 && <ul className={s.responses}>{Object.entries(panel.lines).map(([id,line]) =>
      <li key={id}><b>{name(id)}</b><span>{line}</span></li>)}</ul>}
    {panel.finished ? <div className={s.result}>
      {panel.penalties.length > 0 && <p>+1 punto · {panel.penalties.map(name).join(', ')}</p>}
      {self.alcohol && (!lobby.shared || players.every(p => p.alcohol)) && panel.penalties.includes(self.id) && <p>Se vuoi, un sorso. Puoi sempre passare.</p>}
      <h4>Classifica · meno punti, meglio è</h4>
      {[...players].sort((a,b) => (a.points ?? 0) - (b.points ?? 0)).map(p =>
        <div className={s.playerHeading} key={p.id}><span>{p.name}</span><b>{p.points}</b></div>)}
      {lobby.roundNumber && lobby.roundNumber % 15 === 0 && <p>Pausa acqua! Prendetevi un momento.</p>}
      {next && <p>Prossimo gioco · <b>{next.title}</b></p>}
      {self.host ? <Button disabled={busy} onClick={() => void command('again')}>Prossima manche <ArrowRight /></Button> :
        <p>In attesa dell’host.</p>}
    </div> : <>
      {dj && <LocalClip intensity={lobby.intensity}/>}
      {panel.input && <form noValidate className={s.join} onSubmit={e => { e.preventDefault(); play(answer.trim()) }}>
        <Field label={panel.input === 'number' ? 'La tua stima' : panel.input}
          inputMode={panel.input === 'number' ? 'numeric' : 'text'} autoComplete="off"
          value={answer} onChange={e => setAnswer(e.target.value)} />
        <Button type="submit" disabled={busy}>{dj ? 'Apri le risposte' : 'Conferma'} <Check size={18}/></Button>
      </form>}
      {pass ? <Button className={s.pass} disabled={busy} onClick={() => play('pass')}>
        {label(pass)} <ArrowRight aria-hidden />
      </Button> : !waiting && <div className={s.voteOptions}>{Object.entries(panel.options).map(([key,text]) =>
        <Button key={key} disabled={busy} onClick={() => play(key)}>{label(text)}</Button>)}</div>}
      {waiting && <p role="status">Attendi gli altri giocatori…</p>}
      <Button variant="subtle" disabled={busy} onClick={() => void command('skip')}>Salta la manche</Button>
    </>}
  </section>
}
