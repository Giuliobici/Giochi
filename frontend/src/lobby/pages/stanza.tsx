import { useEffect } from "react";
import { mount } from "../../app/mount";
import { Hand } from "../../game/ui/Hand";
import { invitedCode } from "../domain/invite";
import { useRoom, type Connection } from "../infrastructure/useRoom";
import { JoinForm } from "../ui/JoinForm";
import { WaitingRoom } from "../ui/WaitingRoom";

const LINE: Record<Connection, string> = {
  live: "In diretta",
  connecting: "Mi ricollego…",
  fallback: "Rete lenta, aggiorno ogni pochi secondi",
  offline: "Connessione assente, riprovo da solo…",
};

function RoomPage({ code }: { code: string }) {
  const { room, connection, outside, busy, error, enter, command } = useRoom(code);
  const status = room?.lobby.status;
  useEffect(() => {
    // in braces: scrollTo answers with a promise in some browsers, and React
    // would take it for the effect's clean-up
    window.scrollTo({ top: 0 });
  }, [status]);

  return (
    <main className="page room">
      {outside ? <JoinForm code={code} onJoined={enter} /> : !room ? <p role="status">Apro la stanza…</p> : (
        <>
          <div className="room-head">
            <h1>Stanza {room.lobby.code}</h1>
            <span className="room-line" data-line={connection} role="status">{LINE[connection]}</span>
          </div>
          {error ? <p className="card error" role="alert">{error}</p> : null}
          {room.lobby.status === "waiting" ? <WaitingRoom room={room} busy={busy} command={command} /> : <Hand room={room} busy={busy} command={command} />}
        </>
      )}
    </main>
  );
}

const code = invitedCode();
if (code) mount(<RoomPage code={code} />);
else location.replace("/index.html");
