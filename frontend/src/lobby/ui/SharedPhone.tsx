import { Smartphone, UserPlus } from "lucide-react";
import { useState } from "react";
import type { Command } from "../domain/lobby";

/** One phone that goes round: the host writes the names of who is at the table. */
export function SharedPhone({ shared, busy, command }: { shared: boolean; busy: boolean; command: Command }) {
  const [name, setName] = useState("");
  const [alcohol, setAlcohol] = useState(false);
  return (
    <details className="card fold" open={shared}>
      <summary><Smartphone aria-hidden /> Un solo telefono</summary>
      <form
        noValidate
        onSubmit={async (event) => {
          event.preventDefault();
          if (await command("seat", { name, alcohol })) {
            setName("");
            setAlcohol(false);
          }
        }}
      >
        <p className="hint">Scrivi qui i nomi e passatevi il telefono. Dal primo nome in poi la stanza è chiusa agli altri.</p>
        <label htmlFor="seat-name">Nome del giocatore</label>
        <input id="seat-name" value={name} maxLength={20} autoComplete="off" onChange={(event) => setName(event.target.value)} />
        <label className="check">
          <input type="checkbox" checked={alcohol} onChange={(event) => setAlcohol(event.target.checked)} />
          <span>Gioca con bevande alcoliche</span>
        </label>
        <button type="submit" className="ghost wide" disabled={busy}><UserPlus aria-hidden /> Aggiungi al tavolo</button>
      </form>
    </details>
  );
}
