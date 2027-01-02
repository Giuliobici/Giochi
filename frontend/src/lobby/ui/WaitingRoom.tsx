import { Check, Crown, DoorOpen, Play, UserX } from "lucide-react";
import { useState } from "react";
import { modeOf } from "../../catalogue/domain/modes";
import type { Command, LobbySnapshot } from "../domain/lobby";
import { GamePicker } from "./GamePicker";
import { Invite } from "./Invite";
import { RoundTable } from "./RoundTable";
import { SharedPhone } from "./SharedPhone";

const MIN_PLAYERS = 3;
const MAX_PLAYERS = 10;

/** Between two hands: the table, and what each one may do at it. */
export function WaitingRoom({ room, busy, command }: { room: LobbySnapshot; busy: boolean; command: Command }) {
  const { lobby, players } = room;
  const self = players.find((player) => player.self)!;
  const shared = Boolean(lobby.shared);
  const [picked, setPicked] = useState<string>();
  const guest = self.host ? players.find((player) => player.id === picked && !player.self) : undefined;
  // the order just dropped, until the room says the same
  const [dropped, setDropped] = useState<string[] | null>(null);
  const seated = dropped?.length === players.length && dropped.every((id) => players.some((player) => player.id === id))
    ? dropped.map((id) => players.find((player) => player.id === id)!)
    : players;

  const ready = players.filter((player) => player.ready).length;
  const missing = MIN_PLAYERS - players.length;
  const canStart = missing <= 0 && players.every((player) => player.ready && player.online);
  const rotation = (lobby.rotation ?? lobby.mode).split(",").map((id) => modeOf(id)?.title);

  return (
    <>
      <RoundTable
        players={seated}
        showReady
        selected={guest?.id}
        onSelect={self.host ? (id) => setPicked(id === picked ? undefined : id) : undefined}
        onReorder={self.host ? async (ids) => {
          setDropped(ids);
          await command("seats", { order: ids.join(",") });
          setDropped(null);
        } : undefined}
      >
        <strong>{ready}/{players.length}</strong>
        <span>{ready === 1 ? "pronto" : "pronti"}</span>
      </RoundTable>

      {guest ? (
        <div className="card row-wrap" role="group" aria-label={guest.name}>
          <strong>{guest.name}</strong>
          <span className="spacer" />
          {!shared && guest.online ? (
            <button type="button" className="ghost small" disabled={busy} onClick={() => command("transfer", { playerId: guest.id })}><Crown aria-hidden /> Rendi host</button>
          ) : (
            <button type="button" className="ghost danger small" disabled={busy} onClick={() => command("remove", { playerId: guest.id })}><UserX aria-hidden /> Togli dal tavolo</button>
          )}
        </div>
      ) : null}

      <section className="room-actions">
        <button type="button" className={self.ready ? "ghost wide" : "wide"} disabled={busy} onClick={() => command("ready", { ready: !self.ready })}>
          <Check aria-hidden /> {self.ready ? "Non sono più pronto" : "Sono pronto"}
        </button>
        {self.host ? (
          <button type="button" className="wide" disabled={busy || !canStart} onClick={() => command("start")}><Play aria-hidden /> Avvia {rotation[0]}</button>
        ) : null}
        <p className="hint" role="status">
          {missing > 0 ? `Servono almeno ${MIN_PLAYERS} giocatori: ${missing === 1 ? "ne manca uno" : `ne mancano ${missing}`}.`
            : !canStart ? "Si parte quando tutti sono online e pronti."
            : self.host ? "Ci siete tutti!" : "Ci siete tutti: tocca all’host."}
        </p>
      </section>

      {self.host ? <GamePicker room={lobby} busy={busy} command={command} /> : <p className="card">In programma: <strong>{rotation.join(" → ")}</strong></p>}
      {!shared && players.length < MAX_PLAYERS ? <Invite code={lobby.code} /> : null}
      {self.host && (shared || players.length === 1) && players.length < MAX_PLAYERS ? <SharedPhone shared={shared} busy={busy} command={command} /> : null}

      <label className="check card">
        <input type="checkbox" checked={self.alcohol} disabled={busy} onChange={(event) => command("alcohol", { enabled: event.target.checked })} />
        <span>Gioco con bevande alcoliche</span>
      </label>
      <button type="button" className="ghost" disabled={busy} onClick={() => command("leave")}><DoorOpen aria-hidden /> {shared ? "Chiudi la stanza" : "Lascia la stanza"}</button>
    </>
  );
}
