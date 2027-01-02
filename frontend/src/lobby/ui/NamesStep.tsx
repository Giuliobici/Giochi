import { Plus, X } from "lucide-react";
import { useRef, useState } from "react";
import { MAX_PLAYERS, refusalOf, type Name } from "../domain/setup";
import { PhotoPick } from "./PhotoPick";

/** One phone: who is at the table. Nothing leaves the phone until they start. */
export function NamesStep({ names, onChange }: { names: Name[]; /** from the names as they are THEN: a photo takes a moment, and others are typed meanwhile */ onChange: (change: (names: Name[]) => Name[]) => void }) {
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
          const added = { id: crypto.randomUUID(), name: clean };
          onChange((now) => [...now, added]);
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
            <PhotoPick label={`Foto di ${one.name}`} photo={one.photo} onPick={(photo) => onChange((now) => now.map((other) => (other.id === one.id ? { ...other, photo } : other)))} />
            {one.name}
            <button type="button" className="ghost" aria-label={`Togli ${one.name}`} onClick={() => onChange((now) => now.filter((other) => other.id !== one.id))}>
              <X aria-hidden />
            </button>
          </li>
        ))}
      </ul>
    </>
  );
}
