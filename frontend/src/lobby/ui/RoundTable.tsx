import { ArrowLeftRight, Camera, Check, Crown, GripHorizontal, Plus, WifiOff } from "lucide-react";
import { useRef, useState, type KeyboardEvent, type PointerEvent, type ReactNode } from "react";
import type { Seated } from "../domain/lobby";
import { angleOf, dropAt, dropped, type Drop } from "../domain/seating";

/** how far a finger may slip and still be tapping */
const SLIP_PX = 8;
/** nearer to the middle than this (of the table's width) a direction means nothing: letting go changes nothing */
const MIDDLE = 0.16;

/** always the same colour for the same person, wherever they sit */
const tint = (id: string) => [...id].reduce((sum, char) => sum + char.charCodeAt(0), 0) % 6;

const initials = (name: string) => name.split(/\s+/).slice(0, 2).map((word) => [...word][0]).join("").toUpperCase();

const spot = (i: number, own: number, n: number) => {
  const angle = (angleOf(i, own, n) * Math.PI) / 180;
  return { left: `${50 + 39 * Math.sin(angle)}%`, top: `${50 - 39 * Math.cos(angle)}%` };
};

/** between each chair and the next, an arrow: the way the turn goes */
function Round({ own, n }: { own: number; n: number }) {
  // as long as the gap allows: from six people on, short and close to the middle, clear of the names
  const half = n > 5 ? 6.5 : Math.min(24, 105 / n);
  const R = n > 7 ? 25.5 : n > 5 ? 28.8 : 30;
  const head = n > 5 ? 1.9 : 2.6;
  const at = (degrees: number, r = R) => {
    const a = (degrees * Math.PI) / 180;
    return `${(50 + r * Math.sin(a)).toFixed(2)} ${(50 - r * Math.cos(a)).toFixed(2)}`;
  };
  return (
    <svg className="table-round" viewBox="0 0 100 100" aria-hidden>
      {Array.from({ length: n }, (_, i) => (
        <path key={i} transform={`rotate(${angleOf(i + 0.5, own, n)} 50 50)`} d={`M${at(-half)}A${R} ${R} 0 0 1 ${at(half)}M${at(half - head * 2, R - head)}L${at(half)}L${at(half - head * 2, R + head)}`} />
      ))}
    </svg>
  );
}

/**
 * The people of a room round a table, oneself at the bottom. With `onReorder`
 * they can be dragged: onto somebody, and the two swap; between two, and they
 * sit there. Nobody else moves until the finger lets go, and the table never
 * turns. With `onSelect`, a tap picks one.
 */
