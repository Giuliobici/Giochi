import { KeyRound, LogOut, Palette, Trash2, User } from "lucide-react";
import { useState } from "react";
import { mount } from "../../app/mount";
import { APP_VERSION } from "../../app/infrastructure/version";
import { ApiError, messageOf } from "../../shared/infrastructure/api";
import { Dialog } from "../../shared/ui/Dialog";
import { account, useSession } from "../infrastructure/session";
import { FormField } from "../ui/FormField";

/** the same refusal, in the words of somebody asked for their present password */
function wrongPassword(err: unknown): never {
  if (err instanceof ApiError && err.status === 401) throw new Error("La password attuale non è corretta.");
  throw err;
}

function Account() {
  const session = useSession();
  const [open, setOpen] = useState<"password" | "delete" | null>(null);
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");

  async function leave() {
    try {
      await account("POST", "/api/v1/auth/logout", {});
      location.href = "/index.html";
    } catch (err) {
      setError(messageOf(err));
    }
  }

  return (
    <div className="page account-page">
      <h1>Il tuo account</h1>
      <section className="card">
        <div className="account-head">
          <User aria-hidden />
          <span className="account-name">{session?.username}</span>
        </div>
        {notice ? <p className="hint" role="status">{notice}</p> : null}
        {error ? <p className="error" role="alert">{error}</p> : null}
        <a className="button ghost account-action" href="/aspetto.html"><Palette aria-hidden /> Aspetto dell’app</a>
        <button type="button" className="ghost account-action" onClick={() => setOpen("password")}><KeyRound aria-hidden /> Cambia password</button>
        <button type="button" className="ghost account-action" onClick={leave}><LogOut aria-hidden /> Esci</button>
        <button type="button" className="ghost danger account-action" onClick={() => setOpen("delete")}><Trash2 aria-hidden /> Elimina account</button>
      </section>
      <p className="hint">Versione {APP_VERSION}</p>

      {open === "password" ? (
        <Dialog
          title="Cambia password"
          onCancel={() => setOpen(null)}
          onSubmit={async (form) => {
            await account("POST", "/api/v1/auth/change-password", Object.fromEntries(form)).catch(wrongPassword);
            setOpen(null);
            setNotice("Password aggiornata. Gli altri dispositivi sono stati disconnessi.");
          }}
        >
          <FormField label="Password attuale" type="password" name="password" autoComplete="current-password" />
          <FormField label="Nuova password" type="password" name="newPassword" autoComplete="new-password" hint="Almeno 15 caratteri." />
        </Dialog>
      ) : null}
      {open === "delete" ? (
        <Dialog
          title="Elimina account"
          submitLabel="Elimina per sempre"
          onCancel={() => setOpen(null)}
          onSubmit={async (form) => {
            await account("DELETE", "/api/v1/account", Object.fromEntries(form)).catch(wrongPassword);
            location.href = "/index.html";
          }}
        >
          <p>L’account viene cancellato e tutti i dispositivi disconnessi. Non si può annullare.</p>
          <FormField label="Password" type="password" name="password" autoComplete="current-password" />
        </Dialog>
      ) : null}
    </div>
  );
}

mount(<Account />);
