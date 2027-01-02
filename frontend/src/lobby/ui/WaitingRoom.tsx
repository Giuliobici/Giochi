import { Check } from "lucide-react";
import { useState } from "react";
import { modeOf } from "../../catalogue/domain/modes";
import type { Command, LobbySnapshot } from "../domain/lobby";
import { Leave } from "./Leave";
import { PlayerSheet } from "./PlayerSheet";
import { RoundTable } from "./RoundTable";

/** A guest between two hands: who is there, and one button. */
export function WaitingRoom({ room, busy, command }: { room: LobbySnapshot; busy: boolean; command: Command }) {
  const { lobby, players } = room;
  const [picked, setPicked] = useState<string>();
  const self = players.find((player) => player.self)!;
  const ready = players.filter((player) => player.ready).length;
  const rotation = (lobby.rotation ?? lobby.mode).split(",").map((id) => modeOf(id)?.title);
  return (
    <section className="setup">
      <div className="setup-body" data-step="go">
        <RoundTable players={players} showReady onSelect={(id) => id === self.id && setPicked(id)}>
          <strong>{ready}/{players.length}</strong>
          <span>pronti</span>
        </RoundTable>
        <p className="setup-plan">{lobby.random && rotation.length > 1 ? `A sorpresa, fra ${rotation.length} giochi` : <>Si comincia con <strong>{rotation[0]}</strong></>}</p>
      </div>
      <footer className="setup-foot">
        <p className="hint" role="status">{self.ready ? "Ci sei. Parte l’organizzatore." : "Quando sei al tavolo, dillo agli altri."}</p>
        <button type="button" className={self.ready ? "ghost wide" : "wide"} disabled={busy} onClick={() => command("ready", { ready: !self.ready })}>
          <Check aria-hidden /> {self.ready ? "Non sono più pronto" : "Sono pronto"}
        </button>
        <Leave lobby={lobby} command={command} />
      </footer>
      {picked ? <PlayerSheet id={picked} room={room} command={command} onClose={() => setPicked(undefined)} /> : null}
    </section>
  );
}
