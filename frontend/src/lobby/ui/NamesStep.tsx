import { Plus, X } from "lucide-react";
import { useRef, useState } from "react";
import { MAX_PLAYERS, refusalOf, type Name } from "../domain/setup";

/** One phone: who is at the table. Nothing leaves the phone until they start. */
export function NamesStep({ names, onChange }: { names: Name[]; onChange: (names: Name[]) => void }) {
  const [name, setName] = useState("");
  const [refusal, setRefusal] = useState("");
  const field = useRef<HTMLInputElement>(null);

  return (
    <>
      <form
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          const clean = name.trim();
          const no = refusalOf(clean, names);
          setRefusal(no);
          field.current?.focus();
          if (no) return;
          onChange([...names, { id: crypto.randomUUID(), name: clean }]);
          setName("");
        }}
      >
        <div className="row">
          <input
            ref={field}
            autoFocus
            aria-label="Nome del giocatore"
            placeholder={names.length ? "Un altro nome" : "Il primo nome"}
            value={name}
            maxLength={20}
            autoComplete="off"
            autoCapitalize="words"
            spellCheck={false}
            enterKeyHint="done"
            disabled={names.length >= MAX_PLAYERS}
            onChange={(event) => {
              setName(event.target.value);
              setRefusal("");
            }}
          />
          <button type="submit" aria-label="Aggiungi" disabled={names.length >= MAX_PLAYERS}><Plus aria-hidden /></button>
        </div>
        {refusal ? <p className="error" role="alert">{refusal}</p> : null}
      </form>
      <ul className="names">
        {names.map((one) => (
          <li key={one.id}>
            <button type="button" className="ghost" aria-label={`Togli ${one.name}`} onClick={() => onChange(names.filter((other) => other.id !== one.id))}>
              {one.name} <X aria-hidden />
            </button>
          </li>
        ))}
      </ul>
    </>
  );
}
