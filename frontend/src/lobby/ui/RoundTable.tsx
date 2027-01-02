import { Check, Crown, GripHorizontal, WifiOff } from "lucide-react";
import { useRef, useState, type CSSProperties, type KeyboardEvent, type PointerEvent, type ReactNode } from "react";
import type { Player } from "../domain/lobby";
import { angleOf, chairAt, moved } from "../domain/seating";

/** how far a finger may slip and still be tapping */
const SLIP_PX = 8;

/** always the same colour for the same person, wherever they sit */
const tint = (id: string) => [...id].reduce((sum, char) => sum + char.charCodeAt(0), 0) % 6;

const initials = (name: string) => name.split(/\s+/).slice(0, 2).map((word) => [...word][0]).join("").toUpperCase();

/**
 * The people of a room round a table, oneself at the bottom. With `onReorder`
 * they can be dragged to the chair they really sit on (or moved with the
 * arrows); with `onSelect`, a tap picks one.
 */
export function RoundTable({ players, showReady, active, selected, children, onSelect, onReorder }: {
  players: Player[];
  /** before a hand: who is ready. During one it says nothing */
  showReady?: boolean;
  /** whoever it is about right now */
  active?: string;
  selected?: string;
  /** what lies in the middle */
  children?: ReactNode;
  onSelect?: (id: string) => void;
  onReorder?: (ids: string[]) => void;
}) {
  const table = useRef<HTMLDivElement>(null);
  const [drag, setDrag] = useState<{ id: string; order: string[]; x: number; y: number } | null>(null);
  const press = useRef<{ id: string; x: number; y: number; dragging: boolean } | null>(null);

  const ids = players.map((player) => player.id);
  // while dragging the order is the finger's; somebody coming or going ends it
  const order = drag && drag.order.length === ids.length && drag.order.every((id) => ids.includes(id)) ? drag.order : ids;
  const self = players.find((player) => player.self)!.id;
  // the table stays still under the finger, even when it is oneself being moved
  const own = drag ? ids.indexOf(self) : order.indexOf(self);

  function down(event: PointerEvent<HTMLButtonElement>, id: string) {
    if (event.button !== 0) return;
    press.current = { id, x: event.clientX, y: event.clientY, dragging: false };
    if (onReorder) event.currentTarget.setPointerCapture(event.pointerId);
  }

  function move(event: PointerEvent) {
    const from = press.current;
    if (!from || !onReorder) return;
    if (!from.dragging && Math.hypot(event.clientX - from.x, event.clientY - from.y) < SLIP_PX) return;
    from.dragging = true;
    const box = table.current!.getBoundingClientRect();
    const x = event.clientX - box.left - box.width / 2;
    const y = event.clientY - box.top - box.height / 2;
    const to = chairAt((Math.atan2(x, -y) * 180) / Math.PI, own, order.length);
    setDrag({ id: from.id, order: moved(order, order.indexOf(from.id), to), x, y });
  }

  function up() {
    if (press.current?.dragging && drag && drag.order.join() !== ids.join()) onReorder?.(drag.order);
    setDrag(null);
  }

  function key(event: KeyboardEvent, id: string) {
    const step = event.key === "ArrowRight" ? 1 : event.key === "ArrowLeft" ? -1 : 0;
    if (!step || !onReorder) return;
    event.preventDefault();
    const from = order.indexOf(id);
    onReorder(moved(order, from, (from + step + order.length) % order.length));
  }

  return (
    <div className="table" ref={table} data-crowded={players.length > 7 || undefined}>
      <div className="table-top">{children}</div>
      <ul>
        {players.map((player) => {
          const held = drag?.id === player.id;
          const angle = (angleOf(order.indexOf(player.id), own, order.length) * Math.PI) / 180;
          const place = held
            ? { left: `calc(50% + ${drag.x}px)`, top: `calc(50% + ${drag.y}px)` }
            : { left: `${50 + 39 * Math.sin(angle)}%`, top: `${50 - 39 * Math.cos(angle)}%` };
          const state = !player.online ? "offline" : showReady ? (player.ready ? "pronto" : "non ancora pronto") : "";
          return (
            <li key={player.id} style={place as CSSProperties} data-held={held || undefined}>
              <button
                type="button"
                className="seat"
                data-tint={tint(player.id)}
                data-movable={onReorder ? "" : undefined}
                data-ready={(showReady && player.online && player.ready) || undefined}
                data-offline={!player.online || undefined}
                data-active={player.id === active || undefined}
                aria-pressed={onSelect ? player.id === selected : undefined}
                aria-label={[player.name, player.self && "tu", player.host && "host", state, `punti ${player.points ?? 0}`].filter(Boolean).join(", ")}
                aria-description={onReorder ? "Trascina, o usa le frecce, per cambiare posto" : undefined}
                onPointerDown={(event) => down(event, player.id)}
                onPointerMove={move}
                onPointerUp={up}
                onPointerCancel={up}
                onKeyDown={(event) => key(event, player.id)}
                onClick={() => {
                  // the click that ends a drag picks nobody
                  if (!press.current?.dragging) onSelect?.(player.id);
                  press.current = null;
                }}
              >
                <span className="seat-face" aria-hidden>
                  {initials(player.name)}
                  {player.host ? <Crown className="seat-host" /> : null}
                  {!player.online ? <WifiOff className="seat-state" /> : showReady && player.ready ? <Check className="seat-state" /> : null}
                </span>
                <span className="seat-name">{player.self ? "Tu" : player.name}</span>
                <span className="seat-points">{player.points ?? 0} pt</span>
              </button>
            </li>
          );
        })}
      </ul>
      {onReorder && players.length > 2 ? <p className="table-hint"><GripHorizontal aria-hidden /> Trascina ognuno dove è seduto</p> : null}
    </div>
  );
}
