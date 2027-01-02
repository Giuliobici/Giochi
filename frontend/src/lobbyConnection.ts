import { useEffect, useRef, useState } from 'react'

export type Player = {
  id: string
  name: string
  ready: boolean
  alcohol: boolean
  host: boolean
  self: boolean
  online: boolean
  csrfToken?: string
  points?: number
}

export type GameView = {
  phase: 'clues' | 'vote' | 'guess' | 'result'
  role: 'impostor' | 'civilian'
  word?: string
  turnPlayerId?: string
  turn?: number
  clues: { playerId: string; clue: string }[]
  votesCast: number
  hasVoted: boolean
  outcome?: 'impostor' | 'group' | 'skipped'
  impostorId?: string
  guess?: string
}

export type Panel = {
  prompt: string
  hint: string
  secret?: string
  source?: string
  token: string
  input?: string
  options: Record<string,string>
  lines: Record<string,string>
  penalties: string[]
  finished: boolean
}

export type LobbySnapshot = {
  panel?: Panel
  lobby: {
    code: string
    status: 'waiting' | 'playing' | 'finished'
    rotation?: string
    shared?: boolean
    passTo?: string
    cardCount?: number
    rules?: string[]
    available?: string
    mode: string
    intensity: string
    version: number
    hostPlayerId: string
    roundNumber?: number
  }
  players: Player[]
  game?: GameView
}

export type ConnectionState = 'connecting' | 'live' | 'fallback' | 'offline'

const codePattern = /^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}$/

export function invitedCode() {
  const code = new URLSearchParams(window.location.search).get('lobby')?.toUpperCase() ?? ''
  return codePattern.test(code) ? code : ''
}

export function inviteUrl(code: string) {
  const url = new URL(window.location.pathname, window.location.origin)
  url.searchParams.set('lobby', code)
  return url.toString()
}

function record(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}

export function decodeSnapshot(value: unknown): LobbySnapshot {
  if (!record(value) || !record(value.lobby) || !Array.isArray(value.players)) throw new Error('Snapshot non valido')
  const lobby = value.lobby
  if (typeof lobby.code !== 'string' || !codePattern.test(lobby.code) ||
      !['waiting', 'playing', 'finished'].includes(String(lobby.status)) ||
      typeof lobby.mode !== 'string' || typeof lobby.intensity !== 'string' ||
      typeof lobby.version !== 'number' || !Number.isSafeInteger(lobby.version) ||
      typeof lobby.hostPlayerId !== 'string') throw new Error('Lobby non valida')
  for (const p of value.players) {
    if (!record(p) || typeof p.id !== 'string' || typeof p.name !== 'string' ||
        ['ready', 'alcohol', 'host', 'self', 'online'].some(key => typeof p[key] !== 'boolean') ||
        (p.csrfToken !== undefined && (p.self !== true || typeof p.csrfToken !== 'string'))) throw new Error('Giocatore non valido')
  }
  if (value.players.filter(p => p.self).length !== 1) throw new Error('Identità non valida')
  if (value.game !== undefined) {
    const game = value.game
    if (!record(game) || !['clues', 'vote', 'guess', 'result'].includes(String(game.phase)) ||
        !['impostor', 'civilian'].includes(String(game.role)) ||
        !Array.isArray(game.clues) || game.clues.some(c => !record(c) || typeof c.playerId !== 'string' || typeof c.clue !== 'string') ||
        typeof game.votesCast !== 'number' || typeof game.hasVoted !== 'boolean' ||
        (game.word !== undefined && typeof game.word !== 'string') ||
        (game.phase !== 'result' && game.role === 'impostor' && game.word !== undefined)) throw new Error('Manche non valida')
  }
  if (value.panel !== undefined) {
    const p = value.panel
    if (!record(p) || typeof p.prompt !== 'string' || typeof p.token !== 'string' ||
      typeof p.finished !== 'boolean' || !record(p.options) || !record(p.lines) || !Array.isArray(p.penalties) ||
      (p.source !== undefined && (typeof p.source !== 'string' || !p.source.startsWith('https://') || !p.finished))) {
      throw new Error('Carta non valida')
    }
  }
  return value as LobbySnapshot
}

export function decodeEvent(raw: string, code: string) {
  const event: unknown = JSON.parse(raw)
  if (!record(event) || event.protocolVersion !== 1 || event.type !== 'snapshot') throw new Error('Protocollo non supportato')
  const next = decodeSnapshot(event.data)
  if (next.lobby.code !== code || next.lobby.version !== event.version) throw new Error('Versione non valida')
  return next
}