export function RoundTable({ players, shared, showReady, active, hint, children, onSelect, onReorder }: {
  players: Seated[];
  /** one phone: nobody in particular is looking at it */
  shared?: boolean;
  /** before a hand: who is ready. During one it says nothing */
  showReady?: boolean;
  /** whoever it is about right now */
  active?: string;
  /** what can be done here, when nothing is being dragged */
  hint?: string;
  /** what lies in the middle */
  children?: ReactNode;
  onSelect?: (id: string) => void;
  onReorder?: (ids: string[]) => void;
}) {
  const table = useRef<HTMLDivElement>(null);
  const [drag, setDrag] = useState<{ id: string; x: number; y: number; drop: Drop | null } | null>(null);
  const press = useRef<{ id: string; x: number; y: number; dx: number; dy: number; dragging: boolean } | null>(null);

  const n = players.length;
  const ids = players.map((player) => player.id);
  const self = shared ? 0 : Math.max(0, players.findIndex((player) => player.self));
  // whoever arranges the chairs sees them from one place, even when they move themselves
  const [anchor] = useState(self);
  const own = onReorder ? anchor % Math.max(1, n) : self;
  const from = drag ? ids.indexOf(drag.id) : -1;
  const drop = from >= 0 ? drag!.drop : null;

  function down(event: PointerEvent<HTMLButtonElement>, id: string) {
    if (event.button !== 0) return;
    // held where it was taken: what counts is where the PERSON is, not the finger,
    // or with ten at the table a name dropped on a face would read as beside it
    const chair = event.currentTarget.getBoundingClientRect();
    press.current = {
      id, x: event.clientX, y: event.clientY, dragging: false,
      dx: event.clientX - chair.left - chair.width / 2, dy: event.clientY - chair.top - chair.height / 2,
    };
    if (onReorder) event.currentTarget.setPointerCapture(event.pointerId);
  }

  function move(event: PointerEvent) {
    const start = press.current;
    if (!start || !onReorder) return;
    if (!start.dragging && Math.hypot(event.clientX - start.x, event.clientY - start.y) < SLIP_PX) return;
    start.dragging = true;
    const box = table.current!.getBoundingClientRect();
    const x = event.clientX - start.dx - box.left - box.width / 2;
    const y = event.clientY - start.dy - box.top - box.height / 2;
    const still = Math.hypot(x, y) < box.width * MIDDLE;
    setDrag({ id: start.id, x, y, drop: still ? null : dropAt((Math.atan2(x, -y) * 180) / Math.PI, ids.indexOf(start.id), own, n) });
  }

  function up() {
    if (press.current?.dragging && drop) onReorder?.(dropped(ids, from, drop));
    setDrag(null);
  }

  function key(event: KeyboardEvent, id: string) {
    const step = event.key === "ArrowRight" ? 1 : event.key === "ArrowLeft" ? -1 : 0;
    if (!step || !onReorder || n < 2) return;
    event.preventDefault();
    const at = ids.indexOf(id);
    onReorder(dropped(ids, at, { kind: "swap", with: (at + step + n) % n }));
  }

  const name = (i: number) => (players[i].self && !shared ? "te" : players[i].name);
  const saying = !drag || from < 0 ? hint
    : !drop ? "Portalo su qualcuno, o fra due persone"
    : drop.kind === "swap" ? `Scambia ${name(from)} con ${name(drop.with)}`
    : `Metti ${name(from)} fra ${name(drop.after)} e ${name((drop.after + 1) % n)}`;

  return (
    <div className="table-wrap">
      <div className="table" ref={table} data-crowded={n > 7 || undefined}>
        <div className="table-top">{children}</div>
        {n > 2 ? <Round own={own} n={n} /> : null}
        <ul>
          {players.map((player, i) => {
            const held = i === from;
            const target = drop?.kind === "swap" && drop.with === i;
            const state = player.online === false ? "offline" : showReady ? (player.ready ? "pronto" : "non ancora pronto") : "";
            return (
              <li key={player.id} style={held ? { left: `calc(50% + ${drag!.x}px)`, top: `calc(50% + ${drag!.y}px)` } : spot(i, own, n)} data-held={held || undefined} data-active={player.id === active || undefined}>
                <button
                  type="button"
                  className="seat"
                  data-tint={tint(player.id)}
                  data-movable={onReorder ? "" : undefined}
                  data-ready={(showReady && player.online && player.ready) || undefined}
                  data-offline={player.online === false || undefined}
                  data-active={player.id === active || undefined}
                  data-target={target || undefined}
                  aria-label={[player.name, player.self && !shared && "tu", player.host && !shared && "host", state, `punti ${player.points ?? 0}`].filter(Boolean).join(", ")}
                  aria-description={onReorder ? "Trascina, o usa le frecce, per cambiare posto" : undefined}
                  onPointerDown={(event) => down(event, player.id)}
                  onPointerMove={move}
                  onPointerUp={up}
                  onPointerCancel={() => setDrag(null)}
                  onKeyDown={(event) => key(event, player.id)}
                  onClick={() => {
                    // the click that ends a drag picks nobody
                    if (!press.current?.dragging) onSelect?.(player.id);
                    press.current = null;
                  }}
                >
                  <span className="seat-face" aria-hidden>
                    {player.photo ? <img src={player.photo} alt="" draggable={false} /> : initials(player.name)}
                    {player.self && !shared && !player.photo && onSelect ? <Camera className="seat-photo" /> : null}
                    {player.host && !shared ? <Crown className="seat-host" /> : null}
                    {target ? <ArrowLeftRight className="seat-state" />
                      : player.online === false ? <WifiOff className="seat-state" />
                      : showReady && player.ready ? <Check className="seat-state" /> : null}
                  </span>
                  <span className="seat-name">{player.self && !shared ? "Tu" : player.name}</span>
                  {player.points !== undefined ? <span className="seat-points">{player.points} pt</span> : null}
                </button>
              </li>
            );
          })}
          {from >= 0 ? <li className="chair" aria-hidden style={spot(from, own, n)} /> : null}
          {drop?.kind === "between" ? <li className="gap" aria-hidden style={spot(drop.after + 0.5, own, n)}><Plus /></li> : null}
        </ul>
      </div>
      {saying ? <p className="table-hint" data-dragging={drag ? "" : undefined} aria-live="polite">{onReorder && !drag ? <GripHorizontal aria-hidden /> : null} {saying}</p> : null}
    </div>
  );
}
