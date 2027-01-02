import { ArrowLeft, ArrowRight, Play, Smartphone, UsersRound } from "lucide-react";
import { useEffect, useState } from "react";
import { modeOf } from "../../catalogue/domain/modes";
import type { Command, LobbySnapshot } from "../domain/lobby";
import { MIN_PLAYERS, STEPS, openingSetup, type Place, type Setup, type Step } from "../domain/setup";
import { keepSetup, readSetup } from "../infrastructure/keptSetup";
import { keepTablePhotos, myPhoto, photoFields } from "../infrastructure/photos";
import { Choice } from "./Choice";
import { GamesStep } from "./GamesStep";
import { Invite } from "./Invite";
import { Leave } from "./Leave";
import { NamesStep } from "./NamesStep";
import { PlayerSheet } from "./PlayerSheet";
import { RoundTable } from "./RoundTable";

const ORDER = [["picked", "Come scelti"], ["random", "A caso"]] as const;
const INTENSITY = [["soft", "Tranquilla"], ["medium", "Media"], ["intense", "Intensa"]] as const;

const title = (step: Step, place?: Place) =>
  ({ place: "Come giocate?", people: place === "phone" ? "Chi gioca?" : "Invita gli amici", games: "A cosa giocate?", go: "Si parte!" })[step];

/**
 * The host, before a hand: one question at a time, each on one screen. Going
 * on never waits for the server; on one phone it is not even asked until the
 * last button, which sends the names, the games and the start together.
 */
