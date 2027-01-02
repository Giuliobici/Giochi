import { Crown, UserX } from "lucide-react";
import { Dialog } from "../../shared/ui/Dialog";
import type { Command, LobbySnapshot } from "../domain/lobby";

/** What the host may do about somebody at the table, at any time. */
export function PlayerSheet({ id, room: { lobby, players }, command, onClose }: { id?: string; room: LobbySnapshot; command: Command; onClose: () => void }) {
  const player = players.find((one) => one.id === id);
  if (!player || (player.self && !lobby.shared)) return null;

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
