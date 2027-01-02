// What the host decides before the first hand. It lives on their device until
// they start: on one phone the server hears of it all at once.

import type { LobbySnapshot } from "./lobby";

export const MIN_PLAYERS = 3;
export const MAX_PLAYERS = 10;

export type Place = "phone" | "many";
export type Step = "place" | "people" | "games" | "go";
export const STEPS: Step[] = ["place", "people", "games", "go"];

/** somebody at the table of one phone; `id` is the server's once `seated` */
export interface Name {
  id: string;
  name: string;
  seated?: boolean;
  points?: number;
  photo?: string;
}

export interface Setup {
  step: Step;
  place?: Place;
  names: Name[];
  games: string[];
  intensity: string;
  random: boolean;
}

/** where the host stands when the page opens, or when a hand is over */
export function openingSetup({ lobby, players }: LobbySnapshot, kept: Setup | null): Setup {
  const begun = Boolean(lobby.roundNumber);
  // a room with people or hands in it is the server's to tell
  const mine = kept && !begun && !lobby.shared && (players.length === 1 || kept.place === "many") ? kept : null;
  if (mine) return mine;
  const place = lobby.shared ? "phone" : begun || players.length > 1 ? "many" : undefined;
  return {
    place,
    step: !place ? "place" : lobby.shared && players.length < MIN_PLAYERS ? "people" : begun ? "go" : "people",
    names: lobby.shared ? players.map(({ id, name, points, photo }) => ({ id, name, points, photo, seated: true })) : [],
    games: begun ? (lobby.rotation ?? lobby.mode).split(",") : [],
    intensity: lobby.intensity,
    random: Boolean(lobby.random),
  };
}

/** why a name cannot be added, or "" */
export function refusalOf(name: string, names: Name[]): string {
  const length = [...name].length;
  if (length < 2 || length > 20) return "Un nome ha da 2 a 20 lettere.";
  if (names.some((other) => other.name.toLowerCase() === name.toLowerCase())) return `${name} c’è già.`;
  if (names.length >= MAX_PLAYERS) return `Al tavolo si sta al massimo in ${MAX_PLAYERS}.`;
  return "";
}
