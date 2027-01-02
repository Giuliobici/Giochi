import { ScrollText, SkipForward, Smartphone } from "lucide-react";
import { useState } from "react";
import { modeOf } from "../../catalogue/domain/modes";
import { ModeIcon } from "../../catalogue/ui/ModeIcon";
import { nameOf, withNames, type Command, type LobbySnapshot } from "../../lobby/domain/lobby";
import { Leave } from "../../lobby/ui/Leave";
import { PlayerSheet } from "../../lobby/ui/PlayerSheet";
import { RoundTable } from "../../lobby/ui/RoundTable";
import { ImpostorHand } from "./ImpostorHand";
import { PanelHand } from "./PanelHand";
import { Sips } from "./Sips";

/** A hand being played: the card of the game, then the table it is played at. */
export function Hand({ room, busy, command }: { room: LobbySnapshot; busy: boolean; command: Command }) {
  const { lobby, players, panel, game } = room;
  const title = modeOf(lobby.mode)?.title;
  const host = players.find((player) => player.self)?.host || lobby.shared;
  const [picked, setPicked] = useState<string>();
  const playing = lobby.status === "playing";
  // on one phone, whoever is holding it; then the one person the game waits for
  const active = !playing ? undefined : lobby.passTo ?? (lobby.shared ? players.find((player) => player.self)?.id : panel?.turn ?? game?.starterId);
  const mine = !lobby.shared && players.find((player) => player.id === active)?.self;

  return (
    <>
      {lobby.rules?.map((rule) => <p key={rule} className="rule"><ScrollText aria-hidden /> <span>{withNames(players, rule)} manche</span></p>)}
      <section className="card hand" data-mode={lobby.mode}>
        <header className="hand-head">
          <ModeIcon id={lobby.mode} />
          <h2>{title}</h2>
          <span className="muted">#{lobby.roundNumber}</span>
          {lobby.sips ? <Sips count={lobby.sips} /> : null}
        </header>
        {lobby.passTo ? (
          <>
            <div className="prompt"><span><Smartphone aria-hidden /> Passa il telefono a</span><strong>{nameOf(players, lobby.passTo)}</strong></div>
            {lobby.mode === "impostore" ? <p className="hint">Quando tutti hanno visto la carta, parlate: una parola a testa, per due giri. Poi il telefono rifà il giro per i voti.</p> : null}
            <button type="button" className="wide" disabled={busy} onClick={() => command("reveal")}>Sono {nameOf(players, lobby.passTo)}</button>
          </>
        ) : panel ? <PanelHand key={panel.token} room={room} panel={panel} busy={busy} command={command} />
          : game ? <ImpostorHand key={lobby.roundNumber} room={room} game={game} busy={busy} command={command} />
          : <p>La manche non è disponibile.</p>}
      </section>

      <div className="skip">
        {playing ? (<>
          <button type="button" className="ghost" aria-pressed={lobby.skip?.mine} disabled={busy} onClick={() => command("skip")}>
            <SkipForward aria-hidden /> {lobby.skip?.mine ? "Ci ho ripensato, giochiamo" : lobby.shared ? "Salta la manche" : "Vorrei saltare"}
          </button>
          {lobby.skip && !lobby.shared ? (
            <span className="hint" role="status">{lobby.skip.votes}/{lobby.skip.needed} voti per saltare</span>
          ) : null}
        </>) : null}
        <span className="spacer" />
        <Leave lobby={lobby} command={command} />
      </div>

      <RoundTable players={players} shared={lobby.shared} hint={host ? "Tocca un nome per farlo uscire" : undefined} onSelect={(id) => (host || players.find((player) => player.id === id)?.self) && setPicked(id)} active={active}>
        <ModeIcon id={lobby.mode} />
        {active ? <span className="table-turn">{game && !lobby.shared ? "Comincia" : "Tocca a"}<strong>{mine ? "te!" : nameOf(players, active)}</strong></span> : <span>Meno punti,<br />meglio è</span>}
      </RoundTable>
      {picked ? <PlayerSheet id={picked} room={room} command={command} onClose={() => setPicked(undefined)} /> : null}
    </>
  );
}
