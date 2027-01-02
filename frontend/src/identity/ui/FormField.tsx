import { useId, type InputHTMLAttributes } from "react";
import { PasswordInput } from "./PasswordInput";

/** A labelled field and, under it, what the server found wrong with it. */
export function FormField({ label, error, hint, type, ...input }: InputHTMLAttributes<HTMLInputElement> & { label: string; error?: string; hint?: string }) {
  const id = useId();
  const props = { ...input, id, "aria-invalid": Boolean(error), "aria-describedby": error ? `${id}-error` : undefined };
  return (
    <>
      <label htmlFor={id}>{label}</label>
      {type === "password" ? <PasswordInput {...props} /> : <input {...props} type={type} />}
      {error ? <p id={`${id}-error`} className="error" role="alert">{error}</p> : hint ? <p className="hint">{hint}</p> : null}
    </>
  );
}
