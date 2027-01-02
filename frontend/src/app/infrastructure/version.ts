// The version these pages were built as, and the server's — when they differ,
// a deploy has happened under an open tab, and the page offers a reload
// instead of running old code against a new API.

import { useEffect, useState } from "react";

export const APP_VERSION: string = __APP_VERSION__;

/** asked when the tab comes back into view, and every 15 minutes while it is */
const EVERY_MS = 15 * 60 * 1000;

/** the server's version, when it is not this page's; null while they agree */
export function useNewerVersion(): string | null {
  const [newer, setNewer] = useState<string | null>(null);
  useEffect(() => {
    let stopped = false;
    async function check() {
      if (document.visibilityState !== "visible") return;
      try {
        const { version } = (await (await fetch("/api/version")).json()) as { version: string };
        if (!stopped && version && version !== APP_VERSION && APP_VERSION !== "sviluppo") setNewer(version);
      } catch {
        // offline, or the server restarting for that very deploy: next time
      }
    }
    check();
    const timer = window.setInterval(check, EVERY_MS);
    document.addEventListener("visibilitychange", check);
    return () => {
      stopped = true;
      window.clearInterval(timer);
      document.removeEventListener("visibilitychange", check);
    };
  }, []);
  return newer;
}
