import { ArrowRight, BookOpen, Plus, UsersRound } from "lucide-react";
import { useState, type FormEvent } from "react";
import { mount } from "../../app/mount";
import { useSession } from "../../identity/infrastructure/session";
import { invitedCode, isCode, roomUrl } from "../../lobby/domain/invite";
import { createRoom } from "../../lobby/infrastructure/rooms";
import { messageOf } from "../../shared/infrastructure/api";
import { Dialog } from "../../shared/ui/Dialog";
import { MODES, type Mode } from "../domain/modes";
import { Glasses } from "../ui/Glasses";
import { ModeIcon } from "../ui/ModeIcon";

function Home() {
  const session = useSession();
  const [reading, setReading] = useState<Mode | "all" | null>(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function create() {
    setBusy(true);
    setError("");
    try {
      location.href = roomUrl((await createRoom()).lobby.code);
    } catch (err) {
      setError(messageOf(err));
      setBusy(false);
    }
  }

  function enter(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const code = String(new FormData(event.currentTarget).get("code")).trim().toUpperCase();
    if (isCode(code)) location.href = roomUrl(code);
    else setError("Il codice ha 6 caratteri, senza 0, 1, I e O. Controlla di averlo copiato per intero.");
  }

  return (
    <main className="page home">
      <header className="home-hero">
        <h1>Chi beve?</h1>
        <Glasses />
        <p className="with-icon"><UsersRound aria-hidden /> Da 3 a 10 amici, ognuno dal suo telefono</p>
      </header>

      <section className="card home-play" aria-label="Gioca">
        {session && !session.username ? (
          <a className="button wide" href="/login.html"><Plus aria-hidden /> Accedi e crea una stanza</a>
        ) : (
          <button type="button" className="wide" disabled={busy || !session} onClick={create}><Plus aria-hidden /> Crea una stanza</button>
        )}
        <form noValidate onSubmit={enter}>
          <label htmlFor="code">Hai un codice?</label>
          <div className="row">
            <input id="code" name="code" className="code-input" placeholder="A2BC34" maxLength={6} autoComplete="off" autoCapitalize="characters" spellCheck={false} />
            <button type="submit" className="ghost">Entra <ArrowRight aria-hidden /></button>
          </div>
        </form>
        {error ? <p className="error" role="alert">{error}</p> : null}
      </section>

      <section className="home-modes" aria-labelledby="modes-title">
        <div className="card-head">
          <h2 id="modes-title">I giochi</h2>
          <span className="spacer" />
          <button type="button" className="ghost small" onClick={() => setReading("all")}><BookOpen aria-hidden /> Come si gioca</button>
        </div>
        <ul className="mode-grid">
          {MODES.map((mode) => (
            <li key={mode.id}>
              <button type="button" className="mode-tile" data-mode={mode.id} onClick={() => setReading(mode)}>
                <ModeIcon id={mode.id} />
                <span><strong>{mode.title}</strong><small>{mode.subtitle}</small></span>
              </button>
            </li>
          ))}
        </ul>
      </section>

      {reading ? (
        <Dialog title={reading === "all" ? "Come si gioca" : reading.title} onCancel={() => setReading(null)} footer={false} onSubmit={async () => {}}>
          {reading === "all" ? (
            <>
              <p><strong>Riunitevi.</strong> Uno crea la stanza, gli altri entrano con il QR o il codice. Con un solo telefono, aggiungete i nomi prima di invitare qualcuno.</p>
              <p><strong>Scegliete i giochi.</strong> Si alternano nell’ordine in cui li toccate. Vince chi ha meno punti.</p>
              <p><strong>Saltate quando volete.</strong> Ogni 15 manche c’è una pausa acqua per tutti.</p>
            </>
          ) : (
            <p>{reading.rules}</p>
          )}
        </Dialog>
      ) : null}
    </main>
  );
}

// the links shared before the room had a page of its own were /?lobby=CODE
const invited = invitedCode();
if (invited) location.replace(roomUrl(invited));
else mount(<Home />);
