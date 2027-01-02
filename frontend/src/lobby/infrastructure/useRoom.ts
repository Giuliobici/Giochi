import { useEffect, useRef, useState } from "react";
import { ApiError, messageOf } from "../../shared/infrastructure/api";
import type { Command, LobbySnapshot } from "../domain/lobby";
import { decodeEvent, mergeSnapshot } from "../domain/snapshot";
import { readRoom, sendCommand } from "./rooms";

export type Connection = "connecting" | "live" | "fallback" | "offline";

/** the server speaks at least every 8 seconds: longer than this, the line is dead */
const SILENCE_MS = 12_000;
const POLL_MS = 2_500;

/**
 * A room, as long as the page is open. The socket brings every change; when it
 * drops it is taken up again by itself, and meanwhile the room is asked for
 * over HTTP. `outside` is true for somebody who is not (or no longer) in it.
 */
export function useRoom(code: string) {
  const [room, setRoom] = useState<LobbySnapshot | null>(null);
  const [connection, setConnection] = useState<Connection>("connecting");
  const [outside, setOutside] = useState(!code);
  const [gone, setGone] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const latest = useRef(room);
  latest.current = room;
  // commands go one at a time, in the order they were given: each one carries
  // the version the one before it has produced
  const queue = useRef<Promise<unknown>>(Promise.resolve());
  const waiting = useRef(0);

  function take(next: LobbySnapshot) {
    latest.current = mergeSnapshot(latest.current, next);
    setRoom(latest.current);
  }

  function enter(next: LobbySnapshot) {
    take(next);
    setOutside(false);
  }

  useEffect(() => {
    if (!code || outside) return;
    let gone = false;
    let socket: WebSocket;
    let failures = 0;
    let asking = false;
    let retry = 0;
    let poll = 0;
    let watchdog = 0;

    async function refresh() {
      if (asking) return;
      asking = true;
      try {
        const next = await readRoom(code);
        if (gone) return;
        take(next);
        if (poll) setConnection("fallback");
      } catch (err) {
        if (gone) return;
        if (err instanceof ApiError && [401, 403, 404].includes(err.status)) {
          setGone(latest.current !== null);
          latest.current = null;
          setRoom(null);
          setOutside(true);
        } else if (poll) setConnection("offline");
      } finally {
        asking = false;
      }
    }

    function fallBack() {
      if (!poll) poll = window.setInterval(refresh, POLL_MS);
      void refresh();
    }

    function connect() {
      const ws = new WebSocket(`${location.protocol === "https:" ? "wss" : "ws"}://${location.host}/api/v1/lobbies/${code}/events`);
      socket = ws;
      const listen = () => {
        clearTimeout(watchdog);
        watchdog = window.setTimeout(() => ws.close(), SILENCE_MS);
      };
      listen();
      ws.onmessage = (event) => {
        if (gone || socket !== ws) return;
        try {
          take(decodeEvent(String(event.data), code));
        } catch {
          ws.close();
          return;
        }
        failures = 0;
        listen();
        clearTimeout(grace);
        clearInterval(poll);
        poll = 0;
        setConnection("live");
      };
      ws.onclose = () => {
        if (gone || socket !== ws) return;
        clearTimeout(watchdog);
        setConnection("connecting");
        fallBack();
        retry = window.setTimeout(connect, Math.min(1000 * 2 ** failures++, 15_000));
      };
    }

    const grace = window.setTimeout(fallBack, 1200);
    connect();
    return () => {
      gone = true;
      socket.close();
      for (const timer of [grace, retry, watchdog]) clearTimeout(timer);
      clearInterval(poll);
    };
  }, [code, outside]);

  /** true when it was done; the refusal is in `error` otherwise */
  const command: Command = (action, fields = {}) => {
    const run = async () => {
      const current = latest.current;
      if (!current) return false;
      setError("");
      try {
        const next = await sendCommand(current, action, fields);
        if (next) take(next);
        else location.href = "/index.html";
        return true;
      } catch (err) {
        setError(messageOf(err));
        return false;
      }
    };
    waiting.current++;
    setBusy(true);
    const done = queue.current.then(run).finally(() => {
      if (--waiting.current === 0) setBusy(false);
    });
    queue.current = done;
    return done;
  };

  return { room, connection, outside, gone, busy, error, enter, command };
}
