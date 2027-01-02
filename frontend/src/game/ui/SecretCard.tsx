import { Eye, EyeOff, Fingerprint } from "lucide-react";
import { useEffect, useState, type ReactNode } from "react";

/** A card for one's own eyes: turned by a tap, covered again when one looks away. */
export function SecretCard({ children }: { children: ReactNode }) {
  const [open, setOpen] = useState(false);
  useEffect(() => {
    const cover = () => setOpen(false);
    document.addEventListener("visibilitychange", cover);
    window.addEventListener("blur", cover);
    return () => {
      document.removeEventListener("visibilitychange", cover);
      window.removeEventListener("blur", cover);
    };
  }, []);
  return (
    <button type="button" className="secret" aria-expanded={open} onClick={() => setOpen(!open)}>
      <span key={String(open)}>
        {open ? (
          <>{children}<small><EyeOff aria-hidden /> Copri la carta</small></>
        ) : (
          <><Fingerprint aria-hidden className="secret-mark" /><strong>Solo per te</strong><small><Eye aria-hidden /> Gira la carta</small></>
        )}
      </span>
    </button>
  );
}
