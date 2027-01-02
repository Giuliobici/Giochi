import { Sparkles } from "lucide-react";
import { CHANGELOG } from "../domain/changelog";
import { Dialog } from "../../shared/ui/Dialog";

const DATE = new Intl.DateTimeFormat("it-IT", { day: "numeric", month: "long", year: "numeric" });

/**
 * The Novità window: every release, newest first, with the ones this browser
 * had not seen yet marked as new. Read-only — the single button closes it, and
 * closing is what marks them seen (see Nav).
 */
export function WhatsNew({ unseen, onClose }: { unseen: Set<string>; onClose: () => void }) {
  return (
    <Dialog
      title="Novità"
      onCancel={onClose}
      onSubmit={async () => onClose()}
      submitLabel="Ho capito"
      cancelLabel="Chiudi"
    >
      <div className="releases">
        {CHANGELOG.map((release) => (
          <section key={release.id} className={`release${unseen.has(release.id) ? " unseen" : ""}`}>
            <div className="release-head">
              <h3>{release.title}</h3>
              {unseen.has(release.id) ? (
                <span className="badge current with-icon">
                  <Sparkles aria-hidden />
                  nuovo
                </span>
              ) : null}
              <span className="spacer" />
              <span className="muted small">
                {release.version ? `v${release.version} · ` : ""}
                {DATE.format(new Date(`${release.date}T12:00:00`))}
              </span>
            </div>
            <ul>
              {release.items.map((item) => (
                <li key={item}>{item}</li>
              ))}
            </ul>
          </section>
        ))}
      </div>
    </Dialog>
  );
}
