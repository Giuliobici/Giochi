import { useEffect, useState } from "react";
import { call } from "../../shared/infrastructure/api";
import type { Session } from "../domain/session";

let asked: Promise<Session> | null = null;

/**
 * Who is here, asked once per page however many parts of it want to know.
 * Asking is also what opens the session of somebody new, so two questions at
 * once would open two.
 */
export function session(): Promise<Session> {
  asked ??= call<Session>("GET", "/api/v1/session").catch((err) => {
    asked = null;
    throw err;
  });
  return asked;
}

/** null until the server has answered */
export function useSession(): Session | null {
  const [current, setCurrent] = useState<Session | null>(null);
  useEffect(() => {
    let gone = false;
    session()
      .then((answer) => !gone && setCurrent(answer))
      .catch(() => !gone && setCurrent({ username: "", csrf: "" }));
    return () => {
      gone = true;
    };
  }, []);
  return current;
}

/** a command on the account; the session it answers with replaces the old one */
export async function account(method: "POST" | "DELETE", path: string, body: Record<string, unknown>): Promise<Session> {
  const { csrf } = await session();
  const answer = await call<Session>(method, path, body, { "X-CSRF-Token": csrf });
  asked = answer.csrf ? Promise.resolve(answer) : null;
  return answer;
}
