import { useEffect, useState, type FormEvent } from 'react'
import { Check, Copy, DoorOpen, Play, Plus, UsersRound } from 'lucide-react'
import { Button, Field } from './ui/Controls'
import styles from './Lobby.module.css'

type Player = {
  id: string
  name: string
  ready: boolean
  alcohol: boolean
  host: boolean
  self: boolean
  online?: boolean
  csrfToken?: string
}

type LobbySnapshot = {
  lobby: {
    code: string
    status: 'waiting' | 'playing' | 'finished'
    mode: string
    intensity: string
    version: number
    hostPlayerId: string
  }
  players: Player[]
}

const modes = [
  ['classico', 'Classico'],
  ['stima', 'Stima'],
  ['bomba', 'Bomba'],
  ['impostore', 'Impostore'],
  ['bugiardo', 'Chi sta mentendo?'],
  ['storia', 'Storia vera o balla'],
  ['bluff', 'Bluff'],
]

function messageFor(status: number) {
  if (status === 401 || status === 403) return 'Sessione non valida o scaduta. Riprova ad accedere.'
  if (status === 404) return 'Lobby non trovata o scaduta.'
  if (status === 409) return 'La lobby è cambiata. Aggiorna e riprova.'
  return 'Non è stato possibile completare la richiesta.'
}

async function parseResponse(response: Response) {
  const data = await response.json().catch(() => ({}))
  if (!response.ok) throw new Error(data.error || messageFor(response.status))
  return data as LobbySnapshot
}

