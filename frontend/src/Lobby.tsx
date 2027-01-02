import { memo, useEffect, useRef, useState, type FormEvent } from 'react'
import { Check, Copy, DoorOpen, Play, Plus, UsersRound } from 'lucide-react'
import { QRCodeSVG } from 'qrcode.react'
import { ImpostorGame } from './ImpostorGame'
import { Button, Field } from './ui/Controls'
import { decodeSnapshot, invitedCode, inviteUrl, useLobbyConnection } from './lobbyConnection'
import styles from './Lobby.module.css'

import modes from './content/modalita.json'
import { PartyGame } from './PartyGame'

const InviteQR = memo(function InviteQR({ code }: { code: string }) {
  return <QRCodeSVG value={inviteUrl(code)} size={152} marginSize={4} title="QR di invito alla lobby" />
})

type Settings = { rotation: string[], intensity: string }

function messageFor(status: number) {
  if (status === 401 || status === 403) return 'Sessione non valida o scaduta. Riprova ad accedere.'
  if (status === 413) return 'Il testo è troppo lungo. Accorcialo e riprova.'
  if (status === 404) return 'Lobby non trovata o scaduta.'
  if (status === 409) return 'La lobby è cambiata. Aggiorna e riprova.'
  return 'Non è stato possibile completare la richiesta.'
}

async function parseResponse(response: Response) {
  const data = await response.json().catch(() => ({}))
  if (!response.ok) throw new Error(data.error || messageFor(response.status))
  return decodeSnapshot(data)
}

