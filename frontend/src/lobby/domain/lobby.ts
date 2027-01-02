// What the server says of a room, as ONE player sees it: secrets of the others
// are not hidden here, they never arrive.

export interface Player {
  id: string;
  name: string;
  ready: boolean;
  alcohol: boolean;
  host: boolean;
  self: boolean;
  online: boolean;
  points?: number;
  /** an address of this site, or the picture itself when it has never left the phone */
  photo?: string;
  /** on oneself only: sent back with every command */
  csrfToken?: string;
}

/** whoever can be drawn at a table */
export type Seated = Pick<Player, "id" | "name"> & Partial<Player>;

/** a hand of Impostore */
export interface GameView {
  phase: "talk" | "vote" | "guess" | "result";
  role: "impostor" | "civilian";
  word?: string;
  /** who speaks first; then round the table */
  starterId?: string;
  talkedCount: number;
  hasTalked: boolean;
  votesCast: number;
  hasVoted: boolean;
  outcome?: "impostor" | "group" | "skipped";
  impostorId?: string;
  /** both empty until the end */
  penalties: string[];
  winners: string[];
}

/** a hand of any other game: a card, and what this player may do with it */
export interface Panel {
  prompt: string;
  hint: string;
  secret?: string;
  source?: string;
  /** names the turn: an answer to a turn that is over is refused */
  token: string;
  input?: string;
  options: Record<string, string>;
  lines: Record<string, string>;
  penalties: string[];
  /** empty in the games one can only lose */
  winners: string[];
  /** whose move it is, when it is one person's */
  turn?: string;
  finished: boolean;
}

export interface Room {
  code: string;
  status: "waiting" | "playing" | "finished";
  mode: string;
  /** the games in turn, comma separated, the current one first */
  rotation?: string;
  /** the next game is drawn, not the next in the queue */
  random?: boolean;
  available?: string;
  intensity: string;
  version: number;
  hostPlayerId: string;
  roundNumber?: number;
  /** one phone that goes round */
  shared?: boolean;
  /** whose turn it is to hold it, while the card is covered */
  passTo?: string;
  cardCount?: number;
  rules?: string[];
  /** what the current game costs to whoever loses it */
  sips?: number;
  /** who wants to drop this hand, and how many it takes */
  skip?: { votes: number; needed: number; mine: boolean };
}

export interface LobbySnapshot {
  lobby: Room;
  /** in the order they sit */
  players: Player[];
  panel?: Panel;
  game?: GameView;
}

export type Command = (action: string, fields?: Record<string, unknown>) => Promise<boolean>;

const NAME = /\{([a-f0-9-]{36})\}/g;

export const nameOf = (players: Player[], id?: string) => players.find((player) => player.id === id)?.name ?? "Giocatore uscito";

/** the server writes people as {id}: here they get their names */
export const withNames = (players: Player[], text: string) => text.replace(NAME, (_, id: string) => nameOf(players, id));