export function Lobby() {
  const [snapshot, setSnapshot] = useState<LobbySnapshot | null>(null)
  const [code, setCode] = useState('')
  const [name, setName] = useState('')
  const [alcohol, setAlcohol] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const self = snapshot?.players.find(player => player.self)
  const isHost = Boolean(self?.host)
  const allReady = Boolean(snapshot && snapshot.players.length >= 3 && snapshot.players.every(player => player.ready))

  useEffect(() => {
    const lobbyCode = snapshot?.lobby.code
    if (!lobbyCode) return
    let active = true
    let fallbackTimer: number | undefined
    let reconnectTimer: number | undefined
    let socket: WebSocket | undefined
    let retry = 0

    const refresh = async () => {
      try {
        const response = await fetch('/api/v1/lobbies/' + encodeURIComponent(lobbyCode), { cache: 'no-store' })
        if (!response.ok) throw new Error(messageFor(response.status))
        const next = await response.json() as LobbySnapshot
        if (active) setSnapshot(current => !current || next.lobby.version >= current.lobby.version ? next : current)
      } catch {
        // Keep the last snapshot during a transient outage.
      }
    }

    const connect = () => {
      if (!active) return
      const scheme = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
      socket = new WebSocket(scheme + '//' + window.location.host + '/api/v1/lobbies/' + encodeURIComponent(lobbyCode) + '/events')
      socket.onopen = () => {
        retry = 0
        if (fallbackTimer !== undefined) window.clearInterval(fallbackTimer)
        fallbackTimer = undefined
      }
      socket.onmessage = event => {
        try {
          const message = JSON.parse(String(event.data)) as {
            protocolVersion?: number
            type?: string
            data?: LobbySnapshot
          }
          if (message.protocolVersion !== 1) {
            socket?.close(1002, 'Unsupported protocol')
            return
          }
          if (message.type === 'snapshot' && message.data) {
            setSnapshot(current => !current || message.data!.lobby.version >= current.lobby.version ? message.data! : current)
          }
        } catch {
          socket?.close(1002, 'Invalid message')
        }
      }
      socket.onclose = () => {
        if (!active) return
        if (fallbackTimer === undefined) fallbackTimer = window.setInterval(() => void refresh(), 2500)
        const wait = Math.min(1000 * 2 ** retry, 15000)
        retry += 1
        reconnectTimer = window.setTimeout(connect, wait)
      }
      socket.onerror = () => socket?.close()
    }

    void refresh()
    connect()
    return () => {
      active = false
      socket?.close()
      if (fallbackTimer !== undefined) window.clearInterval(fallbackTimer)
      if (reconnectTimer !== undefined) window.clearTimeout(reconnectTimer)
    }
  }, [snapshot?.lobby.code])

  async function createLobby() {
    setBusy(true)
    setError('')
    setNotice('')
    try {
      const sessionResponse = await fetch('/api/v1/session', { cache: 'no-store' })
      if (!sessionResponse.ok) throw new Error('Accedi dal pulsante Account prima di creare una lobby.')
      const session = await sessionResponse.json() as { email?: string; csrf: string }
      if (!session.email) throw new Error('Accedi dal pulsante Account prima di creare una lobby.')
      const response = await fetch('/api/v1/lobbies', {
        method: 'POST',
        headers: { 'X-CSRF-Token': session.csrf },
      })
      const next = await parseResponse(response)
      setSnapshot(next)
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : messageFor(0))
    } finally {
      setBusy(false)
    }
  }

  async function joinLobby(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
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
      setSnapshot(next)
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : messageFor(0))
    } finally {
      setBusy(false)
    }
  }

  async function command(action: string, fields: Record<string, unknown> = {}) {
    if (!snapshot || !self?.csrfToken) {
      setError('Token di sicurezza non disponibile. Ricarica la lobby.')
      return
    }
    setBusy(true)
    setError('')
    setNotice('')
    try {
      const response = await fetch(
        '/api/v1/lobbies/' + encodeURIComponent(snapshot.lobby.code) + '/' + action,
        {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'X-CSRF-Token': self.csrfToken,
            'Idempotency-Key': crypto.randomUUID(),
          },
          body: JSON.stringify(fields),
        },
      )
      setSnapshot(await parseResponse(response))
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : messageFor(0))
    } finally {
      setBusy(false)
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
      setSnapshot(null)
      return
    }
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
          },
          body: '{}',
        },
      )
      if (!response.ok) throw new Error(messageFor(response.status))
      setSnapshot(null)
      setNotice('Hai lasciato la lobby.')
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : messageFor(0))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className={styles.panel} aria-labelledby="lobby-title">
      <div className={styles.heading}>
        <span className={styles.eyebrow}>MULTIPLAYER</span>
        <h2 id="lobby-title">Gioca insieme</h2>
        <p>Crea una stanza o entra con il codice degli amici.</p>
      </div>
      {error && <p className={styles.error} role="alert">{error}</p>}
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
              maxLength={8}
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
          <div className={styles.code}>
            <div>
              <span>CODICE DELLA STANZA</span>
              <strong>{snapshot.lobby.code}</strong>
            </div>
            <Button variant="surface" onClick={() => void copyCode()} aria-label="Copia codice lobby">
              <Copy size={18} aria-hidden /> Copia
            </Button>
          </div>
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
              {isHost && (
                <div className={styles.hostControls}>
                  <label>
                    Modalità
                    <select
                      value={snapshot.lobby.mode}
                      onChange={event => void command('configure', {
                        mode: event.target.value,
                        intensity: snapshot.lobby.intensity,
                      })}
                      disabled={busy}
                    >
                      {modes.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
                    </select>
                  </label>
                  <label>
                    Intensità
                    <select
                      value={snapshot.lobby.intensity}
                      onChange={event => void command('configure', {
                        mode: snapshot.lobby.mode,
                        intensity: event.target.value,
                      })}
                      disabled={busy}
                    >
                      <option value="soft">Tranquilla</option>
                      <option value="medium">Media</option>
                      <option value="intense">Intensa</option>
                    </select>
                  </label>
                  <Button onClick={() => void command('start')} disabled={busy || !allReady}>
                    <Play size={18} aria-hidden /> Avvia partita
                  </Button>
                  {!allReady && <small>Servono almeno 3 giocatori e tutti devono essere pronti.</small>}
                </div>
              )}
            </>
          ) : (
            <p className={styles.started}>La partita è iniziata.</p>
          )}
          <Button variant="subtle" onClick={() => void leaveLobby()} disabled={busy}><DoorOpen size={18} aria-hidden /> Esci dalla schermata</Button>
        </div>
      )}
    </section>
  )
}
