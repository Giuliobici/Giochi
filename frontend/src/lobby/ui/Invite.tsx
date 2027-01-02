import { Copy, Link } from "lucide-react";
import { QRCodeSVG } from "qrcode.react";
import { useState } from "react";
import { roomUrl } from "../domain/invite";

export function Invite({ code }: { code: string }) {
  const [notice, setNotice] = useState("");

  async function copy(text: string, done: string) {
    try {
      await navigator.clipboard.writeText(text);
      setNotice(done);
    } catch {
      // no clipboard here: the text itself, to be copied by hand
      setNotice(text);
    }
  }

  return (
    <section className="card invite" aria-label="Invita">
      <QRCodeSVG value={roomUrl(code)} size={124} marginSize={2} title="QR di invito alla stanza" />
      <div>
        <h2>Invita gli amici</h2>
        <p className="room-code">{code}</p>
        <div className="row-wrap">
          <button type="button" className="ghost small" onClick={() => copy(code, "Codice copiato.")}><Copy aria-hidden /> Codice</button>
          <button type="button" className="ghost small" onClick={() => copy(roomUrl(code), "Link copiato.")}><Link aria-hidden /> Link</button>
        </div>
        <p className="hint" role="status">{notice}</p>
      </div>
    </section>
  );
}
