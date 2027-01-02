import { LogIn, X } from "lucide-react";
import { useState, type FormEvent } from "react";
import { messageOf } from "../../shared/infrastructure/api";
import type { LobbySnapshot } from "../domain/lobby";
import { keepMyPhoto, myPhoto, photoFields } from "../infrastructure/photos";
import { joinRoom, sendCommand } from "../infrastructure/rooms";
import { PhotoPick } from "./PhotoPick";

/** Somebody with a code who is not in the room yet: a name is enough. */
export function JoinForm({ code, gone, onJoined }: { code: string; /** was at the table until now */ gone?: boolean; onJoined: (room: LobbySnapshot) => void }) {
  const [error, setError] = useState("");
  const [photo, setPhoto] = useState(myPhoto);
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setBusy(true);
    setError("");
    try {
      const room = await joinRoom(code, String(form.get("name")), false);
      keepMyPhoto(photo);
      // one is in all the same, should the photo be refused
      onJoined((photo ? await sendCommand(room, "photo", photoFields(photo)).catch(() => null) : null) ?? room);
    } catch (err) {
      setError(messageOf(err));
      setBusy(false);
    }
  }

  return (
    <section className="card room-door">
      <h1>Stanza {code}</h1>
      {gone ? <p role="status"><strong>Non sei più al tavolo.</strong> Puoi rientrare fra una manche e l’altra.</p> : null}
      <p className="hint">Basta un nome, non serve un account.</p>
      <form noValidate onSubmit={submit}>
        <PhotoPick large label="La tua foto, se vuoi" photo={photo} onPick={setPhoto} />
        {photo ? <button type="button" className="ghost small photo-drop" onClick={() => setPhoto(undefined)}><X aria-hidden /> Senza foto</button> : <p className="hint photo-drop">Foto, se vuoi: la vede solo chi è nella stanza.</p>}
        <label htmlFor="name">Il tuo nome</label>
        <input id="name" name="name" autoFocus autoComplete="nickname" maxLength={20} placeholder="Come ti chiami?" />
        {error ? <p className="error" role="alert">{error}</p> : null}
        <button type="submit" className="wide" disabled={busy}><LogIn aria-hidden /> Siediti al tavolo</button>
      </form>
    </section>
  );
}
