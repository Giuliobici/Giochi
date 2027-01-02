import { PenLine } from "lucide-react";
import { useState } from "react";
import { MODES } from "../../catalogue/domain/modes";
import { ModeIcon } from "../../catalogue/ui/ModeIcon";
import { Dialog } from "../../shared/ui/Dialog";
import type { Command, Room } from "../domain/lobby";

/** Which games, in the order they are tapped. */
export function GamesStep({ lobby, games, onChange, command }: { lobby: Room; games: string[]; onChange: (games: string[]) => void; command: Command }) {
  const [writing, setWriting] = useState(false);
  const available = (lobby.available ?? "").split(",");
  const offered = MODES.filter((mode) => available.includes(mode.id));
  const all = offered.every((mode) => games.includes(mode.id));
  return (
    <>
      <div className="picker">
        {offered.map((mode) => {
          const at = games.indexOf(mode.id);
          return (
            <button key={mode.id} type="button" className="mode-chip" data-mode={mode.id} aria-pressed={at >= 0}
              onClick={() => onChange(at < 0 ? [...games, mode.id] : games.filter((id) => id !== mode.id))}>
              <ModeIcon id={mode.id} />
              <span>{mode.title}</span>
              {at >= 0 ? <b>{at + 1}</b> : null}
            </button>
          );
        })}
        <button type="button" className="mode-chip" onClick={() => onChange(all ? [] : [...games, ...offered.map((mode) => mode.id).filter((id) => !games.includes(id))])}>
          <span>{all ? "Nessuno" : "Tutti"}</span>
        </button>
      </div>
      {games.includes("classico") ? (
        <button type="button" className="ghost small" onClick={() => setWriting(true)}><PenLine aria-hidden /> Carte vostre per Classico · {lobby.cardCount ?? 0}/30</button>
      ) : null}
      {writing ? (
        <Dialog
          title="Una carta vostra"
          submitLabel="Aggiungi"
          cancelLabel="Chiudi"
          onCancel={() => setWriting(false)}
          onSubmit={async (form) => {
            if (await command("card", { text: String(form.get("card")) })) setWriting(false);
            else throw new Error("Carta non aggiunta: da 3 a 120 caratteri, mai uguale a un’altra e senza parlare di alcol.");
          }}
        >
          <label htmlFor="card">Una sfida. Dove scrivi @ va un nome a caso</label>
          <input id="card" name="card" maxLength={120} placeholder="@ imita un amico" autoComplete="off" />
        </Dialog>
      ) : null}
    </>
  );
}
