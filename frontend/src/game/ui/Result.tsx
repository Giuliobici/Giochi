import { ArrowRight, Droplets } from "lucide-react";
import { modeOf } from "../../catalogue/domain/modes";
import { nameOf, type Command, type LobbySnapshot } from "../../lobby/domain/lobby";

const WATER_EVERY = 15;

/** The end of every hand: who pays, what comes next. The points are on the table. */
export function Result({ room: { lobby, players }, penalties, busy, command }: { room: LobbySnapshot; penalties: string[]; busy: boolean; command: Command }) {
  const self = players.find((player) => player.self)!;
  const queue = lobby.rotation?.split(",") ?? [];
  const next = modeOf(queue[1] ?? queue[0]);
  const sips = lobby.sips ?? 1;
  return (
    <div className="result">
      {penalties.length > 0 ? (
        <p>
          <strong>{penalties.map((id) => nameOf(players, id)).join(", ")}</strong>: un punto {penalties.length > 1 ? "a testa " : ""}e {sips === 1 ? "un sorso" : `${sips} sorsi`}, di quello che vi va. Si può sempre passare.
        </p>
      ) : null}
      {lobby.roundNumber && lobby.roundNumber % WATER_EVERY === 0 ? <p className="with-icon"><Droplets aria-hidden /> Pausa acqua! Prendetevi un momento.</p> : null}
      {lobby.random && queue.length > 1 ? <p>Prossimo gioco: <strong>a sorpresa</strong></p> : next ? <p>Prossimo gioco: <strong>{next.title}</strong></p> : null}
      {lobby.shared ? (
        <>
          <button type="button" className="wide" disabled={busy} onClick={() => command("next")}>Prossima manche <ArrowRight aria-hidden /></button>
          <button type="button" className="ghost" disabled={busy} onClick={() => command("again")}>Cambia giocatori o giochi</button>
        </>
      ) : self.host ? (
        <button type="button" className="wide" disabled={busy} onClick={() => command("again")}>Prossima manche <ArrowRight aria-hidden /></button>
      ) : (
        <p className="hint">In attesa dell’organizzatore.</p>
      )}
    </div>
  );
}
