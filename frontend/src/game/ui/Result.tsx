import { ArrowRight, Check, Droplets, Trophy, Wine } from "lucide-react";
import { modeOf } from "../../catalogue/domain/modes";
import { nameOf, type Command, type LobbySnapshot } from "../../lobby/domain/lobby";

const WATER_EVERY = 15;

const list = (names: string[]) => (names.length > 1 ? `${names.slice(0, -1).join(", ")} e ${names[names.length - 1]}` : names[0]);

/**
 * The end of every hand, to be read at a glance: who won, then everybody with
 * as many glasses as they owe. The points are on the table.
 */
export function Result({ room: { lobby, players }, penalties, winners, lines = {}, busy, command }: {
  room: LobbySnapshot;
  penalties: string[];
  winners: string[];
  /** what each one had answered, in the order worth reading */
  lines?: Record<string, string>;
  busy: boolean;
  command: Command;
}) {
  const self = players.find((player) => player.self)!;
  const queue = lobby.rotation?.split(",") ?? [];
  const next = modeOf(queue[1] ?? queue[0]);
  const sips = lobby.sips ?? 1;
  const named = (ids: string[]) => list(ids.map((id) => nameOf(players, id)));
  // the headline is whoever stands out: one against the table, on either side
  const crown = winners.length > 0 && (penalties.length === 0 || winners.length <= penalties.length);
  const verdict = crown
    ? penalties.length === 0 ? "Vincono tutti, nessuno beve!" : `${winners.length > 1 ? "Vincono" : "Vince"} ${named(winners)}!`
    : penalties.length === 0 ? "Nessuno beve"
    : penalties.length === players.length ? "Bevono tutti!"
    : `${penalties.length > 1 ? "Bevono" : "Beve"} ${named(penalties)}!`;
  const order = Object.keys(lines);
  const place = (id: string) => (winners.includes(id) ? -1 : order.includes(id) ? order.indexOf(id) : order.length);
  const rows = [...players].sort((a, b) => place(a.id) - place(b.id));
  return (
    <div className="result">
      <p className="verdict" data-won={crown || undefined} role="status">
        {crown ? <Trophy aria-hidden /> : penalties.length > 0 ? <Wine aria-hidden /> : null}
        <strong>{verdict}</strong>
      </p>
      {penalties.length > 0 || winners.length > 0 ? (
        <ul className="tab">
          {rows.map(({ id, name }) => {
            const pays = penalties.includes(id);
            const won = winners.includes(id);
            return (
              <li key={id} data-won={won || undefined}>
                <b>{name}</b>
                {lines[id] ? <span className="tab-line">{lines[id]}</span> : null}
                <span className="tab-sips" role="img" aria-label={pays ? (sips === 1 ? "beve un sorso" : `beve ${sips} sorsi`) : won ? "ha vinto, non beve" : "non beve"}>
                  {pays ? Array.from({ length: sips }, (_, i) => <Wine key={i} />) : won ? <Trophy /> : <Check />}
                </span>
              </li>
            );
          })}
        </ul>
      ) : null}
      {penalties.length > 0 ? <p className="hint">Si può sempre passare.</p> : null}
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
