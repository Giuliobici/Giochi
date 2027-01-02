import { LogIn, UserPlus } from "lucide-react";
import { useEffect, useState, type FormEvent } from "react";
import { mount } from "../../app/mount";
import { ApiError, messageOf } from "../../shared/infrastructure/api";
import { account, session } from "../infrastructure/session";
import { FormField } from "../ui/FormField";

// where the person was going. Only a path of this site: resolved and compared,
// because "/\evil.example" starts with a slash too
function safeNext() {
  const url = new URL(new URLSearchParams(location.search).get("next") ?? "/", location.origin);
  return url.origin === location.origin ? url.pathname + url.search : "/";
}

function Login() {
  const [creating, setCreating] = useState(false);
  const [refusal, setRefusal] = useState<{ message: string; field?: string }>();
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    session()
      .then((current) => {
        if (current.username) location.replace(safeNext());
      })
      .catch(() => {});
  }, []);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const fields = Object.fromEntries(new FormData(event.currentTarget));
    setBusy(true);
    setRefusal(undefined);
    try {
      await account("POST", `/api/v1/auth/${creating ? "register" : "login"}`, fields);
      location.replace(safeNext());
    } catch (err) {
      const status = err instanceof ApiError ? err.status : 0;
      const message = status === 401 ? "Nome utente o password non corretti."
        : status === 409 && creating ? "Nome utente già in uso. Scegline un altro."
        : messageOf(err);
      setRefusal({ message, field: err instanceof ApiError ? err.field : undefined });
      setBusy(false);
    }
  }

  const about = (field: string) => (refusal?.field === field ? refusal.message : undefined);

  return (
    <div className="page">
      <div className="card">
        <h1 className="with-icon">
          {creating ? <UserPlus aria-hidden /> : <LogIn aria-hidden />}
          {creating ? "Crea un account" : "Accedi"}
        </h1>
        <p className="hint">L’account serve solo a chi crea la stanza. Gli amici entrano con il codice e un nome.</p>
        <form noValidate onSubmit={submit}>
          <FormField label="Nome utente" name="username" autoComplete="username" autoCapitalize="none" spellCheck={false} autoFocus error={about("username")} />
          <FormField
            label="Password"
            type="password"
            name="password"
            autoComplete={creating ? "new-password" : "current-password"}
            error={about("password")}
            hint={creating ? "Almeno 15 caratteri. Non c’è recupero via email: conservala." : undefined}
          />
          {refusal && !refusal.field ? <p className="error" role="alert">{refusal.message}</p> : null}
          <button id="submit" type="submit" disabled={busy}>
            {creating ? "Crea account" : "Accedi"}
          </button>
        </form>
        <p className="switch">
          <button
            type="button"
            className="ghost small"
            onClick={() => {
              setCreating(!creating);
              setRefusal(undefined);
            }}
          >
            {creating ? "Ho già un account" : "Non ho un account"}
          </button>
        </p>
      </div>
    </div>
  );
}

mount(<Login />);