export function HostSetup({ room, busy, command }: { room: LobbySnapshot; busy: boolean; command: Command }) {
  const { lobby, players } = room;
  const [setup, setSetup] = useState<Setup>(() => openingSetup(room, readSetup(lobby.code)));
  const [picked, setPicked] = useState<string>();
  // the order just dropped, until the room says the same
  const [order, setOrder] = useState<string[] | null>(null);
  useEffect(() => keepSetup(lobby.code, setup), [lobby.code, setup]);

  // the faces round one phone stay on it: the room is told the names only
  useEffect(() => {
    if (setup.place === "phone" && setup.names.length) keepTablePhotos(lobby.code, setup.names);
  }, [lobby.code, setup.place, setup.names]);

  const { step, place, names, games, intensity, random } = setup;
  const phone = place === "phone";
  const change = (part: Partial<Setup>) => setSetup((now) => ({ ...now, ...part }));
  const at = STEPS.indexOf(step);
  // where they play is settled once somebody has come in, or a hand was played
  const first = lobby.shared || lobby.roundNumber || players.length > 1 ? 1 : 0;

  const plan = (next: Setup) => ({ mode: next.games[0], rotation: next.games.join(","), intensity: next.intensity, random: next.random });
  function settle(part: Partial<Setup>) {
    const next = { ...setup, ...part };
    setSetup(next);
    // the friends see what they are about to play
    if (next.place === "many") void command("configure", plan(next));
  }

  const people = order?.length === players.length && order.every((id) => players.some((player) => player.id === id))
    ? order.map((id) => players.find((player) => player.id === id)!) : players;
  const enough = (phone ? names : players).length >= MIN_PLAYERS;
  const late = players.filter((player) => !player.ready || !player.online);
  const canStart = enough && games.length > 0 && (phone || late.length === 0);

  const missing = MIN_PLAYERS - (phone ? names : players).length;
  const status = step === "people" || step === "go"
    ? missing > 0 ? `Servono almeno ${MIN_PLAYERS} persone: ${missing === 1 ? "ne manca una" : `ne mancano ${missing}`}.`
      : step === "go" && !phone && late.length ? `Aspettiamo ${late.map((player) => player.name).join(", ")}.` : ""
    : step === "games" && !games.length ? "Scegline almeno uno." : "";

  return (
    <section className="setup">
      <header className="setup-head">
        {at > first ? <button type="button" className="ghost icon-only" aria-label="Indietro" onClick={() => change({ step: STEPS[at - 1] })}><ArrowLeft aria-hidden /></button> : null}
        <h1>{title(step, place)}</h1>
        <ol className="setup-dots" aria-label={`Passo ${at + 1} di ${STEPS.length}`}>{STEPS.map((one, i) => <li key={one} data-done={i <= at || undefined} />)}</ol>
        <Leave icon lobby={lobby} command={command} />
      </header>

      <div className="setup-body" data-step={step}>
        {step === "place" ? (
          <div className="places">
            <button type="button" className="ghost" onClick={() => change({ place: "phone", step: "people" })}>
              <Smartphone aria-hidden /><strong>Un solo telefono</strong><span>Ve lo passate a turno</span>
            </button>
            <button type="button" className="ghost" onClick={() => {
              change({ place: "many", step: "people" });
              const mine = myPhoto();
              if (mine && !players.find((player) => player.self)?.photo) void command("photo", photoFields(mine));
            }}>
              <UsersRound aria-hidden /><strong>Ognuno con il suo</strong><span>Entrano con un codice</span>
            </button>
          </div>
        ) : null}

        {step === "people" ? phone ? <NamesStep names={names} onChange={(next) => setSetup((now) => ({ ...now, names: next(now.names) }))} /> : (
          <>
            <Invite code={lobby.code} />
            <ul className="names" aria-label="Al tavolo">{players.map((player) => <li key={player.id}>{player.self ? "Tu" : player.name}</li>)}</ul>
          </>
        ) : null}

        {step === "games" ? <GamesStep lobby={lobby} games={games} onChange={(next) => change({ games: next })} command={command} /> : null}

        {step === "go" ? (
          <>
            <div className="choices">
              {games.length > 1 ? <Choice label="Ordine dei giochi" value={random ? "random" : "picked"} options={ORDER} onChange={(value) => settle({ random: value === "random" })} /> : null}
              <Choice label="Intensità" value={intensity as (typeof INTENSITY)[number][0]} options={INTENSITY} onChange={(value) => settle({ intensity: value })} />
            </div>
            <RoundTable
              players={phone ? names : people}
              shared={phone}
              showReady={!phone}
              hint="Trascina ognuno dov’è seduto"
              onSelect={phone ? undefined : setPicked}
              onReorder={phone ? (ids) => change({ names: ids.map((id) => names.find((one) => one.id === id)!) }) : async (ids) => {
                setOrder(ids);
                await command("seats", { order: ids.join(",") });
                setOrder(null);
              }}
            >
              {phone ? <><strong>{names.length}</strong><span>giocatori</span></> : <><strong>{players.length - late.length}/{players.length}</strong><span>pronti</span><span className="table-code">{lobby.code}</span></>}
            </RoundTable>
          </>
        ) : null}
      </div>

      <footer className="setup-foot">
        {status ? <p className="hint" role="status">{status}</p> : null}
        {step === "people" ? (
          <button type="button" className="wide" disabled={phone && !enough} onClick={() => change({ step: "games" })}>Avanti <ArrowRight aria-hidden /></button>
        ) : step === "games" ? (
          <button type="button" className="wide" disabled={!games.length} onClick={() => settle({ step: "go" })}>Avanti <ArrowRight aria-hidden /></button>
        ) : step === "go" ? (
          <button
            type="button"
            className="wide"
            disabled={busy || !canStart}
            onClick={() => (phone
              ? command("begin", { ...plan(setup), seats: names.map(({ id, name, seated }) => (seated ? { id, name } : { name })) })
              : command("start"))}
          >
            <Play aria-hidden /> {random && games.length > 1 ? "Inizia, a sorpresa" : `Inizia con ${modeOf(games[0])?.title ?? "…"}`}
          </button>
        ) : null}
      </footer>
      {picked ? <PlayerSheet id={picked} room={room} command={command} onClose={() => setPicked(undefined)} /> : null}
    </section>
  );
}
