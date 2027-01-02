import { session } from "../../identity/infrastructure/session";
import { call } from "../../shared/infrastructure/api";
import type { LobbySnapshot } from "../domain/lobby";
import { decodeSnapshot } from "../domain/snapshot";

const at = (code: string) => `/api/v1/lobbies/${encodeURIComponent(code)}`;

export async function createRoom(): Promise<LobbySnapshot> {
  const { csrf } = await session();
  return decodeSnapshot(await call("POST", "/api/v1/lobbies", undefined, { "X-CSRF-Token": csrf }));
}

export const readRoom = async (code: string) => decodeSnapshot(await call("GET", at(code)));

export const joinRoom = async (code: string, name: string, alcohol: boolean) =>
  decodeSnapshot(await call("POST", `${at(code)}/join`, { name, alcohol }));

/** null when the answer is that one is no longer in the room */
export async function sendCommand(room: LobbySnapshot, action: string, fields: Record<string, unknown>): Promise<LobbySnapshot | null> {
  const headers = {
    "X-CSRF-Token": room.players.find((player) => player.self)?.csrfToken ?? "",
    // one key for both tries: a command whose answer was lost is not done twice
    "Idempotency-Key": crypto.randomUUID(),
  };
  const send = () => call<{ left?: boolean }>("POST", `${at(room.lobby.code)}/${action}`, { ...fields, version: room.lobby.version }, headers);
  const answer = await send().catch((err) => {
    if (err.status === 0) return send();
    throw err;
  });
  return answer.left ? null : decodeSnapshot(answer);
}
