// Reading what comes down the wire, and deciding which of two pictures of the
// same room is the newer.

import { isCode } from "./invite";
import type { LobbySnapshot } from "./lobby";

function record(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null;
}

export function decodeSnapshot(value: unknown): LobbySnapshot {
  if (!record(value) || !record(value.lobby) || !Array.isArray(value.players)) throw new Error("Snapshot non valido");
  const { lobby, game, panel } = value;
  if (typeof lobby.code !== "string" || !isCode(lobby.code) ||
      !["waiting", "playing", "finished"].includes(String(lobby.status)) ||
      typeof lobby.mode !== "string" || typeof lobby.intensity !== "string" ||
      !Number.isSafeInteger(lobby.version) || typeof lobby.hostPlayerId !== "string") throw new Error("Lobby non valida");
  for (const player of value.players) {
    if (!record(player) || typeof player.id !== "string" || typeof player.name !== "string" ||
        ["ready", "alcohol", "host", "self", "online"].some((key) => typeof player[key] !== "boolean") ||
        (player.photo !== undefined && !String(player.photo).startsWith("/api/v1/lobbies/"))) throw new Error("Giocatore non valido");
  }
  if (value.players.filter((player) => player.self).length !== 1) throw new Error("Identità non valida");
  if (game !== undefined && (!record(game) || !["talk", "vote", "guess", "result"].includes(String(game.phase)) ||
      !["impostor", "civilian"].includes(String(game.role)) || !Array.isArray(game.penalties) || !Array.isArray(game.winners))) throw new Error("Manche non valida");
  if (panel !== undefined && (!record(panel) || typeof panel.prompt !== "string" || typeof panel.token !== "string" ||
      typeof panel.finished !== "boolean" || !record(panel.options) || !record(panel.lines) || !Array.isArray(panel.penalties) || !Array.isArray(panel.winners) ||
      (panel.source !== undefined && !String(panel.source).startsWith("https://")))) throw new Error("Carta non valida");
  return value as unknown as LobbySnapshot;
}

export function decodeEvent(raw: string, code: string): LobbySnapshot {
  const event: unknown = JSON.parse(raw);
  if (!record(event) || event.protocolVersion !== 1 || event.type !== "snapshot") throw new Error("Protocollo non supportato");
  const next = decodeSnapshot(event.data);
  if (next.lobby.code !== code || next.lobby.version !== event.version) throw new Error("Versione non valida");
  return next;
}

/** the same object back when nothing changed, so a heartbeat redraws nothing */
export function mergeSnapshot(current: LobbySnapshot | null, next: LobbySnapshot): LobbySnapshot {
  if (!current || current.lobby.code !== next.lobby.code || next.lobby.version > current.lobby.version) return next;
  if (next.lobby.version < current.lobby.version) return current;
  // presence is the one thing that changes without a new version
  const same = next.players.length === current.players.length && next.players.every((player, i) => {
    const before = current.players[i];
    return player.id === before.id && player.online === before.online && player.self === before.self && player.csrfToken === before.csrfToken;
  });
  return same ? current : next;
}
