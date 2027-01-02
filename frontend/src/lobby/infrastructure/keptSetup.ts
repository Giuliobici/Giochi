import type { Setup } from "../domain/setup";

// For this tab only: a reload half-way through the names must not lose them.
const key = (code: string) => `chibeve-tavolo-${code}`;

export function readSetup(code: string): Setup | null {
  try {
    return JSON.parse(sessionStorage.getItem(key(code)) ?? "null") as Setup | null;
  } catch {
    return null;
  }
}

export function keepSetup(code: string, setup: Setup) {
  try {
    sessionStorage.setItem(key(code), JSON.stringify(setup));
  } catch {
    // no storage here: it only lasts until the page is reloaded
  }
}
