import { Crown, Trash2, UserX } from "lucide-react";
import { Dialog } from "../../shared/ui/Dialog";
import type { Command, LobbySnapshot } from "../domain/lobby";
import { keepMyPhoto, photoFields } from "../infrastructure/photos";
import { PhotoPick } from "./PhotoPick";

/** A tap on somebody at the table: on oneself, one's photo; on another, what the host may do about them. */
export function PlayerSheet({ id, room: { lobby, players }, command, onClose }: { id?: string; room: LobbySnapshot; command: Command; onClose: () => void }) {
  const player = players.find((one) => one.id === id);
  if (!player) return null;
  if (player.self && !lobby.shared) {
    const put = (photo?: string) => {
      keepMyPhoto(photo);
      onClose();
      void command("photo", photoFields(photo));
    };
    return (
      <Dialog title="La tua foto" onCancel={onClose} footer={false} onSubmit={async () => {}}>
        <div className="stack">
          <PhotoPick large label="Scegli la tua foto" photo={player.photo} onPick={put} />
          <p className="hint">La vede solo chi è in questa stanza, e si cancella con lei.</p>
          {player.photo ? <button type="button" className="ghost wide" onClick={() => put()}><Trash2 aria-hidden /> Togli la foto</button> : null}
        </div>
      </Dialog>
    );
  }

  // closed at once: what the server makes of it shows on the table
  function act(action: string) {
    onClose();
    void command(action, { playerId: player!.id });
  }
  return (
    <Dialog title={player.name} onCancel={onClose} footer={false} onSubmit={async () => {}}>
      {lobby.status === "playing" ? <p className="hint">La manche in corso si annulla, senza punti per nessuno.</p> : null}
      <div className="stack">
        <button type="button" className="danger wide" onClick={() => act("remove")}><UserX aria-hidden /> Fai uscire {player.name}</button>
        {!lobby.shared && player.online && lobby.status === "waiting" ? (
          <button type="button" className="ghost wide" onClick={() => act("transfer")}><Crown aria-hidden /> Rendi organizzatore</button>
        ) : null}
      </div>
    </Dialog>
  );
}
