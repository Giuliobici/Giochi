import { useEffect, useMemo } from "react";
import { mount } from "../../app/mount";
import { Hand } from "../../game/ui/Hand";
import { invitedCode } from "../domain/invite";
import { withTablePhotos } from "../infrastructure/photos";
import { useRoom, type Connection } from "../infrastructure/useRoom";
import { JoinForm } from "../ui/JoinForm";
import { HostSetup } from "../ui/HostSetup";
import { WaitingRoom } from "../ui/WaitingRoom";

const LINE: Record<Connection, string> = {
  live: "",
  connecting: "Mi ricollego…",
  fallback: "Rete lenta, aggiorno ogni pochi secondi",
  offline: "Connessione assente, riprovo da solo…",
};

function RoomPage({ code }: { code: string }) {
  const { room: told, connection, outside, gone, busy, error, enter, command } = useRoom(code);
  // on one phone the faces are the phone's, not the room's
  const room = useMemo(() => (told?.lobby.shared ? { ...told, players: withTablePhotos(code, told.players) } : told), [told, code]);
  const status = room?.lobby.status;
  const host = room?.players.some((player) => player.self && player.host);
  useEffect(() => {
    // in braces: scrollTo answers with a promise in some browsers, and React
    // would take it for the effect's clean-up
    window.scrollTo({ top: 0 });
  }, [status]);

  return (
    <main className="page room" data-setup={status === "waiting" || undefined}>
      {outside ? <JoinForm code={code} gone={gone} onJoined={enter} /> : !room ? <p role="status">Apro la stanza…</p> : (
        <>
          {connection === "live" ? null : <p className="room-line" data-line={connection} role="status">{LINE[connection]}</p>}
          {error ? <p className="card error" role="alert">{error}</p> : null}
          {room.lobby.status !== "waiting" ? <Hand room={room} busy={busy} command={command} />
            : host ? <HostSetup room={room} busy={busy} command={command} /> : <WaitingRoom room={room} busy={busy} command={command} />}
        </>
      )}
    </main>
  );
}

const code = invitedCode();
if (code) mount(<RoomPage code={code} />);
else location.replace("/index.html");
