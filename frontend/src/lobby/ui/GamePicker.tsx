import { useEffect, useRef, useState } from "react";
import { MODES } from "../../catalogue/domain/modes";
import { ModeIcon } from "../../catalogue/ui/ModeIcon";
import type { Command, Room } from "../domain/lobby";

const INTENSITIES = [["soft", "Tranquilla"], ["medium", "Media"], ["intense", "Intensa"]] as const;

/** The host's table of contents: which games, in which order, how strong. */
export function GamePicker({ room, busy, command }: { room: Room; busy: boolean; command: Command }) {
  const saved = { rotation: (room.rotation ?? room.mode).split(","), intensity: room.intensity };
  // what was tapped shows at once; the room's own word is back when it is saved
  const [draft, setDraft] = useState<typeof saved | null>(null);
  const turn = useRef(0);
  const { rotation, intensity } = draft ?? saved;
  const [card, setCard] = useState("");

  async function configure(next: typeof saved) {
    const mine = ++turn.current;
    setDraft(next);
    await command("configure", { mode: next.rotation[0], rotation: next.rotation.join(","), intensity: next.intensity });
    if (turn.current === mine) setDraft(null);
  }
  useEffect(() => () => void turn.current++, []);

  const available = (room.available ?? "").split(",");
  return (
    <section className="card">
      <h2>A cosa giochiamo?</h2>
      <p className="hint">Toccali nell’ordine in cui volete giocarli.</p>
      <div className="picker">
        {MODES.filter((mode) => available.includes(mode.id)).map((mode) => {
          const at = rotation.indexOf(mode.id);
          return (
            <button
              key={mode.id}
              type="button"
              className="mode-chip"
              data-mode={mode.id}
              aria-pressed={at >= 0}
              disabled={at >= 0 && rotation.length === 1}
              onClick={() => configure({ intensity, rotation: at < 0 ? [...rotation, mode.id] : rotation.filter((id) => id !== mode.id) })}
            >
              <ModeIcon id={mode.id} />
              {mode.title}
              {at >= 0 ? <b>{at + 1}</b> : null}
            </button>
          );
        })}
      </div>
      <h3 id="intensity">Intensità</h3>
      <div className="tabs" role="radiogroup" aria-labelledby="intensity">
        {INTENSITIES.map(([id, name]) => (
          <button key={id} type="button" role="radio" aria-checked={id === intensity} aria-selected={id === intensity} onClick={() => configure({ rotation, intensity: id })}>
            {name}
          </button>
        ))}
      </div>
      {rotation.includes("classico") ? (
        <details className="more">
          <summary>Carte vostre per Classico · {room.cardCount ?? 0}/30</summary>
          <form
            noValidate
            onSubmit={async (event) => {
              event.preventDefault();
              if (await command("card", { text: card })) setCard("");
            }}
          >
            <label htmlFor="card">Una sfida senza alcol. Dove scrivi @ va un nome a caso</label>
            <div className="row">
              <input id="card" value={card} maxLength={120} placeholder="@ imita un amico" onChange={(event) => setCard(event.target.value)} />
              <button type="submit" className="ghost" disabled={busy}>Aggiungi</button>
            </div>
          </form>
        </details>
      ) : null}
    </section>
  );
}
