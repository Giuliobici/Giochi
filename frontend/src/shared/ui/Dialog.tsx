// The frame of every editor: a native <dialog>, opened modal on mount.
//
// Native and not a div with a backdrop, for the same things the vanilla app
// got from it for free: focus trapped inside, Esc to close, the page behind
// inert. Esc fires `cancel`, and it is turned into onCancel — left alone the
// browser would close the dialog while the page still thinks it is open.
//
// Rebuilt for #47 ("poco intuitivi"): the title and its X stay at the top,
// the buttons stay at the bottom and only what is between them scrolls — on a
// phone the buttons used to be below the last field, out of sight. Closing is
// the X, the backdrop or Esc, and none of them throws away what was typed
// without asking; neither does Elimina, which asks inside the dialog instead
// of with the browser's confirm(). On a phone it is a sheet from the bottom,
// and a form fills the screen (see the stylesheet).

import { X } from "lucide-react";
import { useEffect, useRef, useState, type FormEvent, type ReactNode } from "react";
import { messageOf } from "../infrastructure/api";

type Asking = "discard" | "delete" | null;

export function Dialog({
  title,
  children,
  onCancel,
  onSubmit,
  onDelete,
  submitLabel = "Salva",
  cancelLabel = "Annulla",
  footer = true,
  closable = true,
}: {
  title: string;
  children: ReactNode;
  onCancel: () => void;
  /** throws the domain's refusal, which is printed above the buttons */
  onSubmit: (form: FormData) => Promise<void>;
  onDelete?: () => Promise<void>;
  submitLabel?: string;
  cancelLabel?: string;
  /** false for an editor that draws its own buttons and errors (the shares list) */
  footer?: boolean;
  /**
   * false for a dialog that must be answered with one of its buttons: no X,
   * and a tap beside it does nothing. Esc still cancels, as it always did.
   */
  closable?: boolean;
}) {
  const box = useRef<HTMLDialogElement>(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [asking, setAsking] = useState<Asking>(null);
  // something was typed or picked: closing would lose it. Only what the
  // person did counts — a field the form fills in by itself is not theirs.
  const dirty = useRef(false);
  // a press that started on the backdrop: a drag that selects text in a field
  // and ends outside it must not close the dialog
  const pressedOutside = useRef(false);
  const safe = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    const dialog = box.current!;
    if (!dialog.open) dialog.showModal();
    // the browser focuses the first thing it can, which is now the X: the
    // first field is where typing starts, as it was before the X existed
    const first = dialog.querySelector<HTMLElement>(".dialog-body :is(input, select, textarea):not([type=hidden]):not(:disabled)");
    if (first && !dialog.querySelector("[autofocus]")) first.focus();
    return () => dialog.close();
  }, []);

  useEffect(() => {
    if (asking) safe.current?.focus();
  }, [asking]);

  function close() {
    if (busy) return;
    if (footer && dirty.current) setAsking("discard");
    else onCancel();
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (asking) return;
    setBusy(true);
    setError("");
    try {
      await onSubmit(new FormData(event.currentTarget));
    } catch (err) {
      setError(messageOf(err));
    }
    setBusy(false);
  }

  async function remove() {
    if (!onDelete) return;
    setAsking(null);
    setBusy(true);
    try {
      await onDelete();
    } catch (err) {
      setError(messageOf(err));
      setBusy(false);
    }
  }

  return (
    <dialog
      ref={box}
      onCancel={(event) => {
        event.preventDefault();
        if (asking) setAsking(null);
        else if (closable) close();
        else onCancel();
      }}
      onPointerDown={(event) => {
        pressedOutside.current = event.target === box.current;
      }}
      onClick={(event) => {
        if (closable && pressedOutside.current && event.target === box.current) close();
      }}
    >
      <form
        method="dialog"
        className="dialog-frame"
        onSubmit={submit}
        onInput={() => {
          dirty.current = true;
        }}
      >
        <div className="dialog-head">
          <h2>{title}</h2>
          {closable ? (
            <button type="button" className="ghost icon-only dialog-close" aria-label="Chiudi" title="Chiudi" onClick={close}>
              <X aria-hidden />
            </button>
          ) : null}
        </div>
        <div className="dialog-body">{children}</div>
        {footer ? (
          <div className="dialog-foot">
            {error ? <p className="error">{error}</p> : null}
            {asking === "discard" ? (
              <div className="dialog-actions asking" role="alert">
                <span className="dialog-question">Quello che hai scritto non è salvato.</span>
                <button ref={safe} type="button" className="ghost" onClick={() => setAsking(null)}>
                  Continua
                </button>
                <button type="button" className="danger" onClick={onCancel}>
                  Esci senza salvare
                </button>
              </div>
            ) : asking === "delete" ? (
              <div className="dialog-actions asking" role="alert">
                <span className="dialog-question">Eliminare definitivamente? Non si può annullare.</span>
                <button ref={safe} type="button" className="ghost" onClick={() => setAsking(null)}>
                  No
                </button>
                <button type="button" className="danger" onClick={remove}>
                  Sì, elimina
                </button>
              </div>
            ) : (
              <div className="dialog-actions">
                {onDelete ? (
                  <button type="button" className="ghost danger" disabled={busy} onClick={() => setAsking("delete")}>
                    Elimina
                  </button>
                ) : null}
                <span className="spacer" />
                <button type="button" className="ghost" onClick={close}>
                  {cancelLabel}
                </button>
                <button type="submit" disabled={busy}>
                  {submitLabel}
                </button>
              </div>
            )}
          </div>
        ) : null}
      </form>
    </dialog>
  );
}

/**
 * The fields most people leave empty, folded under one line that says what
 * is in there. Open from the start when one of them already holds something:
 * a note that was written is never hidden.
 */
export function More({ label, open = false, children }: { label: string; open?: boolean; children: ReactNode }) {
  return (
    <details className="more full" open={open}>
      <summary>{label}</summary>
      <div className="fields">{children}</div>
    </details>
  );
}

/** what a number input sends back: null for empty, the typed text otherwise */
export function num(form: FormData, field: string): string | null {
  const raw = String(form.get(field) ?? "").trim();
  return raw === "" ? null : raw;
}