export function Lobby() {
  const { snapshot, connection, accessLost, enter, exit } = useLobbyConnection()
  const [code, setCode] = useState(invitedCode)
  const [name, setName] = useState('')
  const [alcohol, setAlcohol] = useState(false)
  const [draft, setDraft] = useState<Settings>()
  const queued = useRef<Settings | undefined>(undefined)
  const saving = useRef(false)
  const [busy, setBusy] = useState(false)
  const pending = useRef(false)
  const [error, setError] = useState('')
  const [seat, setSeat] = useState('')
  const [custom, setCustom] = useState('')
  const [notice, setNotice] = useState('')

  useEffect(() => {
    if (error) document.querySelector<HTMLElement>('[data-lobby-error]')?.scrollIntoView?.({ block: 'nearest' })
  }, [error])
  const self = snapshot?.players.find(player => player.self)
  const shared = snapshot?.lobby.shared
  const receiver = snapshot?.players.find(p => p.id === snapshot.lobby.passTo)
  const status = snapshot?.lobby.status
  useEffect(() => {
    if (status && status !== 'waiting') window.scrollTo?.({ top: 0, behavior: 'instant' })
  }, [status])
  const isHost = Boolean(self?.host)
  const allReady = Boolean(snapshot && snapshot.players.length >= 3 && snapshot.players.every(player => player.ready && player.online))

  async function createLobby() {
    if (pending.current) return
    pending.current = true
    setBusy(true)
    setError('')
    setNotice('')
    try {
      const sessionResponse = await fetch('/api/v1/session', { cache: 'no-store' })
      if (!sessionResponse.ok) throw new Error('Accedi dal pulsante Account prima di creare una lobby.')
      const session = await sessionResponse.json() as { username?: string; csrf: string }
      if (!session.username) throw new Error('Accedi dal pulsante Account prima di creare una lobby.')
      const response = await fetch('/api/v1/lobbies', {
        method: 'POST',
        headers: { 'X-CSRF-Token': session.csrf },
      })
      const next = await parseResponse(response)
      enter(next)
    } catch (reason) {
      setError(reason instanceof TypeError ? 'Connessione interrotta. Riprova tra poco.' : reason instanceof Error ? reason.message : messageFor(0))
    } finally {
      pending.current = false
      setBusy(false)
    }
  }

  async function joinLobby(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending.current) return
    pending.current = true
    setBusy(true)
    setError('')
    setNotice('')
    try {
      const response = await fetch('/api/v1/lobbies/' + encodeURIComponent(code.trim().toUpperCase()) + '/join', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ name, alcohol }),
      })
      const next = await parseResponse(response)
      enter(next)
    } catch (reason) {
      setError(reason instanceof TypeError ? 'Connessione interrotta. Riprova tra poco.' : reason instanceof Error ? reason.message : messageFor(0))
    } finally {
      pending.current = false
      setBusy(false)
    }
  }

  async function command(action: string, fields: Record<string, unknown> = {}) {
    if (!snapshot || !self?.csrfToken) {
      setError('Token di sicurezza non disponibile. Ricarica la lobby.')
      return
    }
    if (pending.current) return
    pending.current = true
    setBusy(true)
    setError('')
    setNotice('')
    try {
      const url = '/api/v1/lobbies/' + encodeURIComponent(snapshot.lobby.code) + '/' + action
      const options: RequestInit = {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'X-CSRF-Token': self.csrfToken,
            'Idempotency-Key': crypto.randomUUID(),
          },
          body: JSON.stringify({ ...fields, version: snapshot.lobby.version }),
      }
      const response = await fetch(url, options).catch(() => fetch(url, options))
      enter(await parseResponse(response))
      if (action === 'seat') { setSeat(''); setAlcohol(false) }
      if (action === 'card') setCustom('')
    } catch (reason) {
      setError(reason instanceof TypeError ? 'Connessione interrotta. Riprova tra poco.' : reason instanceof Error ? reason.message : messageFor(0))
    } finally {
      pending.current = false
      setBusy(false)
    }
  }

  async function shareLobby() {
    if (!snapshot) return
    const url = inviteUrl(snapshot.lobby.code)
    try {
      await navigator.clipboard.writeText(url)
      setNotice('Link copiato.')
    } catch {
      setNotice(url)
    }
  }

  async function copyCode() {
    if (!snapshot) return
    try {
      await navigator.clipboard.writeText(snapshot.lobby.code)
      setNotice('Codice copiato.')
    } catch {
      setNotice('Codice lobby: ' + snapshot.lobby.code)
    }
  }

  async function leaveLobby() {
    if (!snapshot || !self?.csrfToken) {
      exit()
      return
    }
    if (pending.current) return
    pending.current = true
    setBusy(true)
    setError('')
    try {
      const response = await fetch(
        '/api/v1/lobbies/' + encodeURIComponent(snapshot.lobby.code) + '/leave',
        {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'X-CSRF-Token': self.csrfToken,
            'Idempotency-Key': crypto.randomUUID(),
          },
          body: JSON.stringify({ version: snapshot.lobby.version }),
        },
      )
      if (!response.ok && ![403, 404].includes(response.status)) throw new Error(messageFor(response.status))
      exit()
      setNotice('Hai lasciato la lobby.')
    } catch (reason) {
      setError(reason instanceof TypeError ? 'Connessione interrotta. Riprova tra poco.' : reason instanceof Error ? reason.message : messageFor(0))
    } finally {
      pending.current = false
      setBusy(false)
    }
  }

  const order = draft?.rotation ?? (snapshot?.lobby.rotation ?? snapshot?.lobby.mode ?? 'impostore').split(',')
  const available = (snapshot?.lobby.available ?? 'impostore').split(',')
  const title = (id: string) => modes.find(m => m.id === id)?.title
  async function configure(rotation: string[], intensity = draft?.intensity ?? snapshot?.lobby.intensity ?? 'medium') {
    queued.current = { rotation, intensity }
    setDraft(queued.current)
    if (saving.current) return
    saving.current = true
    try {
      while (queued.current) {
        const settings = queued.current
        queued.current = undefined
        await command('configure', {
          mode: settings.rotation[0], rotation: settings.rotation.join(','), intensity: settings.intensity,
        })
      }
    } finally {
      saving.current = false
      setDraft(undefined)
    }
  }

  if (snapshot && snapshot.lobby.status !== 'waiting') {
    return <section className={styles.panel} data-playing data-mode={snapshot.lobby.mode}>
      <div className={styles.playerHeading}>
        <small>{snapshot.lobby.code} · {self?.name}</small>
        <small role="status">{connection === 'live' ? 'In diretta' : 'Sincronizzazione…'}</small>
      </div>
      {error && <p className={styles.error} role="alert" data-lobby-error>{error}</p>}
      {snapshot.lobby.rules?.map(rule => <p key={rule} className={styles.notice}>
        Regola · {rule.replace(/\{([a-f0-9-]{36})\}/g, (_,id) => snapshot.players.find(p => p.id === id)?.name ?? 'Giocatore uscito')} manche
      </p>)}
      {receiver ? <>
        <div className={styles.prompt}>
          <span>{title(snapshot.lobby.mode)} · Passa il telefono a</span>
          <strong>{receiver.name}</strong>
          <span>Solo chi ha il telefono può continuare.</span>
        </div>
        <Button disabled={busy} onClick={() => void command('reveal')}>Sono {receiver.name}</Button>
        <Button variant="subtle" disabled={busy} onClick={() => void command('skip')}>Salta la manche</Button>
      </> : snapshot.panel ? <PartyGame snapshot={snapshot} panel={snapshot.panel} key={snapshot.panel.token}
        busy={busy} command={command} /> : snapshot.game ? <ImpostorGame key={snapshot.lobby.roundNumber} game={snapshot.game} next={title(order[1] ?? order[0])}
              players={snapshot.players} roundNumber={snapshot.lobby.roundNumber ?? 1} busy={busy} command={command} /> :
              <p className={styles.started}>La manche non è disponibile.</p>}
      <Button variant="subtle" disabled={busy} onClick={() => void leaveLobby()}>{shared ? "Chiudi la lobby" : "Lascia la lobby"}</Button>
    </section>
  }

  return (
    <section className={styles.panel} aria-labelledby="lobby-title">
      <div className={styles.heading}>
        <span className={styles.eyebrow}>MULTIPLAYER</span>
        <h2 id="lobby-title">Gioca insieme</h2>
        <p>Crea una stanza o entra con il codice degli amici.</p>
      </div>
      {accessLost && !snapshot && <p className={styles.notice} role="status">Entra con il tuo nome oppure accedi per recuperare la lobby.</p>}
      {error && <p className={styles.error} role="alert" data-lobby-error>{error}</p>}
      {notice && <p className={styles.notice} role="status">{notice}</p>}
      {!snapshot ? (
        <div className={styles.entry}>
          <Button onClick={() => void createLobby()} disabled={busy}>
            <Plus aria-hidden size={19} /> Crea una lobby
          </Button>
          <div className={styles.separator}><span>oppure entra in una lobby</span></div>
          <form onSubmit={joinLobby} className={styles.join}>
            <Field
              label="Il tuo nome"
              name="name"
              value={name}
              onChange={event => setName(event.target.value)}
              placeholder="Come ti chiami?"
              minLength={2}
              maxLength={20}
              required
            />
            <Field
              label="Codice lobby"
              name="code"
              value={code}
              onChange={event => setCode(event.target.value.toUpperCase())}
              placeholder="Es. A2BC34"
              minLength={6}
              maxLength={6}
              autoComplete="off"
              required
            />
            <label className={styles.preference}>
              <input type="checkbox" checked={alcohol} onChange={event => setAlcohol(event.target.checked)} />
              <span>Partecipo con bevande alcoliche</span>
            </label>
            <Button type="submit" variant="surface" disabled={busy}>Entra nella lobby</Button>
          </form>
        </div>
      ) : (
        <div className={styles.room}>
          {isHost && (shared || snapshot.players.length === 1) && snapshot.players.length < 10 &&
            <details open={shared} className={styles.started}>
              <summary>Un solo telefono</summary>
              <form className={styles.join} onSubmit={event => {
                event.preventDefault()
                void command('seat', { name: seat, alcohol })
              }}>
                <p>Aggiungi qui i nomi. Al primo inserimento la stanza diventa privata e il QR si disattiva.</p>
                <Field label="Nome del partecipante" value={seat} onChange={e => setSeat(e.target.value)} />
                <label className={styles.preference}>
                  <input type="checkbox" checked={alcohol} onChange={e => setAlcohol(e.target.checked)} />
                  Preferisce giocare con alcol
                </label>
                <Button type="submit" disabled={busy}>Aggiungi giocatore</Button>
              </form>
            </details>}
          {!shared && <>
          <div className={styles.code}>
            <div>
              <span>CODICE DELLA STANZA</span>
              <strong>{snapshot.lobby.code}</strong>
            </div>
            <Button variant="surface" onClick={() => void copyCode()} aria-label="Copia codice lobby">
              <Copy size={18} aria-hidden /> Copia
            </Button>
          </div>
          <div className={styles.share}>
            <InviteQR code={snapshot.lobby.code} />
            <Button variant="surface" onClick={() => void shareLobby()}>Copia link di invito</Button>
          </div>
          </>}
          <p role="status" className={styles.connection}>
            {connection === 'live' ? 'Connesso' : connection === 'fallback' ? 'Aggiornamento tramite rete di riserva' :
              connection === 'offline' ? 'Connessione assente. Riprovo automaticamente…' : 'Riconnessione in corso…'}
          </p>
          <div className={styles.playerHeading}>
            <h3><UsersRound size={19} aria-hidden /> Giocatori</h3>
            <span>{snapshot.players.length}/10</span>
          </div>
          <ul className={styles.players}>
            {snapshot.players.map(player => (
              <li key={player.id}>
                <span className={styles.playerName}>
                  {player.name}
                  {player.host && <small>HOST</small>}
                  {player.self && <small>TU</small>}
                </span>
                <span className={player.ready ? styles.ready : styles.waiting}>
                  {player.online === false ? 'Offline' : player.ready ? 'Pronto' : 'In attesa'}
                </span>
                {isHost && !player.self && snapshot.lobby.status === 'waiting' &&
                  <Button variant="subtle" disabled={busy} onClick={() => void command(!shared && player.online ? 'transfer' : 'remove', { playerId: player.id })}>
                    {shared ? 'Rimuovi' : player.online ? 'Rendi host' : 'Rimuovi offline'}
                  </Button>}
              </li>
            ))}
          </ul>
          {snapshot.lobby.status === 'waiting' ? (
            <>
              <label className={styles.preference}>
                <input
                  type="checkbox"
                  checked={Boolean(self?.alcohol)}
                  onChange={event => void command('alcohol', { enabled: event.target.checked })}
                  disabled={busy}
                />
                <span>Preferisco giocare con bevande alcoliche</span>
              </label>
              <Button variant="surface" disabled={busy} onClick={() => void command('ready', { ready: !self?.ready })}>
                <Check size={18} aria-hidden /> {self?.ready ? 'Annulla pronto' : 'Sono pronto'}
              </Button>
              <p>In programma · {order.map(title).join(" → ")}</p>
              {isHost && (
                <div className={styles.hostControls}>
                  <strong>Scegli uno o più giochi</strong>
                  <small>Tocca i giochi nell’ordine che preferisci. Tocca di nuovo per rimuoverli.</small>
                  <div className={styles.choices}>{modes.filter(m => available.includes(m.id)).map(m => {
                    const index = order.indexOf(m.id)
                    return <button type="button" key={m.id} data-mode={m.id} aria-pressed={index >= 0}
                      disabled={(busy && !draft) || (index >= 0 && order.length === 1)}
                      onClick={() => configure(index < 0 ? [...order, m.id] : order.filter(id => id !== m.id))}>
                      {index >= 0 && (index+1) + ' · '}{m.title}
                    </button>
                  })}</div>
                  {order.includes('classico') && <details>
                    <summary>Carte vostre · {snapshot.lobby.cardCount ?? 0}/30</summary>
                    <form className={styles.join} onSubmit={e => {
                      e.preventDefault()
                      void command('card', { text: custom })
                    }}>
                      <Field label="Sfida senza alcol · @ inserisce un nome" value={custom} required minLength={3}
                        maxLength={120} onChange={e => setCustom(e.target.value)} placeholder="@ imita un amico" />
                      <Button type="submit" disabled={busy}>Aggiungi al mazzo</Button>
                    </form>
                  </details>}
                  <label>
                    Intensità
                    <select
                      value={draft?.intensity ?? snapshot.lobby.intensity}
                      onChange={event => configure(order, event.target.value)}
                      disabled={busy && !draft}
                    >
                      <option value="soft">Tranquilla</option>
                      <option value="medium">Media</option>
                      <option value="intense">Intensa</option>
                    </select>
                  </label>
                  <Button onClick={() => void command('start')} disabled={busy || !allReady}>
                    <Play size={18} aria-hidden /> Avvia {title(order[0])}
                  </Button>
                  {!allReady && <small>Servono almeno 3 giocatori, tutti online e pronti.</small>}
                </div>
              )}
            </>
          ) : (
            null
          )}
          <Button variant="subtle" onClick={() => void leaveLobby()} disabled={busy}><DoorOpen size={18} aria-hidden /> Lascia la lobby</Button>
        </div>
      )}
    </section>
  )
}
