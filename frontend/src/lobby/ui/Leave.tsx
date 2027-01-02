import { DoorOpen } from "lucide-react";
import { useState } from "react";
import { Dialog } from "../../shared/ui/Dialog";
import type { Command, Room } from "../domain/lobby";

/** The way out, for anybody at any time. It asks once: the button is next to others. */
export function Leave({ lobby, icon, command }: { lobby: Room; /** just the door, where there is no room for words */ icon?: boolean; command: Command }) {
  const [asking, setAsking] = useState(false);
  return (
    <>
      <button type="button" className={icon ? "ghost icon-only" : "ghost small"} aria-label={lobby.shared ? "Chiudi la partita" : "Esci dalla stanza"} onClick={() => setAsking(true)}>
        <DoorOpen aria-hidden /> {icon ? null : lobby.shared ? "Chiudi" : "Esci"}
      </button>
      {asking ? (
        <Dialog title={lobby.shared ? "Chiudere la partita?" : "Uscire dalla stanza?"} onCancel={() => setAsking(false)} footer={false} onSubmit={async () => {}}>
          <p>
            {lobby.shared ? "Nomi e punti si perdono. Per far uscire una persona sola, tocca il suo nome sul tavolo."
              : lobby.status === "playing" ? "La manche in corso si annulla, senza punti per nessuno. Gli altri continuano senza di te."
              : "Gli altri continuano senza di te."}
          </p>
          <div className="dialog-actions">
            <button type="button" className="ghost" onClick={() => setAsking(false)}>Resto</button>
            <button type="button" className="danger" onClick={() => command("leave")}>{lobby.shared ? "Chiudi la partita" : "Esci"}</button>
          </div>
        </Dialog>
      ) : null}
    </>
  );
}
