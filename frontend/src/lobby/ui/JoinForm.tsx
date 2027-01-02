import { LogIn } from "lucide-react";
import { useState, type FormEvent } from "react";
import { messageOf } from "../../shared/infrastructure/api";
import type { LobbySnapshot } from "../domain/lobby";
import { joinRoom } from "../infrastructure/rooms";

/** Somebody with a code who is not in the room yet: a name is enough. */
export function JoinForm({ code, onJoined }: { code: string; onJoined: (room: LobbySnapshot) => void }) {
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setBusy(true);
    setError("");
    try {
      onJoined(await joinRoom(code, String(form.get("name")), form.has("alcohol")));
    } catch (err) {
      setError(messageOf(err));
      setBusy(false);
    }
  }

  return (
    <section className="card room-door">
      <h1>Stanza {code}</h1>
      <p className="hint">Basta un nome, non serve un account.</p>
      <form noValidate onSubmit={submit}>
        <label htmlFor="name">Il tuo nome</label>
        <input id="name" name="name" autoFocus autoComplete="nickname" maxLength={20} placeholder="Come ti chiami?" />
        <label className="check">
          <input type="checkbox" name="alcohol" />
          <span>Gioco con bevande alcoliche</span>
        </label>
        {error ? <p className="error" role="alert">{error}</p> : null}
        <button type="submit" className="wide" disabled={busy}><LogIn aria-hidden /> Siediti al tavolo</button>
      </form>
    </section>
  );
}
