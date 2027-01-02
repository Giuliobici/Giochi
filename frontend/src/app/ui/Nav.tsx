// The top bar. Hiding a link here protects nothing: the server guards every
// page and every endpoint.

import { LogIn, Martini, Palette, RefreshCw, Sparkles, User } from "lucide-react";
import { useEffect, useState } from "react";
import { useSession } from "../../identity/infrastructure/session";
import { markAllSeen, unseenReleases } from "../infrastructure/seenReleases";
import { useNewerVersion } from "../infrastructure/version";
import { WhatsNew } from "./WhatsNew";

export function Nav() {
  const session = useSession();
  const here = location.pathname.split("/").pop() || "index.html";

  const [unseen, setUnseen] = useState(() => new Set(unseenReleases().map((release) => release.id)));
  const [showingNews, setShowingNews] = useState(false);
  // it opens by itself on the home page only: never over a hand being played,
  // nor between a person and the form they came for
  useEffect(() => {
    if (session?.username && here === "index.html" && unseenReleases().length > 0) setShowingNews(true);
  }, [session?.username, here]);

  function closeNews() {
    setShowingNews(false);
    markAllSeen();
    setUnseen(new Set());
  }

  const newer = useNewerVersion();

  return (
    <nav className="topbar">
      <a href="/index.html" className="topbar-brand" aria-label="Chi beve?, la pagina iniziale">
        <Martini aria-hidden />
        <span>Chi beve?</span>
      </a>
      <span className="spacer" />
      <button type="button" className="topbar-link topbar-news" aria-label="Novità" onClick={() => setShowingNews(true)}>
        <Sparkles aria-hidden />
        <span className="topbar-label">Novità</span>
        {unseen.size > 0 ? <span className="topbar-dot" aria-label="da leggere" /> : null}
      </button>
      <a href="/aspetto.html" className="topbar-link" aria-label="Aspetto" aria-current={here === "aspetto.html" ? "page" : undefined}>
        <Palette aria-hidden />
        <span className="topbar-label">Aspetto</span>
      </a>
      {session?.username ? (
        <a
          href="/account.html"
          className="topbar-link topbar-account"
          aria-current={here === "account.html" ? "page" : undefined}
          aria-label={`Il tuo account: ${session.username}`}
        >
          <User aria-hidden />
          <span className="topbar-label">{session.username}</span>
        </a>
      ) : !session || here === "login.html" ? null : (
        <a href={`/login.html?next=${encodeURIComponent(location.pathname + location.search)}`} className="topbar-link primary">
          <LogIn aria-hidden />
          Accedi
        </a>
      )}
      {showingNews ? <WhatsNew unseen={unseen} onClose={closeNews} /> : null}
      {newer ? (
        <div className="toast" role="status">
          <RefreshCw aria-hidden />
          {`È disponibile la versione ${newer}.`}
          <button type="button" className="small" onClick={() => location.reload()}>
            Ricarica
          </button>
        </div>
      ) : null}
    </nav>
  );
}