export function mergeSnapshot(current: LobbySnapshot | null, next: LobbySnapshot): LobbySnapshot {
  if (!current || current.lobby.code !== next.lobby.code || next.lobby.version > current.lobby.version) return next
  if (next.lobby.version < current.lobby.version) return current
  // Only presence can change without a new committed lobby version.
  return next.players.length === current.players.length && next.players.every((player,i) => {
    const before = current.players[i]
    return player.id === before.id && player.online === before.online && player.self === before.self && player.csrfToken === before.csrfToken
  }) ? current : next
}

export function useLobbyConnection() {
  const [roomCode, setRoomCode] = useState(invitedCode)
  const [snapshot, setSnapshot] = useState<LobbySnapshot | null>(null)
  const [connection, setConnection] = useState<ConnectionState>('connecting')
  const [accessLost, setAccessLost] = useState(false)
  const activeCode = useRef(roomCode)

  function enter(next: LobbySnapshot) {
    activeCode.current = next.lobby.code
    setAccessLost(false)
    setSnapshot(current => mergeSnapshot(current, next))
    setRoomCode(next.lobby.code)
    if (invitedCode() !== next.lobby.code) window.history.replaceState(null, '', inviteUrl(next.lobby.code))
  }

  function exit() {
    activeCode.current = ''
    setRoomCode('')
    setSnapshot(null)
    setAccessLost(false)
    const url = new URL(window.location.href)
    url.searchParams.delete('lobby')
    window.history.replaceState(null, '', url)
  }

  useEffect(() => {
    if (!roomCode) return
    let active = true
    let socket: WebSocket | undefined
    let retry = 0
    let reconnect: number | undefined
    let poll: number | undefined
    let watchdog: number | undefined
    let request: AbortController | undefined
    const isCurrent = () => active && activeCode.current === roomCode

    function apply(next: LobbySnapshot) {
      if (isCurrent() && next.lobby.code === roomCode) {
        setSnapshot(current => mergeSnapshot(current, next))
      }
    }

    function stopIfDenied() {
      if (!isCurrent()) return
      activeCode.current = ''
      setAccessLost(true)
      setSnapshot(null)
      setRoomCode('')
    }

    async function refresh() {
      if (!isCurrent() || request) return
      const controller = new AbortController()
      request = controller
      try {
        const response = await fetch('/api/v1/lobbies/' + encodeURIComponent(roomCode), { cache: 'no-store', signal: controller.signal })
        if (!isCurrent()) return
        if ([401, 403, 404].includes(response.status)) return stopIfDenied()
        if (!response.ok) throw new Error('Servizio non disponibile')
        const next = decodeSnapshot(await response.json())
        if (!controller.signal.aborted && isCurrent()) {
          apply(next)
          setConnection('fallback')
        }
      } catch {
        if (isCurrent() && !controller.signal.aborted) setConnection('offline')
      } finally {
        if (request === controller) request = undefined
      }
    }

    function fallback() {
      if (!isCurrent()) return
      if (poll === undefined) poll = window.setInterval(() => void refresh(), 2500)
      void refresh()
    }

    function connect() {
      if (!isCurrent()) return
      const scheme = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
      const ws = new WebSocket(scheme + '//' + window.location.host + '/api/v1/lobbies/' + encodeURIComponent(roomCode) + '/events')
      socket = ws
      const armWatchdog = () => {
        window.clearTimeout(watchdog)
        watchdog = window.setTimeout(() => ws.close(), 12000)
      }
      armWatchdog()
      ws.onmessage = event => {
        if (!isCurrent() || socket !== ws) return
        try {
          const next = decodeEvent(String(event.data), roomCode)
          retry = 0
          armWatchdog()
          window.clearTimeout(grace)
          window.clearInterval(poll)
          poll = undefined
          request?.abort()
          apply(next)
          setConnection('live')
        } catch {
          ws.close(1002, 'Invalid protocol')
        }
      }
      ws.onclose = () => {
        if (!isCurrent() || socket !== ws) return
        window.clearTimeout(watchdog)
        setConnection('connecting')
        fallback()
        reconnect = window.setTimeout(connect, Math.min(1000 * 2 ** retry++, 15000))
      }
      ws.onerror = () => ws.close()
    }

    setConnection('connecting')
    const grace = window.setTimeout(fallback, 1200)
    connect()
    return () => {
      window.clearTimeout(grace)
      active = false
      socket?.close()
      request?.abort()
      window.clearTimeout(watchdog)
      window.clearTimeout(reconnect)
      window.clearInterval(poll)
    }
  }, [roomCode])

  return { snapshot, connection, accessLost, enter, exit }
}
