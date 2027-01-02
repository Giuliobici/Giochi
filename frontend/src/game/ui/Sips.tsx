import { Wine } from "lucide-react";

/** What losing costs: a glass for each sip, and the number in words. */
export function Sips({ count }: { count: number }) {
  return (
    <p className="sips">
      <span aria-hidden>{Array.from({ length: count }, (_, i) => <Wine key={i} />)}</span>
      <b>{count} {count === 1 ? "sorso" : "sorsi"}</b>
    </p>
  );
}
