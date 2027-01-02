// Which release this browser has already been shown. A per-viewer convenience
// and nothing more: in a private window, or with site data cleared, the
// Novità window simply opens again — which is the right failure.

import { CHANGELOG } from "../domain/changelog";

const KEY = "chibeve-novita-vista";

export function lastSeenId(): string | null {
  try {
    return localStorage.getItem(KEY);
  } catch {
    return null;
  }
}

export function markAllSeen() {
  try {
    localStorage.setItem(KEY, CHANGELOG[0].id);
  } catch {
    /* storage unavailable: it will be shown again, harmlessly */
  }
}

/**
 * The releases this browser has not seen, newest first. Somebody who has never
 * opened the window is shown only the latest one: the whole history on a first
 * visit is a wall of text about a past they were not part of.
 */
export function unseenReleases() {
  const seen = lastSeenId();
  if (seen == null) return CHANGELOG.slice(0, 1);
  const at = CHANGELOG.findIndex((release) => release.id === seen);
  // an id no longer in the list: treat as "saw everything but the newest"
  return at < 0 ? CHANGELOG.slice(0, 1) : CHANGELOG.slice(0, at);
}
